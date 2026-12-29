package com.lemon.erp.modules.scm.service;

import com.lemon.erp.common.util.Decimals;
import com.lemon.erp.modules.scm.entity.ScmOrderItem;
import org.springframework.beans.BeanUtils;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

/**
 * 退货金额试算：按表单顺序逐行计算，规则和回写（数量、金额）与保存时相同（{@link ScmTradeDocService}），只改内存中的副本。
 * 同一订单行拆成多行（多个库位、批次）时后一行按前一行退货后的余额计算
 */
final class ReturnEstimator {

    private final boolean replenish;
    /** 订单行 ID → 退货后的数量、金额 */
    private final Map<Long, ScmOrderItem> current = new HashMap<>();

    ReturnEstimator(boolean replenish) {
        this.replenish = replenish;
    }

    /**
     * 试算一行
     *
     * @param item 订单行（不会被修改）
     * @return 退货金额（订单币种）
     */
    BigDecimal add(ScmOrderItem item, BigDecimal qty) {
        ScmOrderItem c = current.computeIfAbsent(item.getId(), k -> {
            ScmOrderItem copy = new ScmOrderItem();
            BeanUtils.copyProperties(item, copy);
            return copy;
        });
        c.setReturnQty(c.getReturnQty().add(qty));
        if (replenish) {
            c.setReplenishQty(Decimals.nz(c.getReplenishQty()).add(qty));
        }
        BigDecimal amount = OrderLineAmounts.returned(c, qty);
        if (replenish) {
            BigDecimal done = OrderLineAmounts.replenishDone(c, qty, amount);
            c.setReceiptAdjust(Decimals.nz(c.getReceiptAdjust()).add(done).subtract(amount));
            c.setDoneAmount(Decimals.nz(c.getDoneAmount()).subtract(done));
        } else {
            c.setReturnAmount(Decimals.nz(c.getReturnAmount()).add(amount));
        }
        return amount;
    }
}
