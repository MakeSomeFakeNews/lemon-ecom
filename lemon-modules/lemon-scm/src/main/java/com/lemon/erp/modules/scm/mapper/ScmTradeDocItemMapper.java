package com.lemon.erp.modules.scm.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lemon.erp.modules.scm.entity.ScmTradeDocItem;
import com.lemon.erp.modules.scm.model.TradeKind;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;

public interface ScmTradeDocItemMapper extends BaseMapper<ScmTradeDocItem> {

    List<ScmTradeDocItem> selectByDocId(@Param("docId") Long docId);

    void insertBatch(@Param("list") List<ScmTradeDocItem> list);

    record Movement(Long orderItemId, TradeKind kind, BigDecimal exchangeRate, BigDecimal qty, BigDecimal amount,
                    BigDecimal taxAmount, BigDecimal discountShare, BigDecimal discountShareNet) {
    }

    /** 退货、关单核对原收发及历史退货。过账锁定订单后用当前读，试算和草稿不加锁。 */
    List<Movement> selectMovements(@Param("ids") Collection<Long> ids, @Param("lock") boolean lock);

    /** 订单明细对应的仓库单据，从近到远用于分配关单差额。 */
    List<java.util.Map<String, Object>> selectWmsDocsNewestFirst(@Param("orderItemIds") java.util.Collection<Long> orderItemIds, @Param("kind") TradeKind kind);

    BigDecimal sumQtyByDocNo(@Param("docNo") String docNo, @Param("kind") TradeKind kind, @Param("materialId") Long materialId);
}
