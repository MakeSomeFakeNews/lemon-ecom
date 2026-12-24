package com.lemon.erp.modules.ecom.notify.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.lemon.erp.common.base.BaseEntity;
import com.lemon.erp.modules.ecom.notify.model.AmzNotificationStatus;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 收到的亚马逊通知（按通知 ID 去重）及处理结果
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_amz_notification")
public class EcomAmzNotification extends BaseEntity {

    /** 对应的店铺，找不到时为空 */
    private Long storeId;
    private Long channelId;
    private String notificationId;
    /** 通知类型（报文原值，可能是系统不处理的类型） */
    private String notificationType;
    private String sellerId;
    private String marketplaceId;
    /** 通知的对象：订单号、ASIN、报告 ID、SKU */
    private String bizKey;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime eventTime;
    private String payload;
    private AmzNotificationStatus status;
    private String message;
    private Integer attempts;
    /** 下次处理时间，为空表示不再自动处理 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime nextTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime processTime;

    @TableField(exist = false)
    private String storeName;
}
