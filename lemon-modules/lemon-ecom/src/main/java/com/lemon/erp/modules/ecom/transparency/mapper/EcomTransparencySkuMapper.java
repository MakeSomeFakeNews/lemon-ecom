package com.lemon.erp.modules.ecom.transparency.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.lemon.erp.modules.ecom.transparency.entity.EcomTransparencySku;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface EcomTransparencySkuMapper extends BaseMapper<EcomTransparencySku> {

    /** 分页，带各状态的码数；lowOnly 只看低于预警数的 */
    IPage<EcomTransparencySku> selectPageList(IPage<EcomTransparencySku> page, @Param("storeId") Long storeId, @Param("keyword") String keyword,
                                              @Param("lowOnly") boolean lowOnly);

    /** 启用、余量低于预警数的 SKU */
    List<EcomTransparencySku> selectLow();

    EcomTransparencySku selectForUpdate(@Param("id") Long id);
}
