package com.lemon.erp.modules.ecom.fba.inbound.model;

/**
 * 备货 / 贴标的负责方（字典 ecom_fba_owner，取值与接口 PrepOwner、LabelOwner 一致）
 */
public enum FbaOwner {
    /** 卖家 */
    SELLER,
    /** 亚马逊（美国站不可用） */
    AMAZON,
    /** 不需要 */
    NONE
}
