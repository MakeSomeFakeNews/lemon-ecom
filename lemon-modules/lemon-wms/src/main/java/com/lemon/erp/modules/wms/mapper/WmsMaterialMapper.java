package com.lemon.erp.modules.wms.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lemon.erp.modules.wms.entity.WmsMaterial;
import org.apache.ibatis.annotations.Param;

import java.util.Collection;
import java.util.List;

public interface WmsMaterialMapper extends BaseMapper<WmsMaterial> {

    /** 锁定物料行（SELECT ... FOR UPDATE），串行化同一物料的并发预留；在事务中调用 */
    WmsMaterial selectForUpdate(@Param("id") Long id);

    /** 按 ID 顺序锁定多个物料行，在事务中调用 */
    List<Long> lockByIds(@Param("ids") Collection<Long> ids);

    /** 编码为该值的物料，加锁读取最新提交的数据（可重复读下普通查询可能看不到刚提交的占用） */
    List<Long> lockByCode(@Param("code") String code);

    /** 基本条码为该值的物料，加锁读取，同 {@link #lockByCode} */
    List<Long> lockByBarcode(@Param("barcode") String barcode);
}
