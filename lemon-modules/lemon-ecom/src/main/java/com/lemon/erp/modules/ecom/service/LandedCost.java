package com.lemon.erp.modules.ecom.service;

import com.lemon.erp.common.util.Decimals;

import java.math.BigDecimal;
import java.util.List;

/**
 * 头程成本按批次取数（先进先出）：仓库现有库存由最近签收的货件组成，先出库的是其中最早的一批。
 * 从现有库存倒推批次，不依赖历史出库记录，期初库存、盘点、移除都不影响
 */
public final class LandedCost {

    private LandedCost() {
    }

    /**
     * 一次签收
     *
     * @param qty  签收数量
     * @param unit 单件头程成本（本位币），没有费用时为空
     */
    public record Layer(BigDecimal qty, BigDecimal unit) {
    }

    /**
     * @param layers 按签收时间从新到旧
     * @param onHand 出库之后的库存
     * @param out    本次出库数量
     * @return 本次出库的头程成本；比最早的批次还早的库存（期初）按最早的批次
     */
    public static BigDecimal fifo(List<Layer> layers, BigDecimal onHand, BigDecimal out) {
        if (layers.isEmpty()) {
            return BigDecimal.ZERO;
        }
        // 从新到旧排列：[0, onHand) 是剩余库存，[onHand, onHand + out) 是本次出库
        BigDecimal from = onHand.max(BigDecimal.ZERO);
        BigDecimal to = from.add(out);
        BigDecimal start = BigDecimal.ZERO;
        BigDecimal cost = BigDecimal.ZERO;
        for (int i = 0; i < layers.size() && start.compareTo(to) < 0; i++) {
            Layer l = layers.get(i);
            BigDecimal end = i == layers.size() - 1 ? to.max(start) : start.add(l.qty());
            BigDecimal overlap = end.min(to).subtract(start.max(from));
            if (overlap.signum() > 0) {
                cost = cost.add(overlap.multiply(Decimals.nz(l.unit())));
            }
            start = end;
        }
        return cost;
    }
}
