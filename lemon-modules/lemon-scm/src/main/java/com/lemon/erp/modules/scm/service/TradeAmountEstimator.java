package com.lemon.erp.modules.scm.service;

import com.lemon.erp.common.util.Decimals;
import com.lemon.erp.modules.scm.entity.ScmOrderItem;
import org.springframework.beans.BeanUtils;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

/**
 * 引用订单的出入库、退货金额试算：按表单顺序逐行计算，规则和回写（数量、金额）与保存时相同（{@link ScmTradeDocService}），
 * 只改内存中的副本。同一订单行拆成多行（多个库位、批次）时后一行按前一行之后的余额计算
 */
final class TradeAmountEstimator {

    private final boolean replenish;
    /** 订单行 ID → 前面各行之后的数量、金额 */
    private final Map<Long, ScmOrderItem> current = new HashMap<>();

    /** @param replenish 退货补发（补收），出入库为 false */
    TradeAmountEstimator(boolean replenish) {
        this.replenish = replenish;
    }

    /** 前面各行退货之后的可退数量 */
    BigDecimal returnable(ScmOrderItem item) {
        return copyOf(item).netQty();
    }

    /**
     * 试算退货的一行
     *
     * @param item 订单行（不会被修改）
     * @return 退货金额（订单币种）
     */
    BigDecimal returned(ScmOrderItem item, BigDecimal qty) {
        ScmOrderItem c = copyOf(item);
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

    /**
     * 出入库一行的金额（订单币种）
     *
     * @param amount 按订单计算的金额（已扣除分摊的整单优惠）
     * @param share  消耗的整单优惠分摊额，amount + share 为优惠前金额
     */
    record Done(BigDecimal amount, BigDecimal share) {
    }

    /**
     * 试算出入库的一行
     *
     * @param item 订单行（不会被修改）
     */
    Done done(ScmOrderItem item, BigDecimal qty) {
        ScmOrderItem c = copyOf(item);
        c.setDoneQty(c.getDoneQty().add(qty));
        Done d = new Done(OrderLineAmounts.outbound(c, qty), OrderLineAmounts.outboundShare(c, qty));
        c.setDoneAmount(Decimals.nz(c.getDoneAmount()).add(d.amount()));
        c.setDoneShare(Decimals.nz(c.getDoneShare()).add(d.share()));
        return d;
    }

    private ScmOrderItem copyOf(ScmOrderItem item) {
        return current.computeIfAbsent(item.getId(), k -> {
            ScmOrderItem copy = new ScmOrderItem();
            BeanUtils.copyProperties(item, copy);
            return copy;
        });
    }
}
