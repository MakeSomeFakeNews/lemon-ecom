package com.lemon.erp.modules.scm.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.lemon.erp.modules.scm.dto.TradeDocQuery;
import com.lemon.erp.modules.scm.entity.ScmTradeDraft;
import com.lemon.erp.modules.scm.model.TradeKind;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface ScmTradeDraftMapper extends BaseMapper<ScmTradeDraft> {

    /** 在校验草稿及读取明细之前按固定顺序锁住表头。 */
    List<Long> lockByIds(@Param("ids") List<Long> ids);

    IPage<ScmTradeDraft> selectPageList(IPage<ScmTradeDraft> page, @Param("kind") TradeKind kind, @Param("q") TradeDocQuery query);

    ScmTradeDraft selectDetail(@Param("id") Long id);
}
