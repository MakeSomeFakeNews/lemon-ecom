package com.lemon.erp.modules.ecom.vat.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lemon.erp.modules.ecom.vat.entity.EcomVatProfile;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface EcomVatProfileMapper extends BaseMapper<EcomVatProfile> {

    List<EcomVatProfile> selectViews();

    EcomVatProfile selectForUpdate(@Param("id") Long id);
}
