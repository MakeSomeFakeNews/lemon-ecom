package com.lemon.erp.modules.ecom.traffic.model;

/**
 * 流量明细的排序（从高到低）
 */
public enum TrafficSort {
    /** 访客数 */
    SESSIONS,
    /** 浏览量 */
    PAGE_VIEWS,
    /** 订购件数 */
    UNITS,
    /** 订购销售额 */
    SALES,
    /** 转化率 */
    CONVERSION
}
