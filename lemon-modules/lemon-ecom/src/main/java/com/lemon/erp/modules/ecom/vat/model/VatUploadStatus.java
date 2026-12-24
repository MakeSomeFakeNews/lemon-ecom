package com.lemon.erp.modules.ecom.vat.model;

/**
 * VAT 发票上传到亚马逊的状态（字典 ecom_vat_upload_status）
 */
public enum VatUploadStatus {
    /** 未上传（非亚马逊订单只生成不上传） */
    NONE,
    /** 待上传：排队中 */
    PENDING,
    /** 处理中：已提交，等待亚马逊处理 */
    SUBMITTED,
    /** 已上传 */
    DONE,
    /** 上传失败 */
    FAILED
}
