package com.lemon.erp.modules.ecom.fba.inbound.dto;

import com.lemon.erp.modules.ecom.dto.InboundBoxRequest;
import com.lemon.erp.modules.ecom.fba.inbound.model.FbaOwner;
import com.lemon.erp.modules.ecom.fba.inbound.model.FbaPrepCategory;
import com.lemon.erp.modules.ecom.fba.inbound.model.FbaPrepType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * FBA 入库计划的请求
 */
public final class FbaInboundRequests {

    private FbaInboundRequests() {
    }

    /** 新增 / 修改草稿：仓库为空时取店铺的发货仓、平台仓 */
    public record PlanRequest(@Size(max = 24, message = "{ecom.valid.fbaIn.tooLong}") String planName,
                              @NotNull(message = "{ecom.valid.selectStore}") Long storeId,
                              @NotNull(message = "{ecom.valid.fbaIn.shipFromRequired}") Long shipFromId,
                              Long fromWarehouseId, Long toWarehouseId,
                              @Size(max = 255, message = "{ecom.valid.remarkCannotExceedCharacters}") String remark,
                              @NotEmpty(message = "{ecom.valid.addLineItems}") @Size(max = 500, message = "{ecom.valid.lineItemsCannotExceed}")
                              List<@Valid @NotNull PlanItem> items) {
    }

    public record PlanItem(@NotNull(message = "{ecom.valid.fbaIn.listingRequired}") Long listingId,
                           @NotNull(message = "{ecom.valid.enterQuantity}") @Min(value = 1, message = "{ecom.valid.fbaIn.qtyRange}")
                           @Max(value = 500000, message = "{ecom.valid.fbaIn.qtyRange}") Integer qty,
                           @NotNull(message = "{ecom.valid.fbaIn.ownerRequired}") FbaOwner prepOwner,
                           @NotNull(message = "{ecom.valid.fbaIn.ownerRequired}") FbaOwner labelOwner,
                           LocalDate expiration,
                           @Size(max = 64, message = "{ecom.valid.fbaIn.tooLong}") String lotCode) {
    }

    /** 设置备货分类 */
    public record PrepRequest(@NotEmpty(message = "{ecom.valid.addLineItems}") @Size(max = 100, message = "{ecom.valid.lineItemsCannotExceed}")
                              List<@Valid @NotNull PrepItem> items) {
    }

    public record PrepItem(@NotBlank(message = "{ecom.valid.sellerSkuRequired}") @Size(max = 64) String sellerSku,
                           @NotNull(message = "{ecom.valid.fbaIn.prepCategoryRequired}") FbaPrepCategory category,
                           @NotEmpty(message = "{ecom.valid.fbaIn.prepTypeRequired}") List<@NotNull FbaPrepType> types) {
    }

    /** 确认方案：amount 为页面上显示并由用户确认的费用，与方案的费用不一致时拒绝 */
    public record ConfirmOption(@NotBlank(message = "{ecom.valid.fbaIn.optionRequired}") @Size(max = 64) String optionId, BigDecimal amount) {
    }

    /** 保存一个装箱组 / 货件的箱子 */
    public record GroupBoxes(@NotBlank(message = "{ecom.valid.fbaIn.optionRequired}") @Size(max = 64) String groupId,
                             @NotNull @Size(max = 500, message = "{ecom.valid.catalog.tooManyBoxes}") List<InboundBoxRequest.@Valid @NotNull Box> boxes) {
    }

    public record TransportGenerate(@NotNull(message = "{ecom.valid.fbaIn.readyDateRequired}") LocalDate readyDate) {
    }

    /** 查询送仓时间窗的货件，为空时全部货件 */
    public record WindowGenerate(@Size(max = 100) List<@NotBlank String> shipmentIds) {
    }

    /** 每个货件选择的运输方案 / 送仓时间窗 */
    public record Selection(@NotBlank(message = "{ecom.valid.fbaIn.optionRequired}") @Size(max = 64) String shipmentId,
                            @NotBlank(message = "{ecom.valid.fbaIn.optionRequired}") @Size(max = 64) String optionId) {
    }

    public record WindowConfirm(@NotEmpty(message = "{ecom.valid.fbaIn.optionRequired}") @Size(max = 100) List<@Valid @NotNull Selection> selections) {
    }

    /** 确认运输：amount 为页面上显示并由用户确认的运费合计（自选承运商为 0） */
    public record TransportConfirm(@NotEmpty(message = "{ecom.valid.fbaIn.optionRequired}") @Size(max = 100) List<@Valid @NotNull Selection> selections,
                                   BigDecimal amount) {
    }

    /**
     * 回传运单号：小包裹填 trackingNo（全部箱子相同）或 boxes（逐箱），零担 / 整车 / 海运填 trackingNo（货运单号）和提单号
     */
    public record Tracking(@NotBlank(message = "{ecom.valid.fbaIn.optionRequired}") @Size(max = 64) String shipmentId,
                           @Pattern(regexp = "^[a-zA-Z0-9-._ ]*$", message = "{ecom.valid.fbaIn.trackingInvalid}")
                           @Size(max = 64, message = "{ecom.valid.trackingNoCannotExceedCharacters}") String trackingNo,
                           @Size(max = 64, message = "{ecom.valid.fbaIn.tooLong}") String billOfLading,
                           @Size(max = 1000) List<@Valid @NotNull BoxTracking> boxes) {
    }

    public record BoxTracking(@NotNull Integer boxNo,
                              @Size(max = 64, message = "{ecom.valid.trackingNoCannotExceedCharacters}") String trackingNo) {
    }

    /** 生成头程货件：links 为关联到已有头程货件的亚马逊货件，其余的自动生成 */
    public record GenerateInbounds(@Size(max = 100) List<@Valid @NotNull Link> links) {
    }

    public record Link(@NotBlank(message = "{ecom.valid.fbaIn.optionRequired}") @Size(max = 64) String shipmentId,
                       @NotNull(message = "{ecom.valid.fbaIn.inboundRequired}") Long inboundId) {
    }
}
