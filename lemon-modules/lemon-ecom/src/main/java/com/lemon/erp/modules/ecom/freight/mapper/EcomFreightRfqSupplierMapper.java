package com.lemon.erp.modules.ecom.freight.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lemon.erp.modules.ecom.freight.dto.FreightViews;
import com.lemon.erp.modules.ecom.freight.entity.EcomFreightRfqSupplier;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface EcomFreightRfqSupplierMapper extends BaseMapper<EcomFreightRfqSupplier> {

    int insertBatch(@Param("items") List<EcomFreightRfqSupplier> items);

    /** 按令牌哈希查找有效的报价链接（跨租户，只返回所属租户与 ID，之后的查询都在该租户中执行），无效时为 null */
    @InterceptorIgnore(tenantLine = "true")
    FreightViews.TokenRef selectByToken(@Param("tokenHash") String tokenHash, @Param("now") LocalDateTime now);
}
