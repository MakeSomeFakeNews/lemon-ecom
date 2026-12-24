package com.lemon.erp.modules.ecom.transparency.model;

/**
 * 透明码状态（字典 ecom_transparency_code_status）
 */
public enum TransparencyCodeStatus {
    /** 可用 */
    AVAILABLE,
    /** 已使用：已分配打印，不会再次分配 */
    USED,
    /** 已作废：标签损坏、丢失等 */
    VOID
}
