package com.lemon.erp.modules.ecom.notify.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.lemon.erp.common.base.BaseEntity;
import com.lemon.erp.common.enums.EnableStatus;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 店铺的通知队列：亚马逊把通知投递到卖家自己的 SQS 队列，系统从队列收取。访问密钥加密保存、只写不读
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_amz_notify_channel")
public class EcomAmzNotifyChannel extends BaseEntity {

    private Long storeId;
    private String queueArn;
    private String region;
    private String endpointUrl;
    @JsonIgnore
    private String credentials;
    private String destinationId;
    /** EventBridge 目的地（只支持 EventBridge 的通知使用） */
    private String bridgeDestinationId;
    private EnableStatus status;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime lastPollTime;
    private Integer lastReceived;
    private String lastError;
    private String remark;

    @TableField(exist = false)
    private String storeName;
    @TableField(exist = false)
    private Integer subscriptionCount;
    @TableField(exist = false)
    private Boolean hasCredentials;
}
