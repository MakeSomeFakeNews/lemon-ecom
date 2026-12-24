package com.lemon.erp.modules.ecom.notify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.lemon.erp.modules.ecom.notify.entity.EcomAmzNotification;
import com.lemon.erp.modules.ecom.notify.model.AmzNotificationStatus;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;

public interface EcomAmzNotificationMapper extends BaseMapper<EcomAmzNotification> {

    /** 列表不返回报文 */
    IPage<EcomAmzNotification> selectPageList(IPage<EcomAmzNotification> page, @Param("storeId") Long storeId, @Param("type") String type,
                                              @Param("status") AmzNotificationStatus status, @Param("keyword") String keyword,
                                              @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);
}
