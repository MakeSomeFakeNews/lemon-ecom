package com.lemon.erp.modules.ecom.freight.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.lemon.erp.common.base.BaseEntity;
import com.lemon.erp.modules.ecom.freight.model.FreightRfqSupplierStatus;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 询价单的物流商与报价链接。令牌明文只在生成时返回一次，库中只有哈希
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_freight_rfq_supplier")
public class EcomFreightRfqSupplier extends BaseEntity {

    /** 询价单 */
    private Long rfqId;
    /** 物流商（供应商） */
    private Long supplierId;
    /** 物流商名称（快照） */
    private String supplierName;
    /** 状态(字典 ecom_freight_rfq_supplier_status) PENDING未发出 INVITED待报价 QUOTED已报价 */
    private FreightRfqSupplierStatus status;
    /** 报价链接令牌的 SHA-256，没有链接或已撤销为空；不返回前端 */
    @JsonIgnore
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String tokenHash;
    /** 链接有效期 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime tokenExpireTime;
    /** 物流商最近打开时间 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime lastViewTime;
    /** 最近报价时间 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime lastQuoteTime;

    /** 链接是否有效（未撤销、未过期） */
    @TableField(exist = false)
    private Boolean linkActive;
}
