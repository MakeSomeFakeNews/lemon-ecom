package com.lemon.erp.modules.fin.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.lemon.erp.modules.fin.dto.VoucherQuery;
import com.lemon.erp.modules.fin.entity.FinVoucher;
import org.apache.ibatis.annotations.Param;

public interface FinVoucherMapper extends BaseMapper<FinVoucher> {

    IPage<FinVoucher> selectPageList(IPage<FinVoucher> page, @Param("q") VoucherQuery query);

    /** 锁定（行锁）并返回最新数据，不存在时返回 null */
    FinVoucher selectForUpdate(@Param("id") Long id);

    FinVoucher selectDetail(@Param("id") Long id);
}
