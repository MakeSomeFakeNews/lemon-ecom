package com.lemon.erp.modules.ecom.customs.model;

/**
 * 退税测算的计税依据来源
 */
public enum RefundBasis {
    /** 已收到增值税专用发票的采购入库不含税均价 */
    INVOICE,
    /** 没有对应的发票，按物料参考成本估算 */
    REF_COST,
    /** 发票和参考成本都没有，不能测算 */
    NONE
}
