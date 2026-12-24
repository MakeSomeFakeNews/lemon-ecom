package com.lemon.erp.modules.ecom.customs.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/**
 * 报关单据的请求
 */
public final class CustomsRequests {

    private CustomsRequests() {
    }

    /**
     * 由头程货件汇总（预览、检查缺失）
     *
     * @param destCountry 运抵国，为空时取货件店铺的站点（各店铺站点相同时）
     * @param currency    申报币种，为空时取第一个物料的申报币种
     */
    public record Preview(
            @NotEmpty(message = "{ecom.valid.customs.selectInbound}") @Size(max = 50, message = "{ecom.valid.customs.tooManyInbounds}") List<@NotNull Long> inboundIds,
            @Size(max = 8, message = "{ecom.valid.customs.countryFormat}") String destCountry,
            @Size(max = 8, message = "{ecom.valid.customs.textTooLong}") String currency) {
    }

    /** 表头（草稿可修改） */
    public record Header(
            @Size(max = 128, message = "{ecom.valid.customs.nameTooLong}") String broker,
            @Size(max = 64, message = "{ecom.valid.customs.textTooLong}") String exportPort,
            @Size(max = 16, message = "{ecom.valid.customs.textTooLong}") String tradeMode,
            @Size(max = 16, message = "{ecom.valid.customs.textTooLong}") String dealTerm,
            @Size(max = 16, message = "{ecom.valid.customs.textTooLong}") String transportMode,
            @Size(max = 64, message = "{ecom.valid.customs.textTooLong}") String transportNo,
            @Size(max = 32, message = "{ecom.valid.customs.textTooLong}") String packageType,
            @Size(max = 64, message = "{ecom.valid.customs.textTooLong}") String contractNo,
            @Size(max = 128, message = "{ecom.valid.customs.nameTooLong}") String shipperName,
            @Size(max = 32, message = "{ecom.valid.customs.textTooLong}") String shipperCode,
            @Size(max = 128, message = "{ecom.valid.customs.nameTooLong}") String consigneeName,
            @Size(max = 255, message = "{ecom.valid.customs.addressTooLong}") String consigneeAddress,
            @Size(max = 255, message = "{ecom.valid.remarkCannotExceedCharacters}") String remark) {
    }

    /** 生成报关单据 */
    public record Create(
            @NotEmpty(message = "{ecom.valid.customs.selectInbound}") @Size(max = 50, message = "{ecom.valid.customs.tooManyInbounds}") List<@NotNull Long> inboundIds,
            @NotBlank(message = "{ecom.valid.customs.countryRequired}") @Size(max = 8, message = "{ecom.valid.customs.countryFormat}") String destCountry,
            @NotBlank(message = "{ecom.valid.customs.currencyRequired}") @Size(max = 8, message = "{ecom.valid.customs.textTooLong}") String currency,
            @NotNull(message = "{ecom.valid.customs.headerRequired}") @jakarta.validation.Valid Header header) {
    }

    /** 登记申报：报关单号可在放行时再补 */
    public record Declare(
            @NotNull(message = "{ecom.valid.customs.declareDateRequired}") LocalDate declareDate,
            @Size(max = 32, message = "{ecom.valid.customs.textTooLong}") String declarationNo) {
    }

    /** 登记放行 */
    public record Release(
            @NotNull(message = "{ecom.valid.customs.releaseDateRequired}") LocalDate releaseDate,
            @NotBlank(message = "{ecom.valid.customs.declarationNoRequired}")
            @Size(max = 32, message = "{ecom.valid.customs.textTooLong}") String declarationNo) {
    }
}
