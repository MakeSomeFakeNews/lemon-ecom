package com.lemon.erp.modules.wms.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lemon.erp.modules.wms.entity.WmsMaterialUnit;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface WmsMaterialUnitMapper extends BaseMapper<WmsMaterialUnit> {

    /** 物料锁内读取当前整组的最后一次插入 ID，空组返回 null */
    Long lockLastId(@Param("materialId") Long materialId);

    /** 包装条码为该值的物料 ID，加锁读取最新提交的数据 */
    List<Long> lockMaterialsByBarcode(@Param("barcode") String barcode);
}
