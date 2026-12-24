package com.lemon.erp.modules.ecom.freight.model;

/**
 * 头程询价单状态（字典 ecom_freight_rfq_status）
 */
public enum FreightRfqStatus {
    /** 草稿 */
    DRAFT,
    /** 询价中 */
    INQUIRING,
    /** 已选定 */
    AWARDED,
    /** 已取消 */
    CANCELLED
}
