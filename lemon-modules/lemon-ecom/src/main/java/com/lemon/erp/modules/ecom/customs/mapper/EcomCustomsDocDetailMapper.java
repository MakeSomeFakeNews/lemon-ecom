package com.lemon.erp.modules.ecom.customs.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lemon.erp.modules.ecom.customs.entity.EcomCustomsDocDetail;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface EcomCustomsDocDetailMapper extends BaseMapper<EcomCustomsDocDetail> {

    int insertBatch(@Param("items") List<EcomCustomsDocDetail> items);
}
