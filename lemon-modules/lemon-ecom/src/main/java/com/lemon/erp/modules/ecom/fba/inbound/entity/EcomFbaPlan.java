package com.lemon.erp.modules.ecom.fba.inbound.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.lemon.erp.common.base.BaseEntity;
import com.lemon.erp.modules.ecom.fba.inbound.model.FbaPlanSource;
import com.lemon.erp.modules.ecom.fba.inbound.model.FbaPlanStatus;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * FBA 入库计划：在系统内完成建计划、装箱、分仓、运输（亚马逊 Fulfillment Inbound API v2024-03-20），完成后为每个亚马逊货件生成头程货件
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_fba_plan")
public class EcomFbaPlan extends BaseEntity {

    private String planNo;
    /** 计划名称（可空，提交时与计划号拼成亚马逊的计划名称） */
    private String planName;
    private Long storeId;
    private Long shipFromId;
    /** 提交时的发货地址（JSON），之后修改地址不影响已建的计划 */
    @JsonIgnore
    private String shipFrom;
    /** 亚马逊站点 ID（提交时取自店铺授权） */
    private String marketplaceId;
    /** 发货仓（本地仓）、平台仓：生成头程货件时使用 */
    private Long fromWarehouseId;
    private Long toWarehouseId;
    private FbaPlanSource sourceType;
    /** 来源发货计划 / 头程货件 */
    private Long sourceId;
    /** 亚马逊入库计划 ID */
    private String inboundPlanId;
    private FbaPlanStatus status;
    /** 已提交装箱信息 1是 */
    private Integer packed;
    private String packingOptionId;
    private String placementOptionId;
    /** 入库配置费（亚马逊返回的币种） */
    private BigDecimal placementFee;
    private String placementCurrency;
    /** 亚马逊合作承运商运费合计 */
    private BigDecimal transportFee;
    private String transportCurrency;
    /** 备货完成（可发货）日期 */
    private LocalDate readyDate;
    private BigDecimal totalQty;
    /** 正在执行的操作批次，为空时才能提交下一个操作 */
    private Long runningBatch;
    private String remark;
    private Long deptId;
    private Long createBy;

    @TableField(exist = false)
    private String storeName;
    @TableField(exist = false)
    private String storeMarketplace;
    @TableField(exist = false)
    private String fromWarehouseName;
    @TableField(exist = false)
    private String toWarehouseName;
    @TableField(exist = false)
    private String shipFromAlias;
    @TableField(exist = false)
    private String sourceNo;
    @TableField(exist = false)
    private String createByName;
    /** 亚马逊货件数 */
    @TableField(exist = false)
    private Integer shipmentCount;

    /** 装箱信息是否已提交到亚马逊 */
    public boolean packedDone() {
        return Integer.valueOf(1).equals(packed);
    }
}
