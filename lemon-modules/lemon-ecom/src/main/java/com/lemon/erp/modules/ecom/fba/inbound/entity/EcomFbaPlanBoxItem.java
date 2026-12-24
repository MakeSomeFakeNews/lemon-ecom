package com.lemon.erp.modules.ecom.fba.inbound.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lemon.erp.common.base.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 箱内的一个平台 SKU 与件数
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_fba_plan_box_item")
public class EcomFbaPlanBoxItem extends BaseEntity {

    private Long planId;
    private String groupId;
    private Integer boxNo;
    private String sellerSku;
    private BigDecimal qty;
}
