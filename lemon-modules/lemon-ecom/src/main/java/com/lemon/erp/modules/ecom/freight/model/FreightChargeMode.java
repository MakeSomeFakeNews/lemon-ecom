package com.lemon.erp.modules.ecom.freight.model;

/**
 * 头程计费方式（字典 ecom_freight_charge_mode）
 */
public enum FreightChargeMode {
    /** 按毛重：单价 × 毛重 */
    PER_KG,
    /** 按体积重：单价 × max(毛重, 体积 × 1000000 ÷ 体积重系数) */
    PER_VOLUME_KG,
    /** 整票价 */
    PER_SHIPMENT
}
