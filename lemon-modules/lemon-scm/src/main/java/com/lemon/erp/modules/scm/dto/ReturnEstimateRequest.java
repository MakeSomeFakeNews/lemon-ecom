package com.lemon.erp.modules.scm.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;

/**
 * 引用订单明细试算，退货和出入库共用
 *
 * @param orderId   引用的订单（引用原出入库单时为其订单）
 * @param replenish 仅退货使用，是否补发（补收）
 * @param items     按表单顺序的明细，同一订单行可以有多行
 */
public record ReturnEstimateRequest(
        @NotNull(message = "{scm.valid.selectOrder}") Long orderId,
        Boolean replenish,
        @NotEmpty(message = "{scm.valid.enterQuantity}") @Valid List<Line> items) {

    public record Line(
            @NotNull(message = "{scm.valid.selectOrder}") Long orderItemId,
            @NotNull(message = "{scm.valid.enterQuantity}")
            @DecimalMin(value = "0", inclusive = false, message = "{scm.valid.quantityMustGreater}")
            @Digits(integer = 14, fraction = 4, message = "{scm.valid.quantityAllowsMostDecimalPlaces}") BigDecimal qty) {
    }
}
