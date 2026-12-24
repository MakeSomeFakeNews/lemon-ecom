package com.lemon.erp.modules.ecom.freight.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.lemon.erp.modules.ecom.freight.entity.EcomFreightQuote;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface EcomFreightQuoteMapper extends BaseMapper<EcomFreightQuote> {

    int insertBatch(@Param("items") List<EcomFreightQuote> items);

    List<EcomFreightQuote> selectByRfq(@Param("rfqId") Long rfqId);

    /** 历史报价，新的在前 */
    IPage<EcomFreightQuote> selectHistory(IPage<EcomFreightQuote> page, @Param("destCountry") String destCountry, @Param("supplierId") Long supplierId,
                                          @Param("transportMode") String transportMode, @Param("excludeRfqId") Long excludeRfqId);
}
