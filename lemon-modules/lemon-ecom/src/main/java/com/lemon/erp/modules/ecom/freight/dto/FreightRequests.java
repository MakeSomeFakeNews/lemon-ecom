package com.lemon.erp.modules.ecom.freight.dto;

import com.lemon.erp.modules.ecom.freight.model.FreightChargeMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 头程询价的请求
 */
public final class FreightRequests {

    /** 一个物流商对一张询价单最多报价的渠道数 */
    public static final int MAX_QUOTES = 10;

    private FreightRequests() {
    }

    /** 新增 / 修改询价单（草稿） */
    public record Rfq(
            Long inboundId,
            Long planId,
            @Size(max = 128, message = "{ecom.valid.freight.textTooLong}") String shipFrom,
            @NotBlank(message = "{ecom.valid.freight.countryRequired}")
            @Pattern(regexp = "^\\s*[A-Za-z]{2,8}\\s*$", message = "{ecom.valid.freight.countryFormat}") String destCountry,
            @Size(max = 128, message = "{ecom.valid.freight.textTooLong}") String destWarehouse,
            @Size(max = 16, message = "{ecom.valid.freight.textTooLong}") String destPostcode,
            @NotNull(message = "{ecom.valid.freight.boxCountRequired}")
            @Min(value = 1, message = "{ecom.valid.freight.boxCountRequired}") @Max(value = 99999, message = "{ecom.valid.boxCountRange}") Integer boxCount,
            @NotNull(message = "{ecom.valid.freight.weightRequired}")
            @DecimalMin(value = "0", inclusive = false, message = "{ecom.valid.freight.weightRequired}")
            @Digits(integer = 9, fraction = 3, message = "{ecom.valid.weightDecimals}") BigDecimal weight,
            @DecimalMin(value = "0", message = "{ecom.valid.weightCannotNegative}")
            @Digits(integer = 9, fraction = 4, message = "{ecom.valid.qtyDecimals}") BigDecimal volume,
            @Min(value = 1000, message = "{ecom.valid.freight.divisorRange}") @Max(value = 10000, message = "{ecom.valid.freight.divisorRange}") Integer volumeDivisor,
            @Size(max = 10, message = "{ecom.valid.freight.textTooLong}") List<@NotBlank @Size(max = 32) String> cargoNatures,
            @Size(max = 255, message = "{ecom.valid.freight.textTooLong}") String cargoDesc,
            @Min(value = 1, message = "{ecom.valid.daysRange}") @Max(value = 365, message = "{ecom.valid.daysRange}") Integer expectDays,
            LocalDate readyDate,
            @Size(max = 500, message = "{ecom.valid.freight.textTooLong}") String note,
            @Size(max = 255, message = "{ecom.valid.remarkCannotExceedCharacters}") String remark,
            @NotNull(message = "{ecom.valid.freight.deadlineRequired}") LocalDateTime deadline,
            @NotEmpty(message = "{ecom.valid.freight.supplierRequired}")
            @Size(max = 20, message = "{ecom.valid.freight.tooManySuppliers}") List<@NotNull Long> supplierIds) {
    }

    /** 追加物流商（询价中） */
    public record AddSuppliers(
            @NotEmpty(message = "{ecom.valid.freight.supplierRequired}")
            @Size(max = 20, message = "{ecom.valid.freight.tooManySuppliers}") List<@NotNull Long> supplierIds) {
    }

    /** 调整报价截止时间（询价中） */
    public record Deadline(@NotNull(message = "{ecom.valid.freight.deadlineRequired}") LocalDateTime deadline) {
    }

    /** 物流商的报价（整体替换该物流商原有的报价） */
    public record Quotes(
            @NotEmpty(message = "{ecom.valid.freight.quoteRequired}")
            @Size(max = MAX_QUOTES, message = "{ecom.valid.freight.tooManyQuotes}") List<@Valid @NotNull Quote> quotes) {
    }

    /** 一个渠道的报价 */
    public record Quote(
            @NotBlank(message = "{ecom.valid.freight.channelRequired}")
            @Size(max = 64, message = "{ecom.valid.freight.channelTooLong}") String channelName,
            @Size(max = 16, message = "{ecom.valid.freight.textTooLong}") String transportMode,
            @NotNull(message = "{ecom.valid.freight.chargeModeRequired}") FreightChargeMode chargeMode,
            @NotNull(message = "{ecom.valid.freight.priceRequired}")
            @DecimalMin(value = "0", inclusive = false, message = "{ecom.valid.freight.priceRequired}")
            @DecimalMax(value = "99999999", message = "{ecom.valid.freight.priceRange}")
            @Digits(integer = 8, fraction = 4, message = "{ecom.valid.freight.priceRange}") BigDecimal unitPrice,
            @DecimalMin(value = "0", message = "{ecom.valid.feeCannotNegative}")
            @Digits(integer = 8, fraction = 2, message = "{ecom.valid.amountDecimals}") BigDecimal surcharge,
            @NotBlank(message = "{ecom.valid.freight.currencyRequired}")
            @Size(max = 8, message = "{ecom.valid.freight.currencyRequired}") String currency,
            @Min(value = 1000, message = "{ecom.valid.freight.divisorRange}") @Max(value = 10000, message = "{ecom.valid.freight.divisorRange}") Integer volumeDivisor,
            @Min(value = 0, message = "{ecom.valid.daysRange}") @Max(value = 365, message = "{ecom.valid.daysRange}") Integer daysMin,
            @Min(value = 0, message = "{ecom.valid.daysRange}") @Max(value = 365, message = "{ecom.valid.daysRange}") Integer daysMax,
            LocalDate validUntil,
            @Size(max = 255, message = "{ecom.valid.remarkCannotExceedCharacters}") String remark) {
    }

    /** 选定报价 */
    public record Award(@NotNull(message = "{ecom.valid.freight.selectQuote}") Long quoteId) {
    }

    /**
     * 写回头程货件
     *
     * @param inboundId 货件，询价单由货件发起时可不填
     * @param channelId 对应的物流渠道（可空：货件不关联渠道）
     */
    public record Apply(Long inboundId, Long channelId) {
    }
}
