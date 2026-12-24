package com.lemon.erp.modules.ecom.fba.inbound.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 入库接口的数据（提交的明细、箱子，取回的方案、货件等）：方案类以 JSON 保存为快照，也直接返回给页面。
 * 尺寸统一为 cm、重量统一为 kg，时间为服务器时区
 */
public final class FbaInboundData {

    private static final String TIME = "yyyy-MM-dd HH:mm:ss";

    private FbaInboundData() {
    }

    /** 发货地址 */
    public record Address(String name, String companyName, String phone, String email, String countryCode, String state, String city, String district,
                          String addressLine1, String addressLine2, String postcode) {
    }

    /** 提交的商品（计划明细、箱内商品） */
    public record ItemInput(String sellerSku, int qty, String prepOwner, String labelOwner, LocalDate expiration, String lotCode) {
    }

    /** 提交的一个箱子（cm、kg） */
    public record BoxInput(BigDecimal length, BigDecimal width, BigDecimal height, BigDecimal weight, List<ItemInput> items) {
    }

    /** 亚马逊返回的箱子（已换算为 cm、kg）；count 为相同箱子的个数 */
    public record Box(String boxId, BigDecimal length, BigDecimal width, BigDecimal height, BigDecimal weight, int count, List<SkuQty> items) {
    }

    /** 平台 SKU 与件数 */
    public record SkuQty(String sellerSku, String fnsku, BigDecimal qty) {
    }

    /** 费用 / 优惠项 */
    public record Fee(String type, String target, String description, BigDecimal amount, String currency) {
    }

    /** 装箱组：可以混装在同一箱的商品 */
    public record PackingGroup(String groupId, List<SkuQty> items) {
    }

    /** 装箱方案，minWeight / maxWeight 为单箱毛重限制（kg，没有返回时为空） */
    public record PackingOption(String id, String status, @JsonFormat(pattern = TIME) LocalDateTime expiration, List<Fee> fees, List<Fee> discounts,
                                BigDecimal feeTotal, String currency, List<PackingGroup> groups, List<String> solutions, BigDecimal minWeight,
                                BigDecimal maxWeight) {
    }

    /** 亚马逊货件 */
    public record Shipment(String shipmentId, String confirmationId, String name, String status, String warehouse, String destinationType, String address,
                           String transportOptionId, List<SkuQty> items) {
    }

    /** 分仓方案：feeTotal 为入库配置费合计 */
    public record PlacementOption(String id, String status, @JsonFormat(pattern = TIME) LocalDateTime expiration, List<Fee> fees, List<Fee> discounts,
                                  BigDecimal feeTotal, String currency, List<Shipment> shipments) {
    }

    /** 运输方案：windowRequired 表示确认前要先确认送仓时间窗 */
    public record TransportOption(String id, String shipmentId, String shippingMode, String shippingSolution, String carrierName, String carrierCode,
                                  BigDecimal quoteAmount, String quoteCurrency, @JsonFormat(pattern = TIME) LocalDateTime quoteExpiration,
                                  @JsonFormat(pattern = TIME) LocalDateTime voidableUntil, boolean windowRequired) {
    }

    /** 送仓时间窗 */
    public record WindowOption(String id, String availability, @JsonFormat(pattern = TIME) LocalDateTime start,
                               @JsonFormat(pattern = TIME) LocalDateTime end, @JsonFormat(pattern = TIME) LocalDateTime validUntil) {
    }

    /** 商品备货要求 */
    public record PrepDetail(String sellerSku, String category, List<String> types, boolean ownersMustMatch, String labelOwnerConstraint,
                             String prepOwnerConstraint) {
    }

    /** 异步操作返回的问题 */
    public record Problem(String code, String message, String details, String severity) {
    }

    /** 异步操作的查询结果 */
    public record OperationState(String status, List<Problem> problems) {
    }

    /** 创建入库计划的结果 */
    public record CreatedPlan(String inboundPlanId, String operationId) {
    }

    /** 亚马逊入库计划的概况：已接受的装箱方案、分仓方案（没有时为空） */
    public record PlanState(String inboundPlanId, String name, String status, String acceptedPacking, String acceptedPlacement, List<String> shipmentIds) {
    }
}
