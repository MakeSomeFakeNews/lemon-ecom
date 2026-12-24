package com.lemon.erp.modules.ecom.model;

/**
 * 头程费用（运费、关税、其他）分摊到各明细的方式（字典 ecom_inbound_cost_alloc）
 */
public enum InboundCostAlloc {
    /** 按数量 */
    QTY,
    /** 按重量：商品尺寸重量（FBA 费用核查中维护）的单件重量 × 件数 */
    WEIGHT,
    /** 按体积：单件长 × 宽 × 高 × 件数 */
    VOLUME,
    /** 按货值：物料参考成本 × 数量 */
    VALUE
}
