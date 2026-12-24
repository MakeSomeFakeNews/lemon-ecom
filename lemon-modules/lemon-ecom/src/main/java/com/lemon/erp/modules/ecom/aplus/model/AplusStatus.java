package com.lemon.erp.modules.ecom.aplus.model;

/**
 * A+ 页面状态（字典 ecom_aplus_status）
 */
public enum AplusStatus {
    /** 本地草稿：还没有保存到亚马逊 */
    LOCAL,
    /** 草稿：已保存到亚马逊，未提交审核 */
    DRAFT,
    /** 审核中 */
    SUBMITTED,
    /** 已通过：已发布到关联的 ASIN */
    APPROVED,
    /** 未通过 */
    REJECTED,
    /** 亚马逊上已不存在 */
    REMOVED
}
