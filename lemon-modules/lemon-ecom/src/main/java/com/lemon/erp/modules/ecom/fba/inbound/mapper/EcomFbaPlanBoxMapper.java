package com.lemon.erp.modules.ecom.fba.inbound.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlanBox;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** FBA 入库计划的箱子 */
public interface EcomFbaPlanBoxMapper extends BaseMapper<EcomFbaPlanBox> {

    void insertBatch(@Param("items") List<EcomFbaPlanBox> items);
}
