package com.lemon.erp.modules.ecom.mcf.dto;

import com.lemon.erp.modules.ecom.mcf.model.McfSpeed;
import com.lemon.erp.modules.ecom.mcf.model.McfStatus;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 多渠道配送的返回数据
 */
public final class McfViews {

    private McfViews() {
    }

    /** 可用于配送的亚马逊 SKU */
    @Data
    public static class SkuOption {
        private Long materialId;
        private String sellerSku;
        private String title;
        private BigDecimal packQty;
        /** 平台可售数量（最近的库存快照），没有快照为 null */
        private BigDecimal fulfillableQty;
    }

    /**
     * 一种物料的配送安排
     *
     * @param sellerSku 选用的亚马逊 SKU，没有可用的为 null
     * @param qty       件数
     */
    public record PlanLine(Long materialId, String materialName, BigDecimal materialQty, String sellerSku, Integer qty, List<SkuOption> options) {
    }

    /** 配送计划：收件人与各物料的安排 */
    public record Plan(String orderNos, String receiver, String address, List<PlanLine> lines) {
    }

    /** 费用明细（接口的费用名称） */
    public record FeeItem(String name, BigDecimal amount) {
    }

    /**
     * 一种时效的预览
     *
     * @param fee     预估费用合计（currency 币种），亚马逊没有返回费用时为 null
     * @param feeBase 折算本位币，没有汇率时为 null
     * @param reasons 不能配送的原因
     */
    public record PreviewOption(McfSpeed speed, boolean fulfillable, BigDecimal fee, String currency, BigDecimal feeBase, List<FeeItem> fees,
                                LocalDateTime earliestArrival, LocalDateTime latestArrival, List<String> reasons) {
    }

    /** 包裹的配送单（包裹列表用） */
    public record PackageMcf(Long packageId, Long mcfId, String mcfNo, McfStatus status, String amzStoreName, String trackingNo, String errorMsg) {
    }
}
