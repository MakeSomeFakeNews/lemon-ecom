package com.lemon.erp.modules.ecom.fba.inbound.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlanBoxItem;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** FBA 入库计划箱内商品 */
public interface EcomFbaPlanBoxItemMapper extends BaseMapper<EcomFbaPlanBoxItem> {

    void insertBatch(@Param("items") List<EcomFbaPlanBoxItem> items);
}
