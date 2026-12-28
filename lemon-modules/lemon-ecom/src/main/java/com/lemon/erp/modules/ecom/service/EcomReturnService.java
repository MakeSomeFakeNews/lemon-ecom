package com.lemon.erp.modules.ecom.service;

import com.lemon.erp.modules.ecom.oper.scope.EcomStoreScope;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.i18n.Messages;
import com.lemon.erp.common.result.PageResult;
import com.lemon.erp.common.util.Decimals;
import com.lemon.erp.framework.data.StatusTransitions;
import com.lemon.erp.framework.dict.DictLookup;
import com.lemon.erp.framework.security.LoginUser;
import com.lemon.erp.framework.security.SecurityUtils;
import com.lemon.erp.modules.ecom.dto.ReturnRequest;
import com.lemon.erp.modules.ecom.entity.EcomOrder;
import com.lemon.erp.modules.ecom.entity.EcomOrderItem;
import com.lemon.erp.modules.ecom.entity.EcomReturn;
import com.lemon.erp.modules.ecom.entity.EcomReturnItem;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.mapper.EcomReturnItemMapper;
import com.lemon.erp.modules.ecom.mapper.EcomReturnMapper;
import com.lemon.erp.modules.ecom.model.EcomConstants;
import com.lemon.erp.modules.ecom.model.EcomLocalStatus;
import com.lemon.erp.modules.ecom.model.EcomOrderLogAction;
import com.lemon.erp.modules.ecom.model.EcomReturnStatus;
import com.lemon.erp.modules.ecom.model.ReturnType;
import com.lemon.erp.modules.scm.dto.TradeDocItemRequest;
import com.lemon.erp.modules.scm.dto.TradeDocRequest;
import com.lemon.erp.modules.scm.entity.ScmTradeDoc;
import com.lemon.erp.modules.scm.entity.ScmTradeDocItem;
import com.lemon.erp.modules.scm.model.TradeKind;
import com.lemon.erp.modules.scm.service.ScmTradeDocService;
import com.lemon.erp.modules.wms.model.StockBizType;
import com.lemon.erp.modules.wms.service.DocNoService;
import com.lemon.erp.modules.wms.service.StockCostService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 退货退款：仅退款直接登记退款；退货退款在收到货物时生成销售退货（引用订单出库的隐式订单，库存增加、红字应收），再登记退款。
 * 退款金额回写订单重算利润，退货入库冲减订单的商品成本
 */
@Service
@RequiredArgsConstructor
public class EcomReturnService {

    private final EcomReturnMapper returnMapper;
    private final EcomReturnItemMapper itemMapper;
    private final EcomOrderService orderService;
    private final EcomStoreService storeService;
    private final ScmTradeDocService tradeDocService;
    private final StockCostService stockCostService;
    private final DocNoService docNoService;
    private final DictLookup dictLookup;
    private final EcomReturnAllocator returnAllocator;
    private final EcomOrderLogService logService;

    // 数据范围按店铺授权（EcomStoreScope，接口执行期间自动过滤），不再按部门 / 制单人
    public PageResult<EcomReturn> page(long current, long size, Long storeId, ReturnType returnType, EcomReturnStatus status, String keyword) {
        Page<EcomReturn> page = Page.of(current, size);
        returnMapper.selectPageList(page, storeId, returnType, status, keyword);
        return PageResult.of(page);
    }

    /**
     * 各状态的单据数（列表的状态标签页），条件与列表相同、不含状态
     *
     * @return 状态 → 单据数
     */
    // 数据范围按店铺授权（EcomStoreScope，接口执行期间自动过滤）
    public Map<String, Long> statusCounts(Long storeId, ReturnType returnType, String keyword) {
        Map<String, Long> out = new LinkedHashMap<>();
        for (Map<String, Object> row : returnMapper.countByStatus(storeId, returnType, keyword)) {
            out.put(String.valueOf(row.get("status")), ((Number) row.get("cnt")).longValue());
        }
        return out;
    }

    public EcomReturn detail(Long id) {
        EcomReturn r = EcomStoreScope.require(() -> returnMapper.selectDetail(id), "ecom.error.returnNotFound");
        r.setItems(itemMapper.selectByReturnId(id));
        return r;
    }

    private EcomReturn require(Long id) {
        return EcomStoreScope.require(() -> returnMapper.selectById(id), "ecom.error.returnNotFound");
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Long create(ReturnRequest req) {
        orderService.lock(req.orderId());
        EcomOrder order = orderService.getForReturn(req.orderId());
        if (order.getLocalStatus() == EcomLocalStatus.CLOSED) {
            throw new BizException("ecom.error.orderClosed", order.getPlatformOrderNo());
        }
        if (req.returnType() == ReturnType.RETURN_REFUND && order.getLocalStatus() != EcomLocalStatus.OUTBOUND
                && order.getLocalStatus() != EcomLocalStatus.SHIPPED && order.getLocalStatus() != EcomLocalStatus.PARTIAL) {
            throw new BizException("ecom.error.orderNotOutbound", order.getPlatformOrderNo());
        }
        EcomStore store = storeService.get(order.getStoreId());
        dictLookup.check(EcomConstants.RETURN_REASON_DICT, req.reason(), "ecom.label.returnReason");
        Map<Long, EcomOrderItem> orderItems = order.getItems().stream().collect(Collectors.toMap(EcomOrderItem::getId, Function.identity()));
        // 多包裹订单：指定的退回包裹需包含该行
        returnAllocator.validate(order, req.items());
        Map<Long, BigDecimal> returned = new HashMap<>();
        for (Map<String, Object> row : itemMapper.selectReturnedQty(order.getId())) {
            returned.put(((Number) row.get("orderItemId")).longValue(), new BigDecimal(row.get("qty").toString()));
        }
        List<EcomReturnItem> items = new ArrayList<>();
        BigDecimal refund = BigDecimal.ZERO;
        for (ReturnRequest.Item ri : req.items()) {
            EcomOrderItem oi = orderItems.get(ri.orderItemId());
            if (oi == null) {
                throw new BizException("ecom.error.orderLineNotFound");
            }
            // 同一行分多条提交时累计；仅退款不占用可退件数，件数不超过购买件数
            BigDecimal available = Decimals.nz(oi.getQty()).subtract(req.returnType() == ReturnType.REFUND_ONLY ? BigDecimal.ZERO
                    : returned.getOrDefault(oi.getId(), BigDecimal.ZERO));
            if (ri.qty().compareTo(available) > 0) {
                throw new BizException("ecom.error.returnQtyExceeds", oi.getSellerSku(), available);
            }
            if (req.returnType() == ReturnType.RETURN_REFUND) {
                returned.merge(oi.getId(), ri.qty(), BigDecimal::add);
            }
            EcomReturnItem it = new EcomReturnItem();
            it.setOrderItemId(oi.getId());
            it.setMaterialId(oi.getMaterialId());
            it.setSellerSku(oi.getSellerSku());
            it.setQty(Decimals.qty(ri.qty()));
            it.setRefundAmount(Decimals.money(Decimals.nz(ri.refundAmount())));
            it.setPackageId(ri.packageId());
            items.add(it);
            refund = refund.add(it.getRefundAmount());
        }
        BigDecimal amount = req.refundAmount() != null ? Decimals.money(req.refundAmount()) : refund;
        BigDecimal refundable = Decimals.nz(order.getTotalAmount()).subtract(Decimals.nz(itemMapper.sumOpenRefund(order.getId()))).max(BigDecimal.ZERO);
        if (amount.compareTo(refundable) > 0) {
            throw new BizException("ecom.error.refundExceeds", order.getPlatformOrderNo(), order.getCurrency() + " " + refundable.toPlainString());
        }
        EcomReturn r = new EcomReturn();
        r.setDocNo(docNoService.next(EcomDocNos.RETURN));
        r.setStoreId(order.getStoreId());
        r.setOrderId(order.getId());
        r.setPlatformOrderNo(order.getPlatformOrderNo());
        r.setReturnType(req.returnType());
        r.setReason(req.reason());
        r.setCurrency(order.getCurrency());
        r.setExchangeRate(order.getExchangeRate());
        r.setRefundAmount(amount);
        if (req.returnType() == ReturnType.RETURN_REFUND) {
            r.setWarehouseId(req.warehouseId() != null ? req.warehouseId() : store.getWarehouseId());
        }
        r.setStatus(EcomReturnStatus.PENDING);
        r.setRemark(req.remark());
        // 定时任务、自动化规则中没有登录用户
        LoginUser user = SecurityUtils.getUserIdOrNull() == null ? null : SecurityUtils.getLoginUser();
        r.setDeptId(user == null ? null : user.deptId());
        returnMapper.insert(r);
        items.forEach(i -> i.setReturnId(r.getId()));
        itemMapper.insertBatch(items);
        logService.log(order.getId(), EcomOrderLogAction.RETURN, EcomOrderLogService.text("ecom.log.returnCreated", r.getDocNo(),
                dictLookup.options("ecom_return_type").getOrDefault(r.getReturnType().name(), r.getReturnType().name()),
                r.getCurrency() + " " + r.getRefundAmount().toPlainString()));
        return r.getId();
    }

    /**
     * 退货入库：生成销售退货单（引用订单出库时的隐式订单明细，数量按多件装折为物料数量），库存增加、红字应收，冲减订单成本。
     * 多包裹订单按包裹的发货单分别生成销售退货（{@link EcomReturnAllocator}），单号都记在 tradeDocNos
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void receive(Long id, LocalDate date) {
        EcomReturn r = require(id);
        if (r.getReturnType() != ReturnType.RETURN_REFUND || r.getStatus() != EcomReturnStatus.PENDING) {
            throw new BizException("ecom.error.returnStatusNotAllow", r.getDocNo());
        }
        orderService.lock(r.getOrderId());
        EcomOrder order = orderService.getForReturn(r.getOrderId());
        Map<Long, EcomOrderItem> orderItems = order.getItems().stream().collect(Collectors.toMap(EcomOrderItem::getId, Function.identity()));
        List<EcomReturnItem> returnItems = itemMapper.selectByReturnId(id);
        // 多包裹订单按包裹的发货单分别退回；不经包裹直接出库的订单用订单上的出库单
        Map<Long, List<EcomReturnAllocator.Portion>> groups = returnAllocator.allocate(order, id, returnItems, orderItems);
        if (groups == null) {
            if (order.getTradeDocId() == null) {
                throw new BizException("ecom.error.orderNotOutbound", order.getPlatformOrderNo());
            }
            groups = new java.util.LinkedHashMap<>();
            groups.put(order.getTradeDocId(), returnItems.stream().map(it -> new EcomReturnAllocator.Portion(it, it.getQty())).toList());
        }
        LocalDate bizDate = date == null ? LocalDate.now() : date;
        List<Long> docIds = new ArrayList<>();
        List<String> docNos = new ArrayList<>();
        BigDecimal cost = BigDecimal.ZERO;
        for (Map.Entry<Long, List<EcomReturnAllocator.Portion>> g : groups.entrySet()) {
            ScmTradeDoc out = tradeDocService.detail(TradeKind.SALES_OUT, g.getKey());
            TradeDocRequest req = new TradeDocRequest(out.getOrderId(), r.getWarehouseId(), bizDate,
                    Messages.get("ecom.text.returnRemark", r.getDocNo(), order.getPlatformOrderNo()), Boolean.FALSE, returnLines(out, order, orderItems, g.getValue()));
            Long docId = tradeDocService.create(TradeKind.SALES_RETURN, req);
            ScmTradeDoc doc = tradeDocService.detail(TradeKind.SALES_RETURN, docId);
            docIds.add(docId);
            docNos.add(doc.getDocNo());
            if (doc.getWmsDocId() != null) {
                cost = cost.add(Decimals.sum(stockCostService.docCosts(StockBizType.IN, List.of(doc.getWmsDocId())).values(), c -> Decimals.nz(c.amount()).abs()));
            }
        }
        if (cost.signum() > 0) {
            Map<Long, BigDecimal> qtyByItem = new HashMap<>();
            returnItems.forEach(it -> qtyByItem.merge(it.getOrderItemId(), it.getQty(), BigDecimal::add));
            orderService.subtractCost(order.getId(), cost, qtyByItem);
        }
        String nos = String.join(",", docNos);
        StatusTransitions.change(returnMapper, EcomReturn::getId, id, EcomReturn::getStatus, EcomReturnStatus.PENDING, EcomReturnStatus.RECEIVED,
                w -> w.set(EcomReturn::getTradeDocId, docIds.get(0)).set(EcomReturn::getTradeDocNo, docNos.get(0))
                        .set(EcomReturn::getTradeDocNos, nos.length() <= 500 ? nos : nos.substring(0, 500)), "ecom.error.returnStatusChanged");
        logService.log(order.getId(), EcomOrderLogAction.RETURN, EcomOrderLogService.text("ecom.log.returnReceived", r.getDocNo(), nos));
    }

    /**
     * 一张出库单上退回的销售退货明细：物料数量（单品 = 件数 × 多件装；组合商品按组成比例 = 件数 × 用量）。
     * 同一物料在出库单上有多行（不同 SKU、单品与组合的组件）时退回到订单行自己对应的那一行（售价不同，应收按原行冲减），
     * 该行可退数量不足（如以前的退货记到了别的行）时才用同物料的其他行，同 SKU 的优先
     */
    private List<TradeDocItemRequest> returnLines(ScmTradeDoc out, EcomOrder order, Map<Long, EcomOrderItem> orderItems, List<EcomReturnAllocator.Portion> portions) {
        Map<String, Long> lineOf = lineOf(out, returnAllocator.outLines(order, out.getId()));
        Map<Long, BigDecimal> avail = new HashMap<>();
        for (Map<String, Object> row : itemMapper.selectReturnable(out.getId())) {
            avail.put(((Number) row.get("orderItemId")).longValue(), new BigDecimal(row.get("qty").toString()));
        }
        List<Need> needs = new ArrayList<>();
        for (EcomReturnAllocator.Portion p : portions) {
            EcomReturnItem it = p.item();
            EcomOrderItem oi = orderItems.get(it.getOrderItemId());
            if (oi == null || !EcomOutboundSupport.mapped(oi)) {
                throw new BizException("ecom.error.returnLineNotInOutbound", it.getSellerSku());
            }
            if (EcomOutboundSupport.isBundle(oi)) {
                for (var part : oi.getParts()) {
                    needs.add(new Need(it.getSellerSku(), part.getMaterialId(), lineOf.get(key(oi.getId(), part.getId())),
                            Decimals.qty(p.qty().multiply(part.getUnitQty()))));
                }
            } else {
                BigDecimal pack = oi.getQty().signum() > 0 ? oi.getMaterialQty().divide(oi.getQty(), 4, java.math.RoundingMode.HALF_UP) : BigDecimal.ONE;
                needs.add(new Need(it.getSellerSku(), oi.getMaterialId(), lineOf.get(key(oi.getId(), null)), Decimals.qty(p.qty().multiply(pack))));
            }
        }
        Map<Long, BigDecimal> taken = new java.util.LinkedHashMap<>();
        Map<Long, String> skuOf = new HashMap<>();
        List<Need> rest = new ArrayList<>();
        // 先全部按对应的行退，剩余的再分到其他行，避免占用别的订单行自己的可退数量
        for (Need n : needs) {
            BigDecimal left = n.lineId() == null ? n.qty() : n.qty().subtract(take(avail, taken, skuOf, n, n.lineId(), n.qty()));
            if (left.signum() > 0) {
                rest.add(new Need(n.sku(), n.materialId(), n.lineId(), left));
            }
        }
        for (Need n : rest) {
            List<ScmTradeDocItem> cands = out.getItems().stream().filter(l -> l.getMaterialId().equals(n.materialId()))
                    .sorted(java.util.Comparator.comparing(l -> n.sku() != null && n.sku().equals(l.getRemark()) ? 0 : 1)).toList();
            if (cands.isEmpty()) {
                throw new BizException("ecom.error.returnLineNotInOutbound", n.sku());
            }
            BigDecimal left = n.qty();
            for (ScmTradeDocItem line : cands) {
                left = left.subtract(take(avail, taken, skuOf, n, line.getOrderItemId(), left));
            }
            if (left.signum() > 0) {
                // 超过可退数量：由销售退货校验并提示
                Long line = n.lineId() != null ? n.lineId() : cands.get(0).getOrderItemId();
                taken.merge(line, left, BigDecimal::add);
                skuOf.putIfAbsent(line, n.sku());
            }
        }
        return taken.entrySet().stream().map(e -> new TradeDocItemRequest(e.getKey(), null, null, null, null, e.getValue(), null, skuOf.get(e.getKey()))).toList();
    }

    /** 退回的物料：lineId 为对应的销售订单行，找不到对应关系时为 null */
    private record Need(String sku, Long materialId, Long lineId, BigDecimal qty) {
    }

    private static BigDecimal take(Map<Long, BigDecimal> avail, Map<Long, BigDecimal> taken, Map<Long, String> skuOf, Need n, Long line, BigDecimal qty) {
        BigDecimal q = qty.min(Decimals.nz(avail.get(line))).max(BigDecimal.ZERO);
        if (q.signum() > 0) {
            avail.merge(line, q.negate(), BigDecimal::add);
            taken.merge(line, q, BigDecimal::add);
            skuOf.putIfAbsent(line, n.sku());
        }
        return q;
    }

    private static String key(Long orderItemId, Long partId) {
        return orderItemId + "|" + partId;
    }

    /**
     * 订单行（组件）→ 销售订单行：出库单明细按传入顺序写入（买赠的赠品在最后），逐行对应；
     * 物料或数量对不上时（如演示数据按日汇总出库）没有对应关系，返回空
     */
    private static Map<String, Long> lineOf(ScmTradeDoc out, List<EcomReturnAllocator.OutLine> sources) {
        Map<String, Long> map = new HashMap<>();
        if (sources.size() > out.getItems().size()) {
            return map;
        }
        for (int i = 0; i < sources.size(); i++) {
            EcomReturnAllocator.OutLine s = sources.get(i);
            ScmTradeDocItem line = out.getItems().get(i);
            if (!s.materialId().equals(line.getMaterialId()) || s.materialQty().compareTo(line.getQty()) != 0) {
                return Map.of();
            }
            map.put(key(s.orderItemId(), s.partId()), line.getOrderItemId());
        }
        return map;
    }

    /** 登记退款：仅退款的待处理单、退货退款已入库的单 */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void refund(Long id) {
        EcomReturn r = require(id);
        EcomReturnStatus from = r.getReturnType() == ReturnType.REFUND_ONLY ? EcomReturnStatus.PENDING : EcomReturnStatus.RECEIVED;
        if (r.getStatus() != from) {
            throw new BizException("ecom.error.returnStatusNotAllow", r.getDocNo());
        }
        StatusTransitions.change(returnMapper, EcomReturn::getId, id, EcomReturn::getStatus, from, EcomReturnStatus.REFUNDED,
                w -> w.set(EcomReturn::getRefundTime, LocalDateTime.now()), "ecom.error.returnStatusChanged");
        orderService.refreshRefund(r.getOrderId());
        logService.log(r.getOrderId(), EcomOrderLogAction.REFUND, EcomOrderLogService.text("ecom.log.refunded", r.getDocNo(),
                r.getCurrency() + " " + r.getRefundAmount().toPlainString()));
    }

    /** 关闭：待处理的单取消 */
    public void close(Long id) {
        EcomReturn r = require(id);
        StatusTransitions.change(returnMapper, EcomReturn::getId, id, EcomReturn::getStatus, EcomReturnStatus.PENDING, EcomReturnStatus.CLOSED,
                "ecom.error.returnStatusNotAllow", r.getDocNo());
    }

    /** 删除待处理、已关闭的单：按状态条件删除，与入库、退款并发时只有一个成功，整批回滚 */
    @Transactional
    public void delete(List<Long> ids) {
        for (Long id : ids.stream().distinct().sorted().toList()) {
            EcomReturn r = require(id);
            int n = returnMapper.delete(Wrappers.<EcomReturn>lambdaQuery().eq(EcomReturn::getId, id)
                    .in(EcomReturn::getStatus, EcomReturnStatus.PENDING, EcomReturnStatus.CLOSED));
            if (n == 0) {
                throw new BizException("ecom.error.returnStatusNotAllow", r.getDocNo());
            }
            itemMapper.delete(Wrappers.<EcomReturnItem>lambdaQuery().eq(EcomReturnItem::getReturnId, id));
        }
    }
}
