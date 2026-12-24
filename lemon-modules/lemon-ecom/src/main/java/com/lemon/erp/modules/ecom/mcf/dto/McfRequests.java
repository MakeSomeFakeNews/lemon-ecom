package com.lemon.erp.modules.ecom.mcf.dto;

import com.lemon.erp.modules.ecom.mcf.model.McfSpeed;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.Map;

/**
 * 多渠道配送的请求
 */
public final class McfRequests {

    private McfRequests() {
    }

    /**
     * 配送内容：待打单的包裹，或本地缺货、还没有包裹的订单（提交时在平台仓生成包裹），二选一
     *
     * @param skus 物料 → 指定的亚马逊 SKU，没有指定的自动选择
     */
    public record Source(Long packageId, Long orderId, @NotNull(message = "{ecom.valid.mcf.amzStoreRequired}") Long amzStoreId, Map<Long, String> skus,
                         Boolean blankBox, Boolean blockAmzl) {
    }

    /**
     * 提交配送
     *
     * @param confirmedFee 页面上确认过的预估费用，提交前重新预览，费用变高时不提交
     */
    public record Create(@NotNull(message = "{ecom.valid.mcf.sourceRequired}") @jakarta.validation.Valid Source source,
                         @NotNull(message = "{ecom.valid.mcf.speedRequired}") McfSpeed speed,
                         @NotNull(message = "{ecom.valid.mcf.feeRequired}") BigDecimal confirmedFee,
                         @Size(max = 200, message = "{ecom.valid.mcf.commentTooLong}") String comment,
                         @Size(max = 255, message = "{ecom.valid.remarkCannotExceedCharacters}") String remark) {
    }
}
