package com.lemon.erp.modules.ecom.mcf.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lemon.erp.common.enums.EnableStatus;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.i18n.Messages;
import com.lemon.erp.common.result.PageResult;
import com.lemon.erp.common.util.Decimals;
import com.lemon.erp.modules.wms.service.DocNoService;
import com.lemon.erp.framework.security.SecurityUtils;
import com.lemon.erp.modules.ecom.connector.AmazonSpConnector;
import com.lemon.erp.modules.ecom.connector.ConnectorContext;
import com.lemon.erp.modules.ecom.connector.ConnectorHttpException;
import com.lemon.erp.modules.ecom.entity.EcomOrder;
import com.lemon.erp.modules.ecom.entity.EcomPackage;
import com.lemon.erp.modules.ecom.entity.EcomPackageItem;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.fba.service.FbaSupport;
import com.lemon.erp.modules.ecom.mapper.EcomOrderMapper;
import com.lemon.erp.modules.ecom.mapper.EcomPackageItemMapper;
import com.lemon.erp.modules.ecom.mapper.EcomPackageMapper;
import com.lemon.erp.modules.ecom.mcf.connector.AmazonOutboundClient;
import com.lemon.erp.modules.ecom.mcf.dto.McfRequests;
import com.lemon.erp.modules.ecom.mcf.dto.McfViews;
import com.lemon.erp.modules.ecom.mcf.entity.EcomMcfItem;
import com.lemon.erp.modules.ecom.mcf.entity.EcomMcfOrder;
import com.lemon.erp.modules.ecom.mcf.mapper.EcomMcfItemMapper;
import com.lemon.erp.modules.ecom.mcf.mapper.EcomMcfOrderMapper;
import com.lemon.erp.modules.ecom.mcf.model.McfStatus;
import com.lemon.erp.modules.ecom.model.EcomOrderLogAction;
import com.lemon.erp.modules.ecom.model.EcomOrderStatus;
import com.lemon.erp.modules.ecom.model.EcomPackageStatus;
import com.lemon.erp.modules.ecom.oper.scope.EcomStoreScope;
import com.lemon.erp.modules.ecom.owh.service.EcomOwhSupport;
import com.lemon.erp.modules.ecom.owh.service.OwhPackageGuard;
import com.lemon.erp.modules.ecom.service.EcomOrderLogService;
import com.lemon.erp.modules.ecom.service.EcomPackageService;
import com.lemon.erp.modules.ecom.service.EcomSyncService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 亚马逊多渠道配送（MCF）：其他平台的自发货订单用某个亚马逊店铺的 FBA 库存配送，流程与海外仓出库一致——
 * <ol>
 *   <li>预览费用与时效（不产生费用）→ 确认后提交；提交前重新预览，费用高于确认的金额时不提交；</li>
 *   <li>提交：先在事务中登记配送单（提交中）、把包裹的发货仓改为该店铺的平台仓并检查库存，再调用亚马逊。超时等不确定的情况保持提交中，
 *       之后按订单号查询确认，不会重复下单；</li>
 *   <li>同步：亚马逊发完后取运单号，包裹按现有流程发货——从平台仓生成销售出库（库存只在这里扣减一次）、预估费用计入订单物流成本、回传原平台；</li>
 *   <li>取消：亚马逊开始拣货前可以取消，取消后包裹恢复原来的发货仓、回到待打单。</li>
 * </ol>
 * 配送单占用的包裹不能在本地打单、取消、拆分（{@link McfPackageGuard}）；亚马逊把配送单也列为一张订单，订单同步时跳过（{@link AmazonSpConnector}）
 */
@Service
@RequiredArgsConstructor
public class McfService {

    private static final String DEFAULT_COMMENT = "Thank you for your order!";
    private static final int DISPLAY_NO_MAX = 40;
    /** 提交后亚马逊仍查不到，超过这么久才认定没有收到 */
    private static final int NOT_FOUND_MINUTES = 5;

    private final EcomMcfOrderMapper mcfMapper;
    private final EcomMcfItemMapper itemMapper;
    private final McfSourceResolver resolver;
    private final AmazonOutboundClient client;
    private final FbaSupport support;
    private final EcomSyncService syncService;
    private final EcomPackageMapper packageMapper;
    private final EcomPackageItemMapper packageItemMapper;
    private final EcomOrderMapper orderMapper;
    private final EcomPackageService packageService;
    private final EcomOrderLogService orderLogService;
    private final OwhPackageGuard owhGuard;
    private final DocNoService docNoService;
    private final com.lemon.erp.modules.ecom.service.EcomTx tx;

    // ---------------------------------------------------------------- 查询

    public PageResult<EcomMcfOrder> page(long current, long size, Long amzStoreId, Long storeId, McfStatus status, String keyword) {
        Page<EcomMcfOrder> page = Page.of(current, size);
        mcfMapper.selectPageList(page, amzStoreId, storeId, status, trim(keyword));
        fillOrderNos(page.getRecords());
        return PageResult.of(page);
    }

    public Map<String, Long> statusCounts(Long amzStoreId, Long storeId, String keyword) {
        Map<String, Long> out = new LinkedHashMap<>();
        for (Map<String, Object> row : mcfMapper.countByStatus(amzStoreId, storeId, trim(keyword))) {
            out.put(String.valueOf(row.get("status")), ((Number) row.get("cnt")).longValue());
        }
        return out;
    }

    public EcomMcfOrder detail(Long id) {
        EcomMcfOrder o = EcomStoreScope.require(() -> mcfMapper.selectDetail(id), "ecom.error.mcf.notFound");
        fillOrderNos(List.of(o));
        o.setItems(itemMapper.selectByMcfId(id));
        return o;
    }

    /** 各包裹最近一张配送单（包裹列表用） */
    public List<McfViews.PackageMcf> byPackages(Collection<Long> packageIds) {
        if (packageIds == null || packageIds.isEmpty()) {
            return List.of();
        }
        Map<Long, EcomMcfOrder> latest = new LinkedHashMap<>();
        mcfMapper.selectByPackageIds(packageIds).forEach(o -> latest.putIfAbsent(o.getPackageId(), o));
        return latest.values().stream().map(o -> new McfViews.PackageMcf(o.getPackageId(), o.getId(), o.getMcfNo(), o.getStatus(), o.getAmzStoreName(),
                o.getTrackingNo(), o.getErrorMsg())).toList();
    }

    private void fillOrderNos(List<EcomMcfOrder> list) {
        if (list.isEmpty()) {
            return;
        }
        Map<Long, LinkedHashSet<String>> nos = new HashMap<>();
        for (Map<String, Object> row : mcfMapper.selectOrderNos(list.stream().map(EcomMcfOrder::getPackageId).toList())) {
            nos.computeIfAbsent(((Number) row.get("packageId")).longValue(), k -> new LinkedHashSet<>()).add(String.valueOf(row.get("orderNo")));
        }
        list.forEach(o -> o.setOrderNos(nos.containsKey(o.getPackageId()) ? String.join(",", nos.get(o.getPackageId())) : null));
    }

    // ---------------------------------------------------------------- 计划与预览

    /** 配送计划：收件人、各物料对应的亚马逊 SKU（不调用接口） */
    public McfViews.Plan plan(McfRequests.Source src) {
        EcomStore amz = resolver.amazonStore(src.amzStoreId());
        McfSourceResolver.Resolved r = resolver.resolve(src);
        EcomOrder o = r.orders().get(0);
        String address = java.util.stream.Stream.of(o.getShipAddress(), o.getShipCity(), o.getShipState(), o.getShipPostcode(), o.getShipCountry())
                .filter(StringUtils::hasText).collect(Collectors.joining(", "));
        return new McfViews.Plan(r.orderNos(), o.getShipName(), address, resolver.lines(r, amz, src.skus()));
    }

    /** 各时效的预估费用与送达时间（不产生费用） */
    public List<McfViews.PreviewOption> preview(McfRequests.Source src) {
        EcomStore amz = resolver.amazonStore(src.amzStoreId());
        McfSourceResolver.Resolved r = resolver.resolve(src);
        return preview(amz, r, resolver.lines(r, amz, src.skus()), src);
    }

    private List<McfViews.PreviewOption> preview(EcomStore amz, McfSourceResolver.Resolved r, List<McfViews.PlanLine> lines, McfRequests.Source src) {
        ConnectorContext ctx = syncService.requireContext(amz);
        return client.preview(ctx, McfSourceResolver.address(r.orders().get(0)), McfSourceResolver.items(lines, amz), features(src)).stream().map(p -> {
            BigDecimal fee = p.fees().isEmpty() ? null : p.fees().values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal rate = fee == null ? null : support.rateOrNull(p.currency(), LocalDate.now());
            return new McfViews.PreviewOption(p.speed(), p.fulfillable(), fee, p.currency(), rate == null ? null : Decimals.money(fee.multiply(rate)),
                    p.fees().entrySet().stream().map(e -> new McfViews.FeeItem(e.getKey(), e.getValue())).toList(),
                    p.earliestArrival(), p.latestArrival(), p.reasons());
        }).toList();
    }

    private static AmazonOutboundClient.Features features(McfRequests.Source src) {
        return new AmazonOutboundClient.Features(Boolean.TRUE.equals(src.blankBox()), Boolean.TRUE.equals(src.blockAmzl()));
    }

    // ---------------------------------------------------------------- 提交

    /**
     * 提交配送（产生真实费用）
     *
     * @return 配送单 ID；亚马逊拒绝时抛出原因，结果不确定时返回的配送单为提交中
     */
    public Long create(McfRequests.Create req) {
        McfRequests.Source src = req.source();
        EcomStore amz = resolver.amazonStore(src.amzStoreId());
        McfSourceResolver.Resolved r = resolver.resolve(src);
        List<McfViews.PlanLine> lines = resolver.lines(r, amz, src.skus());
        ConnectorContext ctx = syncService.requireContext(amz);
        // 重新预览：确认能配送、费用没有变高
        McfViews.PreviewOption option = preview(amz, r, lines, src).stream().filter(p -> p.speed() == req.speed()).findFirst().orElse(null);
        if (option == null || !option.fulfillable()) {
            throw new BizException("ecom.error.mcf.unfulfillable", option == null || option.reasons().isEmpty() ? "-" : String.join("; ", option.reasons()));
        }
        if (option.fee() == null) {
            throw new BizException("ecom.error.mcf.feeUnknown");
        }
        if (option.fee().compareTo(req.confirmedFee()) > 0) {
            throw new BizException("ecom.error.mcf.feeChanged", option.currency(), option.fee().toPlainString());
        }
        BigDecimal feeBase = support.toBase(option.fee(), option.currency(), LocalDate.now());
        EcomMcfOrder o = tx.call(() -> register(req, amz, r, lines, option, feeBase));
        EcomOrder first = r.orders().get(0);
        String displayNo = first.getPlatformOrderNo().length() > DISPLAY_NO_MAX ? first.getPlatformOrderNo().substring(0, DISPLAY_NO_MAX) : first.getPlatformOrderNo();
        try {
            client.create(ctx, new AmazonOutboundClient.CreateRequest(o.getSellerOrderId(), displayNo,
                    first.getOrderTime() == null ? LocalDateTime.now() : first.getOrderTime(),
                    StringUtils.hasText(req.comment()) ? req.comment().trim() : DEFAULT_COMMENT, req.speed(), McfSourceResolver.address(first),
                    McfSourceResolver.items(lines, amz), features(src)));
            mark(o.getId(), McfStatus.SUBMITTED, null);
        } catch (RuntimeException e) {
            confirmSubmitted(ctx, o, e);
        }
        return o.getId();
    }

    /** 登记配送单：锁定包裹、检查平台仓库存、改发货仓（一个事务，在调用亚马逊之前提交） */
    private EcomMcfOrder register(McfRequests.Create req, EcomStore amz, McfSourceResolver.Resolved r, List<McfViews.PlanLine> lines,
                                  McfViews.PreviewOption option, BigDecimal feeBase) {
        Long warehouseId = amz.getPlatformWarehouseId();
        Long packageId;
        Long origin = null;
        if (r.pkg() == null) {
            packageId = createPackage(r.orders().get(0), warehouseId);
        } else {
            packageId = r.pkg().getId();
            EcomPackage locked = packageService.lockPackage(packageId);
            if (locked.getStatus() != EcomPackageStatus.WAIT_LABEL) {
                throw new BizException("ecom.error.ops.packageStatusNotAllow", r.pkg().getPackageNo());
            }
            if (mcfMapper.exists(Wrappers.<EcomMcfOrder>lambdaQuery().eq(EcomMcfOrder::getPackageId, packageId).in(EcomMcfOrder::getStatus, McfStatus.ACTIVE))) {
                throw new BizException("ecom.error.mcf.packageActive", locked.getPackageNo());
            }
            owhGuard.checkReroute(locked);
            List<String> shortages = packageService.shortages(warehouseId, r.need(), r.names(), List.of(packageId));
            if (!shortages.isEmpty()) {
                throw new BizException("ecom.error.mcf.stockShort", String.join("; ", shortages));
            }
            origin = locked.getWarehouseId();
            packageMapper.update(Wrappers.<EcomPackage>lambdaUpdate().set(EcomPackage::getWarehouseId, warehouseId).set(EcomPackage::getErrorMsg, null)
                    .eq(EcomPackage::getId, packageId));
        }
        EcomMcfOrder o = new EcomMcfOrder();
        o.setMcfNo(docNoService.next(McfDocNos.MCF));
        o.setSellerOrderId(AmazonSpConnector.MCF_ORDER_PREFIX + o.getMcfNo());
        o.setPackageId(packageId);
        o.setStoreId(r.orders().get(0).getStoreId());
        o.setAmzStoreId(amz.getId());
        o.setWarehouseId(warehouseId);
        o.setOriginWarehouseId(origin);
        o.setSpeed(req.speed());
        o.setBlankBox(Boolean.TRUE.equals(req.source().blankBox()) ? 1 : 0);
        o.setBlockAmzl(Boolean.TRUE.equals(req.source().blockAmzl()) ? 1 : 0);
        o.setStatus(McfStatus.SUBMITTING);
        o.setEstFee(option.fee());
        o.setFeeCurrency(option.currency());
        o.setEstFeeBase(feeBase);
        o.setEstArrival(option.latestArrival());
        o.setSubmitTime(LocalDateTime.now());
        o.setRemark(trim(req.remark()));
        o.setCreateBy(SecurityUtils.getUserIdOrNull());
        mcfMapper.insert(o);
        for (McfViews.PlanLine l : lines) {
            EcomMcfItem it = new EcomMcfItem();
            it.setMcfId(o.getId());
            it.setMaterialId(l.materialId());
            it.setMaterialQty(l.materialQty());
            it.setSellerSku(l.sellerSku());
            it.setQty(l.qty());
            itemMapper.insert(it);
        }
        orderLogService.log(r.orders().stream().map(EcomOrder::getId).toList(), EcomOrderLogAction.PACKAGE,
                EcomOrderLogService.text("ecom.log.mcfSubmitted", o.getMcfNo(), amz.getName(), option.currency(), option.fee().toPlainString()));
        return o;
    }

    /** 本地缺货的订单：在平台仓生成包裹 */
    private Long createPackage(EcomOrder order, Long warehouseId) {
        EcomOrder fresh = orderMapper.selectByIdsForUpdate(List.of(order.getId())).get(0);
        String shortage = packageService.allocateRemainder(fresh, warehouseId);
        if (shortage != null) {
            throw new BizException("ecom.error.mcf.stockShort", shortage);
        }
        orderMapper.update(Wrappers.<EcomOrder>lambdaUpdate().set(EcomOrder::getAuditTime, LocalDateTime.now()).set(EcomOrder::getWarehouseId, warehouseId)
                .eq(EcomOrder::getId, order.getId()));
        return packageMapper.selectByOrderId(order.getId()).stream().filter(p -> p.getStatus() == EcomPackageStatus.WAIT_LABEL).findFirst()
                .orElseThrow(() -> new BizException("ecom.error.ops.packageNotFound")).getId();
    }

    /** 提交出错：按订单号查询是否已收到。已收到为已提交；明确被拒绝为失败并抛出原因；其他情况保持提交中，由同步确认 */
    private void confirmSubmitted(ConnectorContext ctx, EcomMcfOrder o, RuntimeException error) {
        AmazonOutboundClient.State state;
        try {
            state = client.find(ctx, o.getSellerOrderId());
        } catch (RuntimeException e) {
            mark(o.getId(), McfStatus.SUBMITTING, error.getMessage());
            return;
        }
        if (state != null) {
            mark(o.getId(), McfStatus.SUBMITTED, null);
        } else if (error instanceof ConnectorHttpException h && h.statusCode() >= 400 && h.statusCode() < 500) {
            finish(o.getId(), McfStatus.FAILED, null, error.getMessage());
            throw error;
        } else {
            mark(o.getId(), McfStatus.SUBMITTING, error.getMessage());
        }
    }

    private void mark(Long id, McfStatus status, String error) {
        mcfMapper.update(Wrappers.<EcomMcfOrder>lambdaUpdate().set(EcomMcfOrder::getStatus, status)
                .set(EcomMcfOrder::getErrorMsg, EcomOwhSupport.abbreviate(error)).eq(EcomMcfOrder::getId, id));
    }

    /** 结束（取消、失败）：包裹还没有发货时恢复原来的发货仓 */
    private void finish(Long id, McfStatus status, String amzStatus, String error) {
        tx.run(() -> {
            // 加锁顺序：订单、包裹、配送单
            EcomPackage p = packageService.lockPackage(mcfMapper.selectById(id).getPackageId());
            EcomMcfOrder o = mcfMapper.selectForUpdate(id);
            if (o.getStatus() == McfStatus.SHIPPED || o.getStatus() == McfStatus.CANCELLED || o.getStatus() == McfStatus.FAILED) {
                return;
            }
            mcfMapper.update(Wrappers.<EcomMcfOrder>lambdaUpdate().set(EcomMcfOrder::getStatus, status)
                    .set(amzStatus != null, EcomMcfOrder::getAmzStatus, amzStatus).set(EcomMcfOrder::getSyncTime, LocalDateTime.now())
                    .set(EcomMcfOrder::getErrorMsg, EcomOwhSupport.abbreviate(error)).eq(EcomMcfOrder::getId, id));
            if (p.getStatus() == EcomPackageStatus.WAIT_LABEL && o.getOriginWarehouseId() != null) {
                packageMapper.update(Wrappers.<EcomPackage>lambdaUpdate().set(EcomPackage::getWarehouseId, o.getOriginWarehouseId())
                        .eq(EcomPackage::getId, p.getId()));
            }
            orderLogService.log(orderIds(o.getPackageId()), EcomOrderLogAction.PACKAGE, EcomOrderLogService.text(
                    status == McfStatus.CANCELLED ? "ecom.log.mcfCancelled" : "ecom.log.mcfFailed", o.getMcfNo(), Objects.toString(error, "-")));
        });
    }

    private List<Long> orderIds(Long packageId) {
        return packageItemMapper.selectByPackageIds(List.of(packageId)).stream().map(EcomPackageItem::getOrderId).distinct().toList();
    }

    // ---------------------------------------------------------------- 同步与发货

    /** 同步全部处理中的配送单（定时任务），返回 配送单号 → 失败原因，成功的值为空串 */
    public Map<String, String> syncAll() {
        Map<String, String> out = new LinkedHashMap<>();
        for (EcomMcfOrder o : mcfMapper.selectList(Wrappers.<EcomMcfOrder>lambdaQuery().in(EcomMcfOrder::getStatus, McfStatus.SYNCING)
                .orderByAsc(EcomMcfOrder::getId))) {
            out.put(o.getMcfNo(), Objects.toString(syncQuietly(o.getId()), ""));
        }
        return out;
    }

    /** 手工同步，返回 配送单号 → 失败原因 */
    public Map<String, String> sync(List<Long> ids) {
        Map<String, String> failures = new LinkedHashMap<>();
        for (Long id : ids) {
            String error = syncQuietly(id);
            if (error != null) {
                failures.put(detail(id).getMcfNo(), error);
            }
        }
        return failures;
    }

    /** 按提交给亚马逊的订单号同步（收到配送状态通知时），没有对应的配送单返回 false */
    public boolean syncBySellerOrderId(String sellerOrderId) {
        EcomMcfOrder o = sellerOrderId == null ? null : mcfMapper.selectOne(Wrappers.<EcomMcfOrder>lambdaQuery()
                .eq(EcomMcfOrder::getSellerOrderId, sellerOrderId));
        if (o == null) {
            return false;
        }
        if (McfStatus.SYNCING.contains(o.getStatus())) {
            syncOne(o.getId());
        }
        return true;
    }

    private String syncQuietly(Long id) {
        try {
            syncOne(id);
            EcomMcfOrder after = mcfMapper.selectById(id);
            return after.getStatus() == McfStatus.OUTBOUND ? after.getErrorMsg() : null;
        } catch (BizException e) {
            mcfMapper.update(Wrappers.<EcomMcfOrder>lambdaUpdate().set(EcomMcfOrder::getErrorMsg, EcomOwhSupport.abbreviate(e.getMessage()))
                    .set(EcomMcfOrder::getSyncTime, LocalDateTime.now()).eq(EcomMcfOrder::getId, id));
            return e.getMessage();
        }
    }

    private void syncOne(Long id) {
        EcomMcfOrder o = detail(id);
        if (o.getStatus() == McfStatus.OUTBOUND) {
            ship(id);
            return;
        }
        if (!McfStatus.SYNCING.contains(o.getStatus())) {
            throw new BizException("ecom.error.mcf.notSyncable", o.getMcfNo());
        }
        ConnectorContext ctx = syncService.requireContext(support.amazonStore(o.getAmzStoreId()));
        AmazonOutboundClient.State state = client.find(ctx, o.getSellerOrderId());
        if (state == null) {
            if (o.getStatus() == McfStatus.SUBMITTING && o.getSubmitTime().plusMinutes(NOT_FOUND_MINUTES).isBefore(LocalDateTime.now())) {
                finish(id, McfStatus.FAILED, null, Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.mcf.notReceived"));
            } else {
                throw new BizException("ecom.error.mcf.amazonNotFound", o.getSellerOrderId());
            }
            return;
        }
        if ((o.getPackageStatus() == EcomPackageStatus.CANCELLED || ordersStopped(o.getPackageId())) && !TERMINAL.contains(String.valueOf(state.status()))) {
            // 订单已取消（买家取消、本地取消）但配送单还在：尽快取消，避免白白发货
            client.cancel(ctx, o.getSellerOrderId());
            state = client.find(ctx, o.getSellerOrderId());
        }
        if (state != null) {
            apply(o, state);
        }
    }

    private static final java.util.Set<String> TERMINAL = java.util.Set.of("Cancelled", "Complete", "CompletePartialled", "Unfulfillable", "Invalid");

    /** 包裹中的订单都已被平台取消 / 全额退款 */
    private boolean ordersStopped(Long packageId) {
        List<Long> ids = orderIds(packageId);
        return !ids.isEmpty() && orderMapper.selectByIds(ids).stream().allMatch(x -> x.getStatus() == EcomOrderStatus.CANCELLED || x.getStatus() == EcomOrderStatus.REFUNDED);
    }

    private void apply(EcomMcfOrder o, AmazonOutboundClient.State state) {
        String st = String.valueOf(state.status());
        switch (st) {
            case "Cancelled" -> finish(o.getId(), McfStatus.CANCELLED, st, null);
            case "Unfulfillable", "Invalid" -> finish(o.getId(), McfStatus.FAILED, st, Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.mcf.unfulfillable", st));
            case "Complete" -> {
                boolean tracked = saveShipment(o, state, McfStatus.OUTBOUND, null);
                if (tracked) {
                    ship(o.getId());
                }
            }
            case "CompletePartialled" -> saveShipment(o, state, McfStatus.EXCEPTION, Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.mcf.partial"));
            default -> update(o.getId(), McfStatus.SUBMITTED, st);
        }
    }

    private void update(Long id, McfStatus status, String amzStatus) {
        mcfMapper.update(Wrappers.<EcomMcfOrder>lambdaUpdate().set(EcomMcfOrder::getStatus, status).set(EcomMcfOrder::getAmzStatus, amzStatus)
                .set(EcomMcfOrder::getSyncTime, LocalDateTime.now()).set(EcomMcfOrder::getErrorMsg, null)
                .eq(EcomMcfOrder::getId, id).in(EcomMcfOrder::getStatus, McfStatus.SYNCING));
    }

    /** 记录运单号；亚马逊拆成多个包裹时包裹用第一个运单号，全部运单号另存。还没有运单号时保持已提交，下次再取 */
    private boolean saveShipment(EcomMcfOrder o, AmazonOutboundClient.State state, McfStatus status, String error) {
        if (state.parcels().isEmpty() && status == McfStatus.OUTBOUND) {
            update(o.getId(), McfStatus.SUBMITTED, state.status());
            return false;
        }
        AmazonOutboundClient.Parcel first = state.parcels().isEmpty() ? null : state.parcels().get(0);
        String all = state.parcels().stream().map(p -> Objects.toString(p.carrier(), "-") + " " + p.trackingNo()).distinct().collect(Collectors.joining("; "));
        return mcfMapper.update(Wrappers.<EcomMcfOrder>lambdaUpdate().set(EcomMcfOrder::getStatus, status).set(EcomMcfOrder::getAmzStatus, state.status())
                .set(first != null, EcomMcfOrder::getCarrierName, first == null ? null : cut(first.carrier() == null ? "Amazon" : first.carrier(), 64))
                .set(first != null, EcomMcfOrder::getTrackingNo, first == null ? null : cut(first.trackingNo(), 64))
                .set(EcomMcfOrder::getTrackingNos, cut(all, 500))
                .set(EcomMcfOrder::getShipTime, state.shipTime() == null ? LocalDateTime.now() : state.shipTime())
                .set(EcomMcfOrder::getSyncTime, LocalDateTime.now()).set(EcomMcfOrder::getErrorMsg, error)
                .eq(EcomMcfOrder::getId, o.getId()).in(EcomMcfOrder::getStatus, McfStatus.SYNCING)) > 0;
    }

    /**
     * 包裹发货：写入承运商、运单号、预估费用后按包裹发货的现有流程出库并回传平台；失败时保持已发货待处理，下次同步重试
     */
    private void ship(Long id) {
        EcomOwhSupport.asSystem(() -> {
            EcomMcfOrder o = mcfMapper.selectById(id);
            EcomPackage p = packageMapper.selectById(o.getPackageId());
            if (p.getStatus() == EcomPackageStatus.SHIPPED) {
                mark(id, McfStatus.SHIPPED, null);
                return;
            }
            if (p.getStatus() == EcomPackageStatus.CANCELLED) {
                mark(id, McfStatus.EXCEPTION, Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.mcf.packageCancelled", p.getPackageNo()));
                return;
            }
            tx.run(() -> {
                EcomPackage locked = packageService.lockPackage(p.getId());
                if (locked.getStatus() == EcomPackageStatus.WAIT_LABEL) {
                    packageMapper.update(Wrappers.<EcomPackage>lambdaUpdate().set(EcomPackage::getCarrier, null)
                            .set(EcomPackage::getCarrierOrderNo, o.getSellerOrderId()).set(EcomPackage::getCarrierName, o.getCarrierName())
                            .set(EcomPackage::getTrackingNo, o.getTrackingNo()).set(EcomPackage::getLabelTime, LocalDateTime.now())
                            .set(EcomPackage::getShippingCost, o.getEstFeeBase()).set(EcomPackage::getStatus, EcomPackageStatus.LABELED)
                            .set(EcomPackage::getErrorMsg, null).eq(EcomPackage::getId, p.getId()));
                    orderIds(p.getId()).forEach(packageService::recomputeOrder);
                }
            });
            Map<String, String> failures = packageService.ship(List.of(p.getId()), o.getShipTime());
            mark(id, failures.isEmpty() ? McfStatus.SHIPPED : McfStatus.OUTBOUND, failures.isEmpty() ? null : String.join("; ", failures.values()));
        });
    }

    // ---------------------------------------------------------------- 取消与人工处理

    /** 取消配送：亚马逊开始拣货后不能取消；取消请求被接受但还没有生效时，由同步更新结果 */
    public McfStatus cancel(Long id) {
        EcomMcfOrder o = detail(id);
        if (o.getStatus() != McfStatus.SUBMITTING && o.getStatus() != McfStatus.SUBMITTED) {
            throw new BizException("ecom.error.mcf.notCancellable", o.getMcfNo());
        }
        ConnectorContext ctx = syncService.requireContext(support.amazonStore(o.getAmzStoreId()));
        client.cancel(ctx, o.getSellerOrderId());
        AmazonOutboundClient.State state = client.find(ctx, o.getSellerOrderId());
        if (state != null) {
            apply(o, state);
        }
        return mcfMapper.selectById(id).getStatus();
    }

    /** 需人工处理的配送单：确认按整单发货（出库并回传平台），或结束配送单、包裹改为其他方式发货 */
    public void resolve(Long id, boolean ship) {
        EcomMcfOrder o = detail(id);
        if (o.getStatus() != McfStatus.EXCEPTION) {
            throw new BizException("ecom.error.mcf.notException", o.getMcfNo());
        }
        if (!ship) {
            finish(id, McfStatus.CANCELLED, null, null);
            return;
        }
        if (o.getTrackingNo() == null || o.getPackageStatus() == EcomPackageStatus.CANCELLED) {
            throw new BizException("ecom.error.mcf.cannotShip", o.getMcfNo());
        }
        ship(id);
        EcomMcfOrder after = mcfMapper.selectById(id);
        if (after.getStatus() != McfStatus.SHIPPED) {
            throw new BizException("ecom.error.mcf.shipFailed", Objects.toString(after.getErrorMsg(), "-"));
        }
    }

    /** 可用于配送的亚马逊店铺（选择用） */
    public List<EcomStore> stores() {
        return support.amazonStores().stream().filter(s -> s.getStatus() == EnableStatus.ENABLED && !s.demoStore() && s.getPlatformWarehouseId() != null
                && StringUtils.hasText(s.getCredentials())).map(s -> {
            EcomStore v = new EcomStore();
            v.setId(s.getId());
            v.setCode(s.getCode());
            v.setName(s.getName());
            v.setMarketplace(s.getMarketplace());
            return v;
        }).toList();
    }

    private static String trim(String s) {
        return StringUtils.hasText(s) ? s.trim() : null;
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
