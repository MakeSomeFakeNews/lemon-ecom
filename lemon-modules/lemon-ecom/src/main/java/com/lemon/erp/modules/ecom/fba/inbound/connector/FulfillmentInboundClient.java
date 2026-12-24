package com.lemon.erp.modules.ecom.fba.inbound.connector;

import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.modules.ecom.connector.AmazonSpConnector;
import com.lemon.erp.modules.ecom.connector.ConnectorContext;
import com.lemon.erp.modules.ecom.connector.ConnectorJson;
import com.lemon.erp.modules.ecom.connector.ConnectorSigns;
import com.lemon.erp.modules.ecom.connector.HttpJson;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.Address;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.Box;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.BoxInput;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.CreatedPlan;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.Fee;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.ItemInput;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.OperationState;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.PackingGroup;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.PackingOption;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.PlacementOption;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.PlanState;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.PrepDetail;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.Problem;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.Shipment;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.SkuQty;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.TransportOption;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.WindowOption;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 亚马逊 Fulfillment Inbound API v2024-03-20（创建入库计划、装箱、分仓、运输）与 v0 的 getLabels（箱标），
 * 令牌、接口地址复用 {@link AmazonSpConnector}。
 * <p>
 * 写操作（202）都是异步的，返回 operationId，用 getInboundOperationStatus 查询（SUCCESS / FAILED / IN_PROGRESS）；
 * 分页接口统一用 pagination.nextToken + paginationToken 取完。
 * <p>
 * 说明：按官方接口模型实现，尚未用真实卖家账号联调。需要真实账号核对：
 * <ul>
 *   <li>应用需要「亚马逊物流」（Amazon Fulfillment）角色，未授权时返回 403</li>
 *   <li>箱子尺寸、重量：美国站按英寸 / 磅、其他站点按厘米 / 千克提交，是否有站点只接受另一种单位</li>
 *   <li>运输方案的 preconditions 目前按模型示例只识别 CONFIRMED_DELIVERY_WINDOW</li>
 *   <li>确认运输后 listShipmentBoxes 是否每箱都返回 boxId；相同箱子合并返回（quantity 大于 1）时 boxId 对应哪一箱</li>
 *   <li>getLabels 对新版接口创建的货件：小包裹按 boxId 指定、零担 / 整车按 PageSize + PageStartIndex 分页，各站点支持的 PageType</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class FulfillmentInboundClient {

    private static final String PLATFORM = "Amazon";
    private static final String BASE = "/inbound/fba/2024-03-20";
    private static final String PLANS = BASE + "/inboundPlans";
    private static final String WINDOW_PRECONDITION = "CONFIRMED_DELIVERY_WINDOW";
    private static final String ACCEPTED = "ACCEPTED";
    private static final String BOX_CONTENT = "BOX_CONTENT_PROVIDED";
    private static final int MAX_PAGES = 60;
    /** listPrepDetails、setPrepDetails 一次最多 100 个 SKU */
    public static final int PREP_BATCH = 100;
    /** 按箱号打印时一次最多的箱数（箱号放在地址中，过多会超出长度） */
    private static final int LABEL_BOX_IDS = 100;
    /** getLabels 每页上限 */
    private static final int LABEL_PAGE = 1000;

    private final AmazonSpConnector spConnector;

    // ---------------------------------------------------------------- 异步操作

    public OperationState operation(ConnectorContext ctx, String operationId) {
        JsonNode resp = get(ctx, BASE + "/operations/" + path(operationId));
        List<Problem> problems = new ArrayList<>();
        for (JsonNode p : resp.path("operationProblems")) {
            problems.add(new Problem(HttpJson.text(p, "code"), HttpJson.text(p, "message"), HttpJson.text(p, "details"), HttpJson.text(p, "severity")));
        }
        return new OperationState(HttpJson.text(resp, "operationStatus"), problems);
    }

    // ---------------------------------------------------------------- 计划

    public CreatedPlan createPlan(ConnectorContext ctx, String name, Address from, List<ItemInput> items) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("destinationMarketplaces", List.of(marketplace(ctx)));
        body.put("sourceAddress", address(from));
        body.put("items", items.stream().map(FulfillmentInboundClient::item).toList());
        JsonNode resp = send(ctx, "POST", PLANS, body);
        String planId = HttpJson.text(resp, "inboundPlanId");
        if (planId == null) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(resp.toString()));
        }
        return new CreatedPlan(planId, operationId(resp));
    }

    /** 按名称查找最近创建的有效计划（创建请求结果未知时核对），没有返回 null */
    public String findActivePlan(ConnectorContext ctx, String name) {
        JsonNode resp = get(ctx, PLANS + "?pageSize=30&status=ACTIVE&sortBy=CREATION_TIME&sortOrder=DESC");
        for (JsonNode p : resp.path("inboundPlans")) {
            if (name.equals(HttpJson.text(p, "name"))) {
                return HttpJson.text(p, "inboundPlanId");
            }
        }
        return null;
    }

    public PlanState plan(ConnectorContext ctx, String planId) {
        JsonNode p = get(ctx, plan(planId));
        List<String> shipments = new ArrayList<>();
        p.path("shipments").forEach(s -> shipments.add(HttpJson.text(s, "shipmentId")));
        return new PlanState(HttpJson.text(p, "inboundPlanId"), HttpJson.text(p, "name"), HttpJson.text(p, "status"),
                accepted(p.path("packingOptions"), "packingOptionId"), accepted(p.path("placementOptions"), "placementOptionId"), shipments);
    }

    private static String accepted(JsonNode options, String idField) {
        for (JsonNode o : options) {
            if (ACCEPTED.equals(HttpJson.text(o, "status"))) {
                return HttpJson.text(o, idField);
            }
        }
        return null;
    }

    public List<SkuQty> planItems(ConnectorContext ctx, String planId) {
        return items(pages(ctx, plan(planId) + "/items?pageSize=1000", "items"));
    }

    public boolean hasBoxes(ConnectorContext ctx, String planId) {
        return !get(ctx, plan(planId) + "/boxes?pageSize=1").path("boxes").isEmpty();
    }

    public String cancelPlan(ConnectorContext ctx, String planId) {
        return operationId(send(ctx, "PUT", plan(planId) + "/cancellation", null));
    }

    // ---------------------------------------------------------------- 备货要求

    /** 查询商品的备货分类与负责方限制（每次最多 {@value #PREP_BATCH} 个 SKU） */
    public List<PrepDetail> prepDetails(ConnectorContext ctx, List<String> skus) {
        StringBuilder url = new StringBuilder(BASE).append("/items/prepDetails?marketplaceId=").append(ConnectorSigns.enc(marketplace(ctx)));
        skus.forEach(s -> url.append("&mskus=").append(ConnectorSigns.enc(escapeMsku(s))));
        List<PrepDetail> out = new ArrayList<>();
        for (JsonNode d : get(ctx, url.toString()).path("mskuPrepDetails")) {
            List<String> types = new ArrayList<>();
            d.path("prepTypes").forEach(t -> types.add(t.asString()));
            out.add(new PrepDetail(HttpJson.text(d, "msku"), HttpJson.text(d, "prepCategory"), types, HttpJson.text(d, "allOwnersConstraint") != null,
                    HttpJson.text(d, "labelOwnerConstraint"), HttpJson.text(d, "prepOwnerConstraint")));
        }
        return out;
    }

    /** 接口要求 SKU 中的 % + , 做两次百分号编码：这里先编码一次，拼地址时再编码一次 */
    private static String escapeMsku(String sku) {
        return sku.replace("%", "%25").replace("+", "%2B").replace(",", "%2C");
    }

    public String setPrepDetails(ConnectorContext ctx, List<PrepDetail> details) {
        List<Map<String, Object>> list = details.stream().map(d -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("msku", d.sellerSku());
            m.put("prepCategory", d.category());
            m.put("prepTypes", d.types());
            return m;
        }).toList();
        return operationId(send(ctx, "POST", BASE + "/items/prepDetails", Map.of("marketplaceId", marketplace(ctx), "mskuPrepDetails", list)));
    }

    // ---------------------------------------------------------------- 装箱

    public String generatePackingOptions(ConnectorContext ctx, String planId) {
        return operationId(send(ctx, "POST", plan(planId) + "/packingOptions", null));
    }

    /** 装箱方案与各装箱组的商品 */
    public List<PackingOption> packingOptions(ConnectorContext ctx, String planId) {
        List<PackingOption> out = new ArrayList<>();
        for (JsonNode o : pages(ctx, plan(planId) + "/packingOptions?pageSize=20", "packingOptions")) {
            List<PackingGroup> groups = new ArrayList<>();
            for (JsonNode g : o.path("packingGroups")) {
                groups.add(new PackingGroup(g.asString(), items(pages(ctx, plan(planId) + "/packingGroups/" + path(g.asString()) + "/items?pageSize=100", "items"))));
            }
            Set<String> solutions = new LinkedHashSet<>();
            BigDecimal min = null;
            BigDecimal max = null;
            for (JsonNode c : o.path("supportedConfigurations")) {
                c.path("shippingRequirements").forEach(r -> solutions.add(HttpJson.text(r, "solution")));
                JsonNode w = c.path("boxRequirements").path("weight");
                BigDecimal lo = FbaUnits.toKg(HttpJson.decimal(w, "minimum"), HttpJson.text(w, "unit"));
                BigDecimal hi = FbaUnits.toKg(HttpJson.decimal(w, "maximum"), HttpJson.text(w, "unit"));
                min = min == null || (lo != null && lo.compareTo(min) < 0) ? lo : min;
                max = max == null || (hi != null && hi.compareTo(max) > 0) ? hi : max;
            }
            List<Fee> fees = fees(o.path("fees"));
            out.add(new PackingOption(HttpJson.text(o, "packingOptionId"), HttpJson.text(o, "status"), time(o, "expiration"), fees, fees(o.path("discounts")),
                    total(fees), currency(fees), groups, new ArrayList<>(solutions), min, max));
        }
        return out;
    }

    public String confirmPackingOption(ConnectorContext ctx, String planId, String optionId) {
        return operationId(send(ctx, "POST", plan(planId) + "/packingOptions/" + path(optionId) + "/confirmation", null));
    }

    /**
     * 提交装箱信息：分仓前按装箱组，分仓后按货件（byShipment）
     *
     * @param groups 装箱组 ID / 货件 ID → 箱子
     */
    public String setPackingInformation(ConnectorContext ctx, String planId, boolean byShipment, Map<String, List<BoxInput>> groups) {
        FbaUnits units = FbaUnits.of(marketplace(ctx));
        List<Map<String, Object>> list = new ArrayList<>();
        groups.forEach((id, boxes) -> {
            Map<String, Object> g = new LinkedHashMap<>();
            g.put(byShipment ? "shipmentId" : "packingGroupId", id);
            g.put("boxes", boxes.stream().map(b -> box(b, units)).toList());
            list.add(g);
        });
        return operationId(send(ctx, "POST", plan(planId) + "/packingInformation", Map.of("packageGroupings", list)));
    }

    private static Map<String, Object> box(BoxInput b, FbaUnits units) {
        Map<String, Object> dims = new LinkedHashMap<>();
        dims.put("length", units.length(b.length()));
        dims.put("width", units.length(b.width()));
        dims.put("height", units.length(b.height()));
        dims.put("unitOfMeasurement", units.lengthUnit());
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("contentInformationSource", BOX_CONTENT);
        m.put("dimensions", dims);
        m.put("weight", Map.of("value", units.weight(b.weight()), "unit", units.weightUnit()));
        m.put("quantity", 1);
        m.put("items", b.items().stream().map(FulfillmentInboundClient::item).toList());
        return m;
    }

    // ---------------------------------------------------------------- 分仓

    public String generatePlacementOptions(ConnectorContext ctx, String planId) {
        return operationId(send(ctx, "POST", plan(planId) + "/placementOptions", Map.of()));
    }

    /** 分仓方案，含各货件的目的仓与商品 */
    public List<PlacementOption> placementOptions(ConnectorContext ctx, String planId) {
        List<PlacementOption> out = new ArrayList<>();
        for (JsonNode o : pages(ctx, plan(planId) + "/placementOptions?pageSize=20", "placementOptions")) {
            List<Shipment> shipments = new ArrayList<>();
            for (JsonNode s : o.path("shipmentIds")) {
                shipments.add(shipment(ctx, planId, s.asString(), true));
            }
            List<Fee> fees = fees(o.path("fees"));
            out.add(new PlacementOption(HttpJson.text(o, "placementOptionId"), HttpJson.text(o, "status"), time(o, "expiration"), fees,
                    fees(o.path("discounts")), total(fees), currency(fees), shipments));
        }
        return out;
    }

    public String confirmPlacementOption(ConnectorContext ctx, String planId, String optionId) {
        return operationId(send(ctx, "POST", plan(planId) + "/placementOptions/" + path(optionId) + "/confirmation", null));
    }

    /** 货件详情，withItems 时同时取商品明细 */
    public Shipment shipment(ConnectorContext ctx, String planId, String shipmentId, boolean withItems) {
        JsonNode s = get(ctx, shipment(planId, shipmentId));
        JsonNode dest = s.path("destination");
        JsonNode a = dest.path("address");
        String address = ConnectorJson.join(HttpJson.text(a, "addressLine1"), HttpJson.text(a, "city"), HttpJson.text(a, "stateOrProvinceCode"),
                HttpJson.text(a, "postalCode"), HttpJson.text(a, "countryCode"));
        List<SkuQty> items = withItems ? items(pages(ctx, shipment(planId, shipmentId) + "/items?pageSize=1000", "items")) : List.of();
        return new Shipment(shipmentId, HttpJson.text(s, "shipmentConfirmationId"), HttpJson.text(s, "name"), HttpJson.text(s, "status"),
                HttpJson.text(dest, "warehouseId"), HttpJson.text(dest, "destinationType"), address, HttpJson.text(s, "selectedTransportationOptionId"), items);
    }

    /** 货件的箱子（确认运输后带亚马逊箱号） */
    public List<Box> shipmentBoxes(ConnectorContext ctx, String planId, String shipmentId) {
        List<Box> out = new ArrayList<>();
        for (JsonNode b : pages(ctx, shipment(planId, shipmentId) + "/boxes?pageSize=1000", "boxes")) {
            JsonNode d = b.path("dimensions");
            JsonNode w = b.path("weight");
            String unit = HttpJson.text(d, "unitOfMeasurement");
            out.add(new Box(HttpJson.text(b, "boxId"), FbaUnits.toCm(HttpJson.decimal(d, "length"), unit), FbaUnits.toCm(HttpJson.decimal(d, "width"), unit),
                    FbaUnits.toCm(HttpJson.decimal(d, "height"), unit), FbaUnits.toKg(HttpJson.decimal(w, "value"), HttpJson.text(w, "unit")),
                    Math.max(1, b.path("quantity").asInt(1)), items(iterate(b.path("items")))));
        }
        return out;
    }

    // ---------------------------------------------------------------- 运输

    /** 生成各货件的运输方案：readyTime 为备货完成（可提货）时间 */
    public String generateTransportationOptions(ConnectorContext ctx, String planId, String placementOptionId, List<String> shipmentIds,
                                                LocalDateTime readyTime, Address contact) {
        Map<String, Object> window = Map.of("start", ConnectorJson.toUtcIso(readyTime));
        List<Map<String, Object>> configs = new ArrayList<>();
        for (String id : shipmentIds) {
            Map<String, Object> c = new LinkedHashMap<>();
            c.put("shipmentId", id);
            c.put("readyToShipWindow", window);
            c.put("contactInformation", contact(contact));
            configs.add(c);
        }
        return operationId(send(ctx, "POST", plan(planId) + "/transportationOptions",
                Map.of("placementOptionId", placementOptionId, "shipmentTransportationConfigurations", configs)));
    }

    public List<TransportOption> transportationOptions(ConnectorContext ctx, String planId, String placementOptionId) {
        List<TransportOption> out = new ArrayList<>();
        for (JsonNode o : pages(ctx, plan(planId) + "/transportationOptions?pageSize=20&placementOptionId=" + ConnectorSigns.enc(placementOptionId),
                "transportationOptions")) {
            boolean window = false;
            for (JsonNode p : o.path("preconditions")) {
                window |= WINDOW_PRECONDITION.equals(p.asString());
            }
            JsonNode q = o.path("quote");
            out.add(new TransportOption(HttpJson.text(o, "transportationOptionId"), HttpJson.text(o, "shipmentId"), HttpJson.text(o, "shippingMode"),
                    HttpJson.text(o, "shippingSolution"), HttpJson.text(o.path("carrier"), "name"), HttpJson.text(o.path("carrier"), "alphaCode"),
                    HttpJson.decimal(q, "cost", "amount"), HttpJson.text(q.path("cost"), "code"), time(q, "expiration"), time(q, "voidableUntil"), window));
        }
        return out;
    }

    /** 一次确认全部货件的运输方案：货件 ID → 运输方案 ID */
    public String confirmTransportationOptions(ConnectorContext ctx, String planId, Map<String, String> selections, Address contact) {
        List<Map<String, Object>> list = new ArrayList<>();
        selections.forEach((shipmentId, optionId) -> {
            Map<String, Object> s = new LinkedHashMap<>();
            s.put("shipmentId", shipmentId);
            s.put("transportationOptionId", optionId);
            s.put("contactInformation", contact(contact));
            list.add(s);
        });
        return operationId(send(ctx, "POST", plan(planId) + "/transportationOptions/confirmation", Map.of("transportationSelections", list)));
    }

    public String generateDeliveryWindowOptions(ConnectorContext ctx, String planId, String shipmentId) {
        return operationId(send(ctx, "POST", shipment(planId, shipmentId) + "/deliveryWindowOptions", null));
    }

    public List<WindowOption> deliveryWindowOptions(ConnectorContext ctx, String planId, String shipmentId) {
        List<WindowOption> out = new ArrayList<>();
        for (JsonNode o : pages(ctx, shipment(planId, shipmentId) + "/deliveryWindowOptions?pageSize=100", "deliveryWindowOptions")) {
            out.add(new WindowOption(HttpJson.text(o, "deliveryWindowOptionId"), HttpJson.text(o, "availabilityType"), time(o, "startDate"),
                    time(o, "endDate"), time(o, "validUntil")));
        }
        return out;
    }

    public String confirmDeliveryWindow(ConnectorContext ctx, String planId, String shipmentId, String optionId) {
        return operationId(send(ctx, "POST", shipment(planId, shipmentId) + "/deliveryWindowOptions/" + path(optionId) + "/confirmation", null));
    }

    /** 回传小包裹运单号：亚马逊箱号 → 运单号 */
    public String updateSpdTracking(ConnectorContext ctx, String planId, String shipmentId, Map<String, String> boxTracking) {
        List<Map<String, String>> items = new ArrayList<>();
        boxTracking.forEach((boxId, no) -> items.add(Map.of("boxId", boxId, "trackingId", no)));
        return tracking(ctx, planId, shipmentId, Map.of("spdTrackingDetail", Map.of("spdTrackingItems", items)));
    }

    /** 回传零担 / 整车 / 海运的货运单号（PRO 号），提单号可空 */
    public String updateLtlTracking(ConnectorContext ctx, String planId, String shipmentId, String freightBill, String billOfLading) {
        Map<String, Object> ltl = new LinkedHashMap<>();
        ltl.put("freightBillNumber", List.of(freightBill));
        if (billOfLading != null) {
            ltl.put("billOfLadingNumber", billOfLading);
        }
        return tracking(ctx, planId, shipmentId, Map.of("ltlTrackingDetail", ltl));
    }

    private String tracking(ConnectorContext ctx, String planId, String shipmentId, Map<String, Object> details) {
        return operationId(send(ctx, "PUT", shipment(planId, shipmentId) + "/trackingDetails", Map.of("trackingDetails", details)));
    }

    // ---------------------------------------------------------------- 箱标（v0）

    /**
     * 箱标 PDF 的下载地址（v0 getLabels，LabelType = UNIQUE）：小包裹箱数不多时按亚马逊箱号指定，否则按页取
     *
     * @param pageStart 分页时的起始页（从 0 开始）
     */
    public String labels(ConnectorContext ctx, String confirmationId, String pageType, boolean smallParcel, List<String> boxIds, int pageStart) {
        StringBuilder url = new StringBuilder("/fba/inbound/v0/shipments/").append(path(confirmationId)).append("/labels?PageType=")
                .append(ConnectorSigns.enc(pageType)).append("&LabelType=UNIQUE");
        if (smallParcel && !boxIds.isEmpty() && boxIds.size() <= LABEL_BOX_IDS) {
            url.append("&PackageLabelsToPrint=").append(ConnectorSigns.enc(String.join(",", boxIds)));
        } else {
            url.append("&PageSize=").append(LABEL_PAGE).append("&PageStartIndex=").append(pageStart);
        }
        JsonNode resp = get(ctx, url.toString());
        String download = HttpJson.text(resp.path("payload"), "DownloadURL");
        if (download == null) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(resp.toString()));
        }
        return download;
    }

    // ---------------------------------------------------------------- 工具

    private JsonNode get(ConnectorContext ctx, String pathAndQuery) {
        return HttpJson.get(spConnector.apiEndpoint(ctx) + pathAndQuery, spConnector.apiHeaders(ctx), PLATFORM);
    }

    private JsonNode send(ConnectorContext ctx, String method, String pathAndQuery, Object body) {
        return HttpJson.request(method, spConnector.apiEndpoint(ctx) + pathAndQuery, spConnector.apiHeaders(ctx), body, PLATFORM);
    }

    /** 取完全部分页，url 中已带查询参数 */
    private List<JsonNode> pages(ConnectorContext ctx, String url, String field) {
        List<JsonNode> out = new ArrayList<>();
        String token = null;
        int n = 0;
        do {
            JsonNode resp = get(ctx, token == null ? url : url + "&paginationToken=" + ConnectorSigns.enc(token));
            resp.path(field).forEach(out::add);
            token = HttpJson.text(resp.path("pagination"), "nextToken");
            n++;
        } while (token != null && n < MAX_PAGES);
        return out;
    }

    private static List<JsonNode> iterate(JsonNode array) {
        List<JsonNode> out = new ArrayList<>();
        array.forEach(out::add);
        return out;
    }

    private static String operationId(JsonNode resp) {
        String id = HttpJson.text(resp, "operationId");
        if (id == null) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(resp.toString()));
        }
        return id;
    }

    /** 同一 SKU 的多行（不同有效期、批次）合并 */
    private static List<SkuQty> items(List<JsonNode> nodes) {
        Map<String, SkuQty> out = new LinkedHashMap<>();
        for (JsonNode i : nodes) {
            BigDecimal qty = HttpJson.decimal(i, "quantity");
            SkuQty s = new SkuQty(HttpJson.text(i, "msku"), HttpJson.text(i, "fnsku"), qty == null ? BigDecimal.ZERO : qty);
            out.merge(s.sellerSku(), s, (a, b) -> new SkuQty(a.sellerSku(), a.fnsku(), a.qty().add(b.qty())));
        }
        return new ArrayList<>(out.values());
    }

    private static Map<String, Object> item(ItemInput i) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("msku", i.sellerSku());
        m.put("quantity", i.qty());
        m.put("prepOwner", i.prepOwner());
        m.put("labelOwner", i.labelOwner());
        putText(m, "expiration", i.expiration() == null ? null : i.expiration().toString());
        putText(m, "manufacturingLotCode", i.lotCode());
        return m;
    }

    private static Map<String, Object> address(Address a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", a.name());
        putText(m, "companyName", a.companyName());
        m.put("addressLine1", a.addressLine1());
        putText(m, "addressLine2", a.addressLine2());
        putText(m, "districtOrCounty", a.district());
        m.put("city", a.city());
        putText(m, "stateOrProvinceCode", a.state());
        m.put("postalCode", a.postcode());
        m.put("countryCode", a.countryCode());
        m.put("phoneNumber", a.phone());
        putText(m, "email", a.email());
        return m;
    }

    private static Map<String, Object> contact(Address a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", a.name());
        m.put("phoneNumber", a.phone());
        putText(m, "email", a.email());
        return m;
    }

    private static void putText(Map<String, Object> m, String key, String value) {
        if (value != null && !value.isBlank()) {
            m.put(key, value);
        }
    }

    private static List<Fee> fees(JsonNode array) {
        List<Fee> out = new ArrayList<>();
        for (JsonNode f : array) {
            out.add(new Fee(HttpJson.text(f, "type"), HttpJson.text(f, "target"), HttpJson.text(f, "description"), HttpJson.decimal(f, "value", "amount"),
                    HttpJson.text(f.path("value"), "code")));
        }
        return out;
    }

    private static BigDecimal total(List<Fee> fees) {
        return fees.stream().map(Fee::amount).filter(a -> a != null).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static String currency(List<Fee> fees) {
        return fees.stream().map(Fee::currency).filter(c -> c != null).findFirst().orElse(null);
    }

    private static LocalDateTime time(JsonNode node, String field) {
        return ConnectorJson.isoTime(HttpJson.text(node, field));
    }

    private static String marketplace(ConnectorContext ctx) {
        return ctx.credentials().require("marketplaceId");
    }

    private static String plan(String planId) {
        return PLANS + "/" + path(planId);
    }

    private static String shipment(String planId, String shipmentId) {
        return plan(planId) + "/shipments/" + path(shipmentId);
    }

    private static String path(String s) {
        return ConnectorSigns.enc(s).replace("+", "%20");
    }
}
