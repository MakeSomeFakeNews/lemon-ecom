package com.lemon.erp.modules.ecom.vat.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.lemon.erp.modules.ecom.model.EcomPlatform;
import com.lemon.erp.modules.ecom.model.TaxType;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * VAT 发票的返回数据
 */
public final class VatViews {

    private VatViews() {
    }

    /** 发票明细（订单币种） */
    public record Line(String description, String sku, BigDecimal qty, BigDecimal net, BigDecimal vat, BigDecimal gross) {
    }

    /** 可开票的订单 */
    @Data
    public static class PendingOrder {
        private Long id;
        private Long storeId;
        private String storeName;
        private EcomPlatform platform;
        private String marketplace;
        private String platformOrderNo;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime orderTime;
        private String buyerName;
        private String shipCountry;
        private String currency;
        private BigDecimal totalAmount;
        private BigDecimal refundAmount;
        private TaxType taxType;
        private BigDecimal vatRate;
        /** 该站点（或店铺）已维护卖家税号 */
        private Boolean hasProfile;
    }
}
