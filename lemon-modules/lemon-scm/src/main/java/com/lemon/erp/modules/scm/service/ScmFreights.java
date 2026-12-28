package com.lemon.erp.modules.scm.service;

import com.lemon.erp.common.util.Allocations;
import com.lemon.erp.common.util.Decimals;

import java.math.BigDecimal;
import java.util.List;

/**
 * 运费分摊（纯计算）：采购入库的运费按各行不含税金额的比例分摊到各行，计入存货成本；
 * 按最大余数法取整（{@link Allocations}），各行不小于 0，合计精确等于运费。金额合计为 0（全是赠品）时按数量分摊
 */
public final class ScmFreights {

    private ScmFreights() {
    }

    /**
     * @param freight 运费（不小于 0）
     * @param weights 各行权重（不含税金额）
     * @param qtys    各行数量，权重合计为 0 时按数量分摊
     * @return 各行分摊的运费
     */
    public static List<BigDecimal> allocate(BigDecimal freight, List<BigDecimal> weights, List<BigDecimal> qtys) {
        boolean weighted = weights.stream().anyMatch(w -> w.signum() > 0);
        return Allocations.allocate(Decimals.money(freight), weighted ? weights : qtys, 2);
    }
}
