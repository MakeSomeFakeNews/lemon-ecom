package com.lemon.erp.modules.ecom.traffic.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

/**
 * 同步流量数据：按天创建销售与流量报告任务
 */
public record TrafficSyncRequest(@NotNull(message = "{ecom.valid.selectStore}") Long storeId,
                                 @NotNull(message = "{ecom.valid.traffic.dateRequired}") LocalDate beginDate,
                                 @NotNull(message = "{ecom.valid.traffic.dateRequired}") LocalDate endDate) {
}
