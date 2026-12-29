package com.lemon.erp.modules.scm.dto;

import java.math.BigDecimal;
import java.util.List;

/** 出入库按订单默认优惠试算的金额、分摊优惠、币种和各行优惠前单价，均按订单原币。 */
public record ExecutionEstimate(BigDecimal amount, BigDecimal discount, String currency, List<BigDecimal> grossPrices) {
}
