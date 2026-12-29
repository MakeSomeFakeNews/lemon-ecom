package com.lemon.erp.modules.scm.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lemon.erp.framework.finance.ExchangeRateProvider;
import com.lemon.erp.modules.scm.entity.ScmOrder;
import com.lemon.erp.modules.scm.entity.ScmOrderItem;
import com.lemon.erp.modules.scm.event.OrderCloseAdjustedEvent;
import com.lemon.erp.modules.scm.mapper.ScmOrderItemMapper;
import com.lemon.erp.modules.scm.mapper.ScmOrderMapper;
import com.lemon.erp.modules.scm.mapper.ScmTradeDocItemMapper;
import com.lemon.erp.modules.scm.model.OrderKind;
import com.lemon.erp.modules.scm.model.TradeKind;
import com.lemon.erp.modules.wms.model.StockBizType;
import com.lemon.erp.modules.wms.service.StockCostService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.lemon.erp.modules.scm.model.ScmConstants.tax;

/**
 * 订单关闭时的尾差调整（见 {@link OrderLineAmounts#closeAdjust}）：在关闭的事务中按行计算差额，计入已出入库金额
 * （之后的退货按调整后的金额计算）和 close_adjust，发布 {@link OrderCloseAdjustedEvent} 由财务生成应收 / 应付调整单；
 * 采购订单的差额（不含税，本位币）同时追加到该行最近一张采购入库单的实时库存成本（物料已没有库存时不追加）
 */
@Component
@RequiredArgsConstructor
public class ScmOrderCloseAdjuster {

    private final ScmOrderMapper orderMapper;
    private final ScmOrderItemMapper itemMapper;
    private final ScmTradeDocItemMapper tradeItemMapper;
    private final StockCostService stockCostService;
    private final ApplicationEventPublisher eventPublisher;

    private record Adjustment(BigDecimal fc, BigDecimal amount, BigDecimal tax) {
        private static final Adjustment ZERO = new Adjustment(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);

        Adjustment add(Adjustment other) {
            return new Adjustment(fc.add(other.fc), amount.add(other.amount), tax.add(other.tax));
        }
    }

    /** @param order 已锁定并改为已关闭的订单 */
    @Transactional(propagation = Propagation.MANDATORY)
    public void adjust(ScmOrder order) {
        BigDecimal rate = order.getExchangeRate() == null ? BigDecimal.ONE : order.getExchangeRate();
        Adjustment increase = Adjustment.ZERO;
        Adjustment reduction = Adjustment.ZERO;
        Map<Long, BigDecimal> netByItem = new LinkedHashMap<>();
        Map<Long, Long> materialByItem = new HashMap<>();
        List<ScmOrderItem> items = itemMapper.selectForUpdate(order.getId());
        Map<Long, BigDecimal> adjustments = new LinkedHashMap<>();
        for (ScmOrderItem item : items) {
            adjustments.put(item.getId(), OrderLineAmounts.closeAdjust(item));
        }
        List<Long> reductions = adjustments.entrySet().stream().filter(e -> e.getValue().signum() < 0).map(Map.Entry::getKey).toList();
        Map<Long, TradeBaseAmounts.Balance> history = reductions.isEmpty() ? Map.of()
                : TradeBaseAmounts.Balance.byItem(tradeItemMapper.selectMovements(reductions, true));
        for (ScmOrderItem item : items) {
            BigDecimal diff = adjustments.get(item.getId());
            if (diff.signum() == 0) {
                continue;
            }
            BigDecimal base = ScmTradeDocService.toBase(diff, rate);
            BigDecimal t = tax(base, item.getTaxRate());
            TradeBaseAmounts.Balance balance = history.get(item.getId());
            if (balance != null && balance.matches(item, rate) && balance.tax().signum() >= 0 && balance.amount().compareTo(balance.tax()) >= 0) {
                // 独立单据各自折算、计税，冲减时不能把实际的价税合计、税额或不含税额冲成负数。
                // 关单已冲完原币时，剩余数量只能退零原币，须在本次调整一并冲完本位币及其税额。
                boolean exhausted = diff.negate().compareTo(OrderLineAmounts.refundableBalance(item)) == 0;
                base = exhausted ? balance.amount().negate() : base.max(balance.amount().negate());
                t = t.max(balance.tax().negate()).min(balance.amount().subtract(balance.tax()).add(base));
            }
            itemMapper.addCloseAdjust(item.getId(), diff, base.subtract(t));
            Adjustment line = new Adjustment(diff, base, t);
            if (diff.signum() > 0) {
                increase = increase.add(line);
            } else {
                reduction = reduction.add(line);
            }
            netByItem.put(item.getId(), base.subtract(t));
            materialByItem.put(item.getId(), item.getMaterialId());
        }
        if (netByItem.isEmpty()) {
            return;
        }
        Adjustment total = increase.add(reduction);
        orderMapper.update(Wrappers.<ScmOrder>lambdaUpdate().set(ScmOrder::getCloseAdjust, total.fc())
                .set(ScmOrder::getUpdateTime, LocalDateTime.now()).eq(ScmOrder::getId, order.getId()));
        if (order.getKind() == OrderKind.PURCHASE) {
            addPurchaseCost(netByItem, materialByItem);
        }
        LocalDate date = LocalDate.now();
        // 外币核销以原币决定方向。原币相抵后若本位币仍有余额或方向相反，分开生成可核销的红蓝调整单。
        boolean opposite = total.amount().signum() != 0 && total.amount().signum() != total.fc().signum();
        // 不含税金额相抵后，合单会丢失不同物料的存货或收入科目调整。同一物料内部抵消时仍可合单。
        boolean offset = total.amount().compareTo(total.tax()) == 0 && offsetsAcrossMaterials(netByItem, materialByItem);
        if (opposite || offset) {
            publish(order, date, rate, increase);
            publish(order, date, rate, reduction);
        } else if (total.fc().signum() != 0 || total.amount().signum() != 0 || total.tax().signum() != 0) {
            // 各行金额相互抵消后仍可能有税额差异，须生成调整单让税额与不含税金额同时入账。
            publish(order, date, rate, total);
        }
    }

    private static boolean offsetsAcrossMaterials(Map<Long, BigDecimal> netByItem, Map<Long, Long> materialByItem) {
        Map<Long, BigDecimal> byMaterial = new HashMap<>();
        netByItem.forEach((item, net) -> byMaterial.merge(materialByItem.get(item), net, BigDecimal::add));
        return byMaterial.values().stream().anyMatch(net -> net.signum() != 0);
    }

    private void publish(ScmOrder order, LocalDate date, BigDecimal rate, Adjustment value) {
        eventPublisher.publishEvent(new OrderCloseAdjustedEvent(order.getKind(), order.getId(), order.getOrderNo(), order.getPartnerId(),
                date, value.amount(), value.tax(), order.getCurrency() == null ? ExchangeRateProvider.BASE : order.getCurrency(), rate, value.fc()));
    }

    /** 最近一次入库金额可能小于冲减额，余量只在本订单相关入库单上继续冲减。 */
    private void addPurchaseCost(Map<Long, BigDecimal> netByItem, Map<Long, Long> materialByItem) {
        Map<Long, List<Long>> docs = new HashMap<>();
        for (Map<String, Object> row : tradeItemMapper.selectWmsDocsNewestFirst(netByItem.keySet(), TradeKind.PURCHASE_IN)) {
            Long itemId = ((Number) row.get("orderItemId")).longValue();
            Long docId = ((Number) row.get("wmsDocId")).longValue();
            docs.computeIfAbsent(itemId, k -> new java.util.ArrayList<>()).add(docId);
        }
        netByItem.keySet().stream().sorted(java.util.Comparator.comparing(materialByItem::get)).forEach(itemId -> {
            Long material = materialByItem.get(itemId);
            BigDecimal remaining = netByItem.get(itemId);
            for (Long docId : docs.getOrDefault(itemId, List.of())) {
                if (remaining.signum() == 0) {
                    break;
                }
                BigDecimal applied = stockCostService.addCost(StockBizType.IN, docId, Map.of(material, remaining))
                        .getOrDefault(material, BigDecimal.ZERO);
                remaining = remaining.subtract(applied);
            }
        });
    }
}
