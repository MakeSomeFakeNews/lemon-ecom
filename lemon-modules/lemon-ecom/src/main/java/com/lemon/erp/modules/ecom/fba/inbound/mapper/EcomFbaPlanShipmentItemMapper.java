package com.lemon.erp.modules.ecom.fba.inbound.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlanShipmentItem;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 亚马逊货件明细 */
public interface EcomFbaPlanShipmentItemMapper extends BaseMapper<EcomFbaPlanShipmentItem> {

    void insertBatch(@Param("items") List<EcomFbaPlanShipmentItem> items);
}
