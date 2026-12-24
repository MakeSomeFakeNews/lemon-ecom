package com.lemon.erp.modules.ecom.customs.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.lemon.erp.common.base.BaseEntity;
import com.lemon.erp.modules.ecom.customs.model.CustomsBrandType;
import com.lemon.erp.modules.ecom.customs.model.ExportPreference;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.util.List;

/**
 * 物料报关信息：出口报关品名、HS 编码、申报要素、申报单价、重量与退税率；允许先保存一部分，生成报关单据时检查是否齐全
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_material_customs")
public class EcomMaterialCustoms extends BaseEntity {

    /** 物料 */
    private Long materialId;
    /** 中文报关品名 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String nameCn;
    /** 英文报关品名 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String nameEn;
    /** 出口国 HS 编码（10 位，或带检验检疫附加码 13 位） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String hsCode;
    /** 申报要素 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String declareElements;
    /** 材质 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String texture;
    /** 用途 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String purpose;
    /** 品牌类型(字典 ecom_customs_brand_type) */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private CustomsBrandType brandType;
    /** 出口享惠情况(字典 ecom_export_preference) */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private ExportPreference exportPreference;
    /** 原产国代码，如 CN */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String originCountry;
    /** 申报单价（每报关单位，申报币种） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal declarePrice;
    /** 申报币种 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String currency;
    /** 报关单位，如 个、千克 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String customsUnit;
    /** 1 个物料单位等于多少报关单位 */
    private BigDecimal unitRatio;
    /** 净重（kg，每物料单位） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal netWeight;
    /** 毛重（kg，每物料单位） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal grossWeight;
    /** 是否带电 1是 0否 */
    private Integer hasBattery;
    /** 是否带磁 1是 0否 */
    private Integer hasMagnet;
    /** 出口退税率（%） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal refundRate;
    /** 备注 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String remark;

    /** 物料编码 */
    @TableField(exist = false)
    private String materialCode;
    /** 物料名称 */
    @TableField(exist = false)
    private String materialName;
    /** 规格型号 */
    @TableField(exist = false)
    private String materialSpec;
    /** 计量单位 */
    @TableField(exist = false)
    private String materialUnit;
    /** 目的国 HS 编码与关税率 */
    @TableField(exist = false)
    private List<EcomMaterialCustomsDest> dests;
    /** 目的国编码的文本形式（导出，与导入格式相同），如 US:8504409550:25 */
    @TableField(exist = false)
    private String destText;
}
