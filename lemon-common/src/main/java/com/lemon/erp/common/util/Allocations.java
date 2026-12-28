package com.lemon.erp.common.util;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

/**
 * 金额按权重分摊（最大余数法，纯计算）：先向下取整到最小单位，剩余的最小单位按小数余数从大到小各补一个。
 * 各份与总额同号（或为 0），每份与精确值相差不到一个最小单位，合计严格等于总额
 */
public final class Allocations {

    private Allocations() {
    }

    /**
     * @param total   总额，先四舍五入到 scale 位；负数与正数对称处理
     * @param weights 各份权重，为空或负数按 0；合计为 0 时平均分
     * @param scale   每份保留的小数位
     * @return 与 weights 顺序一致；weights 为空时返回空列表
     */
    public static List<BigDecimal> allocate(BigDecimal total, List<BigDecimal> weights, int scale) {
        int n = weights.size();
        List<BigDecimal> result = new ArrayList<>(n);
        if (n == 0) {
            return result;
        }
        BigInteger units = total.setScale(scale, RoundingMode.HALF_UP).unscaledValue();
        boolean negative = units.signum() < 0;
        BigDecimal abs = new BigDecimal(units.abs());
        List<BigDecimal> w = weights.stream().map(v -> v == null || v.signum() < 0 ? BigDecimal.ZERO : v).toList();
        BigDecimal sum = w.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        if (sum.signum() == 0) {
            w = weights.stream().map(v -> BigDecimal.ONE).toList();
            sum = BigDecimal.valueOf(n);
        }
        BigInteger[] shares = new BigInteger[n];
        BigDecimal[] remainders = new BigDecimal[n];
        BigInteger allocated = BigInteger.ZERO;
        for (int i = 0; i < n; i++) {
            BigDecimal[] parts = abs.multiply(w.get(i)).divideAndRemainder(sum);
            shares[i] = parts[0].toBigInteger();
            remainders[i] = parts[1];
            allocated = allocated.add(shares[i]);
        }
        // 剩余单位数小于余数为正的份数，不会补给余数为 0（含权重为 0）的份；余数相同时先补权重大的，再按顺序
        List<BigDecimal> byWeight = w;
        int rest = units.abs().subtract(allocated).intValueExact();
        IntStream.range(0, n).boxed()
                .sorted(Comparator.comparing((Integer i) -> remainders[i]).thenComparing(byWeight::get).reversed()
                        .thenComparing(Comparator.naturalOrder()))
                .limit(rest)
                .forEach(i -> shares[i] = shares[i].add(BigInteger.ONE));
        for (BigInteger share : shares) {
            result.add(new BigDecimal(negative ? share.negate() : share, scale));
        }
        return result;
    }
}
