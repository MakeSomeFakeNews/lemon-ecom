package com.lemon.erp.modules.ecom.notify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lemon.erp.modules.ecom.notify.entity.EcomAmzNotifyChannel;

import java.util.List;

public interface EcomAmzNotifyChannelMapper extends BaseMapper<EcomAmzNotifyChannel> {

    /** 全部队列（店铺名称、订阅数、是否已填密钥），不返回密钥 */
    List<EcomAmzNotifyChannel> selectViews();
}
