package com.lemon.erp.modules.ecom.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lemon.erp.modules.ecom.entity.EcomSettlementItem;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

public interface EcomSettlementItemMapper extends BaseMapper<EcomSettlementItem> {

    List<EcomSettlementItem> selectBySettlementId(@Param("settlementId") Long settlementId);

    int insertBatch(@Param("items") List<EcomSettlementItem> items);

    /**
     * 结算单中各订单在本结算单与店铺全部已确认结算单中的累计，按 平台订单号 + 类型 + 结算币种 汇总：
     * platformOrderNo、itemType、currency、amount、amountBase
     */
    List<Map<String, Object>> selectOrderFees(@Param("settlementId") Long settlementId, @Param("storeId") Long storeId);

    /** 结算单涉及的平台订单号（去重） */
    List<String> selectOrderNos(@Param("settlementId") Long settlementId);

    /** 一张订单在已确认结算单中的费用，按 类型 + 结算币种 汇总：itemType、currency、amount、amountBase */
    List<Map<String, Object>> selectConfirmedFees(@Param("storeId") Long storeId, @Param("orderNo") String orderNo);

    /** 订单在已确认结算单中的退款，按结算币种汇总：currency、amount、amountBase */
    List<Map<String, Object>> selectSettledRefunds(@Param("storeId") Long storeId, @Param("orderNo") String orderNo);

    /** 不挂订单（没有订单号或订单不在系统中）的明细 */
    List<EcomSettlementItem> selectUnlinked(@Param("settlementId") Long settlementId);
}
