package com.lemon.erp.modules.ecom.customs.service;

import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.util.Decimals;
import com.lemon.erp.modules.ecom.customs.dto.CustomsViews;
import com.lemon.erp.modules.ecom.customs.entity.EcomCustomsDoc;
import com.lemon.erp.modules.ecom.customs.mapper.EcomCustomsDocMapper;
import com.lemon.erp.modules.ecom.customs.model.RefundBasis;
import com.lemon.erp.modules.ecom.oper.scope.EcomStoreScope;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 出口退税测算（只供参考，不做申报）：按已申报、已放行的报关单据统计可退税额 = 数量 × 不含税采购单价 × 退税率。
 * 采购单价取申报日期前已收到增值税专用发票（发票登记中勾稽了采购入库应付单）的采购入库不含税均价，没有时按物料参考成本估算并标注
 */
@Service
@RequiredArgsConstructor
public class EcomCustomsRefundService {

    /** 一次最多统计的单据数，超出时提示缩小日期范围 */
    private static final int MAX_DOCS = 500;
    /** 只统计起始日期之前一年内的采购 */
    private static final int PURCHASE_YEARS = 1;

    private final EcomCustomsDocMapper docMapper;

    public List<CustomsViews.RefundRow> summary(LocalDate begin, LocalDate end) {
        if (begin == null || end == null || end.isBefore(begin)) {
            throw new BizException("ecom.error.customs.refundRangeRequired");
        }
        List<EcomCustomsDoc> docs = docMapper.selectRefundDocs(begin, end, EcomStoreScope.visibleStoreIds(), MAX_DOCS + 1);
        if (docs.isEmpty()) {
            return List.of();
        }
        if (docs.size() > MAX_DOCS) {
            throw new BizException("ecom.error.customs.refundTooMany", MAX_DOCS);
        }
        Map<Long, List<CustomsViews.RefundLine>> lines = docMapper.selectRefundLines(docs.stream().map(EcomCustomsDoc::getId).toList(),
                begin.minusYears(PURCHASE_YEARS)).stream().collect(Collectors.groupingBy(CustomsViews.RefundLine::getDocId));
        List<CustomsViews.RefundRow> out = new ArrayList<>();
        for (EcomCustomsDoc d : docs) {
            List<CustomsViews.RefundLine> ls = lines.getOrDefault(d.getId(), List.of());
            ls.forEach(EcomCustomsRefundService::calculate);
            out.add(new CustomsViews.RefundRow(d.getId(), d.getDocNo(), d.getDeclarationNo(), d.getDeclareDate(), d.getStatus(), d.getDestCountry(),
                    d.getCurrency(), d.getTotalAmount(), Decimals.sum(ls, CustomsViews.RefundLine::getCostAmount),
                    Decimals.sum(ls, CustomsViews.RefundLine::getRefundAmount), ls.stream().anyMatch(l -> l.getBasis() == RefundBasis.REF_COST),
                    ls.stream().anyMatch(l -> l.getRefundAmount() == null), ls));
        }
        return out;
    }

    private static void calculate(CustomsViews.RefundLine l) {
        BigDecimal unit = null;
        if (Decimals.positive(l.getInvoicedQty()) && Decimals.positive(l.getInvoicedAmount())) {
            l.setBasis(RefundBasis.INVOICE);
            unit = l.getInvoicedAmount().divide(l.getInvoicedQty(), Decimals.PRICE_SCALE, RoundingMode.HALF_UP);
        } else if (Decimals.positive(l.getRefCost())) {
            l.setBasis(RefundBasis.REF_COST);
            unit = l.getRefCost();
        } else {
            l.setBasis(RefundBasis.NONE);
        }
        l.setUnitCost(unit);
        if (unit != null) {
            l.setCostAmount(Decimals.money(l.getQty().multiply(unit)));
            if (l.getRefundRate() != null) {
                l.setRefundAmount(Decimals.money(l.getCostAmount().multiply(l.getRefundRate()).divide(Decimals.HUNDRED)));
            }
        }
    }
}
