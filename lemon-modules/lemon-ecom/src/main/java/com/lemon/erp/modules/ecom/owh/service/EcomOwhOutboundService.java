package com.lemon.erp.modules.ecom.owh.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lemon.erp.common.enums.EnableStatus;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.i18n.Messages;
import com.lemon.erp.common.result.PageResult;
import com.lemon.erp.common.util.Decimals;
import com.lemon.erp.modules.ecom.entity.EcomOrder;
import com.lemon.erp.modules.ecom.entity.EcomPackage;
import com.lemon.erp.modules.ecom.entity.EcomPackageItem;
import com.lemon.erp.modules.ecom.mapper.EcomOrderMapper;
import com.lemon.erp.modules.ecom.mapper.EcomPackageItemMapper;
import com.lemon.erp.modules.ecom.mapper.EcomPackageMapper;
import com.lemon.erp.modules.ecom.model.EcomLocalStatus;
import com.lemon.erp.modules.ecom.model.EcomOrderStatus;
import com.lemon.erp.modules.ecom.model.EcomPackageStatus;
import com.lemon.erp.modules.ecom.mcf.service.McfPackageGuard;
import com.lemon.erp.modules.ecom.service.EcomTx;
import com.lemon.erp.modules.ecom.owh.connector.OwhConnector;
import com.lemon.erp.modules.ecom.owh.connector.OwhContext;
import com.lemon.erp.modules.ecom.owh.connector.OwhData;
import com.lemon.erp.modules.ecom.owh.dto.OwhRequests.CancelRequest;
import com.lemon.erp.modules.ecom.owh.dto.OwhRequests.PushRequest;
import com.lemon.erp.modules.ecom.owh.dto.OwhViews.PackageOwh;
import com.lemon.erp.modules.ecom.owh.dto.OwhViews.SyncResult;
import com.lemon.erp.modules.ecom.owh.entity.EcomOwhAccount;
import com.lemon.erp.modules.ecom.owh.entity.EcomOwhOutbound;
import com.lemon.erp.modules.ecom.owh.entity.EcomOwhProduct;
import com.lemon.erp.modules.ecom.owh.entity.EcomOwhWarehouse;
import com.lemon.erp.modules.ecom.owh.mapper.EcomOwhOutboundMapper;
import com.lemon.erp.modules.ecom.owh.mapper.EcomOwhProductMapper;
import com.lemon.erp.modules.ecom.owh.model.OwhOutboundStatus;
import com.lemon.erp.modules.ecom.service.EcomPackageService;
import com.lemon.erp.modules.wms.service.DocNoService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 海外仓出库（一件代发）：发货仓是海外仓的包裹（审核后生成，待打单）不在本地打单，而是「推送海外仓」生成服务商出库单
 * （物流产品按 指定 → 包裹物流渠道对应的产品 → 仓库映射的默认产品 取；仓库映射开启自动推送时由定时任务推送）。
 * 推送失败记录原因、可重推；定时 / 手工同步出库状态，拿到运单号后包裹写入承运商与运单号，按现有流程发货
 * （生成销售出库、成本，订单发完后回传平台）；已推送的可取消，服务商已开始作业时为截单中、之后同步结果。
 * <p>
 * 包裹运费取出库单已同步的操作费 + 尾程运费（本位币），之后同步到的费用再加到订单物流成本（{@link EcomOwhFeeService}）。
 * 服务商接口在事务之外调用；批量推送、同步逐个处理，一个失败不影响其他
 */
@Service
@RequiredArgsConstructor
public class EcomOwhOutboundService {

    /** 待推送标签页的状态键 */
    public static final String PENDING = "PENDING";
    /** 自动推送每次最多处理的包裹数 */
    private static final int AUTO_PUSH_LIMIT = 200;
    /** 推送中超过这么久视为已中断 */
    private static final int PUSHING_TIMEOUT_MINUTES = 10;
    /** 服务商接口暂时不可用（结果未知）的错误 */
    private static final Set<String> UNREACHABLE = Set.of("ecom.error.owh.ioError", "ecom.error.owh.httpError", "ecom.error.owh.badResponse");

    private final EcomOwhOutboundMapper outboundMapper;
    private final EcomOwhProductMapper productMapper;
    private final EcomOwhAccountService accountService;
    private final EcomOwhFeeService feeService;
    private final EcomOwhSupport support;
    private final EcomOwhSkuService skuService;
    private final EcomPackageMapper packageMapper;
    private final EcomPackageItemMapper packageItemMapper;
    private final EcomOrderMapper orderMapper;
    private final EcomPackageService packageService;
    private final DocNoService docNoService;
    private final McfPackageGuard mcfGuard;
    private final EcomTx tx;
    private final TransactionTemplate transactionTemplate;

    // ---------------------------------------------------------------- 查询

    public PageResult<EcomOwhOutbound> page(long current, long size, Long accountId, Long warehouseId, Long storeId, OwhOutboundStatus status, String keyword) {
        Page<EcomOwhOutbound> page = Page.of(current, size);
        outboundMapper.selectPageList(page, accountId, warehouseId, storeId, status, keyword);
        fillOrderNos(page.getRecords());
        return PageResult.of(page);
    }

    /** 待推送的包裹 */
    public PageResult<EcomPackage> pending(long current, long size, Long accountId, Long warehouseId, Long storeId, String keyword) {
        Page<EcomPackage> page = Page.of(current, size);
        outboundMapper.selectPending(page, accountId, warehouseId, storeId, keyword);
        Map<Long, String> nos = orderNos(page.getRecords().stream().map(EcomPackage::getId).toList());
        page.getRecords().forEach(p -> p.setOrderNos(nos.get(p.getId())));
        return PageResult.of(page);
    }

    /** 各状态数量，含待推送 PENDING */
    public Map<String, Long> statusCounts(Long accountId, Long warehouseId, Long storeId, String keyword) {
        Map<String, Long> out = new LinkedHashMap<>();
        out.put(PENDING, outboundMapper.countPending(accountId, warehouseId, storeId, keyword));
        for (Map<String, Object> row : outboundMapper.countByStatus(accountId, warehouseId, storeId, keyword)) {
            out.put(String.valueOf(row.get("status")), ((Number) row.get("cnt")).longValue());
        }
        return out;
    }

    public EcomOwhOutbound detail(Long id) {
        EcomOwhOutbound o = id == null ? null : outboundMapper.selectDetail(id);
        if (o == null) {
            throw new BizException("ecom.error.owh.outboundNotFound");
        }
        fillOrderNos(List.of(o));
        return o;
    }

    /** 包裹的出库明细（物料编码即海外仓 SKU） */
    public List<EcomPackageItem> items(Long id) {
        return packageItemMapper.selectByPackageIds(List.of(detail(id).getPackageId()));
    }

    /** 各包裹最近一张出库单的状态（包裹列表用） */
    public List<PackageOwh> byPackages(Collection<Long> packageIds) {
        if (packageIds == null || packageIds.isEmpty()) {
            return List.of();
        }
        Map<Long, EcomOwhOutbound> latest = new LinkedHashMap<>();
        for (EcomOwhOutbound o : outboundMapper.selectByPackageIds(packageIds)) {
            latest.putIfAbsent(o.getPackageId(), o);
        }
        return latest.values().stream().map(o -> new PackageOwh(o.getPackageId(), o.getId(), o.getOutboundNo(), o.getStatus().name(), o.getOwhOrderNo(),
                o.getTrackingNo(), o.getErrorMsg(), o.getAccountName())).toList();
    }

    /** 订单的海外仓出库单（订单详情用） */
    public List<EcomOwhOutbound> byOrder(Long orderId) {
        List<EcomOwhOutbound> list = outboundMapper.selectByOrderId(orderId);
        fillOrderNos(list);
        return list;
    }

    private void fillOrderNos(List<EcomOwhOutbound> list) {
        Map<Long, String> nos = orderNos(list.stream().map(EcomOwhOutbound::getPackageId).toList());
        list.forEach(o -> o.setOrderNos(nos.get(o.getPackageId())));
    }

    private Map<Long, String> orderNos(List<Long> packageIds) {
        Map<Long, String> out = new HashMap<>();
        if (packageIds.isEmpty()) {
            return out;
        }
        Map<Long, Set<String>> sets = new HashMap<>();
        for (Map<String, Object> row : outboundMapper.selectOrderNos(new LinkedHashSet<>(packageIds))) {
            sets.computeIfAbsent(((Number) row.get("packageId")).longValue(), k -> new LinkedHashSet<>()).add(String.valueOf(row.get("orderNo")));
        }
        sets.forEach((k, v) -> out.put(k, String.join(",", v)));
        return out;
    }

    // ---------------------------------------------------------------- 推送

    /**
     * 批量推送（或重推推送失败的）包裹，逐个处理
     *
     * @return 包裹号 → 失败原因
     */
    public Map<String, String> push(PushRequest req) {
        Map<String, String> failures = new LinkedHashMap<>();
        for (Long id : req.ids()) {
            try {
                pushOne(id, req.productCode());
            } catch (BizException e) {
                EcomPackage p = packageMapper.selectById(id);
                failures.put(p == null ? String.valueOf(id) : p.getPackageNo(), e.getMessage());
            }
        }
        return failures;
    }

    /** 自动推送：仓库映射开启了自动推送、从未推送过的待打单包裹（定时任务） */
    public List<SyncResult> autoPush() {
        List<SyncResult> out = new ArrayList<>();
        for (Long id : outboundMapper.selectAutoPushPackageIds(AUTO_PUSH_LIMIT)) {
            EcomPackage p = packageMapper.selectById(id);
            try {
                pushOne(id, null);
                out.add(new SyncResult(p.getPackageNo(), 1, null));
            } catch (RuntimeException e) {
                out.add(new SyncResult(p.getPackageNo(), 0, String.valueOf(e.getMessage())));
            }
        }
        return out;
    }

    /**
     * 推送一个包裹：先登记为推送中占用包裹，再调用服务商创建出库单（事务之外），成功记为已推送，失败记为推送失败（同一包裹的失败记录复用）并抛出原因
     *
     * @return 出库单 ID
     */
    public Long pushOne(Long packageId, String productCode) {
        EcomPackage p = packageId == null ? null : packageMapper.selectDetail(packageId);
        if (p == null) {
            throw new BizException("ecom.error.ops.packageNotFound");
        }
        if (p.getStatus() != EcomPackageStatus.WAIT_LABEL) {
            throw new BizException("ecom.error.owh.packageNotWaiting", p.getPackageNo());
        }
        EcomOwhWarehouse m = accountService.mappingOf(p.getWarehouseId());
        if (m == null) {
            throw new BizException("ecom.error.owh.notOverseasWarehouse");
        }
        if (m.getStatus() == EnableStatus.DISABLED) {
            throw new BizException("ecom.error.owh.mappingDisabled", m.getWarehouseName());
        }
        EcomOwhAccount a = accountService.get(m.getAccountId());
        String product = resolveProduct(a.getId(), m, p, productCode);
        Claim claim = tx.call(() -> claim(p, a, m, product));
        Long id = claim.outbound().getId();
        OwhData.OutboundResult result;
        try {
            List<EcomPackageItem> items = packageItemMapper.selectByPackageIds(List.of(packageId));
            List<EcomOrder> orders = ordersOf(items);
            checkOrders(p, orders);
            if (product == null) {
                throw new BizException("ecom.error.owh.productRequired", p.getPackageNo());
            }
            OwhData.OutboundDraft draft = draft(p, m, product, items, orders,
                    skuService.skus(a.getId(), items.stream().map(EcomPackageItem::getMaterialId).toList()));
            result = submit(claim, support.connector(a.getProvider()), support.context(a), draft);
        } catch (RuntimeException e) {
            pushFailed(id, claim.token(), e.getMessage());
            throw e;
        }
        tx.run(() -> pushSucceeded(claim, result));
        return id;
    }

    /**
     * 向服务商创建出库单，防止重复：以前的推送结果没有确认的先按参考号查找，已存在时直接使用。发出请求之前记为结果未确认；
     * 创建失败后再查一次，服务商明确拒绝且确实查不到的才算没有提交，其余（超时、查询也失败）保持结果未确认，由取消或重推时向服务商核实
     */
    private OwhData.OutboundResult submit(Claim claim, OwhConnector connector, OwhContext ctx, OwhData.OutboundDraft draft) {
        String existing = claim.retry() && claim.unconfirmed() ? connector.findOutbound(ctx, draft.refNo(), claim.outbound().getCreateTime()) : null;
        if (existing != null) {
            return new OwhData.OutboundResult(existing, null, null, null);
        }
        Long id = claim.outbound().getId();
        if (setUnconfirmed(id, claim.token(), true) == 0) {
            throw new BizException("ecom.error.owh.outboundChanged", claim.outbound().getOutboundNo());
        }
        try {
            return connector.createOutbound(ctx, draft);
        } catch (RuntimeException e) {
            String no;
            try {
                no = connector.findOutbound(ctx, draft.refNo(), claim.outbound().getCreateTime());
            } catch (RuntimeException ignored) {
                // 查不了：结果未确认
                throw e;
            }
            if (no != null) {
                return new OwhData.OutboundResult(no, null, null, null);
            }
            // 以前的推送结果未确认时不能只凭这一次的拒绝认定没有提交
            if (!claim.unconfirmed() && e instanceof BizException b && !UNREACHABLE.contains(b.getMessageKey())) {
                setUnconfirmed(id, claim.token(), false);
            }
            throw e;
        }
    }

    private int setUnconfirmed(Long id, String token, boolean unconfirmed) {
        return outboundMapper.update(owned(id, token).set(EcomOwhOutbound::getUnconfirmed, unconfirmed ? 1 : 0));
    }

    /**
     * 服务商已受理：记为已推送。下单时返回的运单号只说明已取号、还没有出库，等同步到已出库再发货。
     * 占用超时、已被重推或取消接手的不改写新的操作，把服务商单号登记为待核对，处理之前包裹不能取消、改仓或改用其他渠道
     */
    private void pushSucceeded(Claim claim, OwhData.OutboundResult result) {
        Long id = claim.outbound().getId();
        String no = result.owhOrderNo();
        EcomOwhOutbound locked = outboundMapper.selectForUpdate(id);
        if (locked.getStatus() == OwhOutboundStatus.PUSHING && claim.token().equals(locked.getPushToken())) {
            outboundMapper.update(owned(id, claim.token()).set(EcomOwhOutbound::getOwhOrderNo, no)
                    .set(EcomOwhOutbound::getStatus, OwhOutboundStatus.PUSHED).set(EcomOwhOutbound::getEstimateFee, result.estimateFee())
                    .set(EcomOwhOutbound::getFeeCurrency, result.feeCurrency()).set(EcomOwhOutbound::getUnconfirmed, 0)
                    .set(EcomOwhOutbound::getLateOrderNo, withoutLate(locked.getLateOrderNo(), no)).set(EcomOwhOutbound::getErrorMsg, null));
            return;
        }
        if (no.equals(locked.getOwhOrderNo()) && locked.getStatus() != OwhOutboundStatus.PUSHING && locked.getStatus() != OwhOutboundStatus.FAILED) {
            // 接手的操作已经查到并处理了同一张单
            return;
        }
        String late = withoutLate(locked.getLateOrderNo(), no);
        outboundMapper.update(Wrappers.<EcomOwhOutbound>lambdaUpdate().set(EcomOwhOutbound::getLateOrderNo, late == null ? no : late + "," + no)
                .eq(EcomOwhOutbound::getId, id));
    }

    /** 从待核对的单号中去掉一个，没有剩余时为 null */
    static String withoutLate(String late, String no) {
        if (late == null) {
            return null;
        }
        String rest = Arrays.stream(late.split(",")).filter(x -> !x.equals(no)).collect(Collectors.joining(","));
        return rest.isEmpty() ? null : rest;
    }

    /**
     * 作废待核对的服务商单（占用被接手后才返回受理的）：已作废的直接清除，否则向服务商取消，成功的清除；服务商已开始作业、提交截单的保留，之后再核对。
     * 不影响出库单当前的状态
     *
     * @param confirmed 人工已在服务商后台核实处理完，不再调用接口
     * @param expectedLateOrderNo 打开弹窗时显示的全部待核对单号，人工确认时必传
     * @return 是否已全部处理
     */
    public boolean voidLate(Long id, boolean confirmed, String expectedLateOrderNo) {
        EcomOwhOutbound o = detail(id);
        if (o.getLateOrderNo() == null || o.getStatus() == OwhOutboundStatus.PUSHING
                || (confirmed || expectedLateOrderNo != null) && !o.getLateOrderNo().equals(expectedLateOrderNo)) {
            throw new BizException("ecom.error.owh.outboundChanged", o.getOutboundNo());
        }
        if (confirmed) {
            // 用户只确认了弹窗里的单号，不能顺带解除弹窗打开后新到的受理单。
            return tx.call(() -> {
                EcomOwhOutbound locked = outboundMapper.selectForUpdate(id);
                if (locked == null || locked.getStatus() == OwhOutboundStatus.PUSHING || !expectedLateOrderNo.equals(locked.getLateOrderNo())) {
                    throw new BizException("ecom.error.owh.outboundChanged", o.getOutboundNo());
                }
                outboundMapper.update(Wrappers.<EcomOwhOutbound>lambdaUpdate().set(EcomOwhOutbound::getLateOrderNo, null)
                        .eq(EcomOwhOutbound::getId, id));
                return true;
            });
        }
        EcomOwhAccount a = accountService.get(o.getAccountId());
        OwhConnector connector = support.connector(a.getProvider());
        OwhContext ctx = support.context(a);
        for (String no : o.getLateOrderNo().split(",")) {
            if (connector.queryOutbound(ctx, no).status() == OwhOutboundStatus.CANCELLED || connector.cancelOutbound(ctx, no, null)) {
                tx.run(() -> clearLate(id, no));
            }
        }
        return outboundMapper.selectById(id).getLateOrderNo() == null;
    }

    private void clearLate(Long id, String no) {
        EcomOwhOutbound locked = outboundMapper.selectForUpdate(id);
        if (locked.getLateOrderNo() != null) {
            outboundMapper.update(Wrappers.<EcomOwhOutbound>lambdaUpdate().set(EcomOwhOutbound::getLateOrderNo, withoutLate(locked.getLateOrderNo(), no))
                    .eq(EcomOwhOutbound::getId, id));
        }
    }

    /** 仍由本次操作占用的推送中出库单：推送、取消、中断确认各持有自己的标识，占用超时被接手后不能再改写 */
    private static LambdaUpdateWrapper<EcomOwhOutbound> owned(Long id, String token) {
        LambdaUpdateWrapper<EcomOwhOutbound> w = Wrappers.<EcomOwhOutbound>lambdaUpdate().eq(EcomOwhOutbound::getId, id)
                .eq(EcomOwhOutbound::getStatus, OwhOutboundStatus.PUSHING);
        return token == null ? w.isNull(EcomOwhOutbound::getPushToken) : w.eq(EcomOwhOutbound::getPushToken, token);
    }

    private static String newToken() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    /** 登记的出库单；retry 为以前推送失败过，服务商可能已经创建；unconfirmed 为以前的推送结果还没有确认 */
    private record Claim(EcomOwhOutbound outbound, String token, boolean retry, boolean unconfirmed) {
    }

    /** 调用服务商之前登记为推送中并提交：锁定包裹后检查，与多渠道配送、其他推送请求互斥；推送失败的记录复用 */
    private Claim claim(EcomPackage p, EcomOwhAccount a, EcomOwhWarehouse m, String product) {
        EcomPackage locked = packageService.lockPackage(p.getId());
        if (locked.getStatus() != EcomPackageStatus.WAIT_LABEL || !Objects.equals(locked.getWarehouseId(), p.getWarehouseId())) {
            throw new BizException("ecom.error.owh.packageNotWaiting", p.getPackageNo());
        }
        mcfGuard.check(locked);
        List<EcomOwhOutbound> existing = outboundMapper.selectList(Wrappers.<EcomOwhOutbound>lambdaQuery()
                .eq(EcomOwhOutbound::getPackageId, p.getId()).orderByDesc(EcomOwhOutbound::getId));
        if (existing.stream().anyMatch(x -> OwhOutboundStatus.ACTIVE.contains(x.getStatus()))) {
            throw new BizException("ecom.error.owh.packageAlreadyPushed", p.getPackageNo());
        }
        EcomOwhOutbound failed = existing.stream().filter(x -> x.getStatus() == OwhOutboundStatus.FAILED).findFirst().orElse(null);
        if (existing.stream().anyMatch(x -> x.getLateOrderNo() != null)) {
            // 服务商已有受理的单没有核对，再推送会重复发货
            throw new BizException("ecom.error.owh.packageLate", p.getPackageNo());
        }
        LocalDateTime now = LocalDateTime.now();
        String token = newToken();
        if (failed == null) {
            EcomOwhOutbound o = newOutbound(p, a, m, product);
            o.setStatus(OwhOutboundStatus.PUSHING);
            o.setPushTime(now);
            o.setPushCount(1);
            o.setPushToken(token);
            outboundMapper.insert(o);
            return new Claim(o, token, false, false);
        }
        boolean unconfirmed = isUnconfirmed(failed);
        if (unconfirmed && !failed.getAccountId().equals(a.getId())) {
            // 仓库改为对接另一个账号：原账号可能已经收到，要先取消核实
            throw new BizException("ecom.error.owh.packagePushUnconfirmed", p.getPackageNo());
        }
        // 取消与重推互斥：只有状态仍是推送失败的才能占用
        int claimed = outboundMapper.update(Wrappers.<EcomOwhOutbound>lambdaUpdate().set(EcomOwhOutbound::getProductCode, product)
                .set(EcomOwhOutbound::getAccountId, a.getId()).set(EcomOwhOutbound::getMappingId, m.getId())
                .set(EcomOwhOutbound::getStatus, OwhOutboundStatus.PUSHING).set(EcomOwhOutbound::getPushToken, token).set(EcomOwhOutbound::getPushTime, now)
                .set(EcomOwhOutbound::getPushCount, count(failed.getPushCount()) + 1).set(EcomOwhOutbound::getErrorMsg, null)
                .eq(EcomOwhOutbound::getId, failed.getId()).eq(EcomOwhOutbound::getStatus, OwhOutboundStatus.FAILED));
        if (claimed == 0) {
            throw new BizException("ecom.error.owh.outboundChanged", failed.getOutboundNo());
        }
        return new Claim(failed, token, true, unconfirmed);
    }

    private void pushFailed(Long id, String token, String message) {
        outboundMapper.update(owned(id, token).set(EcomOwhOutbound::getStatus, OwhOutboundStatus.FAILED)
                .set(EcomOwhOutbound::getErrorMsg, EcomOwhSupport.abbreviate(message)));
    }

    private static boolean isUnconfirmed(EcomOwhOutbound o) {
        return Integer.valueOf(1).equals(o.getUnconfirmed());
    }

    /**
     * 推送中断（进程退出等）的出库单：超时后按参考号向服务商确认，已创建的记为已推送，没有的记为推送失败（没有提交）；还在推送的不处理。
     * 确认不了的保持推送中，下次同步再确认，也可以取消
     */
    private void confirmPushing(EcomOwhOutbound o) {
        if (o.getPushTime() != null && o.getPushTime().plusMinutes(PUSHING_TIMEOUT_MINUTES).isAfter(LocalDateTime.now())) {
            return;
        }
        String owhOrderNo = createdRemotely(o);
        if (owhOrderNo == null) {
            outboundMapper.update(owned(o.getId(), o.getPushToken()).set(EcomOwhOutbound::getUnconfirmed, 0)
                    .set(EcomOwhOutbound::getStatus, OwhOutboundStatus.FAILED)
                    .set(EcomOwhOutbound::getErrorMsg, Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.owh.pushInterrupted")));
            return;
        }
        confirmRemote(o, o.getPushToken(), owhOrderNo, false);
    }

    /** 锁内读取最新待核对列表，认领远端单和移除同一单号在一次条件更新中完成。占用被接手则两者都不改。 */
    private boolean confirmRemote(EcomOwhOutbound o, String token, String no, boolean restorePushTime) {
        return tx.call(() -> {
            EcomOwhOutbound locked = outboundMapper.selectForUpdate(o.getId());
            if (locked == null || locked.getStatus() != OwhOutboundStatus.PUSHING || !Objects.equals(token, locked.getPushToken())) {
                return false;
            }
            return outboundMapper.update(owned(o.getId(), token).set(EcomOwhOutbound::getUnconfirmed, 0)
                    .set(EcomOwhOutbound::getStatus, OwhOutboundStatus.PUSHED).set(EcomOwhOutbound::getOwhOrderNo, no)
                    .set(EcomOwhOutbound::getLateOrderNo, withoutLate(locked.getLateOrderNo(), no))
                    .set(restorePushTime, EcomOwhOutbound::getPushTime, o.getPushTime()).set(EcomOwhOutbound::getErrorMsg, null)) == 1;
        });
    }

    private EcomOwhOutbound newOutbound(EcomPackage p, EcomOwhAccount a, EcomOwhWarehouse m, String product) {
        EcomOwhOutbound o = new EcomOwhOutbound();
        o.setOutboundNo(docNoService.next(EcomOwhDocNos.OUTBOUND));
        o.setPackageId(p.getId());
        o.setStoreId(p.getStoreId());
        o.setAccountId(a.getId());
        o.setMappingId(m.getId());
        o.setWarehouseId(p.getWarehouseId());
        o.setProductCode(product);
        o.setPushCount(0);
        return o;
    }

    /** 物流产品：指定的 → 包裹物流渠道对应的（启用）→ 仓库映射的默认产品 */
    private String resolveProduct(Long accountId, EcomOwhWarehouse m, EcomPackage p, String productCode) {
        if (StringUtils.hasText(productCode)) {
            return productCode.trim();
        }
        if (p.getChannelId() != null) {
            List<EcomOwhProduct> list = productMapper.selectList(Wrappers.<EcomOwhProduct>lambdaQuery().eq(EcomOwhProduct::getAccountId, accountId)
                    .eq(EcomOwhProduct::getChannelId, p.getChannelId()).eq(EcomOwhProduct::getStatus, EnableStatus.ENABLED));
            EcomOwhProduct match = list.stream().filter(x -> x.getOwhCode() == null || x.getOwhCode().equals(m.getOwhCode())).findFirst().orElse(null);
            if (match != null) {
                return match.getProductCode();
            }
        }
        return m.getDefaultProductCode();
    }

    /** 出库单内容：收件人取第一个订单；明细按物料汇总（SKU 按映射，没有时为物料编码）；申报价值为各行售价 × 件数（订单币种） */
    private static OwhData.OutboundDraft draft(EcomPackage p, EcomOwhWarehouse m, String product, List<EcomPackageItem> items, List<EcomOrder> orders,
                                               Map<Long, String> skus) {
        EcomOrder o = orders.get(0);
        OwhData.Receiver r = new OwhData.Receiver(o.getShipName(), o.getShipPhone(), o.getBuyerEmail(), o.getShipCountry(), o.getShipState(),
                o.getShipCity(), o.getShipPostcode(), o.getShipAddress());
        Map<String, OwhData.Line> lines = new LinkedHashMap<>();
        BigDecimal value = BigDecimal.ZERO;
        for (EcomPackageItem it : items) {
            String sku = skus.getOrDefault(it.getMaterialId(), StringUtils.hasText(it.getMaterialCode()) ? it.getMaterialCode() : String.valueOf(it.getMaterialId()));
            lines.merge(sku, new OwhData.Line(sku, it.getMaterialName(), it.getMaterialQty()), (x, y) -> new OwhData.Line(x.sku(), x.name(), x.qty().add(y.qty())));
            if (it.getPartMain() == null || it.getPartMain() == 1) {
                value = value.add(Decimals.nz(it.getPrice()).multiply(it.getQty()));
            }
        }
        // 海外仓只能按整件发货：汇总后仍不是整数的不能推送（进位会多发，与系统扣减的数量不一致）
        lines.replaceAll((sku, l) -> {
            if (l.qty().stripTrailingZeros().scale() > 0) {
                throw new BizException("ecom.error.owh.qtyNotInteger", sku, l.qty().stripTrailingZeros().toPlainString());
            }
            return new OwhData.Line(l.sku(), l.name(), l.qty().setScale(0, RoundingMode.UNNECESSARY));
        });
        String orderNos = orders.stream().map(EcomOrder::getPlatformOrderNo).collect(Collectors.joining(","));
        return new OwhData.OutboundDraft(p.getPackageNo(), m.getOwhCode(), product, r, new ArrayList<>(lines.values()), o.getCurrency(),
                Decimals.money(value), orderNos, p.getRemark());
    }

    private List<EcomOrder> ordersOf(List<EcomPackageItem> items) {
        Set<Long> ids = items.stream().map(EcomPackageItem::getOrderId).collect(Collectors.toCollection(LinkedHashSet::new));
        if (ids.isEmpty()) {
            return List.of();
        }
        return orderMapper.selectByIds(ids).stream().sorted(Comparator.comparing(EcomOrder::getId)).toList();
    }

    /** 推送前拦截：包裹没有订单、订单已挂起、已被取消 / 退款 */
    private static void checkOrders(EcomPackage p, List<EcomOrder> orders) {
        if (orders.isEmpty()) {
            throw new BizException("ecom.error.ops.packageEmpty", p.getPackageNo());
        }
        for (EcomOrder o : orders) {
            if (o.getLocalStatus() == EcomLocalStatus.ON_HOLD) {
                throw new BizException("ecom.error.ops.packageOrderOnHold", o.getPlatformOrderNo(), Objects.toString(o.getHoldReason(), "-"));
            }
            if (o.getLocalStatus() == EcomLocalStatus.CLOSED || o.getStatus() == EcomOrderStatus.CANCELLED || o.getStatus() == EcomOrderStatus.REFUNDED) {
                throw new BizException("ecom.error.ops.packageOrderCancelled", o.getPlatformOrderNo());
            }
        }
    }

    // ---------------------------------------------------------------- 同步与发货

    /** 同步全部处理中的出库单（定时任务），一张失败不影响其他 */
    public List<SyncResult> syncAll() {
        List<SyncResult> out = new ArrayList<>();
        for (Long id : outboundMapper.selectSyncingIds(OwhOutboundStatus.SYNCING)) {
            out.add(syncQuietly(id));
        }
        return out;
    }

    /** 批量同步（页面），返回 出库单号 → 失败原因 */
    public Map<String, String> sync(List<Long> ids) {
        Map<String, String> failures = new LinkedHashMap<>();
        for (Long id : ids) {
            SyncResult r = syncQuietly(id);
            if (r.message() != null) {
                failures.put(r.name(), r.message());
            }
        }
        return failures;
    }

    private SyncResult syncQuietly(Long id) {
        EcomOwhOutbound o = outboundMapper.selectById(id);
        String no = o == null ? String.valueOf(id) : o.getOutboundNo();
        try {
            syncOne(id);
            EcomOwhOutbound after = outboundMapper.selectById(id);
            return new SyncResult(no, 1, after == null ? null : after.getStatus() == OwhOutboundStatus.OUTBOUND ? after.getErrorMsg() : null);
        } catch (RuntimeException e) {
            recordError(id, String.valueOf(e.getMessage()));
            return new SyncResult(no, 0, String.valueOf(e.getMessage()));
        }
    }

    /**
     * 同步一张：查询服务商的出库状态；已出库且有运单号的发货（已出库但上次发货失败的直接重试发货）
     *
     * @return 同步后的状态
     */
    public OwhOutboundStatus syncOne(Long id) {
        EcomOwhOutbound o = detail(id);
        if (o.getStatus() == OwhOutboundStatus.OUTBOUND) {
            ship(id);
            return outboundMapper.selectById(id).getStatus();
        }
        if (o.getStatus() == OwhOutboundStatus.PUSHING) {
            confirmPushing(o);
            return outboundMapper.selectById(id).getStatus();
        }
        if (!OwhOutboundStatus.SYNCING.contains(o.getStatus()) || o.getOwhOrderNo() == null) {
            throw new BizException("ecom.error.owh.outboundNotSyncable", o.getOutboundNo());
        }
        EcomOwhAccount a = accountService.get(o.getAccountId());
        OwhData.OutboundState state = support.connector(a.getProvider()).queryOutbound(support.context(a), o.getOwhOrderNo());
        applyState(id, state);
        return outboundMapper.selectById(id).getStatus();
    }

    /**
     * 写入服务商状态（同步、服务商回调使用）：取消、截单中、处理中只更新状态；已出库且有运单号时记录运单号并发货
     */
    public void applyState(Long id, OwhData.OutboundState state) {
        LocalDateTime now = LocalDateTime.now();
        OwhOutboundStatus st = state.status() == null ? OwhOutboundStatus.PUSHED : state.status();
        boolean outbound = st == OwhOutboundStatus.OUTBOUND && StringUtils.hasText(state.trackingNo());
        if (st == OwhOutboundStatus.OUTBOUND && !outbound) {
            // 已出库但还没有运单号：保持已推送，下次同步再取
            st = OwhOutboundStatus.PUSHED;
        }
        OwhOutboundStatus target = st;
        transactionTemplate.executeWithoutResult(s -> {
            EcomOwhOutbound locked = outboundMapper.selectForUpdate(id);
            if (!OwhOutboundStatus.SYNCING.contains(locked.getStatus())) {
                return;
            }
            String carrier = StringUtils.hasText(state.carrier()) ? state.carrier().trim() : locked.getCarrierName();
            if (!StringUtils.hasText(carrier)) {
                carrier = productCarrier(locked);
            }
            outboundMapper.update(Wrappers.<EcomOwhOutbound>lambdaUpdate().set(EcomOwhOutbound::getStatus, target)
                    .set(state.rawStatus() != null, EcomOwhOutbound::getOwhStatus, state.rawStatus())
                    .set(outbound, EcomOwhOutbound::getTrackingNo, outbound ? state.trackingNo().trim() : null)
                    .set(outbound, EcomOwhOutbound::getCarrierName, carrier)
                    .set(outbound, EcomOwhOutbound::getOutboundTime, state.shipTime() == null ? now : state.shipTime())
                    .set(EcomOwhOutbound::getSyncTime, now).set(EcomOwhOutbound::getErrorMsg, null)
                    .eq(EcomOwhOutbound::getId, id));
        });
        if (outbound) {
            ship(id);
        }
    }

    /** 承运商：物流产品设置的承运商 → 产品名称 → 产品代码 */
    private String productCarrier(EcomOwhOutbound o) {
        EcomOwhProduct p = productMapper.selectOne(Wrappers.<EcomOwhProduct>lambdaQuery().eq(EcomOwhProduct::getAccountId, o.getAccountId())
                .eq(EcomOwhProduct::getProductCode, o.getProductCode()), false);
        if (p != null && StringUtils.hasText(p.getCarrierName())) {
            return p.getCarrierName();
        }
        if (p != null && StringUtils.hasText(p.getProductName())) {
            return p.getProductName().length() > 64 ? p.getProductName().substring(0, 64) : p.getProductName();
        }
        return o.getProductCode();
    }

    /**
     * 已出库的出库单发货：包裹写入承运商、运单号与运费（出库单待入账的操作费 + 尾程运费）、状态改为待发货，再按包裹发货的现有流程
     * 生成销售出库并回传平台；发货失败时记录原因（保持已出库，下次同步重试）。包裹已经发货（如在包裹打单页面手工发货）的直接记为已发货
     */
    void ship(Long id) {
        EcomOwhSupport.asSystem(() -> {
            EcomOwhOutbound o = outboundMapper.selectById(id);
            EcomPackage p = packageMapper.selectById(o.getPackageId());
            if (p.getStatus() == EcomPackageStatus.SHIPPED) {
                markShipped(id, p.getShipTime());
                return;
            }
            if (p.getStatus() == EcomPackageStatus.CANCELLED) {
                recordError(id, Messages.get("ecom.text.owh.packageCancelled", p.getPackageNo()));
                return;
            }
            try {
                transactionTemplate.executeWithoutResult(s -> {
                    EcomPackage locked = packageService.lockPackage(p.getId());
                    if (locked.getStatus() == EcomPackageStatus.WAIT_LABEL) {
                        BigDecimal cost = feeService.takePendingForShipment(id, p.getId());
                        packageMapper.update(Wrappers.<EcomPackage>lambdaUpdate().set(EcomPackage::getCarrier, null)
                                .set(EcomPackage::getCarrierOrderNo, o.getOwhOrderNo()).set(EcomPackage::getCarrierName, o.getCarrierName())
                                .set(EcomPackage::getTrackingNo, o.getTrackingNo()).set(EcomPackage::getLabelTime, LocalDateTime.now())
                                .set(EcomPackage::getShippingCost, cost).set(EcomPackage::getStatus, EcomPackageStatus.LABELED)
                                .set(EcomPackage::getErrorMsg, null).eq(EcomPackage::getId, p.getId()));
                        packageItemMapper.selectByPackageIds(List.of(p.getId())).stream().map(EcomPackageItem::getOrderId).distinct()
                                .forEach(packageService::recomputeOrder);
                    }
                });
            } catch (BizException e) {
                recordError(id, e.getMessage());
                return;
            }
            LocalDateTime shipTime = o.getOutboundTime() == null ? LocalDateTime.now() : o.getOutboundTime();
            Map<String, String> failures = packageService.ship(List.of(p.getId()), shipTime);
            if (failures.isEmpty()) {
                markShipped(id, shipTime);
            } else {
                recordError(id, String.join("; ", failures.values()));
            }
        });
    }

    private void markShipped(Long id, LocalDateTime shipTime) {
        outboundMapper.update(Wrappers.<EcomOwhOutbound>lambdaUpdate().set(EcomOwhOutbound::getStatus, OwhOutboundStatus.SHIPPED)
                .set(EcomOwhOutbound::getShipTime, shipTime == null ? LocalDateTime.now() : shipTime).set(EcomOwhOutbound::getErrorMsg, null)
                .eq(EcomOwhOutbound::getId, id));
    }

    // ---------------------------------------------------------------- 取消

    /**
     * 取消 / 截单：推送失败、推送中断的先核实服务商没有创建（推送超时时可能实际已创建），没有的直接取消；已推送 / 截单中的调用服务商取消（事务之外），
     * 服务商已开始作业时为截单中，之后同步结果；取消后包裹回到待推送，选择「同时取消包裹」时包裹一并取消（订单回到待审核）
     *
     * @return 取消后的状态
     */
    public OwhOutboundStatus cancel(Long id, CancelRequest req) {
        EcomOwhOutbound o = detail(id);
        OwhOutboundStatus st;
        String owhOrderNo = o.getOwhOrderNo();
        boolean unfinished = o.getStatus() == OwhOutboundStatus.FAILED || o.getStatus() == OwhOutboundStatus.PUSHING;
        boolean confirmedAbsent = req != null && Boolean.TRUE.equals(req.confirmedAbsent());
        Integer expected = req == null ? null : req.expectedPushCount();
        // 旧客户端不传推送轮次，只能确认首次推送。重推后必须重新读取并明确确认当前轮次。
        if (confirmedAbsent && expected == null) {
            expected = 1;
        }
        if ((confirmedAbsent && (!unfinished || !isUnconfirmed(o)))
                || (expected != null && !expected.equals(o.getPushCount()))) {
            throw new BizException("ecom.error.owh.outboundChanged", o.getOutboundNo());
        }
        if (unfinished) {
            owhOrderNo = settleUnfinished(o, confirmedAbsent);
        } else if (o.getStatus() != OwhOutboundStatus.PUSHED && o.getStatus() != OwhOutboundStatus.INTERCEPTING) {
            throw new BizException("ecom.error.owh.outboundNotCancellable", o.getOutboundNo());
        }
        String reason = req == null || !StringUtils.hasText(req.reason()) ? null : req.reason().trim();
        if (unfinished && owhOrderNo == null) {
            st = OwhOutboundStatus.CANCELLED;
            if (reason != null) {
                outboundMapper.update(Wrappers.<EcomOwhOutbound>lambdaUpdate().set(EcomOwhOutbound::getRemark, reason).eq(EcomOwhOutbound::getId, id));
            }
        } else {
            EcomOwhAccount a = accountService.get(o.getAccountId());
            boolean done = support.connector(a.getProvider()).cancelOutbound(support.context(a), owhOrderNo, reason);
            OwhOutboundStatus target = done ? OwhOutboundStatus.CANCELLED : OwhOutboundStatus.INTERCEPTING;
            st = transactionTemplate.execute(s -> {
                EcomOwhOutbound locked = outboundMapper.selectForUpdate(id);
                if (locked.getStatus() == OwhOutboundStatus.CANCELLED) {
                    return OwhOutboundStatus.CANCELLED;
                }
                if (locked.getStatus() != OwhOutboundStatus.PUSHED && locked.getStatus() != OwhOutboundStatus.INTERCEPTING) {
                    throw new BizException("ecom.error.owh.outboundNotCancellable", locked.getOutboundNo());
                }
                outboundMapper.update(Wrappers.<EcomOwhOutbound>lambdaUpdate().set(EcomOwhOutbound::getStatus, target)
                        .set(reason != null, EcomOwhOutbound::getRemark, reason).set(EcomOwhOutbound::getErrorMsg, null)
                        .eq(EcomOwhOutbound::getId, id));
                return target;
            });
        }
        if (st == OwhOutboundStatus.CANCELLED && req != null && Boolean.TRUE.equals(req.cancelPackage())) {
            packageService.cancel(o.getPackageId());
        }
        return st;
    }

    /**
     * 取消推送失败、推送中断的出库单：先占用（与重推互斥，正在推送的不能取消），再向服务商核实；没有创建的记为已取消，
     * 其实已创建的记为已推送、由调用方继续向服务商取消。核实不了的恢复为推送失败并抛出原因
     *
     * @param confirmedAbsent 接口核实不了时，以人工在服务商后台的确认为准（没有该出库单或已作废）
     * @return 服务商单号，没有创建的为 null
     */
    private String settleUnfinished(EcomOwhOutbound o, boolean confirmedAbsent) {
        String token = newToken();
        LocalDateTime now = LocalDateTime.now();
        int claimed = outboundMapper.update(Wrappers.<EcomOwhOutbound>lambdaUpdate().set(EcomOwhOutbound::getStatus, OwhOutboundStatus.PUSHING)
                .set(EcomOwhOutbound::getPushToken, token).set(EcomOwhOutbound::getPushTime, now).eq(EcomOwhOutbound::getId, o.getId())
                // 读详情后另一轮推送可能已再次失败，不能沿用旧快照的人工确认。
                .eq(EcomOwhOutbound::getPushCount, o.getPushCount()).eq(confirmedAbsent, EcomOwhOutbound::getUnconfirmed, 1)
                .and(w -> w.eq(EcomOwhOutbound::getStatus, OwhOutboundStatus.FAILED).or(x -> x.eq(EcomOwhOutbound::getStatus, OwhOutboundStatus.PUSHING)
                        .le(EcomOwhOutbound::getPushTime, now.minusMinutes(PUSHING_TIMEOUT_MINUTES)))));
        if (claimed == 0) {
            throw new BizException("ecom.error.owh.outboundChanged", o.getOutboundNo());
        }
        String owhOrderNo = null;
        try {
            // 占用后重新读取：等待期间其他请求可能重推过，结果未确认
            owhOrderNo = createdRemotely(outboundMapper.selectById(o.getId()));
        } catch (RuntimeException e) {
            if (!confirmedAbsent) {
                pushFailed(o.getId(), token, e.getMessage());
                throw e;
            }
        }
        boolean done = owhOrderNo == null
                ? outboundMapper.update(owned(o.getId(), token).set(EcomOwhOutbound::getUnconfirmed, 0).set(EcomOwhOutbound::getErrorMsg, null)
                        .set(EcomOwhOutbound::getPushTime, o.getPushTime()).set(EcomOwhOutbound::getStatus, OwhOutboundStatus.CANCELLED)) == 1
                : confirmRemote(o, token, owhOrderNo, true);
        if (!done) {
            throw new BizException("ecom.error.owh.outboundChanged", o.getOutboundNo());
        }
        return owhOrderNo;
    }

    /**
     * 推送失败、中断的出库单在服务商处是否其实已经创建，返回服务商单号；请求没有发出去、服务商明确没有的为 null，核实不了时抛出原因。
     * 有的服务商授权失效时按参考号查询也只返回「查不到」，没有查到的再测试一次授权，避免误认为没有创建
     */
    private String createdRemotely(EcomOwhOutbound o) {
        if (!isUnconfirmed(o)) {
            return null;
        }
        EcomPackage p = packageMapper.selectById(o.getPackageId());
        EcomOwhAccount a = accountService.get(o.getAccountId());
        OwhConnector connector = support.connector(a.getProvider());
        OwhContext ctx = support.context(a);
        String no = connector.findOutbound(ctx, p.getPackageNo(), o.getCreateTime());
        if (no == null) {
            connector.test(ctx);
        }
        return no;
    }

    private void recordError(Long id, String message) {
        outboundMapper.update(Wrappers.<EcomOwhOutbound>lambdaUpdate().set(EcomOwhOutbound::getErrorMsg, EcomOwhSupport.abbreviate(message))
                .set(EcomOwhOutbound::getSyncTime, LocalDateTime.now()).eq(EcomOwhOutbound::getId, id));
    }

    private static int count(Integer n) {
        return n == null ? 0 : n;
    }
}
