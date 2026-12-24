package com.lemon.erp.modules.ecom.customs.dto;

import com.lemon.erp.modules.ecom.customs.entity.EcomCustomsDocBox;
import com.lemon.erp.modules.ecom.customs.entity.EcomCustomsDocDetail;
import com.lemon.erp.modules.ecom.customs.entity.EcomCustomsDocItem;
import com.lemon.erp.modules.ecom.customs.model.CustomsStatus;
import com.lemon.erp.modules.ecom.customs.model.RefundBasis;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * 报关单据的返回结构
 */
public final class CustomsViews {

    private CustomsViews() {
    }

    /** 缺少报关信息的物料与字段名称 */
    public record Missing(Long materialId, String materialCode, String materialName, List<String> fields) {
    }

    /**
     * 由头程货件汇总的结果
     *
     * @param missing  缺少的必填信息，不为空时不能生成单据
     * @param warnings 不影响生成的提示（没有装箱、缺目的国编码等）
     */
    public record Preview(String destCountry, String currency, List<EcomCustomsDocItem> items, List<EcomCustomsDocDetail> details,
                          List<EcomCustomsDocBox> boxes, Integer boxCount, BigDecimal netWeight, BigDecimal grossWeight, BigDecimal volume,
                          BigDecimal totalAmount, List<Missing> missing, List<String> warnings) {
    }

    /** 退税测算查询的物料行：报关单据 × 物料 */
    @Data
    public static class RefundLine {
        private Long docId;
        private Long materialId;
        private String materialCode;
        private String materialName;
        private String hsCode;
        /** 报关数量（物料单位） */
        private BigDecimal qty;
        /** 退税率（%） */
        private BigDecimal refundRate;
        private BigDecimal refCost;
        /** 已收到专用发票的采购入库：数量、不含税金额 */
        private BigDecimal invoicedQty;
        private BigDecimal invoicedAmount;

        /** 计税依据来源 */
        private RefundBasis basis;
        /** 不含税单价 */
        private BigDecimal unitCost;
        /** 不含税金额 = 数量 × 不含税单价 */
        private BigDecimal costAmount;
        /** 可退税额 = 不含税金额 × 退税率；缺依据或退税率时为空 */
        private BigDecimal refundAmount;
    }

    /**
     * 一张报关单据的退税测算
     *
     * @param estimated  有按参考成本估算的物料
     * @param incomplete 有缺少成本或退税率、没有计入的物料
     */
    public record RefundRow(Long docId, String docNo, String declarationNo, LocalDate declareDate, CustomsStatus status, String destCountry,
                            String currency, BigDecimal declareAmount, BigDecimal costAmount, BigDecimal refundAmount, boolean estimated,
                            boolean incomplete, List<RefundLine> lines) {
    }
}
