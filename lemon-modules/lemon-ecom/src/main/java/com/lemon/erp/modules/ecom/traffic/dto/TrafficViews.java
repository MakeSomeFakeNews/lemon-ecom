package com.lemon.erp.modules.ecom.traffic.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.lemon.erp.common.util.Decimals;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

/**
 * 流量与转化的查询结果
 */
public final class TrafficViews {

    private TrafficViews() {
    }

    /**
     * 一组可累加的指标，比率由合计重新计算（不对每天的比率求平均）：
     * 转化率 = 订购件数 ÷ 访客数；购买按钮赢得率按浏览量加权；自然流量 = 访客数 − 广告点击（不小于 0）；自然订单占比 = (订购笔数 − 广告订单) ÷ 订购笔数
     */
    @Data
    public static class Metrics {
        private long sessions;
        private long pageViews;
        private long units;
        private long orderItems;
        /** 订购销售额：总览为本位币，明细为店铺币种 */
        private BigDecimal sales = BigDecimal.ZERO;
        private long adClicks;
        private long adOrders;
        /** 系统中同期平台订单的件数、订单数（不含已取消） */
        private BigDecimal systemUnits = BigDecimal.ZERO;
        private long systemOrders;
        /** Σ 购买按钮赢得率 × 浏览量，以及有赢得率的浏览量 */
        @JsonIgnore
        private BigDecimal buyBoxWeight = BigDecimal.ZERO;
        @JsonIgnore
        private long buyBoxViews;

        public BigDecimal getConversion() {
            return percent(units, sessions);
        }

        public BigDecimal getBuyBoxPercent() {
            return buyBoxViews == 0 ? null : buyBoxWeight.divide(BigDecimal.valueOf(buyBoxViews), 2, RoundingMode.HALF_UP);
        }

        public long getNaturalSessions() {
            return Math.max(0, sessions - adClicks);
        }

        public BigDecimal getNaturalSessionPercent() {
            return percent(getNaturalSessions(), sessions);
        }

        public BigDecimal getNaturalOrderPercent() {
            return percent(Math.max(0, orderItems - adOrders), orderItems);
        }

        public void add(TrafficRow r, BigDecimal salesAmount) {
            sessions += r.getSessions();
            pageViews += r.getPageViews();
            units += r.getUnits();
            orderItems += r.getOrderItems();
            sales = sales.add(salesAmount);
            buyBoxWeight = buyBoxWeight.add(Decimals.nz(r.getBuyBoxWeight()));
            buyBoxViews += r.getBuyBoxViews();
        }

        public void addAds(AdsRow r) {
            adClicks += r.getClicks();
            adOrders += r.getOrders();
        }

        public void addOrders(OrderRow r) {
            systemUnits = systemUnits.add(Decimals.nz(r.getQty()));
            systemOrders += r.getOrders();
        }

        private static BigDecimal percent(long part, long whole) {
            return Decimals.percent(BigDecimal.valueOf(part), BigDecimal.valueOf(whole), 2);
        }
    }

    /** 环比：数量与金额为增长率（%），比率为相差的百分点；上期没有数据时为 null */
    public record Change(BigDecimal sessions, BigDecimal pageViews, BigDecimal units, BigDecimal sales, BigDecimal conversion,
                         BigDecimal buyBoxPercent, BigDecimal naturalSessionPercent) {

        public static Change of(Metrics now, Metrics prev) {
            return new Change(growth(now.getSessions(), prev.getSessions()), growth(now.getPageViews(), prev.getPageViews()),
                    growth(now.getUnits(), prev.getUnits()), Decimals.percent(now.getSales().subtract(prev.getSales()), prev.getSales(), 2),
                    diff(now.getConversion(), prev.getConversion()), diff(now.getBuyBoxPercent(), prev.getBuyBoxPercent()),
                    diff(now.getNaturalSessionPercent(), prev.getNaturalSessionPercent()));
        }

        private static BigDecimal growth(long now, long prev) {
            return Decimals.percent(BigDecimal.valueOf(now - prev), BigDecimal.valueOf(prev), 2);
        }

        private static BigDecimal diff(BigDecimal now, BigDecimal prev) {
            return now == null || prev == null ? null : now.subtract(prev);
        }
    }

    /** 趋势中的一天；没有数据的日期 hasData 为 false */
    @Data
    @EqualsAndHashCode(callSuper = true)
    public static class Day extends Metrics {
        private LocalDate date;
        private boolean hasData;
    }

    /**
     * 总览：销售额为本位币
     *
     * @param missingRates 没有维护汇率、销售额未计入的币种
     * @param missingDays  范围内没有流量数据的天数
     */
    public record Overview(LocalDate beginDate, LocalDate endDate, LocalDate prevBegin, LocalDate prevEnd, Metrics total, Metrics prev,
                           Change change, List<Day> days, int missingDays, List<String> missingRates) {
    }

    /** 明细：店铺 × 子 ASIN 在日期范围内的合计，销售额为店铺币种 */
    @Data
    @EqualsAndHashCode(callSuper = true)
    public static class AsinRow extends Metrics {
        private Long storeId;
        private String storeName;
        private String asin;
        private String parentAsin;
        private String sellerSku;
        private Integer skuCount;
        private String title;
        private String currency;
        private Change change;
    }

    // ---------------------------------------------------------------- 数据库汇总行

    @Data
    public static class TrafficRow {
        private Long storeId;
        private LocalDate trafficDate;
        private String asin;
        private String parentAsin;
        private String storeName;
        private String currency;
        private long sessions;
        private long pageViews;
        private long units;
        private long orderItems;
        private BigDecimal sales;
        private BigDecimal buyBoxWeight;
        private long buyBoxViews;
    }

    @Data
    public static class AdsRow {
        private Long storeId;
        private LocalDate adDate;
        private String asin;
        private long clicks;
        private long orders;
    }

    @Data
    public static class OrderRow {
        private Long storeId;
        private LocalDate orderDate;
        private String asin;
        private BigDecimal qty;
        private long orders;
    }

    @Data
    public static class ListingRow {
        private Long storeId;
        private String asin;
        private String sellerSku;
        private Integer skuCount;
        private String title;
    }
}
