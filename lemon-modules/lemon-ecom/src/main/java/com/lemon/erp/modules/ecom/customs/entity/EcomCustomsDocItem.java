package com.lemon.erp.modules.ecom.customs.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lemon.erp.common.base.BaseEntity;
import com.lemon.erp.modules.ecom.customs.model.CustomsBrandType;
import com.lemon.erp.modules.ecom.customs.model.ExportPreference;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 报关单据商品行（按 HS 编码 + 品名合并的快照）
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_customs_doc_item")
public class EcomCustomsDocItem extends BaseEntity {

    /** 报关单据 */
    private Long docId;
    /** 项号 */
    private Integer lineNo;
    /** HS 编码 */
    private String hsCode;
    /** 目的国 HS 编码 */
    private String destHsCode;
    /** 目的国关税率（%） */
    private BigDecimal destDutyRate;
    /** 中文品名 */
    private String nameCn;
    /** 英文品名 */
    private String nameEn;
    /** 申报要素 */
    private String declareElements;
    /** 材质 */
    private String texture;
    /** 用途 */
    private String purpose;
    /** 品牌类型 */
    private CustomsBrandType brandType;
    /** 出口享惠情况 */
    private ExportPreference exportPreference;
    /** 原产国 */
    private String originCountry;
    /** 数量（报关单位） */
    private BigDecimal qty;
    /** 报关单位 */
    private String unit;
    /** 单价（申报币种） */
    private BigDecimal unitPrice;
    /** 总价（申报币种） */
    private BigDecimal amount;
    /** 净重（kg） */
    private BigDecimal netWeight;
    /** 毛重（kg） */
    private BigDecimal grossWeight;
    /** 箱数：混装箱计入箱内毛重最大的一行 */
    private Integer boxCount;
}
