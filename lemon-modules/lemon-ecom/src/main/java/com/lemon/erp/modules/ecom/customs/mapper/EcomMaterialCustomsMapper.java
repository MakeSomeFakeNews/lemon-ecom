package com.lemon.erp.modules.ecom.customs.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.lemon.erp.modules.ecom.customs.entity.EcomMaterialCustoms;
import org.apache.ibatis.annotations.Param;

public interface EcomMaterialCustomsMapper extends BaseMapper<EcomMaterialCustoms> {

    /** keyword 匹配物料编码、名称、报关品名；hsCode 前缀匹配 */
    IPage<EcomMaterialCustoms> selectPageList(IPage<EcomMaterialCustoms> page, @Param("keyword") String keyword, @Param("hsCode") String hsCode);
}
