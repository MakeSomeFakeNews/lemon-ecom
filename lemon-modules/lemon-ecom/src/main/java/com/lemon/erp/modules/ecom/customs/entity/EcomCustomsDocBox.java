package com.lemon.erp.modules.ecom.customs.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lemon.erp.common.base.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 报关单据的装箱明细（快照）：每箱每个商品行一行，整箱毛重、尺寸在同一箱的各行重复
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_customs_doc_box")
public class EcomCustomsDocBox extends BaseEntity {

    /** 报关单据 */
    private Long docId;
    /** 货件单号 */
    private String inboundNo;
    /** 箱号 */
    private Integer boxNo;
    /** 商品行的项号 */
    private Integer lineNo;
    /** 中文品名 */
    private String nameCn;
    /** 英文品名 */
    private String nameEn;
    /** 数量（报关单位） */
    private BigDecimal qty;
    /** 报关单位 */
    private String unit;
    /** 长（cm） */
    private BigDecimal length;
    /** 宽（cm） */
    private BigDecimal width;
    /** 高（cm） */
    private BigDecimal height;
    /** 本行净重（kg） */
    private BigDecimal netWeight;
    /** 整箱毛重（kg） */
    private BigDecimal grossWeight;
}
