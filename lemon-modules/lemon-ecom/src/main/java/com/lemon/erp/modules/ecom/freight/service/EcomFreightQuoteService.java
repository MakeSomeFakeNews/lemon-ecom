package com.lemon.erp.modules.ecom.freight.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lemon.erp.common.enums.EnableStatus;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.util.Decimals;
import com.lemon.erp.framework.data.DetailLines;
import com.lemon.erp.framework.dict.DictLookup;
import com.lemon.erp.framework.finance.ExchangeRateProvider;
import com.lemon.erp.modules.ecom.freight.dto.FreightRequests;
import com.lemon.erp.modules.ecom.freight.entity.EcomFreightQuote;
import com.lemon.erp.modules.ecom.freight.entity.EcomFreightRfqSupplier;
import com.lemon.erp.modules.ecom.freight.mapper.EcomFreightQuoteMapper;
import com.lemon.erp.modules.ecom.freight.mapper.EcomFreightRfqSupplierMapper;
import com.lemon.erp.modules.ecom.freight.model.FreightChargeMode;
import com.lemon.erp.modules.ecom.freight.model.FreightQuoteSource;
import com.lemon.erp.modules.ecom.freight.model.FreightRfqSupplierStatus;
import com.lemon.erp.modules.ecom.model.EcomConstants;
import com.lemon.erp.modules.fin.entity.FinCurrency;
import com.lemon.erp.modules.fin.service.FinCurrencyService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 头程报价的保存与折算（物流商填写和内部代录共用）。
 * 总价 = 单价 × 计费重 + 附加费（整票为单价 + 附加费），本位币总价按当月记账汇率折算，选定后固定
 */
@Service
@RequiredArgsConstructor
public class EcomFreightQuoteService {

    private static final BigDecimal CM3_PER_M3 = new BigDecimal("1000000");
    private static final int WEIGHT_SCALE = 3;

    private final EcomFreightQuoteMapper quoteMapper;
    private final EcomFreightRfqSupplierMapper supplierMapper;
    private final FinCurrencyService currencyService;
    private final ExchangeRateProvider rateProvider;
    private final DictLookup dictLookup;

    /** 可以报价的币种：启用且当月能取到汇率（本位币始终可用） */
    public List<String> currencies() {
        LocalDate today = LocalDate.now();
        return currencyService.currencies().stream().filter(c -> c.getStatus() == EnableStatus.ENABLED).map(FinCurrency::getCode)
                .filter(c -> rateProvider.rate(c, today) != null).toList();
    }

    /**
     * 替换一个物流商的全部报价（调用方已锁定询价单并校验状态，在事务中执行）
     *
     * @param tokenHash 物流商通过链接填写时的令牌哈希，保存时再次确认链接没有被撤销；内部代录为 null
     */
    void replace(EcomFreightRfqSupplier supplier, FreightQuoteSource source, String tokenHash, List<FreightRequests.Quote> quotes) {
        List<String> currencies = currencies();
        LocalDate today = LocalDate.now();
        List<EcomFreightQuote> list = new ArrayList<>();
        for (FreightRequests.Quote r : quotes) {
            EcomFreightQuote q = new EcomFreightQuote();
            q.setSupplierId(supplier.getSupplierId());
            q.setRfqId(supplier.getRfqId());
            q.setSource(source);
            q.setChannelName(r.channelName().trim());
            q.setTransportMode(r.transportMode() == null || r.transportMode().isBlank() ? null : r.transportMode().trim());
            q.setChargeMode(r.chargeMode());
            q.setUnitPrice(r.unitPrice());
            q.setSurcharge(Decimals.money(r.surcharge()));
            q.setCurrency(r.currency().trim().toUpperCase(Locale.ROOT));
            q.setVolumeDivisor(r.chargeMode() == FreightChargeMode.PER_VOLUME_KG ? r.volumeDivisor() : null);
            q.setDaysMin(r.daysMin());
            q.setDaysMax(r.daysMax());
            q.setValidUntil(r.validUntil());
            q.setRemark(r.remark());
            dictLookup.check(EcomConstants.TRANSPORT_MODE_DICT, q.getTransportMode(), "ecom.label.transportMode");
            if (!currencies.contains(q.getCurrency())) {
                throw new BizException("ecom.error.freight.currencyNotAllowed", q.getCurrency());
            }
            if (q.getDaysMin() != null && q.getDaysMax() != null && q.getDaysMax() < q.getDaysMin()) {
                throw new BizException("ecom.error.daysRangeInvalid");
            }
            if (q.getValidUntil() != null && q.getValidUntil().isBefore(today)) {
                throw new BizException("ecom.error.freight.validUntilPast", q.getChannelName());
            }
            list.add(q);
        }
        int updated = supplierMapper.update(Wrappers.<EcomFreightRfqSupplier>lambdaUpdate()
                .set(EcomFreightRfqSupplier::getStatus, FreightRfqSupplierStatus.QUOTED).set(EcomFreightRfqSupplier::getLastQuoteTime, LocalDateTime.now())
                .eq(EcomFreightRfqSupplier::getId, supplier.getId()).eq(tokenHash != null, EcomFreightRfqSupplier::getTokenHash, tokenHash));
        if (updated == 0) {
            throw new BizException("ecom.error.freight.linkInvalid");
        }
        DetailLines.replace(quoteMapper, EcomFreightQuote::getRfqSupplierId, supplier.getId(), list, EcomFreightQuote::setRfqSupplierId,
                quoteMapper::insertBatch);
    }

    /** 折算并按本位币总价从低到高排序，缺汇率的排在最后 */
    List<EcomFreightQuote> compare(List<EcomFreightQuote> quotes) {
        Map<String, BigDecimal> rates = new HashMap<>();
        quotes.forEach(q -> calculate(q, rates));
        return quotes.stream().sorted(Comparator.comparing(EcomFreightQuote::getTotalBase, Comparator.nullsLast(Comparator.naturalOrder()))).toList();
    }

    /** 计算计费重、总价、本位币总价与每公斤单价；已固定（选定后）的使用保存的汇率 */
    private void calculate(EcomFreightQuote q, Map<String, BigDecimal> rates) {
        BigDecimal total = q.getUnitPrice();
        if (q.getChargeMode() != FreightChargeMode.PER_SHIPMENT) {
            q.setChargeWeight(chargeWeight(q));
            total = total.multiply(q.getChargeWeight());
        }
        q.setTotalFc(Decimals.money(total.add(Decimals.nz(q.getSurcharge()))));
        if (q.getExchangeRate() == null) {
            q.setExchangeRate(rates.computeIfAbsent(q.getCurrency(), c -> rateProvider.rate(c, LocalDate.now())));
        }
        q.setRateMissing(q.getExchangeRate() == null);
        q.setExpired(q.getValidUntil() != null && q.getValidUntil().isBefore(LocalDate.now()));
        if (q.getExchangeRate() != null) {
            q.setTotalBase(Decimals.money(q.getTotalFc().multiply(q.getExchangeRate())));
            q.setPerKgBase(Decimals.positive(q.getWeight()) ? q.getTotalBase().divide(q.getWeight(), Decimals.PRICE_SCALE, RoundingMode.HALF_UP) : null);
        }
    }

    private static BigDecimal chargeWeight(EcomFreightQuote q) {
        BigDecimal weight = Decimals.nz(q.getWeight());
        if (q.getChargeMode() == FreightChargeMode.PER_KG || q.getVolume() == null) {
            return weight.setScale(WEIGHT_SCALE, RoundingMode.HALF_UP);
        }
        int divisor = q.getVolumeDivisor() != null ? q.getVolumeDivisor() : q.getRfqDivisor();
        BigDecimal volumeWeight = q.getVolume().multiply(CM3_PER_M3).divide(BigDecimal.valueOf(divisor), WEIGHT_SCALE, RoundingMode.HALF_UP);
        return weight.max(volumeWeight).setScale(WEIGHT_SCALE, RoundingMode.HALF_UP);
    }
}
