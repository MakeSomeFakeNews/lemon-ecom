package com.lemon.erp.modules.ecom.fba.inbound.model;

import java.util.EnumSet;
import java.util.Set;

/**
 * 提交到亚马逊的异步操作（字典 ecom_fba_plan_op），以及允许执行的计划状态
 */
public enum FbaPlanOpType {
    /** 设置商品备货分类 setPrepDetails */
    SET_PREP(EnumSet.of(FbaPlanStatus.DRAFT)),
    /** 创建入库计划 createInboundPlan */
    CREATE_PLAN(EnumSet.of(FbaPlanStatus.DRAFT)),
    /** 生成装箱方案 generatePackingOptions */
    GENERATE_PACKING(EnumSet.of(FbaPlanStatus.CREATED)),
    /** 确认装箱方案 confirmPackingOption */
    CONFIRM_PACKING(EnumSet.of(FbaPlanStatus.CREATED)),
    /** 提交装箱信息 setPackingInformation */
    SET_PACKING(EnumSet.of(FbaPlanStatus.PACKING, FbaPlanStatus.PACKED, FbaPlanStatus.PLACED)),
    /** 生成分仓方案 generatePlacementOptions */
    GENERATE_PLACEMENT(EnumSet.of(FbaPlanStatus.CREATED, FbaPlanStatus.PACKED)),
    /** 确认分仓 confirmPlacementOption */
    CONFIRM_PLACEMENT(EnumSet.of(FbaPlanStatus.CREATED, FbaPlanStatus.PACKED)),
    /** 生成运输方案 generateTransportationOptions */
    GENERATE_TRANSPORT(EnumSet.of(FbaPlanStatus.PLACED)),
    /** 生成送仓时间窗 generateDeliveryWindowOptions */
    GENERATE_WINDOW(EnumSet.of(FbaPlanStatus.PLACED)),
    /** 确认送仓时间窗 confirmDeliveryWindowOptions */
    CONFIRM_WINDOW(EnumSet.of(FbaPlanStatus.PLACED)),
    /** 确认运输 confirmTransportationOptions */
    CONFIRM_TRANSPORT(EnumSet.of(FbaPlanStatus.PLACED)),
    /** 回传运单号 updateShipmentTrackingDetails */
    UPDATE_TRACKING(EnumSet.of(FbaPlanStatus.TRANSPORTED, FbaPlanStatus.DONE)),
    /** 取消计划 cancelInboundPlan */
    CANCEL_PLAN(EnumSet.of(FbaPlanStatus.CREATED, FbaPlanStatus.PACKING, FbaPlanStatus.PACKED, FbaPlanStatus.PLACED,
            FbaPlanStatus.TRANSPORTED, FbaPlanStatus.DONE));

    private final Set<FbaPlanStatus> from;

    FbaPlanOpType(Set<FbaPlanStatus> from) {
        this.from = from;
    }

    public boolean allowedFrom(FbaPlanStatus status) {
        return from.contains(status);
    }
}
