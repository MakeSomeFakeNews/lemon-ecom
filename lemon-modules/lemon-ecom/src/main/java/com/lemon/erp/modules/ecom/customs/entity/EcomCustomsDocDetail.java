package com.lemon.erp.modules.ecom.customs.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lemon.erp.common.base.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 报关单据的物料明细（快照）：每个货件每个物料一行
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_customs_doc_detail")
public class EcomCustomsDocDetail extends BaseEntity {

    /** 报关单据 */
    private Long docId;
    /** 所属商品行的项号 */
    private Integer lineNo;
    /** 头程货件 */
    private Long inboundId;
    /** 货件单号 */
    private String inboundNo;
    /** 物料 */
    private Long materialId;
    /** 物料编码 */
    private String materialCode;
    /** 物料名称 */
    private String materialName;
    /** 数量（物料单位） */
    private BigDecimal qty;
    /** 数量（报关单位） */
    private BigDecimal customsQty;
    /** 申报单价（资料中的币种） */
    private BigDecimal declarePrice;
    /** 资料中的申报币种 */
    private String currency;
    /** 申报金额（单据币种） */
    private BigDecimal amount;
    /** 净重（kg） */
    private BigDecimal netWeight;
    /** 毛重（kg） */
    private BigDecimal grossWeight;
    /** 出口退税率（%） */
    private BigDecimal refundRate;
}
