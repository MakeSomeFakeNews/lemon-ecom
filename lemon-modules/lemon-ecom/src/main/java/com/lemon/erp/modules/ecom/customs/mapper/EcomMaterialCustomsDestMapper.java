package com.lemon.erp.modules.ecom.customs.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lemon.erp.modules.ecom.customs.entity.EcomMaterialCustomsDest;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface EcomMaterialCustomsDestMapper extends BaseMapper<EcomMaterialCustomsDest> {

    int insertBatch(@Param("items") List<EcomMaterialCustomsDest> items);
}
