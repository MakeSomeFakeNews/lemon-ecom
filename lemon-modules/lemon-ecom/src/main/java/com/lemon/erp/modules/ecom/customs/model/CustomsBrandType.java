package com.lemon.erp.modules.ecom.customs.model;

/**
 * 申报要素中的品牌类型（字典 ecom_customs_brand_type），顺序与报关填报代码 0 ~ 4 一致
 */
public enum CustomsBrandType {
    /** 无品牌 */
    NONE,
    /** 境内自主品牌 */
    DOMESTIC_OWN,
    /** 境内收购品牌 */
    DOMESTIC_ACQUIRED,
    /** 境外品牌（贴牌生产） */
    OVERSEAS_OEM,
    /** 境外品牌（其他） */
    OVERSEAS_OTHER
}
