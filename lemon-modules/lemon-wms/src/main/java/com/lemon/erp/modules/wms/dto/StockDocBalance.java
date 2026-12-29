package com.lemon.erp.modules.wms.dto;

import java.math.BigDecimal;

/** 分别保留已计价的出库、入库数量与金额（均取正数），供来源单据核对历史完整性。 */
public record StockDocBalance(Long materialId, BigDecimal outQty, BigDecimal outAmount, BigDecimal inQty, BigDecimal inAmount) {
}
