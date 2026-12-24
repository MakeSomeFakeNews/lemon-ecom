package com.lemon.erp.modules.ecom.mcf.connector;

import com.lemon.erp.modules.ecom.connector.AmazonSpConnector;
import com.lemon.erp.modules.ecom.connector.ConnectorContext;
import com.lemon.erp.modules.ecom.connector.ConnectorHttpException;
import com.lemon.erp.modules.ecom.connector.ConnectorJson;
import com.lemon.erp.modules.ecom.connector.ConnectorSigns;
import com.lemon.erp.modules.ecom.connector.HttpJson;
import com.lemon.erp.modules.ecom.mcf.model.McfSpeed;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 亚马逊多渠道配送：Fulfillment Outbound API v2020-07-01（getFulfillmentPreview、createFulfillmentOrder、getFulfillmentOrder、cancelFulfillmentOrder）。
 * <p>
 * 版本选择：2026-07-04 版已发布，2020-07-01 版在官方文档中标为旧版，但不在弃用列表中、没有下线日期，这里使用资料完整的 2020-07-01 版。
 * 新版的路径（/fulfillment/outbound/2026-07-04）、报文结构、状态取值都不同，以后迁移只改这个类。
 * <p>
 * 限速每秒 2 次、突发 30 次。按公开模型实现，尚未用真实账号联调，需要真实账号核对：
 * <ul>
 *   <li>应用需要「亚马逊物流」角色，店铺要开通多渠道配送</li>
 *   <li>BLANK_BOX、BLOCK_AMZL 在各站点是否可用、附加费用是否包含在预览的费用中</li>
 *   <li>同一个订单号重复提交时返回的状态码（这里不依赖它，出错后按订单号查询确认是否已收到）</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class AmazonOutboundClient {

    private static final String PLATFORM = "Amazon MCF";
    private static final String BASE = "/fba/outbound/2020-07-01/fulfillmentOrders";

    private final AmazonSpConnector spConnector;

    /** 收件地址；电话、城市、州可为空 */
    public record Address(String name, List<String> lines, String city, String state, String postcode, String country, String phone) {
    }

    public record Item(String itemId, String sellerSku, int qty) {
    }

    /** 包装与承运商要求 */
    public record Features(boolean blankBox, boolean blockAmzl) {
    }

    /** 一种时效的预览 */
    public record Preview(McfSpeed speed, boolean fulfillable, Map<String, BigDecimal> fees, String currency, LocalDateTime earliestArrival,
                          LocalDateTime latestArrival, List<String> reasons) {
    }

    public record CreateRequest(String sellerOrderId, String displayOrderId, LocalDateTime orderTime, String comment, McfSpeed speed, Address address,
                                List<Item> items, Features features) {
    }

    /** 亚马逊拆分出的一个包裹 */
    public record Parcel(String carrier, String trackingNo) {
    }

    /**
     * 配送单的当前情况
     *
     * @param status   New / Received / Planning / Processing / Cancelled / Complete / CompletePartialled / Unfulfillable / Invalid
     * @param shipTime 最早的发货时间
     */
    public record State(String status, List<Parcel> parcels, LocalDateTime shipTime) {
    }

    /** 各时效的费用与预计送达 */
    public List<Preview> preview(ConnectorContext ctx, Address address, List<Item> items, Features features) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("marketplaceId", ctx.credentials().require("marketplaceId"));
        body.put("address", address(address));
        body.put("items", items.stream().map(AmazonOutboundClient::item).toList());
        body.put("shippingSpeedCategories", Arrays.stream(McfSpeed.values()).map(McfSpeed::getApiValue).toList());
        putFeatures(body, features);
        JsonNode resp = HttpJson.postJson(url(ctx) + "/preview", spConnector.apiHeaders(ctx), body, PLATFORM);
        List<Preview> out = new ArrayList<>();
        for (JsonNode p : resp.path("payload").path("fulfillmentPreviews")) {
            McfSpeed speed = McfSpeed.of(HttpJson.text(p, "shippingSpeedCategory"));
            if (speed != null) {
                out.add(toPreview(speed, p));
            }
        }
        return out;
    }

    private static Preview toPreview(McfSpeed speed, JsonNode p) {
        Map<String, BigDecimal> fees = new LinkedHashMap<>();
        String currency = null;
        for (JsonNode f : p.path("estimatedFees")) {
            BigDecimal v = HttpJson.decimal(f, "amount", "value");
            if (v != null) {
                fees.merge(String.valueOf(HttpJson.text(f, "name")), v, BigDecimal::add);
                currency = HttpJson.text(f.path("amount"), "currencyCode");
            }
        }
        LocalDateTime earliest = null;
        LocalDateTime latest = null;
        for (JsonNode s : p.path("fulfillmentPreviewShipments")) {
            LocalDateTime e = ConnectorJson.isoTime(HttpJson.text(s, "earliestArrivalDate"));
            LocalDateTime l = ConnectorJson.isoTime(HttpJson.text(s, "latestArrivalDate"));
            earliest = earliest == null || e != null && e.isBefore(earliest) ? e : earliest;
            latest = latest == null || l != null && l.isAfter(latest) ? l : latest;
        }
        List<String> reasons = new ArrayList<>();
        for (JsonNode r : p.path("orderUnfulfillableReasons")) {
            reasons.add(r.asString());
        }
        for (JsonNode i : p.path("unfulfillablePreviewItems")) {
            List<String> itemReasons = new ArrayList<>();
            i.path("itemUnfulfillableReasons").forEach(r -> itemReasons.add(r.asString()));
            reasons.add(HttpJson.text(i, "sellerSku") + ": " + String.join(", ", itemReasons));
        }
        return new Preview(speed, p.path("isFulfillable").asBoolean(false), fees, currency, earliest, latest, reasons);
    }

    /** 创建配送单：FillOrKill（有商品无法配送时整单不配送），立即发货 */
    public void create(ConnectorContext ctx, CreateRequest r) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("marketplaceId", ctx.credentials().require("marketplaceId"));
        body.put("sellerFulfillmentOrderId", r.sellerOrderId());
        body.put("displayableOrderId", r.displayOrderId());
        body.put("displayableOrderDate", ConnectorJson.toUtcIso(r.orderTime()));
        body.put("displayableOrderComment", r.comment());
        body.put("shippingSpeedCategory", r.speed().getApiValue());
        body.put("destinationAddress", address(r.address()));
        body.put("fulfillmentAction", "Ship");
        body.put("fulfillmentPolicy", "FillOrKill");
        body.put("items", r.items().stream().map(AmazonOutboundClient::item).toList());
        putFeatures(body, r.features());
        HttpJson.postJson(url(ctx), spConnector.apiHeaders(ctx), body, PLATFORM);
    }

    /** 查询配送单，亚马逊没有这个订单号时返回 null */
    public State find(ConnectorContext ctx, String sellerOrderId) {
        JsonNode payload;
        try {
            payload = HttpJson.get(url(ctx) + "/" + path(sellerOrderId), spConnector.apiHeaders(ctx), PLATFORM).path("payload");
        } catch (ConnectorHttpException e) {
            if (e.isNotFound()) {
                return null;
            }
            throw e;
        }
        List<Parcel> parcels = new ArrayList<>();
        LocalDateTime shipTime = null;
        for (JsonNode s : payload.path("fulfillmentShipments")) {
            if (!"SHIPPED".equals(HttpJson.text(s, "fulfillmentShipmentStatus"))) {
                continue;
            }
            LocalDateTime t = ConnectorJson.isoTime(HttpJson.text(s, "shippingDate"));
            shipTime = shipTime == null || t != null && t.isBefore(shipTime) ? t : shipTime;
            for (JsonNode p : s.path("fulfillmentShipmentPackage")) {
                String no = HttpJson.text(p, "trackingNumber");
                if (no == null || no.isBlank()) {
                    no = HttpJson.text(p, "amazonFulfillmentTrackingNumber");
                }
                if (no != null && !no.isBlank()) {
                    parcels.add(new Parcel(HttpJson.text(p, "carrierCode"), no.trim()));
                }
            }
        }
        return new State(HttpJson.text(payload.path("fulfillmentOrder"), "fulfillmentOrderStatus"), parcels, shipTime);
    }

    /** 请求取消（亚马逊开始拣货后不能取消，返回错误） */
    public void cancel(ConnectorContext ctx, String sellerOrderId) {
        HttpJson.request("PUT", url(ctx) + "/" + path(sellerOrderId) + "/cancel", spConnector.apiHeaders(ctx), null, PLATFORM);
    }

    private String url(ConnectorContext ctx) {
        return spConnector.apiEndpoint(ctx) + BASE;
    }

    private static Map<String, Object> item(Item i) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("sellerSku", i.sellerSku());
        m.put("sellerFulfillmentOrderItemId", i.itemId());
        m.put("quantity", i.qty());
        return m;
    }

    private static Map<String, Object> address(Address a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", a.name());
        for (int i = 0; i < a.lines().size(); i++) {
            m.put("addressLine" + (i + 1), a.lines().get(i));
        }
        put(m, "city", a.city());
        put(m, "stateOrRegion", a.state());
        m.put("postalCode", a.postcode());
        m.put("countryCode", a.country());
        put(m, "phone", a.phone());
        return m;
    }

    private static void putFeatures(Map<String, Object> body, Features f) {
        List<Map<String, Object>> list = new ArrayList<>();
        if (f.blankBox()) {
            list.add(Map.of("featureName", "BLANK_BOX", "featureFulfillmentPolicy", "Required"));
        }
        if (f.blockAmzl()) {
            list.add(Map.of("featureName", "BLOCK_AMZL", "featureFulfillmentPolicy", "Required"));
        }
        if (!list.isEmpty()) {
            body.put("featureConstraints", list);
        }
    }

    private static void put(Map<String, Object> m, String key, String v) {
        if (v != null && !v.isBlank()) {
            m.put(key, v.trim());
        }
    }

    private static String path(String s) {
        return ConnectorSigns.enc(s).replace("+", "%20");
    }
}
