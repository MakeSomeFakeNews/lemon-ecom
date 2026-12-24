package com.lemon.erp.modules.ecom.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lemon.erp.common.base.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 同步时没能写入的平台订单（如缺少汇率）：保留取到的订单内容，下次同步先重试，写入成功后删除
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_order_sync_failure")
public class EcomOrderSyncFailure extends BaseEntity {

    private Long storeId;
    private String platformOrderNo;
    /** 订单内容（OrderDraft 的 JSON） */
    private String payload;
    private String message;
}
