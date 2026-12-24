package com.lemon.erp.modules.ecom.connector;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 回传发货的结果：状态，以及平台分配 / 确认的运单号与承运商（平台物流托管时由平台生成，框架会回写到订单和还没有运单号的包裹）
 *
 * @param trackingNo 平台返回的运单号，没有为 null
 * @param carrier    平台返回的承运商名称，没有为 null
 * @param message    补充说明（跳过的原因、需要卖家处理的事项等，写入同步日志），可为 null
 * @param parcels    平台拆成多个包裹时的各个包裹，只有一个包裹时可为空
 */
public record ShipmentResult(ShipmentResultStatus status, String trackingNo, String carrier, String message, List<Parcel> parcels) {

    /**
     * 平台拆成的一个包裹
     *
     * @param platformLineIds 包裹中的平台订单行 ID，不清楚时为空
     */
    public record Parcel(String trackingNo, String carrier, List<String> platformLineIds) {
        public Parcel {
            platformLineIds = platformLineIds == null ? List.of() : List.copyOf(platformLineIds);
        }
    }

    public ShipmentResult {
        parcels = parcels == null ? List.of() : parcels.stream().filter(p -> blankToNull(p.trackingNo()) != null).toList();
        if (trackingNo == null && !parcels.isEmpty()) {
            trackingNo = parcels.get(0).trackingNo().trim();
            carrier = carrier == null ? blankToNull(parcels.get(0).carrier()) : carrier;
        }
    }

    public ShipmentResult(ShipmentResultStatus status, String trackingNo, String carrier, String message) {
        this(status, trackingNo, carrier, message, List.of());
    }

    /** 平台物流托管、平台拆成多个包裹：每个包裹一个运单号，订单上记第一个 */
    public static ShipmentResult platformManaged(List<Parcel> parcels) {
        return new ShipmentResult(ShipmentResultStatus.PLATFORM_MANAGED, null, null, null, parcels);
    }

    /** 全部运单号（逗号分隔），用于日志 */
    public String trackingText() {
        return parcels.size() <= 1 ? trackingNo : parcels.stream().map(p -> p.trackingNo().trim()).distinct().collect(Collectors.joining(", "));
    }

    public static ShipmentResult confirmed() {
        return new ShipmentResult(ShipmentResultStatus.CONFIRMED, null, null, null);
    }

    public static ShipmentResult confirmed(String trackingNo, String carrier) {
        return new ShipmentResult(ShipmentResultStatus.CONFIRMED, blankToNull(trackingNo), blankToNull(carrier), null);
    }

    public static ShipmentResult platformManaged(String trackingNo, String carrier) {
        return new ShipmentResult(ShipmentResultStatus.PLATFORM_MANAGED, blankToNull(trackingNo), blankToNull(carrier), null);
    }

    /** 平台还在处理，稍后自动再回传一次；message 说明原因 */
    public static ShipmentResult retryLater(String message) {
        return new ShipmentResult(ShipmentResultStatus.RETRY_LATER, null, null, message);
    }

    public static ShipmentResult skipped(String message) {
        return new ShipmentResult(ShipmentResultStatus.SKIPPED, null, null, message);
    }

    public ShipmentResult withMessage(String msg) {
        return new ShipmentResult(status, trackingNo, carrier, msg, parcels);
    }

    public boolean hasTracking() {
        return trackingNo != null;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
