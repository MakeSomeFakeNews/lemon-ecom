package com.lemon.erp.modules.ecom.traffic.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.i18n.Messages;
import com.lemon.erp.common.util.Decimals;
import com.lemon.erp.modules.ecom.connector.HttpJson;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.fba.model.AmzReportType;
import com.lemon.erp.modules.ecom.fba.service.AmzReportHandler;
import com.lemon.erp.modules.ecom.traffic.entity.EcomTrafficDaily;
import com.lemon.erp.modules.ecom.traffic.mapper.EcomTrafficDailyMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 销售与流量报告（GET_SALES_AND_TRAFFIC_REPORT，JSON）写入 {@code ecom_traffic_daily}：
 * <ul>
 *   <li>salesAndTrafficByDate（dateGranularity = DAY）→ 每天的全店合计</li>
 *   <li>salesAndTrafficByAsin 是整个日期范围的合计，没有日期，因此只在报告为一天、asinGranularity = CHILD 时写入这一天的 ASIN 明细</li>
 * </ul>
 * 亚马逊会回刷最近几天的数据，同一店铺、日期重复处理时整天覆盖
 */
@Component
@RequiredArgsConstructor
public class TrafficReportHandler implements AmzReportHandler {

    private static final int BATCH = 500;

    private final EcomTrafficDailyMapper trafficMapper;
    private final TransactionTemplate transactionTemplate;

    @Override
    public Set<AmzReportType> types() {
        return Set.of(AmzReportType.SALES_TRAFFIC);
    }

    @Override
    public Outcome process(EcomStore store, AmzReportType type, String text, LocalDate snapshotDate) {
        JsonNode root = parse(text);
        JsonNode spec = root.path("reportSpecification");
        if (!AmzReportType.SALES_TRAFFIC.getAmazonType().equals(HttpJson.text(spec, "reportType"))) {
            throw new BizException("ecom.error.traffic.trafficFormat");
        }
        JsonNode options = spec.path("reportOptions");
        String dateGranularity = HttpJson.text(options, "dateGranularity");
        LocalDate start = date(HttpJson.text(spec, "dataStartTime"));
        LocalDate end = date(HttpJson.text(spec, "dataEndTime"));
        List<EcomTrafficDaily> days = new ArrayList<>();
        if (dateGranularity == null || "DAY".equals(dateGranularity)) {
            for (JsonNode n : root.path("salesAndTrafficByDate")) {
                days.add(row(store, date(HttpJson.text(n, "date")), "", null, n.path("salesByDate"), n.path("trafficByDate")));
            }
        }
        JsonNode asinNodes = root.path("salesAndTrafficByAsin");
        boolean asinUsable = start.equals(end) && "CHILD".equals(HttpJson.text(options, "asinGranularity"));
        List<EcomTrafficDaily> asins = asinUsable ? asinRows(store, start, asinNodes) : List.of();
        if (days.isEmpty() && !asinUsable) {
            throw new BizException("ecom.error.traffic.trafficGranularity");
        }
        transactionTemplate.executeWithoutResult(s -> save(store.getId(), days, asinUsable ? start : null, asins));
        String message = asinUsable || asinNodes.isEmpty() ? null
                : Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.traffic.asinSkipped");
        return new Outcome(root.path("salesAndTrafficByDate").size() + asinNodes.size(), days.size() + asins.size(), message, null);
    }

    private void save(Long storeId, List<EcomTrafficDaily> days, LocalDate asinDate, List<EcomTrafficDaily> asins) {
        if (!days.isEmpty()) {
            trafficMapper.delete(Wrappers.<EcomTrafficDaily>lambdaQuery().eq(EcomTrafficDaily::getStoreId, storeId)
                    .in(EcomTrafficDaily::getTrafficDate, days.stream().map(EcomTrafficDaily::getTrafficDate).toList()).eq(EcomTrafficDaily::getAsin, ""));
        }
        if (asinDate != null) {
            trafficMapper.delete(Wrappers.<EcomTrafficDaily>lambdaQuery().eq(EcomTrafficDaily::getStoreId, storeId)
                    .eq(EcomTrafficDaily::getTrafficDate, asinDate).ne(EcomTrafficDaily::getAsin, ""));
        }
        List<EcomTrafficDaily> all = new ArrayList<>(days);
        all.addAll(asins);
        for (int i = 0; i < all.size(); i += BATCH) {
            trafficMapper.insertBatch(all.subList(i, Math.min(all.size(), i + BATCH)));
        }
    }

    private static List<EcomTrafficDaily> asinRows(EcomStore store, LocalDate day, JsonNode nodes) {
        Map<String, EcomTrafficDaily> map = new LinkedHashMap<>();
        for (JsonNode n : nodes) {
            String parent = HttpJson.text(n, "parentAsin");
            String asin = HttpJson.text(n, "childAsin");
            if (asin == null) {
                asin = parent;
            }
            if (asin != null) {
                map.put(asin, row(store, day, asin, parent, n.path("salesByAsin"), n.path("trafficByAsin")));
            }
        }
        return new ArrayList<>(map.values());
    }

    private static EcomTrafficDaily row(EcomStore store, LocalDate day, String asin, String parent, JsonNode sales, JsonNode traffic) {
        EcomTrafficDaily t = new EcomTrafficDaily();
        t.setStoreId(store.getId());
        t.setTrafficDate(day);
        t.setAsin(asin);
        t.setParentAsin(parent);
        t.setSessions(traffic.path("sessions").asInt(0));
        t.setPageViews(traffic.path("pageViews").asInt(0));
        t.setBuyBoxPercent(HttpJson.decimal(traffic, "buyBoxPercentage"));
        t.setUnitsOrdered(sales.path("unitsOrdered").asInt(0));
        t.setOrderItems(sales.path("totalOrderItems").asInt(0));
        BigDecimal amount = HttpJson.decimal(sales, "orderedProductSales", "amount");
        t.setOrderedSales(Decimals.money(Decimals.nz(amount)));
        String currency = HttpJson.text(sales.path("orderedProductSales"), "currencyCode");
        t.setCurrency(currency == null ? store.getCurrency() : currency);
        t.setUnitSessionPercent(HttpJson.decimal(traffic, "unitSessionPercentage"));
        return t;
    }

    private static JsonNode parse(String text) {
        try {
            return HttpJson.MAPPER.readTree(text.startsWith("\uFEFF") ? text.substring(1) : text);
        } catch (JacksonException e) {
            throw new BizException("ecom.error.traffic.trafficFormat");
        }
    }

    private static LocalDate date(String s) {
        try {
            return LocalDate.parse(s.substring(0, 10));
        } catch (NullPointerException | StringIndexOutOfBoundsException | DateTimeException e) {
            throw new BizException("ecom.error.traffic.trafficFormat");
        }
    }
}
