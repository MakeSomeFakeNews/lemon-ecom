package com.lemon.erp.modules.ecom.fba.inbound.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.lemon.erp.common.base.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.util.List;

/**
 * FBA 入库计划的箱子：分仓前按装箱组、分仓后按亚马逊货件归组，外箱尺寸 cm、毛重 kg
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_fba_plan_box")
public class EcomFbaPlanBox extends BaseEntity {

    private Long planId;
    /** 装箱组 ID 或亚马逊货件 ID */
    private String groupId;
    /** 箱号（组内从 1 开始） */
    private Integer boxNo;
    private BigDecimal length;
    private BigDecimal width;
    private BigDecimal height;
    private BigDecimal weight;
    /** 亚马逊箱号（确认运输后返回，如 FBA1234ABCDU000001），箱标和回传运单号使用 */
    private String amazonBoxId;
    /** 已回传的运单号 */
    private String trackingNo;

    @TableField(exist = false)
    private List<EcomFbaPlanBoxItem> items;
}
