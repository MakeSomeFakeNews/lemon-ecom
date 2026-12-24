package com.lemon.erp.modules.ecom.aplus.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.lemon.erp.modules.ecom.aplus.entity.EcomAplusContent;
import com.lemon.erp.modules.ecom.aplus.model.AplusStatus;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface EcomAplusContentMapper extends BaseMapper<EcomAplusContent> {

    /** 列表不返回内容 */
    IPage<EcomAplusContent> selectPageList(IPage<EcomAplusContent> page, @Param("storeId") Long storeId, @Param("status") AplusStatus status,
                                          @Param("keyword") String keyword);

    /** 店铺已保存到亚马逊的页面（不含内容） */
    List<EcomAplusContent> selectRemote(@Param("storeId") Long storeId);

    /** 有审核中页面的店铺 */
    List<Long> selectSubmittedStoreIds();
}
