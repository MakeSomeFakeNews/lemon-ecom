package com.lemon.erp.modules.ecom.fba.inbound.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lemon.erp.common.base.BaseEntity;
import com.lemon.erp.modules.ecom.fba.inbound.model.FbaPlanOptionKind;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 从亚马逊取回的方案快照（JSON）：页面刷新后直接显示，确认时按它核对有效期和金额
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_fba_plan_option")
public class EcomFbaPlanOption extends BaseEntity {

    private Long planId;
    private FbaPlanOptionKind kind;
    /** 送仓时间窗按货件保存，其他为空串 */
    private String refKey;
    private String content;
}
