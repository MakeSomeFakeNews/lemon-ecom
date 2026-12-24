package com.lemon.erp.modules.ecom.customs.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lemon.erp.modules.ecom.customs.entity.EcomCustomsDocItem;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface EcomCustomsDocItemMapper extends BaseMapper<EcomCustomsDocItem> {

    int insertBatch(@Param("items") List<EcomCustomsDocItem> items);
}
