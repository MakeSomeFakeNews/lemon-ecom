package com.lemon.erp.modules.ecom.freight.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.lemon.erp.modules.ecom.freight.entity.EcomFreightRfq;
import com.lemon.erp.modules.ecom.freight.model.FreightRfqStatus;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

public interface EcomFreightRfqMapper extends BaseMapper<EcomFreightRfq> {

    /** keyword 匹配询价单号、目的仓、物流商名称 */
    IPage<EcomFreightRfq> selectPageList(IPage<EcomFreightRfq> page, @Param("status") FreightRfqStatus status, @Param("destCountry") String destCountry,
                                         @Param("keyword") String keyword);

    EcomFreightRfq selectDetail(@Param("id") Long id);

    /** 各状态的条数（status 传 null，条件与列表相同）：[{ status, cnt }] */
    List<Map<String, Object>> countByStatus(@Param("status") FreightRfqStatus status, @Param("destCountry") String destCountry,
                                            @Param("keyword") String keyword);

    /** 锁定询价单：保存报价与选定、取消互斥 */
    EcomFreightRfq lockById(@Param("id") Long id);
}
