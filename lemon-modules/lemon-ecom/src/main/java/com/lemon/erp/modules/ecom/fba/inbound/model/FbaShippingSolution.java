package com.lemon.erp.modules.ecom.fba.inbound.model;

/**
 * 运输方式的承运方案（字典 ecom_fba_shipping_solution，取值与接口 shippingSolution 一致）
 */
public enum FbaShippingSolution {
    /** 自选承运商 */
    USE_YOUR_OWN_CARRIER,
    /** 亚马逊合作承运商 */
    AMAZON_PARTNERED_CARRIER;

    public boolean is(String value) {
        return name().equals(value);
    }
}
