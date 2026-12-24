package com.lemon.erp.modules.ecom.customs.model;

/**
 * 报关单据状态（字典 ecom_customs_status）
 */
public enum CustomsStatus {
    /** 草稿 */
    DRAFT,
    /** 已申报 */
    DECLARED,
    /** 已放行 */
    RELEASED,
    /** 已取消 */
    CANCELLED
}
