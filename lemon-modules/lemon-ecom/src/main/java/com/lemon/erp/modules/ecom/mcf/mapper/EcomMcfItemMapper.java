package com.lemon.erp.modules.ecom.mcf.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lemon.erp.modules.ecom.mcf.entity.EcomMcfItem;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface EcomMcfItemMapper extends BaseMapper<EcomMcfItem> {

    /** 配送单明细（带物料编码、名称） */
    List<EcomMcfItem> selectByMcfId(@Param("mcfId") Long mcfId);
}
