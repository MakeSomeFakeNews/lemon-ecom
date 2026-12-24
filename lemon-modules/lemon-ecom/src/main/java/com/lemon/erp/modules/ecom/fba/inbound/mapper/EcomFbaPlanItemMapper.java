package com.lemon.erp.modules.ecom.fba.inbound.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlanItem;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** FBA 入库计划明细 */
public interface EcomFbaPlanItemMapper extends BaseMapper<EcomFbaPlanItem> {

    List<EcomFbaPlanItem> selectByPlanId(@Param("planId") Long planId);

    void insertBatch(@Param("items") List<EcomFbaPlanItem> items);
}
