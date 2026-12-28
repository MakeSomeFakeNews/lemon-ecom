package com.lemon.erp.modules.ecom.vat.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.lemon.erp.modules.ecom.vat.dto.VatRequests;
import com.lemon.erp.modules.ecom.vat.dto.VatViews;
import com.lemon.erp.modules.ecom.vat.entity.EcomVatInvoice;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public interface EcomVatInvoiceMapper extends BaseMapper<EcomVatInvoice> {

    /** 列表不返回明细 */
    IPage<EcomVatInvoice> selectPageList(IPage<EcomVatInvoice> page, @Param("q") VatRequests.Query q);

    EcomVatInvoice selectDetail(@Param("id") Long id);

    /** 待开票：已发货、VAT / GST 由卖家申报（不是平台代扣代缴）、还没有发票的订单 */
    IPage<VatViews.PendingOrder> selectPending(IPage<VatViews.PendingOrder> page, @Param("storeId") Long storeId, @Param("keyword") String keyword,
                                               @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    /** 发票已开贷项的含税金额合计 */
    BigDecimal sumCredited(@Param("originId") Long originId);

    /** 发票已开贷项的税额合计 */
    BigDecimal sumCreditedVat(@Param("originId") Long originId);
}
