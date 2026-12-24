package com.lemon.erp.modules.ecom.transparency.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lemon.erp.common.base.BaseEntity;
import com.lemon.erp.modules.ecom.transparency.model.TransparencyCodeStatus;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 透明码：每个码只对应一件商品，租户内唯一，分配打印后不能再次分配
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_transparency_code")
public class EcomTransparencyCode extends BaseEntity {

    private Long skuId;
    private Long storeId;
    private String code;
    private TransparencyCodeStatus status;
    private Long importBatchId;
    private Long printBatchId;
}
