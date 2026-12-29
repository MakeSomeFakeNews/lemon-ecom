package com.lemon.erp.modules.ecom.service;

import com.lemon.erp.modules.ecom.oper.scope.EcomStoreScope;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.i18n.Messages;
import com.lemon.erp.common.result.PageResult;
import com.lemon.erp.common.util.Decimals;
import com.lemon.erp.framework.dict.DictLookup;
import com.lemon.erp.framework.excel.ImportExecutor;
import com.lemon.erp.framework.excel.ImportRequest;
import com.lemon.erp.framework.excel.ImportResult;
import com.lemon.erp.framework.excel.ImportRow;
import com.lemon.erp.framework.finance.ExchangeRateProvider;
import com.lemon.erp.framework.security.LoginUser;
import com.lemon.erp.framework.security.SecurityUtils;
import com.lemon.erp.modules.ecom.dto.OrderDraft;
import com.lemon.erp.modules.ecom.dto.OrderEditRequest;
import com.lemon.erp.modules.ecom.dto.OrderImportRow;
import com.lemon.erp.modules.ecom.dto.OrderQuery;
import com.lemon.erp.modules.ecom.dto.OutboundRequest;
import com.lemon.erp.modules.ecom.dto.ShipRequest;
import com.lemon.erp.modules.ecom.entity.EcomOrder;
import com.lemon.erp.modules.ecom.entity.EcomOrderItem;
import com.lemon.erp.modules.ecom.entity.EcomOrderTag;
import com.lemon.erp.modules.ecom.entity.EcomSettlementItem;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.mapper.EcomFeeAllocationMapper;
import com.lemon.erp.modules.ecom.mapper.EcomInboundItemMapper;
import com.lemon.erp.modules.ecom.mapper.EcomOrderItemMapper;
import com.lemon.erp.modules.ecom.mapper.EcomOrderMapper;
import com.lemon.erp.modules.ecom.mapper.EcomOrderTagMapper;
import com.lemon.erp.modules.ecom.mapper.EcomPackageItemMapper;
import com.lemon.erp.modules.ecom.mapper.EcomPackageMapper;
import com.lemon.erp.modules.ecom.mapper.EcomReturnItemMapper;
import com.lemon.erp.modules.ecom.mapper.EcomSettlementItemMapper;
import com.lemon.erp.modules.ecom.model.EcomConstants;
import com.lemon.erp.modules.ecom.model.EcomLocalStatus;
import com.lemon.erp.modules.ecom.model.EcomOrderLogAction;
import com.lemon.erp.modules.ecom.model.EcomOrderStatus;
import com.lemon.erp.modules.ecom.model.EcomOrderType;
import com.lemon.erp.modules.ecom.model.EcomPlatform;
import com.lemon.erp.modules.ecom.model.FulfillmentType;
import com.lemon.erp.modules.ecom.model.SettlementItemType;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 平台订单：导入 / 同步写入 → 匹配在线商品得到本地物料 → 出库（直接开单生成销售出库，客户为店铺对应的客户，金额按汇率折为本位币）
 * → 发货（填写运单，回传平台）。利润 = 本位币金额 − (平台费用 + 退款) × 汇率 − 商品成本 − 物流成本
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EcomOrderService {

    /** 批量锁定订单时每批的数量 */
    private static final int LOCK_BATCH = 500;
    /** 可以直接出库（不经过包裹）的处理状态 */
    private static final Set<EcomLocalStatus> OUTBOUND_ALLOWED = EnumSet.of(EcomLocalStatus.PENDING, EcomLocalStatus.EXCEPTION, EcomLocalStatus.OUT_OF_STOCK);
    /** 不能取消的处理状态（已出库的走退货退款） */
    private static final Set<EcomLocalStatus> CANCEL_DENIED = EnumSet.of(EcomLocalStatus.OUTBOUND, EcomLocalStatus.SHIPPED, EcomLocalStatus.PARTIAL,
            EcomLocalStatus.CLOSED);
    /** 不能修改收件信息的处理状态（已打单的面单上已是原地址） */
    private static final Set<EcomLocalStatus> EDIT_DENIED = EnumSet.of(EcomLocalStatus.SHIPPED, EcomLocalStatus.CLOSED, EcomLocalStatus.PARTIAL,
            EcomLocalStatus.LABELED);

    /** 平台可以补充信息的处理状态：还没有审核、没有出库 */
    private static final Set<EcomLocalStatus> REFRESH_ALLOWED = EnumSet.of(EcomLocalStatus.PENDING, EcomLocalStatus.ON_HOLD,
            EcomLocalStatus.EXCEPTION, EcomLocalStatus.OUT_OF_STOCK);
    /** 订单状态不允许出库（未付款、已取消、已有包裹等）：不是订单本身的异常，批量出库失败时不标记为异常 */
    private static final Set<String> NOT_EXCEPTION = Set.of("ecom.error.orderStatusNotAllow", "ecom.error.orderCancelledCannotOutbound",
            "ecom.error.orderUnpaid", "ecom.error.ops.orderHasPackages", "ecom.error.orderNotFound");
    private static final int EXCEPTION_MAX = 255;
    /** 订单行 ID 在平台内唯一、合并付款后不变的平台 */
    private static final Set<EcomPlatform> GLOBAL_LINE_ID = EnumSet.of(EcomPlatform.EBAY);

    private final EcomOrderMapper orderMapper;
    private final EcomOrderItemMapper itemMapper;
    private final EcomInboundItemMapper inboundItemMapper;
    private final EcomPackageMapper packageMapper;
    private final EcomPackageItemMapper packageItemMapper;
    private final EcomOrderTagMapper tagMapper;
    private final EcomStoreService storeService;
    private final EcomOutboundSupport outboundSupport;
    private final EcomPackageService packageService;
    private final ExchangeRateProvider rateProvider;
    private final EcomTaxService taxService;
    private final Validator validator;
    private final TransactionTemplate transactionTemplate;
    private final ApplicationEventPublisher eventPublisher;
    private final EcomOrderLogService logService;
    private final DictLookup dictLookup;
    private final EcomSettlementItemMapper settlementItemMapper;
    private final EcomReturnItemMapper returnItemMapper;
    private final EcomFeeAllocationMapper feeAllocationMapper;
    private final EcomTx tx;

    // ---------------------------------------------------------------- 查询

    // 数据范围按店铺授权（EcomStoreScope，接口执行期间自动过滤），不再按部门 / 制单人
    public PageResult<EcomOrder> page(long current, long size, OrderQuery query) {
        Page<EcomOrder> page = Page.of(current, size);
        orderMapper.selectPageList(page, query);
        attachTags(page.getRecords());
        attachBriefItems(page.getRecords());
        return PageResult.of(page);
    }

    /** 列表行内显示的商品（缩略图、SKU × 数量） */
    private void attachBriefItems(List<EcomOrder> orders) {
        if (orders.isEmpty()) {
            return;
        }
        Map<Long, List<EcomOrderItem>> byOrder = itemMapper.selectBriefByOrderIds(orders.stream().map(EcomOrder::getId).toList())
                .stream().collect(Collectors.groupingBy(EcomOrderItem::getOrderId));
        orders.forEach(o -> o.setItems(byOrder.getOrDefault(o.getId(), List.of())));
    }

    /** 带出订单的标签 */
    private void attachTags(List<EcomOrder> orders) {
        if (orders.isEmpty()) {
            return;
        }
        Map<Long, List<EcomOrderTag>> byOrder = tagMapper.selectByOrderIds(orders.stream().map(EcomOrder::getId).toList())
                .stream().collect(Collectors.groupingBy(EcomOrderTag::getOrderId));
        orders.forEach(o -> o.setTags(byOrder.getOrDefault(o.getId(), List.of())));
    }

    /**
     * 各处理状态的订单数（列表的状态标签页），条件与列表相同、不含处理状态
     *
     * @return 处理状态 → 订单数
     */
    // 数据范围按店铺授权（EcomStoreScope，接口执行期间自动过滤），不再按部门 / 制单人
    public Map<String, Long> statusCounts(OrderQuery query) {
        Map<String, Long> out = new LinkedHashMap<>();
        for (Map<String, Object> row : orderMapper.countByLocalStatus(query)) {
            out.put(String.valueOf(row.get("localStatus")), ((Number) row.get("cnt")).longValue());
        }
        return out;
    }

    public EcomOrder detail(Long id) {
        EcomOrder o = EcomStoreScope.require(() -> orderMapper.selectDetail(id), "ecom.error.orderNotFound");
        List<EcomOrderItem> items = outboundSupport.attachParts(itemMapper.selectByOrderId(id));
        Map<Long, Map<String, Object>> alloc = new HashMap<>();
        packageItemMapper.selectAllocated(id).forEach(r -> alloc.put(((Number) r.get("orderItemId")).longValue(), r));
        for (EcomOrderItem it : items) {
            Map<String, Object> r = alloc.get(it.getId());
            it.setAllocatedQty(r == null ? BigDecimal.ZERO : new BigDecimal(String.valueOf(r.get("qty"))));
            it.setLockedQty(r == null ? BigDecimal.ZERO : new BigDecimal(String.valueOf(r.get("locked"))));
        }
        o.setItems(items);
        o.setPackages(packageMapper.selectByOrderId(id));
        attachTags(List.of(o));
        return o;
    }

    EcomOrder require(Long id) {
        return EcomStoreScope.require(() -> orderMapper.selectById(id), "ecom.error.orderNotFound");
    }

    /**
     * 锁定订单并读取最新内容（按店铺权限）：修改状态、金额前调用，避免同步与人工操作、重复点击互相覆盖。
     * 必须是事务中的第一个读取，加锁顺序为先订单、后包裹
     */
    EcomOrder lock(Long id) {
        return EcomStoreScope.require(() -> orderMapper.selectByIdsForUpdate(List.of(id)).stream().findFirst().orElse(null), "ecom.error.orderNotFound");
    }

    /** 按平台订单号锁定店铺的订单（按 ID 顺序加锁），不在系统中的忽略 */
    void lockByOrderNos(Long storeId, List<String> orderNos) {
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < orderNos.size(); i += LOCK_BATCH) {
            orderMapper.selectList(Wrappers.<EcomOrder>lambdaQuery().select(EcomOrder::getId).eq(EcomOrder::getStoreId, storeId)
                    .in(EcomOrder::getPlatformOrderNo, orderNos.subList(i, Math.min(orderNos.size(), i + LOCK_BATCH)))).forEach(o -> ids.add(o.getId()));
        }
        List<Long> sorted = ids.stream().distinct().sorted().toList();
        for (int i = 0; i < sorted.size(); i += LOCK_BATCH) {
            orderMapper.selectByIdsForUpdate(sorted.subList(i, Math.min(sorted.size(), i + LOCK_BATCH)));
        }
    }

    public List<EcomOrderItem> items(Long orderId) {
        return itemMapper.selectByOrderId(orderId);
    }

    // ---------------------------------------------------------------- 导入 / 同步写入

    /**
     * Excel 导入：逐行校验后按 店铺 + 平台订单号 合并为订单，任何一行出错整批不导入；已存在的订单跳过
     */
    public ImportResult importRows(ImportRequest<OrderImportRow> req) {
        List<ImportResult.RowError> errors = new ArrayList<>();
        Map<String, OrderDraft> drafts = new LinkedHashMap<>();
        Map<String, Integer> firstRow = new LinkedHashMap<>();
        for (ImportRow<OrderImportRow> row : req.rows()) {
            if (row == null || row.data() == null) {
                continue;
            }
            Set<ConstraintViolation<OrderImportRow>> violations = validator.validate(row.data());
            if (!violations.isEmpty()) {
                errors.add(new ImportResult.RowError(row.rowNum(), violations.stream().map(ConstraintViolation::getMessage).distinct()
                        .sorted().collect(Collectors.joining("；"))));
                continue;
            }
            OrderImportRow r = row.data();
            EcomStore store = storeService.findByCode(r.getStoreCode());
            if (store == null) {
                errors.add(new ImportResult.RowError(row.rowNum(), Messages.get("ecom.error.storeCodeNotFound", r.getStoreCode())));
                continue;
            }
            String key = store.getId() + "|" + r.getPlatformOrderNo().trim();
            OrderDraft d = drafts.computeIfAbsent(key, k -> toDraft(store, r));
            firstRow.putIfAbsent(key, row.rowNum());
            d.getLines().add(toLine(r));
        }
        if (!errors.isEmpty()) {
            return new ImportResult(req.rows().size(), 0, errors);
        }
        int[] created = {0};
        try {
            transactionTemplate.executeWithoutResult(status -> {
                for (Map.Entry<String, OrderDraft> e : drafts.entrySet()) {
                    try {
                        if (saveDraft(e.getValue(), false)) {
                            created[0]++;
                        }
                    } catch (BizException ex) {
                        errors.add(new ImportResult.RowError(firstRow.get(e.getKey()), ex.getMessage()));
                    }
                }
                if (!errors.isEmpty()) {
                    status.setRollbackOnly();
                }
            });
        } catch (RuntimeException ex) {
            if (errors.isEmpty()) {
                throw ex;
            }
        }
        if (!errors.isEmpty()) {
            return new ImportResult(req.rows().size(), 0, errors);
        }
        return new ImportResult(drafts.size(), created[0], List.of());
    }

    private static OrderDraft toDraft(EcomStore store, OrderImportRow r) {
        OrderDraft d = new OrderDraft();
        d.setStoreId(store.getId());
        d.setPlatformOrderNo(r.getPlatformOrderNo().trim());
        d.setOrderTime(r.getOrderTime());
        d.setPaidTime(r.getPaidTime());
        d.setStatus(r.getStatus());
        d.setFulfillment(r.getFulfillment());
        d.setBuyerName(r.getBuyerName());
        d.setBuyerEmail(r.getBuyerEmail());
        d.setShipName(r.getShipName());
        d.setShipPhone(r.getShipPhone());
        d.setShipCountry(r.getShipCountry());
        d.setShipState(r.getShipState());
        d.setShipCity(r.getShipCity());
        d.setShipPostcode(r.getShipPostcode());
        d.setShipAddress(r.getShipAddress());
        d.setCurrency(r.getCurrency());
        d.setShipBy(r.getShipBy());
        d.setNote(r.getNote());
        return d;
    }

    private static OrderDraft.Line toLine(OrderImportRow r) {
        OrderDraft.Line l = new OrderDraft.Line();
        l.setPlatformLineId(r.getPlatformLineId());
        l.setSellerSku(r.getSellerSku().trim());
        l.setPlatformItemId(r.getPlatformItemId());
        l.setTitle(r.getTitle());
        l.setQty(r.getQty());
        l.setPrice(r.getPrice());
        l.setShipping(r.getShipping());
        l.setTax(r.getTax());
        l.setDiscount(r.getDiscount());
        return l;
    }

    /**
     * 写入一张订单：店铺中已有同号订单时不重复写入（同步时平台状态变化则更新状态，取消的订单关闭）
     *
     * @param updateExisting 已存在时是否更新平台状态、补充金额与收件信息（渠道同步 true，Excel 导入 false）
     * @return 是否新增
     */
    @Transactional
    public boolean saveDraft(OrderDraft d, boolean updateExisting) {
        EcomStore store = storeService.requireEnabled(d.getStoreId());
        List<String> truncated = fitColumns(d);
        EcomOrder existing = orderMapper.selectOne(Wrappers.<EcomOrder>lambdaQuery().eq(EcomOrder::getStoreId, store.getId())
                .eq(EcomOrder::getPlatformOrderNo, d.getPlatformOrderNo()));
        if (existing != null) {
            if (updateExisting) {
                EcomOrder locked = lock(existing.getId());
                boolean rerun = d.getStatus() != null && d.getStatus() != locked.getStatus() && syncStatus(locked, d.getStatus());
                // 买家取消申请在订单行上，没有返回订单行时不能当成已撤回
                if (!d.getLines().isEmpty() || d.isCancelRequested()) {
                    syncCancelRequest(orderMapper.selectById(existing.getId()), d);
                }
                boolean refreshed = refresh(existing.getId(), store, d);
                if (rerun && !refreshed) {
                    eventPublisher.publishEvent(new OrderRefreshedEvent(existing.getId()));
                }
            }
            return false;
        }
        if (d.getLines().isEmpty()) {
            if (updateExisting && d.getStatus() == EcomOrderStatus.CANCELLED) {
                // 本地没有、平台已取消且不再返回商品的订单：不需要处理
                return false;
            }
            throw new BizException("ecom.error.orderHasNoLines", d.getPlatformOrderNo());
        }
        allotOrderAmounts(d);
        EcomOrder o = new EcomOrder();
        o.setStoreId(store.getId());
        o.setPlatformOrderNo(d.getPlatformOrderNo());
        o.setOrderTime(d.getOrderTime() == null ? LocalDateTime.now() : d.getOrderTime());
        o.setStoreTime(StoreTimes.of(store, o.getOrderTime()));
        o.setPaidTime(d.getPaidTime());
        o.setStatus(d.getStatus() == null ? EcomOrderStatus.UNSHIPPED : d.getStatus());
        o.setFulfillment(d.getFulfillment() == null ? FulfillmentType.SELLER : d.getFulfillment());
        o.setBuyerName(d.getBuyerName());
        o.setBuyerEmail(d.getBuyerEmail());
        o.setShipName(d.getShipName());
        o.setShipPhone(d.getShipPhone());
        o.setShipCountry(d.getShipCountry() == null ? null : d.getShipCountry().trim().toUpperCase());
        o.setShipState(d.getShipState());
        o.setShipCity(d.getShipCity());
        o.setShipPostcode(d.getShipPostcode());
        o.setShipAddress(d.getShipAddress());
        o.setCurrency(StringUtils.hasText(d.getCurrency()) ? d.getCurrency().trim().toUpperCase() : store.getCurrency());
        o.setShipBy(d.getShipBy());
        o.setDeliverBy(d.getDeliverBy());
        o.setNote(d.getNote());
        o.setWeight(d.getWeight());
        o.setOrderType(d.getOrderType());
        o.setSourceOrderId(d.getSourceOrderId());
        o.setSourceTicketId(d.getSourceTicketId());
        o.setSourceReturnId(d.getSourceReturnId());
        o.setExchangeRate(rateOf(o.getCurrency(), o.getOrderTime().toLocalDate()));

        List<EcomOrderItem> items = new ArrayList<>();
        BigDecimal item = BigDecimal.ZERO, shipping = BigDecimal.ZERO, tax = BigDecimal.ZERO, discount = BigDecimal.ZERO;
        for (OrderDraft.Line l : d.getLines()) {
            EcomOrderItem it = newItem(l);
            items.add(it);
            item = item.add(it.getAmount());
            shipping = shipping.add(it.getShipping());
            tax = tax.add(it.getTax());
            discount = discount.add(it.getDiscount());
        }
        o.setItemAmount(item);
        o.setShippingAmount(shipping);
        o.setTaxAmount(tax);
        o.setDiscountAmount(discount);
        o.setTotalAmount(item.add(shipping).add(tax).subtract(discount));
        o.setTotalBase(Decimals.money(o.getTotalAmount().multiply(o.getExchangeRate())));
        o.setPlatformFee(estimateCommission(store, o.getTotalAmount()));
        o.setFulfillmentFee(BigDecimal.ZERO);
        o.setOtherFee(BigDecimal.ZERO);
        o.setFeeActual(0);
        o.setRefundAmount(BigDecimal.ZERO);
        o.setCostAmount(BigDecimal.ZERO);
        o.setShippingCost(BigDecimal.ZERO);
        o.setReturnFee(BigDecimal.ZERO);
        EcomOrderTax.assign(o, taxService.resolve(store.getMarketplace(), o.getShipCountry()));
        String exception = outboundSupport.match(store.getId(), items);
        o.setException(exception);
        if (o.getStatus() == EcomOrderStatus.CANCELLED) {
            o.setLocalStatus(EcomLocalStatus.CLOSED);
        } else {
            o.setLocalStatus(exception == null ? EcomLocalStatus.PENDING : EcomLocalStatus.EXCEPTION);
        }
        o.setProfit(profitOf(o));
        // 定时任务、自动化规则中没有登录用户
        LoginUser user = SecurityUtils.getUserIdOrNull() == null ? null : SecurityUtils.getLoginUser();
        o.setDeptId(user == null ? null : user.deptId());
        orderMapper.insert(o);
        items.forEach(i -> i.setOrderId(o.getId()));
        itemMapper.insertBatch(items);
        outboundSupport.saveParts(o.getId(), items);
        logService.log(o.getId(), EcomOrderLogAction.CREATE, createLogText(o, updateExisting));
        if (o.getOrderType() == EcomOrderType.RESEND && o.getSourceOrderId() != null) {
            logService.log(o.getSourceOrderId(), EcomOrderLogAction.RESEND, EcomOrderLogService.text("ecom.log.resendCreated", o.getPlatformOrderNo()));
        }
        if (!truncated.isEmpty()) {
            logService.log(o.getId(), EcomOrderLogAction.CREATE, EcomOrderLogService.text("ecom.log.addressTruncated", String.join(", ", truncated)));
        }
        syncCancelRequest(o, d);
        closeMergedUnpaid(o, store, items);
        applyEarlierSettlement(o);
        // 审单规则（同一事务中同步执行，规则出错不影响写入）
        eventPublisher.publishEvent(new OrderSavedEvent(o.getId()));
        return true;
    }

    /**
     * 结算单先于订单导入：导入时这些明细按「不挂订单」分摊到了 SKU，订单写入后改为挂订单——删除分摊结果，
     * 已确认的把实际费用回写到订单，否则同一笔费用在订单和分摊中各计一次
     */
    private void applyEarlierSettlement(EcomOrder o) {
        if (o.getOrderType() == EcomOrderType.MANUAL || o.getOrderType() == EcomOrderType.RESEND
                || !settlementItemMapper.exists(Wrappers.<EcomSettlementItem>lambdaQuery().eq(EcomSettlementItem::getPlatformOrderNo, o.getPlatformOrderNo()))) {
            return;
        }
        feeAllocationMapper.deleteByOrder(o.getStoreId(), o.getPlatformOrderNo());
        List<SettledFee> fees = settledFees(settlementItemMapper.selectConfirmedFees(o.getStoreId(), o.getPlatformOrderNo()));
        if (!fees.isEmpty()) {
            applySettlementFees(o.getStoreId(), o.getPlatformOrderNo(), fees);
        }
    }

    /** 结算明细汇总（itemType、currency、amount、amountBase）→ 回写订单的费用，不回写的类型忽略 */
    static List<SettledFee> settledFees(List<Map<String, Object>> rows) {
        List<SettledFee> out = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            SettlementItemType.OrderFee column = SettlementItemType.valueOf((String) row.get("itemType")).orderFeeColumn();
            if (column != null) {
                out.add(new SettledFee(column, (String) row.get("currency"), new BigDecimal(row.get("amount").toString()),
                        new BigDecimal(row.get("amountBase").toString())));
            }
        }
        return out;
    }

    /** 写入日志的内容：来源（同步 / 导入 / 手工 / 补发），SKU 未匹配时带上异常 */
    private static String createLogText(EcomOrder o, boolean synced) {
        String source = o.getOrderType() == EcomOrderType.MANUAL ? EcomOrderLogService.text("ecom.log.createManual")
                : o.getOrderType() == EcomOrderType.RESEND ? EcomOrderLogService.text("ecom.log.createResend")
                : EcomOrderLogService.text(synced ? "ecom.log.createSync" : "ecom.log.createImport");
        return o.getException() == null ? source : source + EcomOrderLogService.text("ecom.log.withException", o.getException());
    }

    /** 新订单写入后执行审单规则（EcomOrderOpsService 同步处理） */
    public record OrderSavedEvent(Long orderId) {
    }

    /**
     * 渠道同步发现平台状态变化：
     * <ul>
     *   <li>取消 / 退款，货还没有出库：没有打单的释放包裹并关闭；已打单（或已推送海外仓）的挂起，由人工取消面单后再关闭</li>
     *   <li>取消 / 退款，货已出库：已取消的不能再发货（未发出的包裹释放），已发货的保留平台状态（取消的订单不计入报表，成本会丢失），
     *       都在订单上提示登记退货；平台已发货但还没有出库记账的，先保持已发货以便出库</li>
     *   <li>从取消 / 退款恢复（纠纷撤销、取消申请被拒）：重新打开订单；本系统人工取消的、已登记全额退款的不恢复</li>
     *   <li>已发货的不回退为待发货：本地发货后平台状态更新有延迟</li>
     * </ul>
     *
     * @return 是否需要重新执行审单规则
     */
    private boolean syncStatus(EcomOrder o, EcomOrderStatus status) {
        boolean stopped = status == EcomOrderStatus.CANCELLED || status == EcomOrderStatus.REFUNDED;
        boolean wasStopped = o.getStatus() == EcomOrderStatus.CANCELLED || o.getStatus() == EcomOrderStatus.REFUNDED;
        if (stopped) {
            stopByPlatform(o, status);
            return false;
        }
        if (wasStopped) {
            return resumeByPlatform(o, status);
        }
        if (o.getStatus() == EcomOrderStatus.SHIPPED) {
            return false;
        }
        logPlatformStatus(o.getId(), status);
        setStatus(o.getId(), status);
        // 付款后才能自动审核
        return o.getStatus() == EcomOrderStatus.PENDING && status == EcomOrderStatus.UNSHIPPED;
    }

    private void logPlatformStatus(Long id, EcomOrderStatus status) {
        logService.log(id, EcomOrderLogAction.PLATFORM_STATUS, EcomOrderLogService.text("ecom.log.platformStatus",
                dictLookup.options("ecom_order_status").getOrDefault(status.name(), status.name())));
    }

    private void setStatus(Long id, EcomOrderStatus status) {
        orderMapper.update(Wrappers.<EcomOrder>lambdaUpdate().set(EcomOrder::getStatus, status).eq(EcomOrder::getId, id));
    }

    private void stopByPlatform(EcomOrder o, EcomOrderStatus status) {
        EcomLocalStatus local = o.getLocalStatus();
        if (local == EcomLocalStatus.CLOSED) {
            if (o.getStatus() != EcomOrderStatus.CANCELLED) {
                logPlatformStatus(o.getId(), status);
                setStatus(o.getId(), status);
            }
            return;
        }
        if (!CANCEL_DENIED.contains(local)) {
            if (o.getStatus() == EcomOrderStatus.SHIPPED) {
                return;
            }
            logPlatformStatus(o.getId(), status);
            stopUnshipped(o, status);
            return;
        }
        String notice = EcomOrderLogService.text("ecom.text.ops.platformStoppedShipped");
        boolean keep = status == EcomOrderStatus.CANCELLED && o.getStatus() == EcomOrderStatus.SHIPPED;
        if (keep && notice.equals(o.getException())) {
            return;
        }
        logPlatformStatus(o.getId(), status);
        if (!keep) {
            setStatus(o.getId(), status);
        }
        if (local == EcomLocalStatus.PARTIAL) {
            packageService.releaseOrder(o.getId());
        }
        orderMapper.update(Wrappers.<EcomOrder>lambdaUpdate().set(EcomOrder::getException, notice).eq(EcomOrder::getId, o.getId()));
    }

    /** 货还没有出库的订单被取消 / 全额退款：已打单的挂起，否则释放包裹并关闭；退款的订单没有收入，按全额退款计算利润 */
    private void stopUnshipped(EcomOrder o, EcomOrderStatus status) {
        if (packageService.hasLabeled(o.getId())) {
            orderMapper.update(Wrappers.<EcomOrder>lambdaUpdate().set(EcomOrder::getStatus, status)
                    .set(EcomOrder::getHoldPrevStatus, o.getLocalStatus() == EcomLocalStatus.ON_HOLD ? o.getHoldPrevStatus() : o.getLocalStatus())
                    .set(EcomOrder::getLocalStatus, EcomLocalStatus.ON_HOLD).set(EcomOrder::getHoldRuleId, null)
                    .set(EcomOrder::getHoldReason, EcomOrderLogService.text("ecom.text.ops.platformCancelledHold")).eq(EcomOrder::getId, o.getId()));
            return;
        }
        packageService.releaseOrder(o.getId());
        o.setStatus(status);
        if (status == EcomOrderStatus.REFUNDED) {
            o.setRefundAmount(Decimals.nz(o.getTotalAmount()).max(Decimals.nz(o.getRefundAmount())));
        }
        orderMapper.update(Wrappers.<EcomOrder>lambdaUpdate().set(EcomOrder::getStatus, status).set(EcomOrder::getLocalStatus, EcomLocalStatus.CLOSED)
                .set(EcomOrder::getRefundAmount, o.getRefundAmount()).set(EcomOrder::getProfit, profitOf(o))
                .set(EcomOrder::getVatAmount, o.getVatAmount()).set(EcomOrder::getWithheldTax, o.getWithheldTax())
                .set(EcomOrder::getHoldPrevStatus, null).set(EcomOrder::getHoldReason, null).set(EcomOrder::getHoldRuleId, null)
                .eq(EcomOrder::getId, o.getId()));
    }

    /** 平台从取消 / 退款恢复 */
    private boolean resumeByPlatform(EcomOrder o, EcomOrderStatus status) {
        if (logService.has(o.getId(), EcomOrderLogAction.CANCEL)) {
            return false;
        }
        BigDecimal refund = settledRefund(o).max(registeredRefund(o.getId()));
        if (refund.signum() > 0 && refund.compareTo(Decimals.nz(o.getTotalAmount())) >= 0) {
            return false;
        }
        logPlatformStatus(o.getId(), status);
        Long id = o.getId();
        if (CANCEL_DENIED.contains(o.getLocalStatus()) && o.getLocalStatus() != EcomLocalStatus.CLOSED) {
            boolean notice = EcomOrderLogService.text("ecom.text.ops.platformStoppedShipped").equals(o.getException());
            orderMapper.update(Wrappers.<EcomOrder>lambdaUpdate()
                    .set(EcomOrder::getStatus, o.getLocalStatus() == EcomLocalStatus.SHIPPED ? EcomOrderStatus.SHIPPED : status)
                    .set(notice, EcomOrder::getException, null).eq(EcomOrder::getId, id));
            return false;
        }
        o.setStatus(status);
        o.setRefundAmount(refund);
        orderMapper.update(Wrappers.<EcomOrder>lambdaUpdate().set(EcomOrder::getStatus, status).set(EcomOrder::getRefundAmount, refund)
                .set(EcomOrder::getProfit, profitOf(o)).set(EcomOrder::getVatAmount, o.getVatAmount())
                .set(EcomOrder::getWithheldTax, o.getWithheldTax()).eq(EcomOrder::getId, id));
        if (o.getLocalStatus() == EcomLocalStatus.CLOSED) {
            String exception = outboundSupport.matchAndSave(o.getStoreId(), itemMapper.selectByOrderId(id));
            orderMapper.update(Wrappers.<EcomOrder>lambdaUpdate().set(EcomOrder::getException, exception)
                    .set(EcomOrder::getLocalStatus, exception == null ? EcomLocalStatus.PENDING : EcomLocalStatus.EXCEPTION).eq(EcomOrder::getId, id));
        } else if (o.getLocalStatus() == EcomLocalStatus.ON_HOLD
                && EcomOrderLogService.text("ecom.text.ops.platformCancelledHold").equals(o.getHoldReason())) {
            releaseHold(o);
        }
        return true;
    }

    /**
     * 渠道同步再次取到已有的订单：待付款的订单平台往往不给金额和收件信息，付款后才有。
     * 未处理的订单按平台更新行件数、金额；收件信息只补空的，不覆盖已填写（可能是人工修改）的
     *
     * @return 是否已重新执行审单规则
     */
    private boolean refresh(Long id, EcomStore store, OrderDraft d) {
        EcomOrder o = orderMapper.selectById(id);
        if (!REFRESH_ALLOWED.contains(o.getLocalStatus()) || packageService.hasActive(id)) {
            warnLinesChanged(o, d);
            warnCurrencyChanged(o, d);
            warnFulfillmentChanged(o, d);
            return false;
        }
        List<String> changes = new ArrayList<>();
        BigDecimal before = Decimals.nz(o.getTotalAmount());
        String currencyBefore = o.getCurrency();
        if (fulfillmentChanged(o, d)) {
            changes.add(EcomOrderLogService.text("ecom.log.refreshFulfillment", fulfillmentName(o.getFulfillment()), fulfillmentName(d.getFulfillment())));
            o.setFulfillment(d.getFulfillment());
            if (o.getLocalStatus() == EcomLocalStatus.OUT_OF_STOCK) {
                // 缺货是按原来的发货仓判断的
                o.setLocalStatus(EcomLocalStatus.PENDING);
                orderMapper.update(Wrappers.<EcomOrder>lambdaUpdate().set(EcomOrder::getException, null).eq(EcomOrder::getId, id));
                o.setException(null);
            }
        }
        if (refreshAmounts(o, d)) {
            changes.add(EcomOrderLogService.text("ecom.log.refreshAmount", before.toPlainString(), o.getTotalAmount().toPlainString()));
            if (!Objects.equals(currencyBefore, o.getCurrency())) {
                changes.add(EcomOrderLogService.text("ecom.log.refreshCurrency", currencyBefore, o.getCurrency()));
            }
            o.setPlatformFee(estimateCommission(store, o.getTotalAmount()));
            if (Integer.valueOf(1).equals(o.getFeeActual())) {
                // 已有确认的结算单：实际费用以结算为准（按新的币种、汇率重新折算），没有结算佣金的才用估算
                setSettledFees(o, settledFees(settlementItemMapper.selectConfirmedFees(o.getStoreId(), o.getPlatformOrderNo())));
            }
        }
        boolean address = !StringUtils.hasText(o.getShipAddress()) && StringUtils.hasText(d.getShipAddress())
                || !StringUtils.hasText(o.getShipCountry()) && StringUtils.hasText(d.getShipCountry());
        if (address) {
            changes.add(EcomOrderLogService.text("ecom.log.refreshAddress"));
            o.setShipCountry(fill(o.getShipCountry(), d.getShipCountry() == null ? null : d.getShipCountry().trim().toUpperCase()));
            EcomOrderTax.assign(o, taxService.resolve(store.getMarketplace(), o.getShipCountry()));
        }
        o.setShipName(fill(o.getShipName(), d.getShipName()));
        o.setShipPhone(fill(o.getShipPhone(), d.getShipPhone()));
        o.setShipState(fill(o.getShipState(), d.getShipState()));
        o.setShipCity(fill(o.getShipCity(), d.getShipCity()));
        o.setShipPostcode(fill(o.getShipPostcode(), d.getShipPostcode()));
        o.setShipAddress(fill(o.getShipAddress(), d.getShipAddress()));
        o.setBuyerName(fill(o.getBuyerName(), d.getBuyerName()));
        o.setBuyerEmail(fill(o.getBuyerEmail(), d.getBuyerEmail()));
        o.setPaidTime(o.getPaidTime() == null ? d.getPaidTime() : o.getPaidTime());
        o.setShipBy(d.getShipBy() == null ? o.getShipBy() : d.getShipBy());
        o.setDeliverBy(d.getDeliverBy() == null ? o.getDeliverBy() : d.getDeliverBy());
        o.setProfit(profitOf(o));
        orderMapper.updateById(o);
        if (!changes.isEmpty()) {
            logService.log(id, EcomOrderLogAction.PLATFORM_STATUS, EcomOrderLogService.text("ecom.log.platformRefresh", String.join(", ", changes)));
            eventPublisher.publishEvent(new OrderRefreshedEvent(id));
        }
        if (address) {
            eventPublisher.publishEvent(new EcomOrderCheckService.AddressChangedEvent(id));
        }
        return !changes.isEmpty();
    }

    /** 平台补充了金额或收件信息后重新执行审单规则（EcomOrderOpsService 同步处理） */
    public record OrderRefreshedEvent(Long orderId) {
    }

    private static String fill(String current, String value) {
        return StringUtils.hasText(current) ? current : value;
    }

    /**
     * 平台订单行与本地订单行的对应关系：有平台行 ID 时按 ID，没有时按 SKU（每行只对应一次）。
     * 件数为 0 的行是平台已取消的行
     *
     * @param pairs    本地订单行 ID → 平台行
     * @param added    平台新增的行
     * @param removed  平台已取消 / 删除的本地行
     * @param reliable 能否判断增删：两边的行都有平台行 ID；没有 ID 时行对应不上可能只是标识变化，不增删
     */
    private record LineDiff(Map<Long, OrderDraft.Line> pairs, List<OrderDraft.Line> added, List<EcomOrderItem> removed, boolean reliable) {

        boolean structural() {
            return !added.isEmpty() || !removed.isEmpty();
        }
    }

    /** 对比订单行；平台这次没有给出有效的行（没有行、全部行没有金额或件数为 0）时返回 null，不能当成行被取消 */
    private static LineDiff diff(List<EcomOrderItem> items, OrderDraft d) {
        List<OrderDraft.Line> lines = d.getLines().stream().filter(l -> l.getQty() == null || l.getQty().signum() > 0).toList();
        if (lines.isEmpty() || lines.stream().allMatch(l -> lineAmount(l).signum() == 0)) {
            return null;
        }
        Map<Long, OrderDraft.Line> pairs = new LinkedHashMap<>();
        List<OrderDraft.Line> added = new ArrayList<>();
        // 行 ID、SKU 都相同的先对应（部分平台的行 ID 是商品 ID，同一订单中会重复），剩下的行 ID 相同即为同一行（SKU 被更换）
        List<OrderDraft.Line> rest = new ArrayList<>();
        for (OrderDraft.Line l : lines) {
            EcomOrderItem exact = l.getPlatformLineId() == null ? null : items.stream().filter(i -> !pairs.containsKey(i.getId())
                    && l.getPlatformLineId().equals(i.getPlatformLineId()) && !skuChanged(i, l)).findFirst().orElse(null);
            if (exact == null) {
                rest.add(l);
            } else {
                pairs.put(exact.getId(), l);
            }
        }
        for (OrderDraft.Line l : rest) {
            EcomOrderItem it = items.stream().filter(i -> !pairs.containsKey(i.getId()) && (l.getPlatformLineId() != null
                    ? l.getPlatformLineId().equals(i.getPlatformLineId()) : same(l.getSellerSku(), i.getSellerSku()))).findFirst().orElse(null);
            if (it == null) {
                added.add(l);
            } else {
                pairs.put(it.getId(), l);
            }
        }
        List<EcomOrderItem> removed = items.stream().filter(i -> !pairs.containsKey(i.getId())).toList();
        boolean reliable = d.getLines().stream().allMatch(l -> StringUtils.hasText(l.getPlatformLineId()) && StringUtils.hasText(l.getSellerSku()))
                && items.stream().allMatch(i -> StringUtils.hasText(i.getPlatformLineId()));
        return new LineDiff(pairs, added, removed, reliable);
    }

    /** 同一平台行的 SKU 是否被更换；平台没有返回 SKU 时不算 */
    private static boolean skuChanged(EcomOrderItem i, OrderDraft.Line l) {
        return StringUtils.hasText(l.getSellerSku()) && (i.getSellerSku() == null || !l.getSellerSku().trim().equalsIgnoreCase(i.getSellerSku().trim()));
    }

    /** 平台没有给出金额时仍能确定的商品更换：行 ID 在两边都唯一对应、SKU 不同。本地订单行 ID → 平台行 */
    private static Map<Long, OrderDraft.Line> replacedLines(List<EcomOrderItem> items, OrderDraft d) {
        Map<Long, OrderDraft.Line> out = new LinkedHashMap<>();
        for (EcomOrderItem i : items) {
            String lineId = i.getPlatformLineId();
            if (!StringUtils.hasText(lineId) || items.stream().filter(x -> lineId.equals(x.getPlatformLineId())).count() > 1) {
                continue;
            }
            List<OrderDraft.Line> lines = d.getLines().stream().filter(l -> lineId.equals(l.getPlatformLineId())).toList();
            if (lines.size() == 1 && (lines.get(0).getQty() == null || lines.get(0).getQty().signum() > 0) && skuChanged(i, lines.get(0))) {
                out.put(i.getId(), lines.get(0));
            }
        }
        return out;
    }

    private static String describeReplaced(Map<Long, OrderDraft.Line> replaced, List<EcomOrderItem> items) {
        return describe(new LineDiff(replaced, List.of(), List.of(), true), items.stream().filter(i -> replaced.containsKey(i.getId())).toList());
    }

    /** 行、SKU、件数变化的说明：SKU 原件数 → 新件数，更换 SKU 的为 原 SKU × 件数 → 新 SKU × 件数；没有变化时为空 */
    private static String describe(LineDiff diff, List<EcomOrderItem> items) {
        List<String> out = new ArrayList<>();
        for (EcomOrderItem i : items) {
            OrderDraft.Line l = diff.pairs().get(i.getId());
            BigDecimal now = l == null ? BigDecimal.ZERO : l.getQty() == null ? i.getQty() : Decimals.qty(l.getQty());
            if (l != null && skuChanged(i, l)) {
                out.add(i.getSellerSku() + " × " + plain(i.getQty()) + " → " + l.getSellerSku().trim() + " × " + plain(now)); // i18n-ignore 符号
            } else if (now.compareTo(i.getQty()) != 0) {
                out.add(i.getSellerSku() + " " + plain(i.getQty()) + " → " + plain(now));
            }
        }
        diff.added().forEach(l -> out.add(l.getSellerSku() + " 0 → " + plain(Decimals.nz(l.getQty()))));
        return String.join(", ", out);
    }

    private static String plain(BigDecimal v) {
        return v.signum() == 0 ? "0" : v.stripTrailingZeros().toPlainString();
    }

    /**
     * 已处理的订单（已生成包裹、已出库）平台修改了订单行：不改本地数据，记日志并提示——还没有发货的挂起，
     * 由人工取消包裹后按平台重新处理；已出库的写在异常说明中。同一变化只提示一次
     */
    private void warnLinesChanged(EcomOrder o, OrderDraft d) {
        if (o.getLocalStatus() == EcomLocalStatus.SHIPPED || o.getLocalStatus() == EcomLocalStatus.CLOSED) {
            return;
        }
        List<EcomOrderItem> items = itemMapper.selectByOrderId(o.getId());
        LineDiff diff = diff(items, d);
        if (diff != null && diff.structural() && !diff.reliable()) {
            return;
        }
        String text = diff == null ? describeReplaced(replacedLines(items, d), items) : describe(diff, items);
        if (text.isEmpty()) {
            return;
        }
        String content = cut(EcomOrderLogService.text("ecom.log.platformLinesChanged", text), EXCEPTION_MAX);
        if (!logService.hasContent(o.getId(), content)) {
            stopShipping(o, content);
        }
    }

    /** 已处理的订单平台更正了币种：应收、利润已按原币种折算，不改本地数据，挂起或提示人工处理 */
    private void warnCurrencyChanged(EcomOrder o, OrderDraft d) {
        if (o.getLocalStatus() == EcomLocalStatus.CLOSED || !StringUtils.hasText(d.getCurrency()) || o.getCurrency() == null
                || d.getCurrency().trim().equalsIgnoreCase(o.getCurrency()) || diff(itemMapper.selectByOrderId(o.getId()), d) == null) {
            return;
        }
        String content = EcomOrderLogService.text("ecom.log.platformCurrencyChanged", o.getCurrency(), d.getCurrency().trim().toUpperCase());
        if (!logService.hasContent(o.getId(), content)) {
            stopShipping(orderMapper.selectById(o.getId()), content);
        }
    }

    /**
     * 平台上的配送方式变了（如待付款时按自发货写入，付款后由平台仓配送）：人工改过配送方式的以人工为准。
     * 人工修改按处理记录识别
     */
    private boolean fulfillmentChanged(EcomOrder o, OrderDraft d) {
        return d.getFulfillment() != null && d.getFulfillment() != o.getFulfillment()
                && !logService.lastStartsWith(o.getId(), EcomOrderLogService.text("ecom.log.manualFulfillment"), "\u0000");
    }

    private String fulfillmentName(FulfillmentType type) {
        return type == null ? "-" : dictLookup.options("ecom_fulfillment").getOrDefault(type.name(), type.name());
    }

    /** 已生成包裹的自发货订单，平台改为平台仓配送：继续发货会重复，挂起由人工取消包裹 */
    private void warnFulfillmentChanged(EcomOrder o, OrderDraft d) {
        EcomLocalStatus st = orderMapper.selectById(o.getId()).getLocalStatus();
        if (d.getFulfillment() != FulfillmentType.PLATFORM || st == EcomLocalStatus.SHIPPED || st == EcomLocalStatus.CLOSED || !fulfillmentChanged(o, d)) {
            return;
        }
        String content = EcomOrderLogService.text("ecom.log.platformFulfillmentChanged");
        if (!logService.hasContent(o.getId(), content)) {
            stopShipping(orderMapper.selectById(o.getId()), content);
        }
    }

    /** 提示并停止发货：待审核到待发货的订单挂起（已挂起的只记日志），已出库的写入异常说明 */
    private void stopShipping(EcomOrder o, String reason) {
        logService.log(o.getId(), EcomOrderLogAction.PLATFORM_STATUS, reason);
        if (CANCEL_DENIED.contains(o.getLocalStatus())) {
            orderMapper.update(Wrappers.<EcomOrder>lambdaUpdate().set(EcomOrder::getException, reason).eq(EcomOrder::getId, o.getId()));
        } else if (o.getLocalStatus() != EcomLocalStatus.ON_HOLD) {
            orderMapper.update(Wrappers.<EcomOrder>lambdaUpdate().set(EcomOrder::getHoldPrevStatus, o.getLocalStatus())
                    .set(EcomOrder::getLocalStatus, EcomLocalStatus.ON_HOLD).set(EcomOrder::getHoldReason, reason)
                    .set(EcomOrder::getHoldRuleId, null).eq(EcomOrder::getId, o.getId()));
        }
    }

    /**
     * 买家申请取消（{@link OrderDraft#isCancelRequested()}）：没有发货的订单挂起并写明原因，由人工同意或拒绝；
     * 人工取消挂起后，同一次申请不再重复挂起。平台不再返回申请时（买家撤回、卖家已拒绝）自动取消因此产生的挂起
     */
    private void syncCancelRequest(EcomOrder o, OrderDraft d) {
        EcomLocalStatus local = o.getLocalStatus();
        if (local == EcomLocalStatus.SHIPPED || local == EcomLocalStatus.CLOSED || o.getStatus() == EcomOrderStatus.CANCELLED
                || o.getStatus() == EcomOrderStatus.REFUNDED) {
            return;
        }
        String requested = EcomOrderLogService.text("ecom.text.ops.buyerCancelRequested");
        String withdrawn = EcomOrderLogService.text("ecom.text.ops.buyerCancelWithdrawn");
        boolean open = logService.lastStartsWith(o.getId(), requested, withdrawn);
        if (d.isCancelRequested() == open) {
            return;
        }
        if (d.isCancelRequested()) {
            stopShipping(o, cut(requested + (StringUtils.hasText(d.getCancelRequestReason()) ? "：" + d.getCancelRequestReason().trim() : ""), EXCEPTION_MAX)); // i18n-ignore 标点
            return;
        }
        logService.log(o.getId(), EcomOrderLogAction.UNHOLD, withdrawn);
        if (local == EcomLocalStatus.ON_HOLD && o.getHoldReason() != null && o.getHoldReason().startsWith(requested)) {
            releaseHold(o);
        } else if (o.getException() != null && o.getException().startsWith(requested)) {
            orderMapper.update(Wrappers.<EcomOrder>lambdaUpdate().set(EcomOrder::getException, null).eq(EcomOrder::getId, o.getId()));
        }
    }

    /** 自动取消系统产生的挂起：回到挂起前的状态，有包裹时按包裹汇总 */
    private void releaseHold(EcomOrder o) {
        orderMapper.update(Wrappers.<EcomOrder>lambdaUpdate()
                .set(EcomOrder::getLocalStatus, o.getHoldPrevStatus() == null ? EcomLocalStatus.PENDING : o.getHoldPrevStatus())
                .set(EcomOrder::getHoldPrevStatus, null).set(EcomOrder::getHoldReason, null).eq(EcomOrder::getId, o.getId()));
        if (packageService.hasActive(o.getId())) {
            packageService.recomputeOrder(o.getId());
        }
    }

    /**
     * 合并付款：付款后平台生成新订单号，原来的待付款订单不再返回，一直留在本地。新订单写入后，同店铺中待付款、还没有处理、
     * 且全部订单行（行 ID、SKU、件数）都在新订单中的旧订单关闭。只用于行 ID 在平台内唯一的平台（eBay）——
     * 沃尔玛的行号、Ozon 和美客多的商品编号在不同订单中会重复
     */
    private void closeMergedUnpaid(EcomOrder created, EcomStore store, List<EcomOrderItem> items) {
        if (!GLOBAL_LINE_ID.contains(store.getPlatform())) {
            return;
        }
        List<String> lineIds = items.stream().map(EcomOrderItem::getPlatformLineId).filter(StringUtils::hasText).distinct().toList();
        if (lineIds.isEmpty()) {
            return;
        }
        for (Long id : orderMapper.selectUnpaidByLineIds(store.getId(), lineIds, created.getId())) {
            EcomOrder old = lock(id);
            boolean covered = itemMapper.selectByOrderId(id).stream().allMatch(i -> items.stream().anyMatch(n -> i.getPlatformLineId() != null
                    && i.getPlatformLineId().equals(n.getPlatformLineId()) && same(i.getSellerSku(), n.getSellerSku()) && i.getQty().compareTo(n.getQty()) == 0));
            if (!covered || old.getStatus() != EcomOrderStatus.PENDING || !REFRESH_ALLOWED.contains(old.getLocalStatus()) || packageService.hasActive(id)) {
                continue;
            }
            orderMapper.update(Wrappers.<EcomOrder>lambdaUpdate().set(EcomOrder::getStatus, EcomOrderStatus.CANCELLED)
                    .set(EcomOrder::getLocalStatus, EcomLocalStatus.CLOSED).set(EcomOrder::getHoldReason, null).set(EcomOrder::getHoldPrevStatus, null)
                    .set(EcomOrder::getHoldRuleId, null).eq(EcomOrder::getId, id));
            logService.log(id, EcomOrderLogAction.PLATFORM_STATUS, EcomOrderLogService.text("ecom.log.mergedInto", created.getPlatformOrderNo()));
            logService.log(created.getId(), EcomOrderLogAction.PLATFORM_STATUS, EcomOrderLogService.text("ecom.log.mergedFrom", old.getPlatformOrderNo()));
        }
    }

    /**
     * 描述性内容按列长度截断，否则整单一直写入失败；订单号、SKU、行 ID 等标识不截断（截断后会对应错，照常报错）。
     * 邮箱截断后无效，直接清空
     *
     * @return 被截断的收件信息（记日志提醒核对），没有时为空
     */
    static List<String> fitColumns(OrderDraft d) {
        List<String> cut = new ArrayList<>();
        d.setBuyerName(fit(d.getBuyerName(), 64, null, cut));
        d.setBuyerEmail(d.getBuyerEmail() != null && d.getBuyerEmail().trim().length() > 128 ? null : d.getBuyerEmail());
        d.setShipName(fit(d.getShipName(), 64, "ecom.label.shipName", cut));
        d.setShipPhone(fit(d.getShipPhone(), 32, "ecom.label.shipPhone", cut));
        d.setShipCountry(fit(d.getShipCountry(), 8, "ecom.label.shipCountry", cut));
        d.setShipState(fit(d.getShipState(), 64, "ecom.label.shipState", cut));
        d.setShipCity(fit(d.getShipCity(), 64, "ecom.label.shipCity", cut));
        d.setShipPostcode(fit(d.getShipPostcode(), 16, "ecom.label.shipPostcode", cut));
        d.setShipAddress(fit(d.getShipAddress(), 255, "ecom.label.shipAddress", cut));
        d.setNote(fit(d.getNote(), 255, null, cut));
        d.getLines().forEach(l -> l.setTitle(fit(l.getTitle(), 255, null, cut)));
        return cut;
    }

    private static String fit(String v, int max, String label, List<String> cut) {
        if (v == null || v.length() <= max) {
            return v;
        }
        String t = v.trim();
        if (t.length() <= max) {
            return t;
        }
        if (label != null) {
            cut.add(EcomOrderLogService.text(label));
        }
        // 不在代理对（表情等）中间截断
        return t.substring(0, Character.isHighSurrogate(t.charAt(max - 1)) ? max - 1 : max);
    }

    /**
     * 平台更换了商品但没有返回金额：按新商品匹配，金额保留原值；原来有金额的挂起，由人工核对金额后再发货
     *
     * @return 是否要重新执行审单规则（挂起的不用）
     */
    private boolean refreshReplaced(EcomOrder o, List<EcomOrderItem> saved, OrderDraft d) {
        Map<Long, OrderDraft.Line> replaced = replacedLines(saved, d);
        if (replaced.isEmpty()) {
            return false;
        }
        String text = describeReplaced(replaced, saved);
        boolean priced = false;
        for (EcomOrderItem it : saved) {
            OrderDraft.Line l = replaced.get(it.getId());
            if (l != null) {
                priced |= Decimals.nz(it.getAmount()).signum() != 0;
                replaceSku(it, l);
                it.setQty(l.getQty() == null ? it.getQty() : Decimals.qty(l.getQty()));
                itemMapper.updateById(it);
            }
        }
        rematch(o, saved);
        if (priced) {
            holdUnpriced(o, text);
            return false;
        }
        logService.log(o.getId(), EcomOrderLogAction.PLATFORM_STATUS, EcomOrderLogService.text("ecom.log.platformLinesUpdated", text));
        return true;
    }

    private static void replaceSku(EcomOrderItem it, OrderDraft.Line l) {
        it.setSellerSku(l.getSellerSku().trim());
        it.setPlatformItemId(l.getPlatformItemId());
        it.setTitle(l.getTitle());
    }

    /** 商品已更换、新金额未知：挂起待核对，同时更新内存中的订单（调用方随后整单保存） */
    private void holdUnpriced(EcomOrder o, String text) {
        String reason = cut(EcomOrderLogService.text("ecom.log.platformSkuNoAmount", text), EXCEPTION_MAX);
        boolean held = o.getLocalStatus() == EcomLocalStatus.ON_HOLD;
        stopShipping(o, reason);
        if (!held) {
            o.setHoldPrevStatus(o.getLocalStatus());
            o.setLocalStatus(EcomLocalStatus.ON_HOLD);
            o.setHoldReason(reason);
        }
    }

    /** 行、SKU、件数变了：重新匹配物料，原来的缺货、未匹配判断不再适用 */
    private void rematch(EcomOrder o, List<EcomOrderItem> items) {
        String exception = outboundSupport.matchAndSave(o.getStoreId(), items);
        EcomLocalStatus st = exception == null ? EcomLocalStatus.PENDING : EcomLocalStatus.EXCEPTION;
        if (o.getLocalStatus() == EcomLocalStatus.ON_HOLD) {
            o.setHoldPrevStatus(st);
        } else {
            o.setLocalStatus(st);
        }
        o.setException(exception);
        orderMapper.update(Wrappers.<EcomOrder>lambdaUpdate().set(EcomOrder::getException, exception).eq(EcomOrder::getId, o.getId()));
    }

    /**
     * 按平台更新订单行（增加、删除、件数、金额）并重算订单金额；平台这次没有给金额时只处理能确定的商品更换（{@link #refreshReplaced}），
     * 无法判断增删时不改。返回是否有变化
     */
    private boolean refreshAmounts(EcomOrder o, OrderDraft d) {
        List<EcomOrderItem> saved = itemMapper.selectByOrderId(o.getId());
        LineDiff diff = diff(saved, d);
        if (diff == null) {
            return refreshReplaced(o, saved, d);
        }
        if (diff.structural() && !diff.reliable()) {
            return false;
        }
        String unpriced = null;
        Map<Long, OrderDraft.Line> pairs = diff.pairs();
        Set<Long> kept = keepUnpriced(saved, pairs, d);
        allotOrderAmounts(d);
        List<EcomOrderItem> items = new ArrayList<>(saved);
        boolean skuChanged = pairs.entrySet().stream().anyMatch(e -> saved.stream().anyMatch(i -> i.getId().equals(e.getKey()) && skuChanged(i, e.getValue())));
        if (diff.structural() || skuChanged) {
            logService.log(o.getId(), EcomOrderLogAction.PLATFORM_STATUS, EcomOrderLogService.text("ecom.log.platformLinesUpdated", describe(diff, saved)));
            if (!diff.removed().isEmpty()) {
                List<Long> ids = diff.removed().stream().map(EcomOrderItem::getId).toList();
                outboundSupport.deleteParts(ids);
                itemMapper.deleteByIds(ids);
                items.removeAll(diff.removed());
            }
            for (OrderDraft.Line l : diff.added()) {
                EcomOrderItem it = newItem(l);
                it.setOrderId(o.getId());
                itemMapper.insert(it);
                pairs.put(it.getId(), l);
                items.add(it);
            }
        }
        BigDecimal item = BigDecimal.ZERO, shipping = BigDecimal.ZERO, tax = BigDecimal.ZERO, discount = BigDecimal.ZERO;
        boolean changed = diff.structural() || skuChanged;
        boolean rematch = changed;
        for (EcomOrderItem it : items) {
            OrderDraft.Line l = pairs.get(it.getId());
            BigDecimal qty = Decimals.qty(l.getQty());
            boolean sku = skuChanged(it, l);
            boolean keep = kept.contains(it.getId());
            BigDecimal amount = lineAmount(l);
            BigDecimal ship = Decimals.money(Decimals.nz(l.getShipping()));
            BigDecimal lineTax = Decimals.money(Decimals.nz(l.getTax()));
            BigDecimal off = Decimals.money(Decimals.nz(l.getDiscount()));
            boolean qtyDiff = qty.compareTo(Decimals.nz(it.getQty())) != 0;
            if (keep && (sku || qtyDiff)) {
                // 商品、件数变了而金额未知：保留的是原金额，挂起待核对
                unpriced = (unpriced == null ? "" : unpriced + ", ") + it.getSellerSku() + " × " + plain(it.getQty()) + " → " // i18n-ignore 符号
                        + (sku ? l.getSellerSku().trim() : it.getSellerSku()) + " × " + plain(qty); // i18n-ignore 符号
            }
            if (sku) {
                replaceSku(it, l);
            }
            if (sku || qtyDiff || amount.compareTo(Decimals.nz(it.getAmount())) != 0 || ship.compareTo(Decimals.nz(it.getShipping())) != 0
                    || lineTax.compareTo(Decimals.nz(it.getTax())) != 0 || off.compareTo(Decimals.nz(it.getDiscount())) != 0) {
                it.setQty(qty);
                it.setPrice(Decimals.nz(l.getPrice()));
                it.setAmount(amount);
                it.setShipping(ship);
                it.setTax(lineTax);
                it.setDiscount(off);
                itemMapper.updateById(it);
                changed = true;
                rematch |= qtyDiff;
            }
            item = item.add(amount);
            shipping = shipping.add(ship);
            tax = tax.add(lineTax);
            discount = discount.add(off);
        }
        BigDecimal total = item.add(shipping).add(tax).subtract(discount);
        String currency = StringUtils.hasText(d.getCurrency()) ? d.getCurrency().trim().toUpperCase() : o.getCurrency();
        if (!changed && total.compareTo(Decimals.nz(o.getTotalAmount())) == 0 && currency.equals(o.getCurrency())) {
            return false;
        }
        if (rematch) {
            rematch(o, items);
        }
        if (unpriced != null) {
            holdUnpriced(o, unpriced);
        }
        if (!currency.equals(o.getCurrency())) {
            o.setCurrency(currency);
            o.setExchangeRate(rateOf(currency, o.getOrderTime().toLocalDate()));
        }
        o.setItemAmount(item);
        o.setShippingAmount(shipping);
        o.setTaxAmount(tax);
        o.setDiscountAmount(discount);
        o.setTotalAmount(total);
        o.setTotalBase(Decimals.money(total.multiply(o.getExchangeRate())));
        return true;
    }

    /** 平台是否给出了这一行的金额：明确的 0 也算；只有单价为 0、没有金额的是连接器对缺少金额的占位，不算 */
    private static boolean priced(OrderDraft.Line l) {
        return l.getAmount() != null || Decimals.nz(l.getPrice()).signum() != 0;
    }

    /**
     * 平台这次没有给出金额的行沿用已保存的金额，不以空值覆盖（不论商品是否更换，同一报文重复同步结果不变；之后平台给出金额时照常更新）。
     * 运费、税在订单级给出时仍按商品金额重新分摊
     *
     * @return 沿用金额的订单行 ID
     */
    private static Set<Long> keepUnpriced(List<EcomOrderItem> saved, Map<Long, OrderDraft.Line> pairs, OrderDraft d) {
        Set<Long> kept = new HashSet<>();
        for (EcomOrderItem it : saved) {
            OrderDraft.Line l = pairs.get(it.getId());
            if (l == null || priced(l) || Decimals.nz(it.getAmount()).signum() == 0) {
                continue;
            }
            kept.add(it.getId());
            l.setPrice(it.getPrice());
            l.setAmount(it.getAmount());
            if (l.getShipping() == null && d.getShippingAmount() == null) {
                l.setShipping(it.getShipping());
            }
            if (l.getTax() == null && d.getTaxAmount() == null) {
                l.setTax(it.getTax());
            }
            if (l.getDiscount() == null) {
                l.setDiscount(it.getDiscount());
            }
        }
        return kept;
    }

    /**
     * 平台只给订单级运费 / 税时按商品金额分摊到订单行（尾差计入最后一行）：应收、按 SKU 的利润都按订单行计算，
     * 行合计必须等于买家实付
     */
    static void allotOrderAmounts(OrderDraft d) {
        allot(d.getLines(), d.getShippingAmount(), OrderDraft.Line::getShipping, OrderDraft.Line::setShipping);
        allot(d.getLines(), d.getTaxAmount(), OrderDraft.Line::getTax, OrderDraft.Line::setTax);
    }

    private static void allot(List<OrderDraft.Line> lines, BigDecimal orderAmount, Function<OrderDraft.Line, BigDecimal> getter,
                              BiConsumer<OrderDraft.Line, BigDecimal> setter) {
        if (orderAmount == null || lines.isEmpty()) {
            return;
        }
        BigDecimal target = Decimals.money(orderAmount);
        if (lines.stream().map(l -> Decimals.money(getter.apply(l))).reduce(BigDecimal.ZERO, BigDecimal::add).compareTo(target) == 0) {
            return;
        }
        BigDecimal base = lines.stream().map(EcomOrderService::lineAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal rest = target;
        for (int i = 0; i < lines.size(); i++) {
            OrderDraft.Line l = lines.get(i);
            BigDecimal part = i == lines.size() - 1 ? rest : base.signum() > 0
                    ? Decimals.money(target.multiply(lineAmount(l)).divide(base, 6, RoundingMode.HALF_UP))
                    : Decimals.money(target.divide(BigDecimal.valueOf(lines.size()), 6, RoundingMode.HALF_UP));
            setter.accept(l, part);
            rest = rest.subtract(part);
        }
    }

    private static EcomOrderItem newItem(OrderDraft.Line l) {
        EcomOrderItem it = new EcomOrderItem();
        it.setPlatformLineId(l.getPlatformLineId());
        it.setSellerSku(l.getSellerSku());
        it.setPlatformItemId(l.getPlatformItemId());
        it.setTitle(l.getTitle());
        it.setQty(Decimals.qty(l.getQty()));
        it.setPrice(l.getPrice() == null ? BigDecimal.ZERO : l.getPrice());
        it.setAmount(Decimals.money(l.getAmount() != null ? l.getAmount() : it.getQty().multiply(it.getPrice())));
        it.setShipping(Decimals.money(Decimals.nz(l.getShipping())));
        it.setTax(Decimals.money(Decimals.nz(l.getTax())));
        it.setDiscount(Decimals.money(Decimals.nz(l.getDiscount())));
        return it;
    }

    private static BigDecimal lineAmount(OrderDraft.Line l) {
        return Decimals.money(l.getAmount() != null ? l.getAmount() : Decimals.nz(l.getQty()).multiply(Decimals.nz(l.getPrice())));
    }

    private BigDecimal rateOf(String currency, LocalDate date) {
        BigDecimal rate = rateProvider.rate(currency, date);
        if (rate == null) {
            throw new BizException("ecom.error.exchangeRateMissing", currency, date.getYear() + "-" + String.format("%02d", date.getMonthValue()));
        }
        return rate;
    }

    private static BigDecimal estimateCommission(EcomStore store, BigDecimal total) {
        BigDecimal rate = Decimals.nz(store.getCommissionRate());
        return Decimals.money(total.multiply(rate).divide(Decimals.HUNDRED, 6, RoundingMode.HALF_UP));
    }

    /** 按 {@link #profitOf} 计算利润（演示数据按日汇总出库后回写订单时使用） */
    public static BigDecimal computeProfit(EcomOrder o) {
        return profitOf(o);
    }

    /**
     * 利润（本位币）= 本位币金额 − (平台代扣税 + 需申报 VAT + 佣金 + 配送费 + 退货处理费 + 其他费用 + 退款) × 汇率 − 商品成本 − 物流成本。
     * 先按订单上的税率重算税额（{@link EcomOrderTax#apply}，写回 vatAmount / withheldTax）；没有税率时税额为 0
     */
    static BigDecimal profitOf(EcomOrder o) {
        EcomOrderTax.apply(o);
        BigDecimal feesFc = Decimals.nz(o.getWithheldTax()).add(Decimals.nz(o.getVatAmount()))
                .add(Decimals.nz(o.getPlatformFee())).add(Decimals.nz(o.getFulfillmentFee())).add(Decimals.nz(o.getReturnFee()))
                .add(Decimals.nz(o.getOtherFee())).add(Decimals.nz(o.getRefundAmount()));
        return Decimals.money(Decimals.nz(o.getTotalBase()).subtract(feesFc.multiply(Decimals.nz(o.getExchangeRate())))
                .subtract(Decimals.nz(o.getCostAmount())).subtract(Decimals.nz(o.getShippingCost())));
    }

    // ---------------------------------------------------------------- 处理

    /** 异常订单补充映射后重新匹配 */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void rematch(Long id) {
        EcomOrder o = lock(id);
        if (o.getLocalStatus() != EcomLocalStatus.EXCEPTION && o.getLocalStatus() != EcomLocalStatus.PENDING) {
            throw new BizException("ecom.error.orderStatusNotAllow", o.getPlatformOrderNo());
        }
        List<EcomOrderItem> items = itemMapper.selectByOrderId(id);
        String exception = outboundSupport.matchAndSave(o.getStoreId(), items);
        orderMapper.update(Wrappers.<EcomOrder>lambdaUpdate().set(EcomOrder::getException, exception)
                .set(EcomOrder::getLocalStatus, exception == null ? EcomLocalStatus.PENDING : EcomLocalStatus.EXCEPTION).eq(EcomOrder::getId, id));
        logService.log(id, EcomOrderLogAction.REMATCH, exception == null ? EcomOrderLogService.text("ecom.log.matched") : exception);
    }

    /** 订单是否已全部匹配物料（不是异常） */
    public boolean isMatched(Long id) {
        EcomOrder o = orderMapper.selectById(id);
        return o != null && o.getLocalStatus() != EcomLocalStatus.EXCEPTION;
    }

    /**
     * 批量出库：每张订单一个事务，失败的订单记为异常并返回原因，不影响其他订单
     *
     * @return 平台订单号 → 失败原因（成功的不在其中）
     */
    public Map<String, String> outbound(OutboundRequest req) {
        Map<String, String> failures = new LinkedHashMap<>();
        for (Long id : req.ids()) {
            try {
                tx.run(() -> outboundOne(id, req.warehouseId(), req.bizDate()));
            } catch (BizException e) {
                EcomOrder o = orderMapper.selectById(id);
                String no = o == null ? String.valueOf(id) : o.getPlatformOrderNo();
                failures.put(no, e.getMessage());
                if (o != null && !NOT_EXCEPTION.contains(e.getMessageKey())) {
                    orderMapper.update(Wrappers.<EcomOrder>lambdaUpdate().set(EcomOrder::getLocalStatus, EcomLocalStatus.EXCEPTION)
                            .set(EcomOrder::getException, cut(e.getMessage(), EXCEPTION_MAX)).eq(EcomOrder::getId, id)
                            .in(EcomOrder::getLocalStatus, EcomLocalStatus.PENDING, EcomLocalStatus.EXCEPTION));
                }
            } catch (RuntimeException e) {
                // 数据库冲突等临时错误：不标记异常，下次可以重试，也不影响其他订单
                log.warn("Outbound failed for order {}", id, e);
                EcomOrder o = orderMapper.selectById(id);
                failures.put(o == null ? String.valueOf(id) : o.getPlatformOrderNo(), String.valueOf(e.getMessage()));
            }
        }
        return failures;
    }

    /**
     * 出库：按配送方式取仓库（平台配送从店铺的平台仓、自发货从默认发货仓），直接开单生成销售出库（客户为店铺对应的客户，
     * 明细单价 = 本行本位币金额 ÷ 物料数量，税率 0），成本取出库成本；平台已发货的订单（FBA）出库后直接为已发货
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void outboundOne(Long id, Long warehouseId, LocalDate bizDate) {
        EcomOrder o = lock(id);
        if (!OUTBOUND_ALLOWED.contains(o.getLocalStatus())) {
            throw new BizException("ecom.error.orderStatusNotAllow", o.getPlatformOrderNo());
        }
        if (o.getStatus() == EcomOrderStatus.CANCELLED || o.getStatus() == EcomOrderStatus.REFUNDED) {
            throw new BizException("ecom.error.orderCancelledCannotOutbound", o.getPlatformOrderNo());
        }
        if (o.getStatus() == EcomOrderStatus.PENDING) {
            throw new BizException("ecom.error.orderUnpaid", o.getPlatformOrderNo());
        }
        if (packageService.hasActive(id)) {
            throw new BizException("ecom.error.ops.orderHasPackages", o.getPlatformOrderNo());
        }
        EcomStore store = storeService.requireEnabled(o.getStoreId());
        List<EcomOrderItem> items = itemMapper.selectByOrderId(id);
        String exception = outboundSupport.matchAndSave(store.getId(), items);
        if (exception != null) {
            throw new BizException("ecom.error.orderSkuUnmapped", exception);
        }
        // 仓库：指定的 > 平台配送取店铺平台仓 > 审单规则指定的发货仓 > 店铺默认发货仓
        Long wh = warehouseId != null ? warehouseId : o.getFulfillment() == FulfillmentType.PLATFORM ? store.getPlatformWarehouseId()
                : o.getWarehouseId() != null ? o.getWarehouseId() : store.getWarehouseId();
        if (wh == null) {
            throw new BizException("ecom.error.storePlatformWarehouseMissing", store.getName());
        }
        LocalDate date = bizDate == null ? LocalDate.now() : bizDate;
        // 组合商品每个组件一行出库
        List<EcomOutboundSupport.Line> lines = items.stream().flatMap(it -> EcomOutboundSupport.Line.wholeExpanded(it).stream()).toList();
        EcomOutboundSupport.Result r = outboundSupport.outbound(o, store, wh, date, lines,
                Messages.get("ecom.text.outboundRemark", store.getName(), o.getPlatformOrderNo()));
        Map<Long, BigDecimal> itemCosts = EcomOutboundSupport.costByItem(lines, r);
        for (EcomOrderItem it : items) {
            it.setCost(itemCosts.getOrDefault(it.getId(), BigDecimal.ZERO));
            itemMapper.updateById(it);
        }
        EcomOutboundSupport.costByPart(lines, r).forEach(outboundSupport::addPartCost);
        BigDecimal shippingCost = o.getFulfillment() == FulfillmentType.PLATFORM ? landedCost(store.getId(), wh, items) : Decimals.nz(o.getShippingCost());
        o.setTradeDocId(r.docId());
        o.setTradeDocNo(r.docNo());
        o.setWarehouseId(wh);
        o.setCostAmount(r.totalCost());
        o.setShippingCost(shippingCost);
        o.setException(null);
        o.setLocalStatus(o.getStatus() == EcomOrderStatus.SHIPPED ? EcomLocalStatus.SHIPPED : EcomLocalStatus.OUTBOUND);
        if (o.getLocalStatus() == EcomLocalStatus.SHIPPED && o.getShipTime() == null) {
            o.setShipTime(LocalDateTime.now());
        }
        // 出库记账前平台已全额退款的，出库后才改为已退款（见 saveRefunded）
        if (fullyRefunded(o)) {
            o.setStatus(EcomOrderStatus.REFUNDED);
        }
        o.setProfit(profitOf(o));
        orderMapper.updateById(o);
        orderMapper.update(Wrappers.<EcomOrder>lambdaUpdate().set(EcomOrder::getException, null).eq(EcomOrder::getId, id));
        logService.log(id, EcomOrderLogAction.OUTBOUND, EcomOrderLogService.text("ecom.log.outbound", r.docNo()));
    }

    /**
     * 平台配送订单的头程分摊（出库之后计算）：按先进先出，从仓库现有库存对应的货件批次取单件头程成本（{@link LandedCost}）；
     * 该仓库没有签收过货件时取店铺最近一次货件的单件头程成本
     */
    private BigDecimal landedCost(Long storeId, Long warehouseId, List<EcomOrderItem> items) {
        Map<Long, BigDecimal> qty = new LinkedHashMap<>();
        for (EcomOrderItem it : items) {
            EcomOutboundSupport.Line.wholeExpanded(it).forEach(l -> qty.merge(l.materialId(), l.materialQty(), BigDecimal::add));
        }
        BigDecimal total = BigDecimal.ZERO;
        for (Map.Entry<Long, BigDecimal> e : qty.entrySet()) {
            List<LandedCost.Layer> layers = inboundItemMapper.selectLandedLayers(warehouseId, e.getKey());
            if (layers.isEmpty()) {
                BigDecimal unit = inboundItemMapper.selectLatestUnitLanded(storeId, e.getKey());
                total = total.add(Decimals.nz(unit).multiply(e.getValue()));
            } else {
                total = total.add(LandedCost.fifo(layers, Decimals.nz(inboundItemMapper.selectOnHand(warehouseId, e.getKey())), e.getValue()));
            }
        }
        return Decimals.money(total);
    }

    /**
     * 发货：已出库的订单填写承运商、运单号，物流成本按选择的渠道和重量试算（或直接填写）；提交后向平台回传发货（有渠道接口时）
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void ship(Long id, ShipRequest req, BigDecimal estimatedCost) {
        EcomOrder o = lock(id);
        if (o.getLocalStatus() != EcomLocalStatus.OUTBOUND) {
            throw new BizException("ecom.error.orderNotOutbound", o.getPlatformOrderNo());
        }
        if (o.getStatus() == EcomOrderStatus.CANCELLED || o.getStatus() == EcomOrderStatus.REFUNDED) {
            throw new BizException("ecom.error.orderCancelledCannotShip", o.getPlatformOrderNo());
        }
        BigDecimal cost = req.shippingCost() != null ? req.shippingCost() : estimatedCost != null ? estimatedCost : Decimals.nz(o.getShippingCost());
        o.setCarrier(req.carrier().trim());
        o.setTrackingNo(req.trackingNo().trim());
        o.setShipTime(req.shipTime() == null ? LocalDateTime.now() : req.shipTime());
        o.setChannelId(req.channelId());
        o.setShippingCost(Decimals.money(cost));
        o.setStatus(EcomOrderStatus.SHIPPED);
        o.setLocalStatus(EcomLocalStatus.SHIPPED);
        o.setProfit(profitOf(o));
        orderMapper.updateById(o);
        logService.log(id, EcomOrderLogAction.SHIP, o.getCarrier() + " " + o.getTrackingNo());
        eventPublisher.publishEvent(new OrderShippedEvent(o.getId()));
    }

    /** 发货后回传平台（事务提交后由渠道同步服务处理） */
    public record OrderShippedEvent(Long orderId) {
    }

    /** 取消：只能取消还没有出库的订单；已出库的走退货退款 */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void cancel(Long id) {
        EcomOrder o = lock(id);
        if (CANCEL_DENIED.contains(o.getLocalStatus())) {
            throw new BizException("ecom.error.orderOutboundCannotCancel", o.getPlatformOrderNo());
        }
        if (packageService.hasLabeled(id)) {
            throw new BizException("ecom.error.ops.orderHasLabeledPackage", o.getPlatformOrderNo());
        }
        packageService.releaseOrder(id);
        orderMapper.update(Wrappers.<EcomOrder>lambdaUpdate().set(EcomOrder::getStatus, EcomOrderStatus.CANCELLED)
                .set(EcomOrder::getLocalStatus, EcomLocalStatus.CLOSED).set(EcomOrder::getHoldReason, null).eq(EcomOrder::getId, id));
        logService.log(id, EcomOrderLogAction.CANCEL, null);
    }

    /** 修改收件信息、备注（未发货时） */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void update(Long id, OrderEditRequest req) {
        EcomOrder o = lock(id);
        if (EDIT_DENIED.contains(o.getLocalStatus())) {
            throw new BizException("ecom.error.orderStatusNotAllow", o.getPlatformOrderNo());
        }
        // 挂起的订单可能已打单或已推送海外仓：面单、出库单上是原地址
        if (addressChanged(o, req) && packageService.hasLabeled(id)) {
            throw new BizException("ecom.error.ops.orderHasLabeledPackage", o.getPlatformOrderNo());
        }
        if (req.fulfillment() != null && req.fulfillment() != o.getFulfillment() && packageService.hasActive(id)) {
            throw new BizException("ecom.error.ops.orderHasPackages", o.getPlatformOrderNo());
        }
        o.setShipName(req.shipName());
        o.setShipPhone(req.shipPhone());
        o.setShipCountry(req.shipCountry() == null ? null : req.shipCountry().trim().toUpperCase());
        o.setShipState(req.shipState());
        o.setShipCity(req.shipCity());
        o.setShipPostcode(req.shipPostcode());
        o.setShipAddress(req.shipAddress());
        o.setRemark(req.remark());
        if (req.fulfillment() != null && req.fulfillment() != o.getFulfillment()) {
            // 以这条记录识别人工修改，之后同步不再覆盖
            logService.log(id, EcomOrderLogAction.EDIT, EcomOrderLogService.text("ecom.log.manualFulfillment") + " " + fulfillmentName(req.fulfillment()));
            o.setFulfillment(req.fulfillment());
        }
        // 收件国家可能变化：重新匹配税率并重算利润
        EcomOrderTax.assign(o, taxService.resolve(storeService.get(o.getStoreId()).getMarketplace(), o.getShipCountry()));
        o.setProfit(profitOf(o));
        orderMapper.updateById(o);
        if (o.getTaxType() == null) {
            orderMapper.update(Wrappers.<EcomOrder>lambdaUpdate().set(EcomOrder::getTaxType, null).set(EcomOrder::getVatRate, null).eq(EcomOrder::getId, id));
        }
        orderMapper.update(Wrappers.<EcomOrder>lambdaUpdate().set(EcomOrder::getWeight, req.weight()).eq(EcomOrder::getId, id));
        packageService.refreshReceiver(o);
        logService.log(id, EcomOrderLogAction.EDIT, Stream.of(o.getShipName(), o.getShipCountry(), o.getShipState(), o.getShipCity(), o.getShipPostcode(),
                o.getShipAddress()).filter(StringUtils::hasText).collect(Collectors.joining(", ")));
        // 地址可能变化：重新校验地址、黑名单与利润预估
        eventPublisher.publishEvent(new EcomOrderCheckService.AddressChangedEvent(id));
    }

    // ---------------------------------------------------------------- 费用与退款回写

    /**
     * 订单在已确认结算单中的一项费用合计
     *
     * @param amount     结算币种金额：费用为负，退佣、赔偿等为正
     * @param amountBase 本位币金额（按各结算单汇率）
     */
    public record SettledFee(SettlementItemType.OrderFee column, String currency, BigDecimal amount, BigDecimal amountBase) {
    }

    /**
     * 结算单确认后回写实际费用：费用记为正数，退佣、赔偿等冲减费用（可为负）；退款取结算与已登记退款中较大的
     *
     * @param fees 订单在全部已确认结算单（含本次）中的累计——费用和退款常在不同结算周期入账，只取本次会覆盖之前的
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void applySettlementFees(Long storeId, String platformOrderNo, List<SettledFee> fees) {
        EcomOrder found = orderMapper.selectOne(Wrappers.<EcomOrder>lambdaQuery().select(EcomOrder::getId).eq(EcomOrder::getStoreId, storeId)
                .eq(EcomOrder::getPlatformOrderNo, platformOrderNo));
        if (found == null) {
            return;
        }
        EcomOrder o = lock(found.getId());
        setSettledFees(o, fees);
        o.setFeeActual(1);
        saveRefunded(o);
    }

    /** 把已确认结算单中的累计费用折为订单币种填到订单（不保存），没有结算明细的费用栏不变 */
    private void setSettledFees(EcomOrder o, List<SettledFee> fees) {
        Map<SettlementItemType.OrderFee, BigDecimal> sums = new EnumMap<>(SettlementItemType.OrderFee.class);
        fees.forEach(f -> sums.merge(f.column(), toOrderCurrency(o, f.currency(), f.amount(), f.amountBase()), BigDecimal::add));
        sums.forEach((column, sum) -> {
            BigDecimal fee = sum.negate();
            switch (column) {
                case COMMISSION -> o.setPlatformFee(fee);
                case FULFILLMENT -> o.setFulfillmentFee(fee);
                case RETURN_FEE -> o.setReturnFee(fee);
                case OTHER -> o.setOtherFee(fee);
                case REFUND -> o.setRefundAmount(fee.max(registeredRefund(o.getId())).max(BigDecimal.ZERO));
            }
        });
    }

    /** 结算金额折为订单币种：币种相同取原币，不同时按本位币 ÷ 订单汇率 */
    private static BigDecimal toOrderCurrency(EcomOrder o, String currency, BigDecimal amount, BigDecimal amountBase) {
        if (currency == null || currency.equals(o.getCurrency()) || Decimals.nz(o.getExchangeRate()).signum() <= 0) {
            return Decimals.money(amount);
        }
        return Decimals.nz(amountBase).divide(o.getExchangeRate(), Decimals.MONEY_SCALE, RoundingMode.HALF_UP);
    }

    /** 已登记退款（退货退款单）合计 */
    private BigDecimal registeredRefund(Long orderId) {
        return Decimals.money(returnItemMapper.sumRefunded(orderId));
    }

    /** 已确认结算单中的退款合计（订单币种，正数） */
    private BigDecimal settledRefund(EcomOrder o) {
        BigDecimal sum = BigDecimal.ZERO;
        for (Map<String, Object> row : settlementItemMapper.selectSettledRefunds(o.getStoreId(), o.getPlatformOrderNo())) {
            sum = sum.add(toOrderCurrency(o, (String) row.get("currency"), new BigDecimal(row.get("amount").toString()),
                    new BigDecimal(row.get("amountBase").toString())));
        }
        return sum.negate().max(BigDecimal.ZERO);
    }

    private static boolean fullyRefunded(EcomOrder o) {
        return Decimals.nz(o.getRefundAmount()).signum() > 0 && o.getRefundAmount().compareTo(Decimals.nz(o.getTotalAmount())) >= 0;
    }

    /**
     * 退款金额变化后保存：全额退款的平台状态改为已退款，货还没有出库的同时停止发货；
     * 平台已发货但还没有出库记账的（平台配送）保持已发货，出库后再改（已退款的订单不能出库）
     */
    private void saveRefunded(EcomOrder o) {
        boolean stop = false;
        if (fullyRefunded(o) && o.getStatus() != EcomOrderStatus.CANCELLED) {
            boolean notOut = !CANCEL_DENIED.contains(o.getLocalStatus());
            if (!notOut) {
                o.setStatus(EcomOrderStatus.REFUNDED);
            } else if (o.getStatus() != EcomOrderStatus.SHIPPED) {
                o.setStatus(EcomOrderStatus.REFUNDED);
                stop = true;
            }
        }
        o.setProfit(profitOf(o));
        orderMapper.updateById(o);
        if (stop) {
            stopUnshipped(o, EcomOrderStatus.REFUNDED);
        }
    }

    /**
     * 退货退款登记退款后（退款单已改为已退款）更新订单的退款金额：取已登记退款合计与已结算退款中较大的——
     * 平台结算已计入的退款再登记时不重复扣减
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void refreshRefund(Long orderId) {
        EcomOrder o = lock(orderId);
        o.setRefundAmount(registeredRefund(orderId).max(settledRefund(o)));
        saveRefunded(o);
    }

    /**
     * 退货入库后冲减商品成本：订单和退回的订单行同时冲减，按 SKU 的利润与订单利润一致
     *
     * @param qtyByItem 订单行 → 退回件数，成本按 行单件成本 × 件数 的比例分到各行
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void subtractCost(Long orderId, BigDecimal cost, Map<Long, BigDecimal> qtyByItem) {
        if (cost == null || cost.signum() == 0) {
            return;
        }
        EcomOrder o = lock(orderId);
        o.setCostAmount(Decimals.money(Decimals.nz(o.getCostAmount()).subtract(cost.abs()).max(BigDecimal.ZERO)));
        o.setProfit(profitOf(o));
        orderMapper.updateById(o);
        List<EcomOrderItem> items = itemMapper.selectByOrderId(orderId).stream()
                .filter(i -> qtyByItem.containsKey(i.getId()) && Decimals.nz(i.getCost()).signum() > 0 && i.getQty().signum() > 0).toList();
        List<BigDecimal> weights = items.stream().map(i -> i.getCost().multiply(qtyByItem.get(i.getId())).divide(i.getQty(), 6, RoundingMode.HALF_UP)).toList();
        BigDecimal total = weights.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal rest = cost.abs();
        for (int i = 0; i < items.size() && total.signum() > 0; i++) {
            EcomOrderItem it = items.get(i);
            BigDecimal part = i == items.size() - 1 ? rest : Decimals.money(cost.abs().multiply(weights.get(i)).divide(total, 6, RoundingMode.HALF_UP));
            rest = rest.subtract(part);
            itemMapper.update(Wrappers.<EcomOrderItem>lambdaUpdate().set(EcomOrderItem::getCost, Decimals.money(it.getCost().subtract(part).max(BigDecimal.ZERO)))
                    .eq(EcomOrderItem::getId, it.getId()));
        }
    }

    /** 店铺的已出库 / 已发货订单明细中各物料已退货数量之外可退的行（退货退款校验用） */
    public EcomOrder getForReturn(Long orderId) {
        EcomOrder o = require(orderId);
        o.setItems(outboundSupport.attachParts(itemMapper.selectByOrderId(orderId)));
        return o;
    }

    /** 承诺发货时间最早的待处理订单（看板） */
    public List<EcomOrder> urgent(int top) {
        Page<EcomOrder> page = Page.of(1, top);
        OrderQuery q = new OrderQuery();
        q.setOverdue(true);
        orderMapper.selectPageList(page, q);
        return page.getRecords().stream().sorted(Comparator.comparing(EcomOrder::getShipBy, Comparator.nullsLast(Comparator.naturalOrder()))).toList();
    }

    /**
     * 手工创建订单（客服补发等）：按草稿写入，与导入 / 同步的订单相同（匹配在线商品、汇率、审单规则），之后走正常的审核、打单、发货；
     * 写入备注（标记来源，如「补发：原订单 xxx」），返回订单 ID。店铺中已有同号订单时报错
     */
    @Transactional
    public Long createManual(OrderDraft d, String remark) {
        if (orderMapper.exists(Wrappers.<EcomOrder>lambdaQuery().eq(EcomOrder::getStoreId, d.getStoreId())
                .eq(EcomOrder::getPlatformOrderNo, d.getPlatformOrderNo()))) {
            throw new BizException("ecom.error.cs.manualOrderExists", d.getPlatformOrderNo());
        }
        saveDraft(d, false);
        EcomOrder o = orderMapper.selectOne(Wrappers.<EcomOrder>lambdaQuery().eq(EcomOrder::getStoreId, d.getStoreId())
                .eq(EcomOrder::getPlatformOrderNo, d.getPlatformOrderNo()));
        if (StringUtils.hasText(remark)) {
            orderMapper.update(Wrappers.<EcomOrder>lambdaUpdate().set(EcomOrder::getRemark, remark.length() <= 255 ? remark : remark.substring(0, 255))
                    .eq(EcomOrder::getId, o.getId()));
        }
        return o.getId();
    }

    private static boolean addressChanged(EcomOrder o, OrderEditRequest r) {
        return differs(o.getShipName(), r.shipName()) || differs(o.getShipPhone(), r.shipPhone()) || differs(o.getShipCountry(), r.shipCountry())
                || differs(o.getShipState(), r.shipState()) || differs(o.getShipCity(), r.shipCity())
                || differs(o.getShipPostcode(), r.shipPostcode()) || differs(o.getShipAddress(), r.shipAddress());
    }

    private static boolean differs(String a, String b) {
        return !(a == null ? "" : a.trim()).equalsIgnoreCase(b == null ? "" : b.trim());
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }

    static boolean same(Object a, Object b) {
        return Objects.equals(a, b);
    }
}
