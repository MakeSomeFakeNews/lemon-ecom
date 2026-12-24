package com.lemon.erp.modules.ecom.mcf.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.lemon.erp.common.base.BaseEntity;
import com.lemon.erp.modules.ecom.mcf.model.McfSpeed;
import com.lemon.erp.modules.ecom.mcf.model.McfStatus;
import com.lemon.erp.modules.ecom.model.EcomPackageStatus;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 多渠道配送单（MCF）：其他平台订单的一个包裹，由亚马逊店铺的 FBA 库存配送。包裹的发货仓改为该店铺的平台仓，
 * 亚马逊发货后包裹按现有流程发货（销售出库从平台仓扣减、回传原平台）
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_mcf_order")
public class EcomMcfOrder extends BaseEntity {

    private String mcfNo;
    /** 向亚马逊提交的订单号（sellerFulfillmentOrderId） */
    private String sellerOrderId;
    private Long packageId;
    /** 订单所属的店铺 */
    private Long storeId;
    /** 使用 FBA 库存的亚马逊店铺 */
    private Long amzStoreId;
    private Long warehouseId;
    /** 包裹原来的发货仓，取消后恢复 */
    private Long originWarehouseId;
    private McfSpeed speed;
    private Integer blankBox;
    private Integer blockAmzl;
    private McfStatus status;
    /** 亚马逊的订单状态 */
    private String amzStatus;
    private BigDecimal estFee;
    private String feeCurrency;
    /** 预估费用（本位币），发货时计入订单物流成本 */
    private BigDecimal estFeeBase;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime estArrival;
    private String carrierName;
    private String trackingNo;
    /** 亚马逊拆成多个包裹时的全部运单号 */
    private String trackingNos;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime submitTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime shipTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime syncTime;
    private String errorMsg;
    private String remark;
    private Long createBy;

    @TableField(exist = false)
    private String packageNo;
    @TableField(exist = false)
    private EcomPackageStatus packageStatus;
    @TableField(exist = false)
    private String storeName;
    @TableField(exist = false)
    private String amzStoreName;
    @TableField(exist = false)
    private String warehouseName;
    @TableField(exist = false)
    private String orderNos;
    @TableField(exist = false)
    private String shipName;
    @TableField(exist = false)
    private String shipCountry;
    @TableField(exist = false)
    private List<EcomMcfItem> items;
}
