package com.lemon.erp.modules.scm.service;

import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.util.Allocations;
import com.lemon.erp.common.util.Decimals;
import com.lemon.erp.modules.scm.entity.ScmOrderItem;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

import static com.lemon.erp.modules.scm.model.ScmConstants.tax;

/**
 * 整单优惠（含抹零，含税金额）按行金额比例分摊到各行（纯计算）。
 * <p>
 * 各行减少的金额按最大余数法取整（{@link Allocations}），净额在 0 与原额之间，分摊后的行金额合计精确等于 原合计 − 优惠；
 * 行金额直接保存，单价 = 行金额 / 数量（4 位小数，仅供展示和部分出入库时按单价计算），原价记入 origPrice。
 * 在促销、返利抵扣之后执行（先促销、再返利、最后整单优惠）
 */
public final class WholeDiscounts {

    private WholeDiscounts() {
    }

    /**
     * 按金额比例分摊
     *
     * @param amounts  各行金额（不小于 0）
     * @param discount 优惠金额，为空或 0 时原样返回
     * @return 分摊后的各行金额，合计 = 原合计 − 优惠
     */
    public static List<BigDecimal> allocate(List<BigDecimal> amounts, BigDecimal discount) {
        BigDecimal off = Decimals.money(discount);
        if (off.signum() == 0) {
            return new ArrayList<>(amounts);
        }
        if (off.signum() < 0) {
            throw new BizException("scm.error.wholeDiscountNegative");
        }
        BigDecimal total = Decimals.sum(amounts, a -> a);
        if (off.compareTo(total) > 0) {
            throw new BizException("scm.error.wholeDiscountExceedsTotal", total.stripTrailingZeros().toPlainString());
        }
        // 优惠不超过合计，各行分摊额向上取整也不超过行金额，净额始终在 0 与原额之间
        List<BigDecimal> offs = Allocations.allocate(off, amounts, 2);
        List<BigDecimal> result = new ArrayList<>(amounts.size());
        for (int i = 0; i < amounts.size(); i++) {
            result.add(amounts.get(i).subtract(offs.get(i)));
        }
        return result;
    }

    /**
     * 订单明细应用整单优惠：改写行金额、税额、单价，原价为空时记入优惠前的单价，分摊额记入 discountShare
     *
     * @param items    明细（金额已按促销、返利后的单价计算），赠品金额为 0 不参与
     * @param discount 整单优惠，为空或 0 不处理
     */
    public static void apply(List<ScmOrderItem> items, BigDecimal discount) {
        if (discount == null || discount.signum() == 0) {
            return;
        }
        List<BigDecimal> amounts = allocate(items.stream().map(ScmOrderItem::getAmount).toList(), discount);
        for (int i = 0; i < items.size(); i++) {
            ScmOrderItem item = items.get(i);
            BigDecimal amount = amounts.get(i);
            if (amount.compareTo(item.getAmount()) == 0) {
                continue;
            }
            if (item.getOrigPrice() == null) {
                item.setOrigPrice(item.getPrice());
            }
            item.setGrossUnitPrice(item.getPrice());
            item.setDiscountShare(Decimals.nz(item.getDiscountShare()).add(item.getAmount().subtract(amount)));
            item.setAmount(amount);
            item.setTaxAmount(tax(amount, item.getTaxRate()));
            item.setPrice(item.getQty().signum() == 0 ? item.getPrice() : amount.divide(item.getQty(), 4, RoundingMode.HALF_UP));
        }
    }
}
