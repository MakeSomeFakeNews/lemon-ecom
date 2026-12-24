package com.lemon.erp.modules.ecom.freight.model;

/**
 * 询价单中物流商的报价状态（字典 ecom_freight_rfq_supplier_status）
 */
public enum FreightRfqSupplierStatus {
    /** 未发出 */
    PENDING,
    /** 待报价 */
    INVITED,
    /** 已报价 */
    QUOTED
}
