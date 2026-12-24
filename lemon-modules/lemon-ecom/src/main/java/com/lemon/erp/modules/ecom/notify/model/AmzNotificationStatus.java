package com.lemon.erp.modules.ecom.notify.model;

/**
 * 通知的处理状态（字典 ecom_amz_notification_status）
 */
public enum AmzNotificationStatus {
    /** 待处理（含等待合并、限速推迟的） */
    PENDING,
    /** 已处理 */
    DONE,
    /** 无需处理（没有对应的店铺或数据、已被更新的通知代替） */
    IGNORED,
    /** 处理失败 */
    FAILED
}
