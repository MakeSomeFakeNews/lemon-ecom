package com.lemon.erp.modules.ecom.customs.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lemon.erp.modules.ecom.customs.entity.EcomCustomsDocBox;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface EcomCustomsDocBoxMapper extends BaseMapper<EcomCustomsDocBox> {

    int insertBatch(@Param("items") List<EcomCustomsDocBox> items);
}
