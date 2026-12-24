package com.lemon.erp.modules.ecom.freight.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.lemon.erp.common.base.BaseEntity;
import com.lemon.erp.modules.ecom.freight.model.FreightRfqStatus;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 头程询价单：草稿 → 询价中（已发出）→ 已选定，未选定前可取消；选定后可把费用、渠道、承运商写回头程货件
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_freight_rfq")
public class EcomFreightRfq extends BaseEntity {

    /** 询价单号 */
    private String rfqNo;
    /** 店铺（由头程货件 / 发货计划带出，手工询价为空） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long storeId;
    /** 来源头程货件 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long inboundId;
    /** 来源发货计划 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long planId;
    /** 起运地 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String shipFrom;
    /** 目的国代码 */
    private String destCountry;
    /** 目的仓 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String destWarehouse;
    /** 目的地邮编 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String destPostcode;
    /** 箱数 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Integer boxCount;
    /** 毛重（kg） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal weight;
    /** 体积（m³） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal volume;
    /** 体积重系数（cm³ / kg） */
    private Integer volumeDivisor;
    /** 货物性质(业务字典 ecom_cargo_nature)，多个用逗号分隔 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String cargoNature;
    /** 品名说明（物流商可见） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String cargoDesc;
    /** 期望时效（天） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Integer expectDays;
    /** 备货完成日期 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDate readyDate;
    /** 给物流商的说明（物流商可见） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String note;
    /** 内部备注 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String remark;
    /** 报价截止时间 */
    private LocalDateTime deadline;
    /** 状态(字典 ecom_freight_rfq_status) DRAFT草稿 INQUIRING询价中 AWARDED已选定 CANCELLED已取消 */
    private FreightRfqStatus status;
    /** 选定的报价 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long awardedQuoteId;
    /** 选定时间 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime awardTime;
    /** 费用已写回的头程货件 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long appliedInboundId;
    /** 写回时间 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime applyTime;
    /** 制单人部门 */
    private Long deptId;
    /** 制单人 */
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Long createBy;

    /** 店铺 */
    @TableField(exist = false)
    private String storeName;
    /** 来源头程货件单号 */
    @TableField(exist = false)
    private String inboundNo;
    /** 来源发货计划号 */
    @TableField(exist = false)
    private String planNo;
    /** 写回的货件单号 */
    @TableField(exist = false)
    private String appliedInboundNo;
    /** 制单人 */
    @TableField(exist = false)
    private String createByName;
    /** 询价的物流商数 */
    @TableField(exist = false)
    private Integer supplierCount;
    /** 已报价的物流商数 */
    @TableField(exist = false)
    private Integer quotedCount;
    /** 物流商 */
    @TableField(exist = false)
    private List<EcomFreightRfqSupplier> suppliers;
    /** 报价（折算本位币后按总价从低到高） */
    @TableField(exist = false)
    private List<EcomFreightQuote> quotes;
}
