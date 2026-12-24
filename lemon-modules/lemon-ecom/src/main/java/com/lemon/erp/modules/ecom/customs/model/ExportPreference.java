package com.lemon.erp.modules.ecom.customs.model;

/**
 * 申报要素中的出口享惠情况（字典 ecom_export_preference），顺序与报关填报代码 0 ~ 3 一致
 */
public enum ExportPreference {
    /** 出口货物在最终目的国不享受优惠关税 */
    NO,
    /** 享受优惠关税 */
    YES,
    /** 不能确定 */
    UNCERTAIN,
    /** 不适用 */
    NOT_APPLICABLE
}
