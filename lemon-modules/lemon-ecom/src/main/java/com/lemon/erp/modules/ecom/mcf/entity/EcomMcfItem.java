package com.lemon.erp.modules.ecom.mcf.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.lemon.erp.common.base.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 多渠道配送单明细：物料对应的亚马逊 SKU 与件数
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_mcf_item")
public class EcomMcfItem extends BaseEntity {

    private Long mcfId;
    private Long materialId;
    private BigDecimal materialQty;
    /** 亚马逊店铺的平台 SKU */
    private String sellerSku;
    private Integer qty;

    @TableField(exist = false)
    private String materialCode;
    @TableField(exist = false)
    private String materialName;
}
