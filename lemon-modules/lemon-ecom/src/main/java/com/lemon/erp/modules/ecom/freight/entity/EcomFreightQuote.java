package com.lemon.erp.modules.ecom.freight.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.lemon.erp.common.base.BaseEntity;
import com.lemon.erp.modules.ecom.freight.model.FreightChargeMode;
import com.lemon.erp.modules.ecom.freight.model.FreightQuoteSource;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 物流商对询价单的一个渠道报价；计费重、汇率、本位币总价在选定时保存，之前按当月汇率实时计算
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_freight_quote")
public class EcomFreightQuote extends BaseEntity {

    /** 询价单 */
    private Long rfqId;
    /** 询价单的物流商 */
    private Long rfqSupplierId;
    /** 物流商（供应商） */
    private Long supplierId;
    /** 来源(字典 ecom_freight_quote_source) PORTAL物流商报价 INTERNAL内部代录 */
    private FreightQuoteSource source;
    /** 渠道名称 */
    private String channelName;
    /** 运输方式(业务字典 ecom_transport_mode) */
    private String transportMode;
    /** 计费方式(字典 ecom_freight_charge_mode) PER_KG按毛重 PER_VOLUME_KG按体积重（与毛重取大） PER_SHIPMENT整票 */
    private FreightChargeMode chargeMode;
    /** 单价（每 kg，或整票价） */
    private BigDecimal unitPrice;
    /** 附加费合计（报价币种） */
    private BigDecimal surcharge;
    /** 报价币种 */
    private String currency;
    /** 该渠道的体积重系数，为空取询价单 */
    private Integer volumeDivisor;
    /** 时效下限（天） */
    private Integer daysMin;
    /** 时效上限（天） */
    private Integer daysMax;
    /** 报价有效期 */
    private LocalDate validUntil;
    /** 备注 */
    private String remark;
    /** 计费重（kg），选定时保存 */
    private BigDecimal chargeWeight;
    /** 折算汇率，选定时保存 */
    private BigDecimal exchangeRate;
    /** 本位币总价，选定时保存 */
    private BigDecimal totalBase;

    /** 物流商 */
    @TableField(exist = false)
    private String supplierName;
    /** 报价币种总价 */
    @TableField(exist = false)
    private BigDecimal totalFc;
    /** 每公斤本位币单价（按毛重） */
    @TableField(exist = false)
    private BigDecimal perKgBase;
    /** 没有维护汇率，不能折算 */
    @TableField(exist = false)
    private Boolean rateMissing;
    /** 报价已过有效期 */
    @TableField(exist = false)
    private Boolean expired;
    /** 是否选定的报价 */
    @TableField(exist = false)
    private Boolean awarded;
    /** 询价单号（历史报价） */
    @TableField(exist = false)
    private String rfqNo;
    /** 目的国（历史报价） */
    @TableField(exist = false)
    private String destCountry;
    /** 目的仓（历史报价） */
    @TableField(exist = false)
    private String destWarehouse;
    /** 毛重（kg，历史报价） */
    @TableField(exist = false)
    private BigDecimal weight;
    /** 体积（m³，历史报价） */
    @TableField(exist = false)
    private BigDecimal volume;
    /** 询价单的体积重系数（历史报价） */
    @TableField(exist = false)
    private Integer rfqDivisor;
}
