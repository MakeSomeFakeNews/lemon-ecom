package com.lemon.erp.modules.ecom.notify.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lemon.erp.common.base.BaseEntity;
import com.lemon.erp.modules.ecom.notify.model.AmzNotificationType;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 店铺已建立的亚马逊通知订阅。订阅属于卖家账号，同一账号的多个站点店铺对应同一个订阅
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_amz_subscription")
public class EcomAmzSubscription extends BaseEntity {

    private Long storeId;
    private AmzNotificationType notificationType;
    private String payloadVersion;
    private String subscriptionId;
    private String destinationId;
}
