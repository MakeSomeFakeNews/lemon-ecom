package com.lemon.erp.modules.ecom.transparency.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lemon.erp.modules.ecom.transparency.entity.EcomTransparencyBatch;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface EcomTransparencyBatchMapper extends BaseMapper<EcomTransparencyBatch> {

    /** SKU 最近的批次 */
    List<EcomTransparencyBatch> selectRecent(@Param("skuId") Long skuId, @Param("limit") int limit);
}
