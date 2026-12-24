package com.lemon.erp.modules.ecom.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lemon.erp.common.base.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 待自动重试的发货回传：失败时写入，回传成功或不再重试时删除
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_ship_retry")
public class EcomShipRetry extends BaseEntity {

    private Long storeId;
    /** 订单，合包一次提交的为 0 */
    private Long orderId;
    /** 包裹，整单回传的为 0 */
    private Long packageId;
    /** 已自动重试的次数 */
    private Integer tries;
    private LocalDateTime nextTime;
    private String message;
}
