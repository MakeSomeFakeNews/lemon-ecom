package com.lemon.erp.modules.ecom.freight.dto;

import com.lemon.erp.modules.ecom.freight.entity.EcomFreightQuote;
import com.lemon.erp.modules.ecom.freight.model.FreightChargeMode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 头程询价的返回结构
 */
public final class FreightViews {

    private FreightViews() {
    }

    /** 由头程货件 / 发货计划带出的询价内容 */
    public record Prefill(Long inboundId, Long planId, String sourceNo, String storeName, String shipFrom, String destCountry, String destWarehouse,
                          Integer boxCount, BigDecimal weight, BigDecimal volume, List<String> cargoNatures, String cargoDesc) {
    }

    /** 生成的报价链接：令牌只返回这一次 */
    public record Link(Long rfqSupplierId, String supplierName, String quoteToken, LocalDateTime expireTime) {
    }

    public record Option(String value, String label) {
    }

    /**
     * 物流商打开报价链接看到的内容：只有货物与运输要求、自己的报价；不含店铺、货件号、内部备注、其他物流商和选定结果
     *
     * @param editable 是否还能报价（询价中且未过截止时间）
     */
    public record PublicRfq(String rfqNo, String supplierName, String shipFrom, String destCountry, String destWarehouse, String destPostcode,
                            Integer boxCount, BigDecimal weight, BigDecimal volume, Integer volumeDivisor, List<Option> cargoNatures, String cargoDesc,
                            Integer expectDays, LocalDate readyDate, String note, LocalDateTime deadline, boolean editable, int maxQuotes,
                            List<Option> transportModes, List<String> currencies, List<PublicQuote> quotes) {
    }

    public record PublicQuote(String channelName, String transportMode, FreightChargeMode chargeMode, BigDecimal unitPrice, BigDecimal surcharge,
                              String currency, Integer volumeDivisor, Integer daysMin, Integer daysMax, LocalDate validUntil, String remark) {

        public static PublicQuote of(EcomFreightQuote q) {
            return new PublicQuote(q.getChannelName(), q.getTransportMode(), q.getChargeMode(), q.getUnitPrice(), q.getSurcharge(), q.getCurrency(),
                    q.getVolumeDivisor(), q.getDaysMin(), q.getDaysMax(), q.getValidUntil(), q.getRemark());
        }
    }

    /** 令牌对应的租户、询价单与物流商 */
    public record TokenRef(Long tenantId, Long rfqId, Long rfqSupplierId) {
    }
}
