package com.lemon.erp.modules.ecom.transparency.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lemon.erp.modules.ecom.transparency.entity.EcomTransparencyCode;
import org.apache.ibatis.annotations.Param;

import java.util.Collection;
import java.util.List;

public interface EcomTransparencyCodeMapper extends BaseMapper<EcomTransparencyCode> {

    int insertBatch(@Param("items") List<EcomTransparencyCode> items);

    /** 已存在的码 */
    List<String> selectExisting(@Param("codes") Collection<String> codes);

    /** 按导入顺序取前 n 个可用的码 */
    List<EcomTransparencyCode> selectAvailable(@Param("skuId") Long skuId, @Param("n") int n);

    /** 分配：可用 → 已使用，返回实际更新的行数 */
    int markUsed(@Param("ids") Collection<Long> ids, @Param("batchId") Long batchId);
}
