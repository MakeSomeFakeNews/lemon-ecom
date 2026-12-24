package com.lemon.erp.modules.ecom.fba.inbound.model;

/**
 * FBA 入库计划状态（字典 ecom_fba_plan_status）：草稿 → 已建计划 →（已选装箱方案 → 已装箱）→ 已分仓 → 已确认运输 → 已完成（生成头程货件）；
 * 「已建计划」可以跳过装箱直接分仓，分仓后再按货件装箱
 */
public enum FbaPlanStatus {
    /** 草稿：还没有提交到亚马逊 */
    DRAFT,
    /** 已建计划：亚马逊已创建入库计划 */
    CREATED,
    /** 已选装箱方案，待填写各箱 */
    PACKING,
    /** 已装箱，待分仓 */
    PACKED,
    /** 已分仓，待确认运输 */
    PLACED,
    /** 已确认运输，待生成头程货件 */
    TRANSPORTED,
    /** 已完成：全部亚马逊货件都有对应的头程货件 */
    DONE,
    /** 已取消 */
    CANCELLED
}
