package com.lemon.erp.modules.ecom.fba.inbound.model;

/**
 * 商品备货分类（字典 ecom_fba_prep_category，取值与接口 PrepCategory 一致）
 */
public enum FbaPrepCategory {
    /** 不需要备货 */
    NONE,
    ADULT,
    BABY,
    FC_PROVIDED,
    FRAGILE,
    GRANULAR,
    HANGER,
    LIQUID,
    PERFORATED,
    SET,
    SHARP,
    SMALL,
    TEXTILE,
    /** 未分类：需要先设置分类才能创建入库计划 */
    UNKNOWN
}
