package com.lemon.erp.modules.ecom.fba.inbound.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlanShipment;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 亚马逊货件 */
public interface EcomFbaPlanShipmentMapper extends BaseMapper<EcomFbaPlanShipment> {

    /** 计划的货件，带对应头程货件的单号、状态 */
    List<EcomFbaPlanShipment> selectByPlanId(@Param("planId") Long planId);
}
