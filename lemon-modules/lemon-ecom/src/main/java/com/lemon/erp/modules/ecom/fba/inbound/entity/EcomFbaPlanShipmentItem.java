package com.lemon.erp.modules.ecom.fba.inbound.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lemon.erp.common.base.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 亚马逊货件的明细：平台 SKU、件数与亚马逊已接收件数
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_fba_plan_shipment_item")
public class EcomFbaPlanShipmentItem extends BaseEntity {

    private Long planId;
    /** 亚马逊货件 ID */
    private String shipmentId;
    private String sellerSku;
    private String fnsku;
    private BigDecimal qty;
    /** 亚马逊已接收件数，没有同步时为空 */
    private BigDecimal receivedQty;
}
