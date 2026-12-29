package com.lemon.erp.modules.wms.model;

import com.lemon.erp.common.util.Allocations;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * 移动加权平均的计算（纯函数）：按物料维护 数量 / 金额 / 单价，每次入库、出库后重新计算单价。
 * <ul>
 *   <li>入库：按指定单价（采购不含税单价、填写的成本价等）计价，没有指定时按当前均价；单价 = 金额 / 数量</li>
 *   <li>出库：按当前均价计价（指定单价的如采购退货按指定单价，但不超过剩余金额）；出完时剩余金额全部转出，不留尾差</li>
 *   <li>数量为 0 时保留最后的单价，下次入库没有指定单价时按它计价；从未有过单价时取参考成本价</li>
 * </ul>
 */
public final class MovingAverage {

    /** 单价保留的小数位 */
    public static final int PRICE_SCALE = 6;

    private MovingAverage() {
    }

    /** 某物料的成本状态 */
    public record State(BigDecimal qty, BigDecimal amount, BigDecimal unitCost) {
        public static final State EMPTY = new State(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
    }

    /**
     * 一次变动的结果
     *
     * @param next     变动后的状态
     * @param unitCost 本次变动的成本单价
     * @param amount   本次变动的成本金额，与数量同号
     */
    public record Result(State next, BigDecimal unitCost, BigDecimal amount) {
    }

    /**
     * 当前均价：有库存时为单价；没有库存且没有单价时取参考成本价
     *
     * @param refCost 物料的参考成本价，可为空
     */
    public static BigDecimal average(State s, BigDecimal refCost) {
        if (s.unitCost().signum() > 0 || s.qty().signum() > 0) {
            return s.unitCost();
        }
        return refCost == null ? BigDecimal.ZERO : refCost;
    }

    /**
     * @param qty       变动数量，正数入库、负数出库
     * @param specified 指定的单价，为空按当前均价
     * @param refCost   参考成本价，可为空
     */
    public static Result apply(State s, BigDecimal qty, BigDecimal specified, BigDecimal refCost) {
        return apply(s, qty, specified, refCost, null);
    }

    /**
     * 购销单按实际金额（非负）计价。金额为空时直接按库存总额与数量的比值计算，避免先舍入均价。
     * 余额不足、清仓、库存数量为零时仍遵循普通出入库规则。
     */
    public static Result applyAmount(State s, BigDecimal qty, BigDecimal amount, BigDecimal refCost) {
        BigDecimal unit = null;
        if (amount != null) {
            unit = amount.divide(qty.abs(), PRICE_SCALE, RoundingMode.HALF_UP);
        } else if (s.qty().signum() > 0) {
            amount = s.amount().multiply(qty.abs()).divide(s.qty(), 2, RoundingMode.HALF_UP);
        }
        return apply(s, qty, unit, refCost, amount);
    }

    private static Result apply(State s, BigDecimal qty, BigDecimal specified, BigDecimal refCost, BigDecimal exactAmount) {
        BigDecimal avg = average(s, refCost);
        BigDecimal cost = specified == null ? avg : specified;
        if (qty.signum() >= 0) {
            BigDecimal amount = exactAmount != null ? exactAmount : money(qty.multiply(cost));
            BigDecimal nq = s.qty().add(qty);
            BigDecimal na = s.amount().add(amount);
            return new Result(state(nq, na, cost), cost, amount);
        }
        BigDecimal out = qty.negate();
        BigDecimal nq = s.qty().subtract(out);
        BigDecimal amount;
        if (nq.signum() <= 0) {
            // 出完：剩余金额全部转出；数量账实不符（成本数量少于出库数量）时超出部分按单价计价
            amount = s.amount().add(money(nq.negate().multiply(cost)));
        } else {
            amount = exactAmount != null ? exactAmount : money(out.multiply(cost));
            if (amount.compareTo(s.amount()) > 0 && s.amount().signum() >= 0) {
                amount = s.amount();
            }
        }
        BigDecimal na = nq.signum() <= 0 ? BigDecimal.ZERO : s.amount().subtract(amount);
        BigDecimal unit = out.signum() == 0 ? cost : amount.divide(out, PRICE_SCALE, RoundingMode.HALF_UP);
        return new Result(state(nq, na, s.unitCost().signum() > 0 || s.qty().signum() > 0 ? s.unitCost() : avg), unit, amount.negate());
    }

    /** 变动后的状态：有库存时单价 = 金额 / 数量，否则保留 fallback */
    private static State state(BigDecimal qty, BigDecimal amount, BigDecimal fallback) {
        BigDecimal unit = qty.signum() > 0 ? amount.divide(qty, PRICE_SCALE, RoundingMode.HALF_UP) : fallback;
        return new State(qty, amount, unit.setScale(PRICE_SCALE, RoundingMode.HALF_UP));
    }

    /** 不指定单价、只按当前均价计价的金额（调拨、查询） */
    public static BigDecimal value(BigDecimal qty, BigDecimal unitCost) {
        return money(qty.multiply(unitCost));
    }

    /**
     * 把金额按权重分摊到各行（最大余数法），返回各行的单价（金额 / 数量）；各行金额非负且合计等于总金额。
     * 权重合计为 0 时按数量分摊
     */
    public static List<BigDecimal> allocate(BigDecimal total, List<BigDecimal> qtys, List<BigDecimal> weights) {
        boolean weighted = weights.stream().anyMatch(w -> w.signum() > 0);
        List<BigDecimal> amounts = Allocations.allocate(total, weighted ? weights : qtys, 2);
        List<BigDecimal> result = new ArrayList<>(qtys.size());
        for (int i = 0; i < qtys.size(); i++) {
            result.add(qtys.get(i).signum() == 0 ? BigDecimal.ZERO
                    : amounts.get(i).divide(qtys.get(i), PRICE_SCALE, RoundingMode.HALF_UP));
        }
        return result;
    }

    private static BigDecimal money(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP);
    }
}
