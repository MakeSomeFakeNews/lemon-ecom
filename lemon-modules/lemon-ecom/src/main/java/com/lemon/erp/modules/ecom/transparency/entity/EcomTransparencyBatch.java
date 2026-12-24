package com.lemon.erp.modules.ecom.transparency.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.lemon.erp.common.base.BaseEntity;
import com.lemon.erp.modules.ecom.transparency.model.TransparencyBatchType;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 透明码的导入 / 分配打印批次
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_transparency_batch")
public class EcomTransparencyBatch extends BaseEntity {

    private Long skuId;
    private Long storeId;
    private TransparencyBatchType batchType;
    private Integer qty;
    /** 导入的文件名，或打印用途（采购单、头程货件等） */
    private String remark;
    /** 打印次数（分配批次，补打时累加） */
    private Integer printCount;
    private Long createBy;

    @TableField(exist = false)
    private String createByName;
}
