package com.lemon.erp.modules.ecom.owh.connector;

import com.lemon.erp.common.exception.BizException;

/** 调拨单身份一致，两次核对中仅一方报告出库。仍拒绝本次查单，但保留阻止撤单所需的单号。 */
public final class TransferShipmentConflict extends BizException {

    private final String orderNo;

    TransferShipmentConflict(String provider, String refNo, String orderNo) {
        super("ecom.error.owh.findIncomplete", provider, refNo);
        this.orderNo = orderNo;
    }

    public String orderNo() {
        return orderNo;
    }
}
