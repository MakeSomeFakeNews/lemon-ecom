package com.lemon.erp.modules.ecom.vat.dto;

import com.lemon.erp.modules.ecom.vat.model.VatInvoiceType;
import com.lemon.erp.modules.ecom.vat.model.VatUploadStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * VAT 发票的请求
 */
public final class VatRequests {

    private VatRequests() {
    }

    /** 按订单开票；upload 为 true 时亚马逊订单开票后排队上传 */
    public record Generate(@NotEmpty(message = "{ecom.valid.ops.selectRecords}") @Size(max = 200, message = "{ecom.valid.ops.tooManyRecords}") List<Long> orderIds,
                           boolean upload) {
    }

    /**
     * 开贷项发票
     *
     * @param returnId      退货退款单，可不填
     * @param amount        含税金额（发票币种）
     * @param transactionId 亚马逊交易号（VAT 发票数据报告的 transaction-id），上传到亚马逊时必填
     */
    public record Credit(@NotNull Long invoiceId, Long returnId,
                         @NotNull(message = "{ecom.valid.vat.amountRequired}") @DecimalMin(value = "0", inclusive = false, message = "{ecom.valid.vat.amountRequired}")
                         @Digits(integer = 16, fraction = 2, message = "{ecom.valid.amountDecimals}") BigDecimal amount,
                         @Size(max = 255) String reason,
                         @Pattern(regexp = "^[A-Za-z0-9 ,/\\\\_;:#-]{0,64}$", message = "{ecom.valid.vat.transactionInvalid}") String transactionId) {
    }

    /** 补充亚马逊交易号（上传前） */
    public record Supplement(@Pattern(regexp = "^[A-Za-z0-9 ,/\\\\_;:#-]{0,64}$", message = "{ecom.valid.vat.transactionInvalid}") String transactionId) {
    }

    /** 发票查询 */
    @Data
    public static class Query {
        private Long storeId;
        private VatInvoiceType invoiceType;
        private VatUploadStatus uploadStatus;
        private String keyword;
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        private LocalDate beginDate;
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        private LocalDate endDate;
    }
}
