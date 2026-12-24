package com.lemon.erp.modules.ecom.transparency.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.lemon.erp.common.base.BaseEntity;
import com.lemon.erp.common.enums.EnableStatus;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 加入亚马逊透明计划的平台 SKU：停用表示已退出，不再分配透明码
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_transparency_sku")
public class EcomTransparencySku extends BaseEntity {

    private Long storeId;
    private Long listingId;
    private String sellerSku;
    private String asin;
    /** 登记透明计划时使用的 GTIN（UPC / EAN），填写后导入时核对 */
    private String gtin;
    /** 余量低于它时预警，0 不预警 */
    private Integer warnQty;
    private EnableStatus status;
    private String remark;

    @TableField(exist = false)
    private String storeName;
    @TableField(exist = false)
    private String title;
    @TableField(exist = false)
    private Integer availableQty;
    @TableField(exist = false)
    private Integer usedQty;
    @TableField(exist = false)
    private Integer voidQty;
}
