package com.lemon.erp.modules.ecom.fba.inbound.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.lemon.erp.common.base.BaseEntity;
import com.lemon.erp.modules.ecom.fba.inbound.model.FbaOwner;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * FBA 入库计划明细：一个平台 SKU 一行（一个计划中同一 SKU 只能有一个有效期）
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_fba_plan_item")
public class EcomFbaPlanItem extends BaseEntity {

    private Long planId;
    private Long listingId;
    private String sellerSku;
    /** 件数（平台 SKU，整数） */
    private BigDecimal qty;
    /** 备货负责方 */
    private FbaOwner prepOwner;
    /** 贴标负责方 */
    private FbaOwner labelOwner;
    /** 有效期（有保质期的商品） */
    private LocalDate expiration;
    /** 生产批号 */
    private String lotCode;
    /** 来源发货计划明细 */
    private Long shipmentPlanItemId;

    @TableField(exist = false)
    private String title;
    @TableField(exist = false)
    private String fnsku;
    @TableField(exist = false)
    private String platformItemId;
}
