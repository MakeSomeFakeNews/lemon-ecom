package com.lemon.erp.modules.ecom.traffic.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lemon.erp.common.result.PageResult;
import com.lemon.erp.common.util.Decimals;
import com.lemon.erp.modules.ecom.analytics.service.AnalyticsDates;
import com.lemon.erp.modules.ecom.fba.model.AmzReportType;
import com.lemon.erp.modules.ecom.fba.service.AmzReportService;
import com.lemon.erp.modules.ecom.fba.service.FbaSupport;
import com.lemon.erp.modules.ecom.traffic.dto.TrafficQuery;
import com.lemon.erp.modules.ecom.traffic.dto.TrafficSyncRequest;
import com.lemon.erp.modules.ecom.traffic.dto.TrafficViews;
import com.lemon.erp.modules.ecom.traffic.mapper.EcomTrafficDailyMapper;
import com.lemon.erp.modules.ecom.traffic.model.TrafficSort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * 流量与转化：访客数、浏览量、购买按钮赢得率、订购件数与销售额、转化率的趋势和 ASIN 明细，与上一个同样长度的区间比较；
 * 结合广告日报估算自然流量占比（1 − 广告点击 ÷ 访客数）、自然订单占比，并列出系统中同期的平台订单作核对。口径见 {@link TrafficViews.Metrics}
 */
@Service
@RequiredArgsConstructor
public class EcomTrafficService {

    private static final int DEFAULT_DAYS = 30;
    private static final int MAX_DAYS = 366;
    /** 亚马逊的数据约延迟 2 天 */
    static final int DELAY_DAYS = 2;

    private final EcomTrafficDailyMapper trafficMapper;
    private final AmzReportService reportService;
    private final FbaSupport support;

    public TrafficViews.Overview overview(TrafficQuery q) {
        AnalyticsDates range = range(q);
        AnalyticsDates prev = range.previous();
        Set<String> missingRates = new TreeSet<>();
        Map<LocalDate, TrafficViews.Day> days = new HashMap<>();
        TrafficViews.Metrics total = collect(q, range, days, missingRates);
        TrafficViews.Metrics before = collect(q, prev, null, missingRates);
        List<TrafficViews.Day> list = new ArrayList<>();
        int missing = 0;
        for (LocalDate d = range.begin(); !d.isAfter(range.end()); d = d.plusDays(1)) {
            TrafficViews.Day day = days.get(d);
            if (day == null) {
                day = new TrafficViews.Day();
                day.setDate(d);
            }
            if (!day.isHasData()) {
                missing++;
            }
            list.add(day);
        }
        return new TrafficViews.Overview(range.begin(), range.end(), prev.begin(), prev.end(), total, before,
                TrafficViews.Change.of(total, before), list, missing, new ArrayList<>(missingRates));
    }

    /** 汇总一个区间（销售额折算本位币），days 不为 null 时同时按天累加 */
    private TrafficViews.Metrics collect(TrafficQuery q, AnalyticsDates range, Map<LocalDate, TrafficViews.Day> days, Set<String> missingRates) {
        String asin = blankToNull(q.asin());
        String keyword = blankToNull(q.keyword());
        TrafficViews.Metrics total = new TrafficViews.Metrics();
        Map<String, Optional<BigDecimal>> rates = new HashMap<>();
        for (TrafficViews.TrafficRow r : trafficMapper.selectDaily(q.storeId(), asin, keyword, null, range.begin(), range.end())) {
            BigDecimal rate = Decimals.nz(r.getSales()).signum() == 0 ? BigDecimal.ONE
                    : rates.computeIfAbsent(r.getCurrency() + YearMonth.from(r.getTrafficDate()),
                    k -> Optional.ofNullable(support.rateOrNull(r.getCurrency(), r.getTrafficDate()))).orElse(null);
            if (rate == null) {
                missingRates.add(r.getCurrency());
            }
            BigDecimal sales = rate == null ? BigDecimal.ZERO : Decimals.money(r.getSales().multiply(rate));
            total.add(r, sales);
            if (days != null) {
                TrafficViews.Day day = day(days, r.getTrafficDate());
                day.setHasData(true);
                day.add(r, sales);
            }
        }
        for (TrafficViews.AdsRow r : trafficMapper.selectAds(q.storeId(), asin, keyword, null, range.begin(), range.end())) {
            total.addAds(r);
            if (days != null) {
                day(days, r.getAdDate()).addAds(r);
            }
        }
        for (TrafficViews.OrderRow r : trafficMapper.selectOrders(q.storeId(), asin, keyword, null, range.from(), range.to())) {
            total.addOrders(r);
            if (days != null) {
                day(days, r.getOrderDate()).addOrders(r);
            }
        }
        return total;
    }

    private static TrafficViews.Day day(Map<LocalDate, TrafficViews.Day> days, LocalDate date) {
        return days.computeIfAbsent(date, d -> {
            TrafficViews.Day day = new TrafficViews.Day();
            day.setDate(d);
            return day;
        });
    }

    /** ASIN 明细（店铺币种），按 sort 从高到低 */
    public PageResult<TrafficViews.AsinRow> page(long current, long size, TrafficQuery q) {
        AnalyticsDates range = range(q);
        Page<TrafficViews.TrafficRow> page = Page.of(current, size);
        trafficMapper.selectAsinPage(page, q.storeId(), blankToNull(q.asin()), blankToNull(q.keyword()), null, range.begin(), range.end(),
                q.sort() == null ? TrafficSort.SESSIONS : q.sort());
        if (page.getRecords().isEmpty()) {
            return new PageResult<>(List.of(), page.getTotal());
        }
        AnalyticsDates prev = range.previous();
        Set<String> asins = page.getRecords().stream().map(TrafficViews.TrafficRow::getAsin).collect(Collectors.toCollection(TreeSet::new));
        Set<Long> storeIds = page.getRecords().stream().map(TrafficViews.TrafficRow::getStoreId).collect(Collectors.toCollection(TreeSet::new));
        Map<String, TrafficViews.Metrics> before = new HashMap<>();
        for (TrafficViews.TrafficRow r : trafficMapper.selectByAsins(storeIds, asins, prev.begin(), prev.end())) {
            before.computeIfAbsent(key(r.getStoreId(), r.getAsin()), k -> new TrafficViews.Metrics()).add(r, Decimals.nz(r.getSales()));
        }
        trafficMapper.selectAds(q.storeId(), null, null, asins, prev.begin(), prev.end())
                .forEach(r -> before.computeIfPresent(key(r.getStoreId(), r.getAsin()), (k, m) -> {
                    m.addAds(r);
                    return m;
                }));
        Map<String, TrafficViews.AdsRow> ads = trafficMapper.selectAds(q.storeId(), null, null, asins, range.begin(), range.end()).stream()
                .collect(Collectors.toMap(r -> key(r.getStoreId(), r.getAsin()), r -> r));
        Map<String, TrafficViews.OrderRow> orders = trafficMapper.selectOrders(q.storeId(), null, null, asins, range.from(), range.to()).stream()
                .collect(Collectors.toMap(r -> key(r.getStoreId(), r.getAsin()), r -> r));
        Map<String, TrafficViews.ListingRow> listings = trafficMapper.selectListings(storeIds, asins).stream()
                .collect(Collectors.toMap(r -> key(r.getStoreId(), r.getAsin()), r -> r));
        List<TrafficViews.AsinRow> rows = new ArrayList<>();
        for (TrafficViews.TrafficRow r : page.getRecords()) {
            String key = key(r.getStoreId(), r.getAsin());
            TrafficViews.AsinRow row = new TrafficViews.AsinRow();
            row.setStoreId(r.getStoreId());
            row.setStoreName(r.getStoreName());
            row.setAsin(r.getAsin());
            row.setParentAsin(r.getParentAsin());
            row.setCurrency(r.getCurrency());
            row.add(r, Decimals.nz(r.getSales()));
            Optional.ofNullable(ads.get(key)).ifPresent(row::addAds);
            Optional.ofNullable(orders.get(key)).ifPresent(row::addOrders);
            Optional.ofNullable(listings.get(key)).ifPresent(l -> {
                row.setSellerSku(l.getSellerSku());
                row.setSkuCount(l.getSkuCount());
                row.setTitle(l.getTitle());
            });
            row.setChange(TrafficViews.Change.of(row, before.getOrDefault(key, new TrafficViews.Metrics())));
            rows.add(row);
        }
        return new PageResult<>(rows, page.getTotal());
    }

    /** 按天创建报告任务，返回任务数（同一天还在进行的不重复创建） */
    public int sync(TrafficSyncRequest req) {
        return reportService.createDaily(req.storeId(), AmzReportType.SALES_TRAFFIC, req.beginDate(), req.endDate()).size();
    }

    private static AnalyticsDates range(TrafficQuery q) {
        return AnalyticsDates.of(q.beginDate(), q.endDate() == null ? LocalDate.now().minusDays(DELAY_DAYS) : q.endDate(), DEFAULT_DAYS, MAX_DAYS);
    }

    private static String key(Long storeId, String asin) {
        return storeId + "|" + asin;
    }

    private static String blankToNull(String s) {
        return StringUtils.hasText(s) ? s.trim() : null;
    }
}
