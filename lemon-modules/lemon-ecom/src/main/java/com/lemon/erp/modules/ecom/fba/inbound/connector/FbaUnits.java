package com.lemon.erp.modules.ecom.fba.inbound.connector;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 入库接口的尺寸、重量单位：美国站按英寸 / 磅提交，其他站点按厘米 / 千克；系统内统一保存 cm / kg。
 * 提交时向上取整到 2 位小数（不少报），取回时尺寸保留 1 位、重量保留 2 位小数，抵消换算误差
 */
public enum FbaUnits {
    IMPERIAL("IN", "LB"),
    METRIC("CM", "KG");

    private static final String US_MARKETPLACE = "ATVPDKIKX0DER";
    private static final BigDecimal CM_PER_IN = new BigDecimal("2.54");
    private static final BigDecimal KG_PER_LB = new BigDecimal("0.45359237");

    private final String lengthUnit;
    private final String weightUnit;

    FbaUnits(String lengthUnit, String weightUnit) {
        this.lengthUnit = lengthUnit;
        this.weightUnit = weightUnit;
    }

    public static FbaUnits of(String marketplaceId) {
        return US_MARKETPLACE.equals(marketplaceId) ? IMPERIAL : METRIC;
    }

    /** 是否美国站（贴标、备货不能由亚马逊负责） */
    public static boolean isUs(String marketplaceId) {
        return US_MARKETPLACE.equals(marketplaceId);
    }

    public String lengthUnit() {
        return lengthUnit;
    }

    public String weightUnit() {
        return weightUnit;
    }

    public BigDecimal length(BigDecimal cm) {
        return this == METRIC ? cm : cm.divide(CM_PER_IN, 2, RoundingMode.UP);
    }

    public BigDecimal weight(BigDecimal kg) {
        return this == METRIC ? kg : kg.divide(KG_PER_LB, 2, RoundingMode.UP);
    }

    /** 接口返回的长度换算为 cm */
    public static BigDecimal toCm(BigDecimal value, String unit) {
        if (value == null) {
            return null;
        }
        return IMPERIAL.lengthUnit.equals(unit) ? value.multiply(CM_PER_IN).setScale(1, RoundingMode.HALF_UP) : value;
    }

    /** 接口返回的重量换算为 kg */
    public static BigDecimal toKg(BigDecimal value, String unit) {
        if (value == null) {
            return null;
        }
        return IMPERIAL.weightUnit.equals(unit) ? value.multiply(KG_PER_LB).setScale(2, RoundingMode.HALF_UP) : value;
    }
}
