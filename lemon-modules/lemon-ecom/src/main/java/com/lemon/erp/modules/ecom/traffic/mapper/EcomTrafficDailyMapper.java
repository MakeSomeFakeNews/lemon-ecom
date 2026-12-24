package com.lemon.erp.modules.ecom.traffic.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.lemon.erp.modules.ecom.traffic.dto.TrafficViews;
import com.lemon.erp.modules.ecom.traffic.entity.EcomTrafficDaily;
import com.lemon.erp.modules.ecom.traffic.model.TrafficSort;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface EcomTrafficDailyMapper extends BaseMapper<EcomTrafficDaily> {

    int insertBatch(@Param("items") List<EcomTrafficDaily> items);

    /** 按 店铺 + 日期 汇总：没有 ASIN、关键字条件时取全店合计行 */
    List<TrafficViews.TrafficRow> selectDaily(@Param("storeId") Long storeId, @Param("asin") String asin, @Param("keyword") String keyword,
                                              @Param("asins") Collection<String> asins, @Param("begin") LocalDate begin, @Param("end") LocalDate end);

    /** 按 店铺 + 子 ASIN 汇总 */
    IPage<TrafficViews.TrafficRow> selectAsinPage(IPage<TrafficViews.TrafficRow> page, @Param("storeId") Long storeId, @Param("asin") String asin,
                                                  @Param("keyword") String keyword, @Param("asins") Collection<String> asins,
                                                  @Param("begin") LocalDate begin, @Param("end") LocalDate end, @Param("sort") TrafficSort sort);

    List<TrafficViews.TrafficRow> selectByAsins(@Param("storeIds") Collection<Long> storeIds, @Param("asins") Collection<String> asins,
                                                @Param("begin") LocalDate begin, @Param("end") LocalDate end);

    /** 广告点击与订单：asins 不为空时按 店铺 + ASIN 汇总，否则按 店铺 + 日期 */
    List<TrafficViews.AdsRow> selectAds(@Param("storeId") Long storeId, @Param("asin") String asin, @Param("keyword") String keyword,
                                        @Param("asins") Collection<String> asins, @Param("begin") LocalDate begin, @Param("end") LocalDate end);

    /** 系统平台订单：asins 不为空时按 店铺 + ASIN 汇总，否则按 店铺 + 下单日；下单时间 [from, to) */
    List<TrafficViews.OrderRow> selectOrders(@Param("storeId") Long storeId, @Param("asin") String asin, @Param("keyword") String keyword,
                                             @Param("asins") Collection<String> asins, @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    List<TrafficViews.ListingRow> selectListings(@Param("storeIds") Collection<Long> storeIds, @Param("asins") Collection<String> asins);
}
