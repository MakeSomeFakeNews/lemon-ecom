package com.lemon.erp.modules.ecom.traffic.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lemon.erp.common.base.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 流量与转化日报：店铺 × 日期 × 子 ASIN；asin 为空串的行是全店合计（访客数跨 ASIN 去重，不等于各 ASIN 之和）
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_traffic_daily")
public class EcomTrafficDaily extends BaseEntity {

    private Long storeId;
    /** 站点当地日期 */
    private LocalDate trafficDate;
    private String asin;
    private String parentAsin;
    private Integer sessions;
    private Integer pageViews;
    /** 购买按钮赢得率（%） */
    private BigDecimal buyBoxPercent;
    private Integer unitsOrdered;
    private Integer orderItems;
    private BigDecimal orderedSales;
    private String currency;
    /** 转化率（%）= 订购件数 ÷ 访客数 */
    private BigDecimal unitSessionPercent;
}
