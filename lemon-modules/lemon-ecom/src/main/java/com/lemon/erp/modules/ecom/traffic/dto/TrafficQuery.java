package com.lemon.erp.modules.ecom.traffic.dto;

import com.lemon.erp.modules.ecom.traffic.model.TrafficSort;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

/**
 * 流量与转化的查询条件；日期为空取有数据的最近 30 天（到前天）
 *
 * @param asin    精确的子 ASIN
 * @param keyword ASIN / 平台 SKU / 标题
 */
public record TrafficQuery(Long storeId, String asin, String keyword, @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate beginDate,
                           @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate, TrafficSort sort) {
}
