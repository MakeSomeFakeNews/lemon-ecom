package com.lemon.erp.modules.ecom.fba.inbound.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.lemon.erp.common.base.BaseEntity;
import com.lemon.erp.modules.ecom.model.InboundStatus;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 分仓确认后的亚马逊货件：目的仓、运输方案、送仓时间窗，以及对应的本系统头程货件
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_fba_plan_shipment")
public class EcomFbaPlanShipment extends BaseEntity {

    private Long planId;
    /** 亚马逊货件 ID（接口使用，38 位） */
    private String shipmentId;
    /** FBA 货件号（FBA 开头，确认运输后返回，显示在箱标上） */
    private String confirmationId;
    private String shipmentName;
    /** 目的仓代码（如 ONT8），亚马逊优化分仓时可能为空 */
    private String destWarehouse;
    private String destAddress;
    /** 亚马逊的货件状态 */
    private String amazonStatus;
    private BigDecimal totalQty;
    private String transportOptionId;
    private String shippingMode;
    private String shippingSolution;
    private String carrierName;
    private String carrierCode;
    /** 亚马逊合作承运商报价 */
    private BigDecimal quoteAmount;
    private String quoteCurrency;
    /** 免费取消的截止时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime voidableUntil;
    private String windowOptionId;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime windowStart;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime windowEnd;
    /** 已回传的运单号（小包裹为第一箱，整车 / 零担为货运单号） */
    private String trackingNo;
    /** 对应的头程货件 */
    private Long inboundId;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime receiptSyncTime;

    @TableField(exist = false)
    private List<EcomFbaPlanShipmentItem> items;
    @TableField(exist = false)
    private String inboundNo;
    /** 头程货件状态，已删除时为空 */
    @TableField(exist = false)
    private InboundStatus inboundStatus;
    @TableField(exist = false)
    private String inboundTrackingNo;

    /** 是否有有效（未取消、未删除）的头程货件 */
    public boolean linked() {
        return inboundId != null && inboundStatus != null && inboundStatus != InboundStatus.CANCELLED;
    }
}
