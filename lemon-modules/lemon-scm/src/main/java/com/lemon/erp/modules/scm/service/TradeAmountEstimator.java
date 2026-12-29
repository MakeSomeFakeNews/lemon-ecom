package com.lemon.erp.modules.scm.service;

import com.lemon.erp.common.util.Decimals;
import com.lemon.erp.modules.scm.entity.ScmOrderItem;
import org.springframework.beans.BeanUtils;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

/**
 * 引用订单的出入库、退货先用 include 汇总数量，再按表单顺序逐行试算。
 * 同一订单行拆成多行时，初始快照确定本单可分摊的合计，后一行使用前一行回写后的副本。
 * 数量按 addDone / addReturn 更新，金额计算和回写与正式单共用 {@link OrderLineAmounts.Posting}。
 */
final class TradeAmountEstimator {

    private final boolean replenish;
    private final Map<Long, ScmOrderItem> current = new HashMap<>();
    private final Map<Long, BigDecimal> totals = new HashMap<>();

    TradeAmountEstimator(boolean replenish) {
        this.replenish = replenish;
    }

    /** 一张单内按订单行汇总。库位、批次和序列号仅拆分实物，不单独决定整行的优惠尾差。 */
    void include(Long orderItemId, BigDecimal qty) {
        if (orderItemId != null && qty != null) {
            totals.merge(orderItemId, qty, BigDecimal::add);
        }
    }

    OrderLineAmounts.Posting shipment(ScmOrderItem source, ScmOrderItem updated, BigDecimal qty) {
        return OrderLineAmounts.shipment(updated, qty, source, totals.getOrDefault(source.getId(), qty));
    }

    OrderLineAmounts.Posting returned(ScmOrderItem source, ScmOrderItem updated, BigDecimal qty) {
        return OrderLineAmounts.returned(updated, qty, replenish, source, totals.getOrDefault(source.getId(), qty));
    }

    BigDecimal returnable(ScmOrderItem item) {
        return copyOf(item).netQty();
    }

    OrderLineAmounts.Posting returned(ScmOrderItem item, BigDecimal qty) {
        ScmOrderItem c = copyOf(item);
        c.setReturnQty(c.getReturnQty().add(qty));
        if (replenish) {
            c.setReplenishQty(Decimals.nz(c.getReplenishQty()).add(qty));
        }
        OrderLineAmounts.Posting line = returned(item, c, qty);
        line.applyTo(c);
        return line;
    }

    OrderLineAmounts.Posting done(ScmOrderItem item, BigDecimal qty) {
        ScmOrderItem c = copyOf(item);
        c.setDoneQty(c.getDoneQty().add(qty));
        OrderLineAmounts.Posting line = shipment(item, c, qty);
        line.applyTo(c);
        return line;
    }

    private ScmOrderItem copyOf(ScmOrderItem item) {
        return current.computeIfAbsent(item.getId(), k -> {
            ScmOrderItem copy = new ScmOrderItem();
            BeanUtils.copyProperties(item, copy);
            return copy;
        });
    }
}
