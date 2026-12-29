package com.lemon.erp.modules.scm.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * 退货金额试算结果，与保存后单据的 价税合计、整单优惠 一致（本位币）
 *
 * @param amount   退货金额（价税合计）
 * @param discount 对应的整单优惠：优惠前合计 = amount + discount
 * @param grossPrices 本次各行优惠前单价（本位币）
 */
public record ReturnEstimate(BigDecimal amount, BigDecimal discount, List<BigDecimal> grossPrices) {
}
