package com.lemon.erp.modules.ecom.mcf.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.lemon.erp.modules.ecom.mcf.dto.McfViews;
import com.lemon.erp.modules.ecom.mcf.entity.EcomMcfOrder;
import com.lemon.erp.modules.ecom.mcf.model.McfStatus;
import org.apache.ibatis.annotations.Param;

import java.util.Collection;
import java.util.List;
import java.util.Map;

public interface EcomMcfOrderMapper extends BaseMapper<EcomMcfOrder> {

    IPage<EcomMcfOrder> selectPageList(IPage<EcomMcfOrder> page, @Param("amzStoreId") Long amzStoreId, @Param("storeId") Long storeId,
                                      @Param("status") McfStatus status, @Param("keyword") String keyword);

    /** 各状态数量：[{ status, cnt }] */
    List<Map<String, Object>> countByStatus(@Param("amzStoreId") Long amzStoreId, @Param("storeId") Long storeId, @Param("keyword") String keyword);

    EcomMcfOrder selectDetail(@Param("id") Long id);

    EcomMcfOrder selectForUpdate(@Param("id") Long id);

    /** 若干包裹的配送单，按 ID 倒序 */
    List<EcomMcfOrder> selectByPackageIds(@Param("ids") Collection<Long> ids);

    /** 包裹的平台订单号：[{ packageId, orderNo }] */
    List<Map<String, Object>> selectOrderNos(@Param("ids") Collection<Long> packageIds);

    /** 物料在亚马逊店铺中可用于配送的在线商品（平台仓配送、单品、未删除），带平台可售数量 */
    List<McfViews.SkuOption> selectSkuOptions(@Param("storeId") Long storeId, @Param("materialIds") Collection<Long> materialIds);
}
