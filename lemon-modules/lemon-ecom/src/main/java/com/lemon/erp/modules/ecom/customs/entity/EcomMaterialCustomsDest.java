package com.lemon.erp.modules.ecom.customs.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lemon.erp.common.base.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 物料的目的国 HS 编码与关税率
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_material_customs_dest")
public class EcomMaterialCustomsDest extends BaseEntity {

    /** 物料 */
    private Long materialId;
    /** 目的国代码，如 US */
    private String country;
    /** 目的国 HS 编码 */
    private String hsCode;
    /** 关税率（%） */
    private BigDecimal dutyRate;
}
