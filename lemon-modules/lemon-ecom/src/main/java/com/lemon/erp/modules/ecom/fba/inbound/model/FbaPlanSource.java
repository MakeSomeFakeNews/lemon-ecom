package com.lemon.erp.modules.ecom.fba.inbound.model;

/**
 * FBA 入库计划的来源（字典 ecom_fba_plan_source）
 */
public enum FbaPlanSource {
    /** 手工新建 */
    MANUAL,
    /** 发货计划 */
    SHIPMENT_PLAN,
    /** 头程货件（草稿） */
    INBOUND
}
