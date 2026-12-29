package com.lemon.erp.modules.scm.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lemon.erp.common.util.Allocations;
import com.lemon.erp.common.util.Decimals;
import com.lemon.erp.modules.scm.entity.ScmCustomer;
import com.lemon.erp.modules.scm.entity.ScmOrder;
import com.lemon.erp.modules.scm.entity.ScmOrderItem;
import com.lemon.erp.modules.scm.entity.ScmSupplier;
import com.lemon.erp.modules.scm.entity.ScmTradeDoc;
import com.lemon.erp.modules.scm.entity.ScmTradeDocItem;
import com.lemon.erp.modules.scm.mapper.ScmCustomerMapper;
import com.lemon.erp.modules.scm.mapper.ScmSupplierMapper;
import com.lemon.erp.modules.scm.mapper.ScmTradeDocMapper;
import com.lemon.erp.modules.scm.model.OrderKind;
import com.lemon.erp.modules.scm.model.TradeKind;
import com.lemon.erp.modules.wms.dto.StockDocBalance;
import com.lemon.erp.modules.wms.dto.StockDocItemRequest;
import com.lemon.erp.modules.wms.dto.StockDocRequest;
import com.lemon.erp.modules.wms.model.MovingAverage;
import com.lemon.erp.modules.wms.service.StockCostService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 采购入库 / 退货、销售出库 / 退货的实时库存成本（按金额计价，单价仅供展示）：
 * <ul>
 *   <li>业务单价 = 行不含税金额（本位币，已含促销、返利、整单优惠的分摊）/ 数量</li>
 *   <li>采购入库按行不含税金额加分摊运费，采购退货按退货不含税金额冲减，运费不退</li>
 *   <li>销售出库按当前均价出库；销售退货按该订单原销售出库的实际成本入库，没有时按当前均价</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class ScmStockCosts {

    private final ScmSupplierMapper supplierMapper;
    private final ScmCustomerMapper customerMapper;
    private final ScmTradeDocMapper docMapper;
    private final StockCostService costService;

    /** 行金额按单据顺序传给仓库，空值表示按确认时的移动加权平均成本计价。 */
    record Posting(StockDocRequest request, List<BigDecimal> amounts) {
    }

    Posting enrich(TradeKind kind, ScmOrder order, Collection<ScmOrderItem> before, List<ScmTradeDocItem> items, StockDocRequest req) {
        List<BigDecimal> amounts = new ArrayList<>(Collections.nCopies(items.size(), null));
        if (kind == TradeKind.SALES_RETURN) {
            allocateReturns(order.getId(), before, items, amounts);
        }
        List<StockDocItemRequest> enriched = new ArrayList<>(items.size());
        for (int i = 0; i < items.size(); i++) {
            ScmTradeDocItem item = items.get(i);
            BigDecimal net = item.getAmount().subtract(item.getTaxAmount());
            if (kind == TradeKind.PURCHASE_IN) {
                amounts.set(i, net.add(Decimals.nz(item.getFreightShare())));
            } else if (kind == TradeKind.PURCHASE_RETURN) {
                amounts.set(i, net);
            }
            BigDecimal cost = amounts.get(i) == null ? null : unitPrice(amounts.get(i), item.getQty());
            enriched.add(req.items().get(i).withCost(cost, unitPrice(net, item.getQty())));
        }
        String name = partnerName(kind.getOrderKind(), order.getPartnerId());
        return new Posting(req.withItems(enriched).withPartner(order.getPartnerId(), name), amounts);
    }

    private static BigDecimal unitPrice(BigDecimal amount, BigDecimal qty) {
        return amount.divide(qty, MovingAverage.PRICE_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * 按原订单、物料汇总实际出库和已退回的流水（含补发），先算本次可冲回的成本，再分到行。
     * 全退时结清实际余额。直接退货没有来源流水，保留空值，由仓库锁定成本记录后按均价计价。
     */
    private void allocateReturns(Long orderId, Collection<ScmOrderItem> before, List<ScmTradeDocItem> items, List<BigDecimal> amounts) {
        List<Long> wmsDocIds = docMapper.selectList(Wrappers.<ScmTradeDoc>lambdaQuery().select(ScmTradeDoc::getWmsDocId)
                        .eq(ScmTradeDoc::getOrderId, orderId).in(ScmTradeDoc::getKind, TradeKind.SALES_OUT, TradeKind.SALES_RETURN)
                        .last("FOR UPDATE"))
                .stream().map(ScmTradeDoc::getWmsDocId).filter(Objects::nonNull).toList();
        Map<Long, StockDocBalance> balances = costService.docBalances(wmsDocIds);
        Map<Long, List<ScmOrderItem>> sources = before.stream().collect(Collectors.groupingBy(ScmOrderItem::getMaterialId));
        Map<Long, List<Integer>> groups = new HashMap<>();
        for (int i = 0; i < items.size(); i++) {
            groups.computeIfAbsent(items.get(i).getMaterialId(), k -> new ArrayList<>()).add(i);
        }
        groups.forEach((materialId, indices) -> {
            StockDocBalance balance = balances.get(materialId);
            if (balance == null || balance.outQty().signum() == 0) {
                return;
            }
            List<BigDecimal> qtys = indices.stream().map(i -> items.get(i).getQty()).toList();
            BigDecimal total = returnAmount(balance, sources.get(materialId), Decimals.sum(qtys));
            List<BigDecimal> shares = Allocations.allocate(total, qtys, 2);
            for (int i = 0; i < indices.size(); i++) {
                amounts.set(indices.get(i), shares.get(i));
            }
        });
    }

    private static BigDecimal returnAmount(StockDocBalance balance, List<ScmOrderItem> lines, BigDecimal qty) {
        BigDecimal issued = Decimals.sum(lines, ScmOrderItem::getDoneQty);
        BigDecimal returned = Decimals.sum(lines, ScmOrderItem::getReturnQty);
        BigDecimal remaining = issued.subtract(returned);
        if (balance.outQty().compareTo(issued) == 0 && balance.inQty().compareTo(returned) == 0) {
            BigDecimal available = balance.outAmount().subtract(balance.inAmount()).max(BigDecimal.ZERO);
            return OrderLineAmounts.portion(available, qty, remaining);
        }
        // 缺少计价流水（旧单、寄售仓）时，不能从部分出库中扣除全部退货。
        // 沿用已计价出库均价，以退货前后可退数量的估值差记账，避免多次独立退货重复舍入。
        BigDecimal before = balance.outAmount().multiply(remaining).divide(balance.outQty(), 2, RoundingMode.HALF_UP);
        BigDecimal after = balance.outAmount().multiply(remaining.subtract(qty)).divide(balance.outQty(), 2, RoundingMode.HALF_UP);
        return before.subtract(after);
    }

    private String partnerName(OrderKind kind, Long partnerId) {
        if (partnerId == null) {
            return null;
        }
        if (kind == OrderKind.PURCHASE) {
            ScmSupplier s = supplierMapper.selectById(partnerId);
            return s == null ? null : s.getName();
        }
        ScmCustomer c = customerMapper.selectById(partnerId);
        return c == null ? null : c.getName();
    }
}
