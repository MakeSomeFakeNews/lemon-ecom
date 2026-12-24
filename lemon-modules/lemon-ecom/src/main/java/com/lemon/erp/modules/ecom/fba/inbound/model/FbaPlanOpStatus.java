package com.lemon.erp.modules.ecom.fba.inbound.model;

/**
 * 异步操作的状态（字典 ecom_fba_plan_op_status）：提交中 → 亚马逊处理中 → 成功 / 失败；
 * 提交时网络中断、长时间没有结果的为「结果未知」，继续操作前先按亚马逊的实际状态核对
 */
public enum FbaPlanOpStatus {
    /** 提交中 */
    SUBMITTING,
    /** 亚马逊处理中 */
    IN_PROGRESS,
    /** 成功 */
    SUCCESS,
    /** 失败 */
    FAILED,
    /** 结果未知 */
    UNKNOWN
}
