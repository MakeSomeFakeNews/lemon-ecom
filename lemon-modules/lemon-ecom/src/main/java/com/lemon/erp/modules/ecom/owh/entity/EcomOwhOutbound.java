package com.lemon.erp.modules.ecom.owh.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.lemon.erp.common.base.BaseEntity;
import com.lemon.erp.modules.ecom.model.EcomPackageStatus;
import com.lemon.erp.modules.ecom.owh.model.OwhOutboundStatus;
import com.lemon.erp.modules.ecom.owh.model.OwhProvider;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 海外仓出库单（一件代发）：一个包裹推送到海外仓生成一张；拿到运单号后包裹按现有流程发货（销售出库、回传平台）
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_owh_outbound")
public class EcomOwhOutbound extends BaseEntity {

    private String outboundNo;
    private Long packageId;
    private Long storeId;
    private Long accountId;
    private Long mappingId;
    private Long warehouseId;
    private String productCode;
    private String owhOrderNo;
    private OwhOutboundStatus status;
    private String owhStatus;
    private String carrierName;
    private String trackingNo;
    private BigDecimal estimateFee;
    private String feeCurrency;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime pushTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime outboundTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime shipTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime syncTime;
    private Integer pushCount;
    /** 推送请求已发出、结果还没有确认 1 是：服务商可能已经收到，核实之前包裹不能取消、改仓、拆合或改用其他渠道 */
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Integer unconfirmed;
    /** 推送中占用者的标识：每次推送、取消生成新的，占用超时被接手后原操作不能再改写 */
    @JsonIgnore
    private String pushToken;
    /** 推送占用被接手之后服务商才返回的受理单号（多个用逗号分隔），待核对；处理之前包裹视为被海外仓占用 */
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String lateOrderNo;
    private String errorMsg;
    private String remark;
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Long createBy;

    @TableField(exist = false)
    private String packageNo;
    @TableField(exist = false)
    private EcomPackageStatus packageStatus;
    @TableField(exist = false)
    private String storeName;
    @TableField(exist = false)
    private String accountName;
    @TableField(exist = false)
    private OwhProvider provider;
    @TableField(exist = false)
    private String owhCode;
    @TableField(exist = false)
    private String warehouseName;
    @TableField(exist = false)
    private String productName;
    /** 包裹中的平台订单号（逗号分隔） */
    @TableField(exist = false)
    private String orderNos;
    @TableField(exist = false)
    private String shipName;
    @TableField(exist = false)
    private String shipCountry;
    /** 已同步的费用合计（本位币） */
    @TableField(exist = false)
    private BigDecimal feeBase;
}
