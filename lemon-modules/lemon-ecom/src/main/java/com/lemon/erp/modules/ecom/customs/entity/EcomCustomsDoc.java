package com.lemon.erp.modules.ecom.customs.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.lemon.erp.common.base.BaseEntity;
import com.lemon.erp.modules.ecom.customs.model.CustomsStatus;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * 报关单据：草稿 → 已申报 → 已放行，草稿、已申报可取消；商品行、物料明细、装箱明细是生成时的快照
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_customs_doc")
public class EcomCustomsDoc extends BaseEntity {

    /** 单据号 */
    private String docNo;
    /** 状态(字典 ecom_customs_status) DRAFT草稿 DECLARED已申报 RELEASED已放行 CANCELLED已取消 */
    private CustomsStatus status;
    /** 运抵国（目的国代码） */
    private String destCountry;
    /** 申报币种 */
    private String currency;
    /** 报关单号 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String declarationNo;
    /** 报关行 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String broker;
    /** 申报日期 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDate declareDate;
    /** 放行日期 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDate releaseDate;
    /** 出口口岸 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String exportPort;
    /** 贸易方式(业务字典 ecom_trade_mode) */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String tradeMode;
    /** 成交方式(业务字典 ecom_deal_term) */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String dealTerm;
    /** 运输方式(业务字典 ecom_transport_mode) */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String transportMode;
    /** 提运单号 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String transportNo;
    /** 包装种类 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String packageType;
    /** 合同协议号 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String contractNo;
    /** 境内发货人 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String shipperName;
    /** 发货人统一社会信用代码 / 海关编码 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String shipperCode;
    /** 境外收货人 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String consigneeName;
    /** 境外收货人地址 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String consigneeAddress;
    /** 件数（箱） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Integer boxCount;
    /** 净重合计（kg） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal netWeight;
    /** 毛重合计（kg） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal grossWeight;
    /** 体积合计（m³） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal volume;
    /** 申报总价（申报币种） */
    private BigDecimal totalAmount;
    /** 备注 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String remark;
    /** 制单人部门 */
    private Long deptId;
    /** 制单人 */
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Long createBy;

    /** 制单人 */
    @TableField(exist = false)
    private String createByName;
    /** 包含的货件单号（列表显示，逗号分隔） */
    @TableField(exist = false)
    private String inboundNos;
    /** 包含的货件 */
    @TableField(exist = false)
    private List<EcomCustomsDocInbound> inbounds;
    /** 商品行 */
    @TableField(exist = false)
    private List<EcomCustomsDocItem> items;
    /** 物料明细 */
    @TableField(exist = false)
    private List<EcomCustomsDocDetail> details;
    /** 装箱明细 */
    @TableField(exist = false)
    private List<EcomCustomsDocBox> boxes;
}
