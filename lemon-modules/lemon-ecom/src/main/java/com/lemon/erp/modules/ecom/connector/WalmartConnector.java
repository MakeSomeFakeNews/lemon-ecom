package com.lemon.erp.modules.ecom.connector;

import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.modules.ecom.dto.OrderDraft;
import com.lemon.erp.modules.ecom.entity.EcomOrder;
import com.lemon.erp.modules.ecom.entity.EcomOrderItem;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.model.EcomOrderStatus;
import com.lemon.erp.modules.ecom.model.EcomPlatform;
import com.lemon.erp.modules.ecom.model.FulfillmentType;
import com.lemon.erp.modules.ecom.model.ListingStatus;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/**
 * 沃尔玛 Marketplace API（美国站）。授权（KEYS）：clientId、clientSecret（Developer Portal 生成的 API Key），
 * 可选 shipNode（多发货节点时回传库存的节点 ID）。
 * <p>
 * 认证：POST {网关}/v3/token（Basic clientId:clientSecret，grant_type=client_credentials）得到约 15 分钟有效的 access_token，
 * {@link #ensureToken} 把 accessToken 与过期时间 accessTokenExpiresAt（毫秒时间戳）缓存到授权信息并 updateCredentials，
 * 过期前 60 秒刷新；业务请求带 WM_SEC.ACCESS_TOKEN、WM_QOS.CORRELATION_ID（每次随机）、WM_SVC.NAME，返回 401 时重新取令牌重试一次。
 * 令牌接口与业务接口在同一网关：正式 marketplace.walmartapis.com、沙箱 sandbox.walmartapis.com，店铺填写自定义地址时都指向它。
 * <p>
 * 只支持美国站：加拿大、墨西哥、智利使用另一套 Global Marketplace API（请求头 WM_MARKET、WM_GLOBAL_VERSION，订单过滤条件也不同），
 * 店铺站点是这些国家时直接报错，避免用美国站接口取错数据。
 * <p>
 * 接口：
 * <ul>
 *   <li>订单 GET /v3/orders：默认只返回自发货订单，因此按 shipNodeType = SellerFulfilled、WFSFulfilled（映射为 PLATFORM）、3PLFulfilled（第三方仓，按自发货）
 *       各拉一遍，每页 200 条按 meta.nextCursor 翻页。createdStartDate 不填时默认只取最近 7 天创建的订单，与 lastModifiedStartDate 一起传最近 179 天
 *       （接口最多提供 180 天）；replacementInfo = true 才会返回补发订单。一次查询最多取 10,000 单，结果更多时把更新时间的范围对半缩小，分段拉取</li>
 *   <li>发货 POST /v3/orders/{purchaseOrderId}/shipping（按订单行、件数）；承运商不在沃尔玛的枚举中时用 otherCarrier，必须带查询链接（trackingURL），填 17TRACK 的查询地址</li>
 *   <li>库存 PUT /v3/inventory?sku=…（逐个 SKU，每分钟 200 次）；商品 GET /v3/items（nextCursor 翻页，offset 方式最多到 10,000）</li>
 * </ul>
 * 编码约定：平台订单号为 purchaseOrderId，订单行 platformLineId 为 lineNumber，sellerSku 取 item.sku（沃尔玛订单行只有卖家 SKU，
 * 没有退路），订单行 platformItemId 为空；在线商品 platformItemId 为 wpid（沃尔玛商品 ID），库存只按 sellerSku 回传。
 * 金额：订单行 charges 中 PRODUCT 计为商品金额（行合计，单价 = 金额 / 数量，含订阅折扣等负数项）、SHIPPING 计为运费，税额为各项 tax 之和
 * （由沃尔玛代收代缴）。部分取消的订单只写入没有取消的行和件数。
 * 访问令牌 accessToken / accessTokenExpiresAt 是连接器自己缓存的（{@link CredentialField#cached}），店铺表单不显示。WFS 订单回传发货时跳过。
 * <p>
 * 说明：按公开文档实现，尚未用真实卖家账号联调。需要真实账号联调确认：
 * <ul>
 *   <li>lastModifiedStartDate 与 createdStartDate 同时传时两个条件都生效（文档没有说明两者的关系）</li>
 *   <li>数量大于 1 的订单行，PRODUCT 的 chargeAmount 是行合计还是单价；行内部分取消后 charges 是否已扣减（现按原数量的金额按比例折算）</li>
 *   <li>买家申请取消（orderLine.intentToCancel）的订单，沃尔玛会拒绝发货：由框架挂起，需要卖家在后台处理</li>
 *   <li>商品列表不返回配送方式：WFS 商品要在在线商品中手工改为平台配送，否则会向卖家仓库存回传数量</li>
 * </ul>
 */
@Component
public class WalmartConnector implements ChannelConnector {

    static final String PLATFORM = "Walmart";
    static final String SVC_NAME = "Walmart Marketplace";
    static final long REFRESH_AHEAD_MILLIS = 60_000L;
    private static final int ORDER_LIMIT = 200;
    /** 一次查询最多能取的订单数，超过时接口报错 */
    static final int MAX_RESULTS = 10_000;
    private static final int CREATED_DAYS = 179;
    private static final int ITEM_LIMIT = 200;
    private static final int MAX_PAGES = 50;
    private static final int MAX_ITEM_PAGES = 200;
    private static final List<String> SHIP_NODE_TYPES = List.of("SellerFulfilled", "WFSFulfilled", "3PLFulfilled");
    /** 沃尔玛的承运商枚举（Ship Order Lines 的 carrierName.carrier），其他承运商按 otherCarrier 传 */
    private static final List<String> CARRIERS = List.of("UPS", "USPS", "FedEx", "Airborne", "OnTrac", "DHL Ecommerce - US", "DHL", "LS", "UDS", "UPSMI",
            "FDX", "PILOT", "ESTES", "SAIA", "FDS Express", "Seko Worldwide", "HIT Delivery", "FEDEXSP", "RL Carriers",
            "Metropolitan Warehouse & Delivery", "China Post", "YunExpress", "Yellow Freight Sys", "AIT Worldwide Logistics", "Chukou1", "Sendle",
            "Landmark Global", "Sunyou", "Yanwen", "4PX", "GLS", "OSM Worldwide", "FIRST MILE", "AM Trucking", "CEVA", "India Post", "SF Express", "CNE",
            "TForce Freight", "AxleHire", "LSO", "Royal Mail", "ABF Freight System", "WanB", "Roadrunner Freight", "Meyer Distribution", "AAA Cooper",
            "Canada Post", "Southeastern Freight Lines", "Japan Post", "Correos de Mexico", "XPO Logistics", "JD Logistics", "YDH", "JCEX", "Flyt",
            "Deutsche Post", "Better Trucks", "Asendia", "SFC", "UBI", "ePost Global", "YF Logistics", "RXO", "Estes Express", "Shypmax",
            "WIN.IT America", "PITT OHIO", "PostNord Sweden", "Equick", "Whistl", "Tusou", "Shiprocket", "USPS First Class Mail", "DTDC", "PTS",
            "ShipGlobal", "Western Post", "Aramex", "Xindus", "Spreetail", "P2PG", "UniUni", "GOFO", "SwiftX", "Exelot", "DoorDash", "SpeedX");
    private static final String TRACKING_URL = "https://t.17track.net/en#nums=";
    private static final ConnectorInfo INFO = new ConnectorInfo(EcomPlatform.WALMART, AuthType.KEYS, List.of(
            CredentialField.text("clientId", "ecom.label.cred.walmartClientId", true),
            CredentialField.secret("clientSecret", "ecom.label.cred.walmartClientSecret"),
            CredentialField.text("shipNode", "ecom.label.cred.walmartShipNode", false),
            CredentialField.cached("accessToken", true),
            CredentialField.cached("accessTokenExpiresAt", false)),
            "https://marketplace.walmartapis.com", "https://sandbox.walmartapis.com",
            EnumSet.of(ConnectorCapability.ORDERS, ConnectorCapability.SHIP_CONFIRM, ConnectorCapability.INVENTORY_PUSH,
                    ConnectorCapability.LISTINGS),
            "https://developer.walmart.com/us-marketplace/docs");

    @Override
    public ConnectorInfo info() {
        return INFO;
    }

    // ---------------------------------------------------------------- 令牌

    @Override
    public void ensureToken(ConnectorContext ctx) {
        String site = ctx.store() == null ? null : ctx.store().getMarketplace();
        if (site != null && !site.isBlank() && !"US".equalsIgnoreCase(site.trim()) && !"GLOBAL".equalsIgnoreCase(site.trim())) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, "only the US marketplace is supported, store marketplace is " + site);
        }
        StoreCredentials c = ctx.credentials();
        String token = c.get("accessToken");
        String expires = c.get("accessTokenExpiresAt");
        if (token != null && expires != null) {
            try {
                if (Long.parseLong(expires) - REFRESH_AHEAD_MILLIS > System.currentTimeMillis()) {
                    return;
                }
            } catch (NumberFormatException ignored) {
                // 过期时间无法解析时重新获取
            }
        }
        String basic = Base64.getEncoder().encodeToString((c.require("clientId") + ":" + c.require("clientSecret")).getBytes(StandardCharsets.UTF_8));
        Map<String, String> headers = Map.of("Authorization", "Basic " + basic, "Accept", "application/json",
                "WM_SVC.NAME", SVC_NAME, "WM_QOS.CORRELATION_ID", UUID.randomUUID().toString());
        JsonNode resp = HttpJson.postForm(ctx.baseUrl(INFO) + "/v3/token", headers, "grant_type=client_credentials", PLATFORM);
        String accessToken = HttpJson.text(resp, "access_token");
        if (accessToken == null) {
            throw new BizException("ecom.error.connectorAuthFailed", PLATFORM, HttpJson.abbreviate(resp.toString()));
        }
        long expiresIn = resp.path("expires_in").asLong(900);
        Map<String, String> changes = new HashMap<>();
        changes.put("accessToken", accessToken);
        changes.put("accessTokenExpiresAt", String.valueOf(System.currentTimeMillis() + expiresIn * 1000));
        ctx.updateCredentials(changes);
    }

    /** 执行一个业务请求：先确保令牌有效，返回 401 时清掉缓存的令牌重新获取后重试一次 */
    private JsonNode exec(ConnectorContext ctx, Function<Map<String, String>, JsonNode> request) {
        ensureToken(ctx);
        try {
            return checked(request.apply(headers(ctx)));
        } catch (BizException e) {
            if (!isUnauthorized(e)) {
                throw e;
            }
            Map<String, String> clear = new HashMap<>();
            clear.put("accessToken", null);
            clear.put("accessTokenExpiresAt", null);
            ctx.updateCredentials(clear);
            ensureToken(ctx);
            return checked(request.apply(headers(ctx)));
        }
    }

    private static boolean isUnauthorized(BizException e) {
        return ConnectorHttpException.is(e, 401);
    }

    private static Map<String, String> headers(ConnectorContext ctx) {
        return Map.of("WM_SEC.ACCESS_TOKEN", ctx.credentials().require("accessToken"), "WM_QOS.CORRELATION_ID", UUID.randomUUID().toString(),
                "WM_SVC.NAME", SVC_NAME, "Accept", "application/json");
    }

    /** 2xx 但带 errors 的响应（部分接口如此，订单列表在 list.errors）也视为失败；严重程度为 INFO / WARN 的只是提示 */
    private static JsonNode checked(JsonNode resp) {
        for (JsonNode errors : List.of(resp.path("errors"), resp.path("list").path("errors"))) {
            JsonNode list = errors.isObject() && errors.has("error") ? errors.path("error") : errors;
            boolean failed = !list.isArray() && !list.isEmpty();
            for (JsonNode e : list.isArray() ? list : List.<JsonNode>of()) {
                String severity = HttpJson.text(e, "severity");
                failed |= !"INFO".equals(severity) && !"WARN".equals(severity);
            }
            if (failed) {
                throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(errors.toString()));
            }
        }
        return resp;
    }

    // ---------------------------------------------------------------- 订单

    /**
     * 订单的拉取位置：发货节点类型、更新时间的范围（end 为空表示到现在）、下一页的查询串（为空表示从这个范围的第一页开始）。
     * 续拉时编码为「节点类型|起|止|查询串」；也识别早先的「节点类型|查询串」
     */
    private record Position(String nodeType, Instant start, Instant end, String query) {

        static Position parse(String cursor, Instant since) {
            String[] p = cursor.split("\\|", 4);
            return p.length == 4
                    ? new Position(p[0], Instant.parse(p[1]), p[2].isEmpty() ? null : Instant.parse(p[2]), p[3].isEmpty() ? null : p[3])
                    : new Position(p[0], since, null, cursor.substring(cursor.indexOf('|') + 1));
        }

        String encode() {
            return nodeType + "|" + start + "|" + (end == null ? "" : end) + "|" + (query == null ? "" : query);
        }

        String firstPage(Instant now) {
            return "?createdStartDate=" + ConnectorSigns.enc(now.minus(CREATED_DAYS, ChronoUnit.DAYS).toString())
                    + "&lastModifiedStartDate=" + ConnectorSigns.enc(start.toString())
                    + (end == null ? "" : "&lastModifiedEndDate=" + ConnectorSigns.enc(end.toString()))
                    + "&limit=" + ORDER_LIMIT + "&shipNodeType=" + nodeType + "&productInfo=false&replacementInfo=true";
        }
    }

    @Override
    public List<OrderDraft> fetchOrders(ConnectorContext ctx, LocalDateTime since) {
        String base = ctx.baseUrl(INFO);
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        Instant from = since.atZone(ZoneId.systemDefault()).toInstant().truncatedTo(ChronoUnit.SECONDS);
        Position pos = ctx.orderCursor() == null ? new Position(SHIP_NODE_TYPES.get(0), from, null, null) : Position.parse(ctx.orderCursor(), from);
        List<OrderDraft> drafts = new ArrayList<>();
        for (int page = 0; pos != null; page++) {
            if (page >= MAX_PAGES) {
                ConnectorJson.warnPageLimit(PLATFORM, "orders " + pos.nodeType(), MAX_PAGES);
                ctx.continueOrdersAt(pos.encode());
                break;
            }
            String url = base + "/v3/orders" + (pos.query() == null ? pos.firstPage(now) : pos.query());
            JsonNode list;
            try {
                list = exec(ctx, h -> HttpJson.get(url, h, PLATFORM)).path("list");
            } catch (ConnectorHttpException e) {
                if (drafts.isEmpty() || e.statusCode() != 429) {
                    throw e;
                }
                // 持续被限流：保留已取到的订单，下次从这一页继续
                ctx.continueOrdersAt(pos.encode());
                break;
            }
            Instant end = pos.end() == null ? now : pos.end();
            if (pos.query() == null && list.path("meta").path("totalCount").asInt(0) > MAX_RESULTS && Duration.between(pos.start(), end).toMinutes() > 1) {
                Instant middle = pos.start().plusSeconds(Duration.between(pos.start(), end).toSeconds() / 2);
                pos = new Position(pos.nodeType(), pos.start(), middle, null);
                continue;
            }
            JsonNode orders = list.path("elements").path("order");
            for (JsonNode o : orders) {
                drafts.add(toDraft(ctx.store(), o, pos.nodeType()));
            }
            pos = next(pos, orders.isEmpty() ? null : HttpJson.text(list.path("meta"), "nextCursor"), from);
        }
        return drafts;
    }

    /** 下一页 → 同一节点类型的下一段时间 → 下一个节点类型，都拉完时为 null */
    private static Position next(Position pos, String cursor, Instant from) {
        if (cursor != null && !cursor.isBlank()) {
            return new Position(pos.nodeType(), pos.start(), pos.end(), safeQuery(cursor.trim()));
        }
        if (pos.end() != null) {
            // 两段重叠 1 秒，避免边界上的订单两边都不算
            return new Position(pos.nodeType(), pos.end().minusSeconds(1), null, null);
        }
        int i = SHIP_NODE_TYPES.indexOf(pos.nodeType()) + 1;
        return i <= 0 || i >= SHIP_NODE_TYPES.size() ? null : new Position(SHIP_NODE_TYPES.get(i), from, null, null);
    }

    /** nextCursor 是可以直接使用的查询串，其中没有编码的字符（空格、加号、竖线等）补上编码 */
    static String safeQuery(String cursor) {
        StringBuilder sb = new StringBuilder(cursor.startsWith("?") ? "" : "?");
        for (int i = 0; i < cursor.length(); i++) {
            char ch = cursor.charAt(i);
            if (ch <= ' ' || ch > '~' || "+|\"<>\\^`{}[]#".indexOf(ch) >= 0) {
                sb.append(ConnectorSigns.enc(String.valueOf(ch)).replace("+", "%20"));
            } else {
                sb.append(ch);
            }
        }
        return sb.toString();
    }

    static OrderDraft toDraft(EcomStore store, JsonNode o, String requestedNodeType) {
        OrderDraft d = new OrderDraft();
        d.setStoreId(store.getId());
        d.setPlatformOrderNo(HttpJson.text(o, "purchaseOrderId"));
        d.setOrderTime(ConnectorJson.unixMillis(o.get("orderDate")));
        d.setPaidTime(d.getOrderTime());
        d.setBuyerEmail(HttpJson.text(o, "customerEmailId"));
        String nodeType = HttpJson.text(o.path("shipNode"), "type");
        if (nodeType == null) {
            nodeType = requestedNodeType;
        }
        d.setFulfillment("WFSFulfilled".equals(nodeType) ? FulfillmentType.PLATFORM : FulfillmentType.SELLER);
        JsonNode ship = o.path("shippingInfo");
        d.setShipPhone(HttpJson.text(ship, "phone"));
        d.setShipBy(ConnectorJson.unixMillis(ship.get("estimatedShipDate")));
        d.setDeliverBy(ConnectorJson.unixMillis(ship.get("estimatedDeliveryDate")));
        JsonNode addr = ship.path("postalAddress");
        d.setShipName(HttpJson.text(addr, "name"));
        d.setBuyerName(d.getShipName());
        d.setShipAddress(ConnectorJson.join(HttpJson.text(addr, "address1"), HttpJson.text(addr, "address2")));
        d.setShipCity(HttpJson.text(addr, "city"));
        d.setShipState(HttpJson.text(addr, "state"));
        d.setShipPostcode(HttpJson.text(addr, "postalCode"));
        d.setShipCountry(country(HttpJson.text(addr, "country")));
        String original = HttpJson.text(o, "originalCustomerOrderID");
        d.setNote("REPLACEMENT".equals(HttpJson.text(o, "orderType"))
                ? ConnectorJson.join(HttpJson.text(o, "customerOrderId"), "REPLACEMENT", original) : HttpJson.text(o, "customerOrderId"));
        List<String> lineStatuses = new ArrayList<>();
        for (JsonNode line : o.path("orderLines").path("orderLine")) {
            for (JsonNode st : line.path("orderLineStatuses").path("orderLineStatus")) {
                String s = HttpJson.text(st, "status");
                if (s != null) {
                    lineStatuses.add(s);
                }
            }
        }
        d.setStatus(status(lineStatuses));
        for (JsonNode line : o.path("orderLines").path("orderLine")) {
            JsonNode intent = line.path("intentToCancel");
            if (!intent.isMissingNode() && !intent.isNull() && !intent.asString().isBlank() && !"false".equalsIgnoreCase(intent.asString())) {
                d.setCancelRequested(true);
            }
        }
        for (JsonNode line : o.path("orderLines").path("orderLine")) {
            OrderDraft.Line l = new OrderDraft.Line();
            l.setPlatformLineId(HttpJson.text(line, "lineNumber"));
            l.setSellerSku(HttpJson.text(line.path("item"), "sku"));
            l.setTitle(HttpJson.text(line.path("item"), "productName"));
            BigDecimal qty = HttpJson.decimal(line, "orderLineQuantity", "amount");
            BigDecimal ordered = qty == null || qty.signum() <= 0 ? BigDecimal.ONE : qty;
            BigDecimal kept = d.getStatus() == EcomOrderStatus.CANCELLED ? ordered : ordered.subtract(cancelledQty(line, ordered));
            if (kept.signum() <= 0) {
                // 整行已取消，其他行仍要处理
                continue;
            }
            l.setQty(kept);
            BigDecimal product = null;
            BigDecimal shipping = null;
            BigDecimal tax = null;
            for (JsonNode ch : line.path("charges").path("charge")) {
                BigDecimal amount = HttpJson.decimal(ch, "chargeAmount", "amount");
                String type = HttpJson.text(ch, "chargeType");
                if ("PRODUCT".equals(type)) {
                    product = ConnectorJson.add(product, amount);
                } else if ("SHIPPING".equals(type)) {
                    shipping = ConnectorJson.add(shipping, amount);
                }
                tax = ConnectorJson.add(tax, HttpJson.decimal(ch, "tax", "taxAmount", "amount"));
                if (d.getCurrency() == null) {
                    d.setCurrency(HttpJson.text(ch.path("chargeAmount"), "currency"));
                }
            }
            product = share(product, kept, ordered);
            shipping = share(shipping, kept, ordered);
            tax = share(tax, kept, ordered);
            l.setAmount(product);
            l.setPrice(product == null ? BigDecimal.ZERO : product.divide(l.getQty(), 4, RoundingMode.HALF_UP));
            l.setShipping(shipping);
            l.setTax(tax);
            d.getLines().add(l);
        }
        if (d.getCurrency() == null) {
            d.setCurrency(store.getCurrency());
        }
        return d;
    }

    /** 订单行中已取消的件数（各状态的件数之和等于行数量时才扣减，避免行数量已经扣减过时重复扣） */
    private static BigDecimal cancelledQty(JsonNode line, BigDecimal ordered) {
        BigDecimal cancelled = BigDecimal.ZERO;
        BigDecimal all = BigDecimal.ZERO;
        for (JsonNode st : line.path("orderLineStatuses").path("orderLineStatus")) {
            BigDecimal q = HttpJson.decimal(st, "statusQuantity", "amount");
            if (q != null) {
                all = all.add(q);
                if ("Cancelled".equalsIgnoreCase(HttpJson.text(st, "status"))) {
                    cancelled = cancelled.add(q);
                }
            }
        }
        return all.compareTo(ordered) == 0 ? cancelled : BigDecimal.ZERO;
    }

    private static BigDecimal share(BigDecimal amount, BigDecimal qty, BigDecimal ordered) {
        return amount == null || qty.compareTo(ordered) == 0 ? amount : amount.multiply(qty).divide(ordered, 2, RoundingMode.HALF_UP);
    }

    /**
     * 订单状态按行状态汇总：全部 Cancelled → CANCELLED；其余行全部 Refund → REFUNDED；其余行都是 Shipped / Delivered / Refund → SHIPPED；
     * 还有 Created / Acknowledged（以及不认识的状态）→ UNSHIPPED
     */
    static EcomOrderStatus status(List<String> lineStatuses) {
        List<String> active = lineStatuses.stream().filter(s -> !"Cancelled".equalsIgnoreCase(s)).toList();
        if (active.isEmpty()) {
            return lineStatuses.isEmpty() ? EcomOrderStatus.UNSHIPPED : EcomOrderStatus.CANCELLED;
        }
        if (active.stream().allMatch("Refund"::equalsIgnoreCase)) {
            return EcomOrderStatus.REFUNDED;
        }
        return active.stream().allMatch(s -> "Shipped".equalsIgnoreCase(s) || "Delivered".equalsIgnoreCase(s) || "Refund".equalsIgnoreCase(s))
                ? EcomOrderStatus.SHIPPED : EcomOrderStatus.UNSHIPPED;
    }

    // ---------------------------------------------------------------- 发货

    /** 按订单行回传，支持一张订单分多个包裹部分发货 */
    @Override
    public boolean partialShipment() {
        return true;
    }

    @Override
    public ShipmentResult confirmShipment(ConnectorContext ctx, EcomOrder order, List<EcomOrderItem> items) {
        if (order.getFulfillment() == FulfillmentType.PLATFORM) {
            return ShipmentResult.skipped("WFS");
        }
        if (order.getTrackingNo() == null || order.getTrackingNo().isBlank()) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, "tracking number missing");
        }
        long shipTime = (order.getShipTime() == null ? LocalDateTime.now() : order.getShipTime())
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        Map<String, Object> carrierName = new LinkedHashMap<>();
        String carrier = order.getCarrier() == null ? "" : order.getCarrier().trim();
        String known = CARRIERS.stream().filter(k -> carrierKey(k).equals(carrierKey(carrier))).findFirst().orElse(null);
        carrierName.put(known != null ? "carrier" : "otherCarrier", known != null ? known : carrier.isEmpty() ? "Other" : carrier);
        String no = order.getPlatformOrderNo();
        String sellerOrderId = no.length() <= 30 ? no : no.substring(0, 30);
        List<Map<String, Object>> lines = new ArrayList<>();
        for (EcomOrderItem it : items) {
            if (it.getPlatformLineId() == null) {
                throw new BizException("ecom.error.connectorLineIdMissing", order.getPlatformOrderNo());
            }
            Map<String, Object> tracking = new LinkedHashMap<>();
            tracking.put("shipDateTime", shipTime);
            tracking.put("carrierName", carrierName);
            tracking.put("methodCode", "Standard");
            tracking.put("trackingNumber", order.getTrackingNo());
            if (known == null) {
                tracking.put("trackingURL", TRACKING_URL + ConnectorSigns.enc(order.getTrackingNo().trim()));
            }
            Map<String, Object> st = new LinkedHashMap<>();
            st.put("status", "Shipped");
            BigDecimal qty = it.getQty() == null || it.getQty().signum() <= 0 ? BigDecimal.ONE : it.getQty();
            st.put("statusQuantity", Map.of("unitOfMeasurement", "EACH", "amount", qty.stripTrailingZeros().toPlainString()));
            st.put("trackingInfo", tracking);
            Map<String, Object> line = new LinkedHashMap<>();
            line.put("lineNumber", it.getPlatformLineId());
            line.put("sellerOrderId", sellerOrderId);
            line.put("orderLineStatuses", Map.of("orderLineStatus", List.of(st)));
            lines.add(line);
        }
        Map<String, Object> body = Map.of("orderShipment", Map.of("orderLines", Map.of("orderLine", lines)));
        String url = ctx.baseUrl(INFO) + "/v3/orders/" + ConnectorSigns.enc(order.getPlatformOrderNo()) + "/shipping";
        try {
            exec(ctx, h -> HttpJson.postJson(url, h, body, PLATFORM));
        } catch (BizException e) {
            // 上次回传实际已成功（超时后重试）时接口会拒绝：查询订单，该运单号已在这些行上就不算失败
            if (retryLater(e) || !alreadyShipped(ctx, order, items)) {
                throw e;
            }
            return ShipmentResult.skipped("already shipped with tracking number " + order.getTrackingNo());
        }
        return ShipmentResult.confirmed(order.getTrackingNo(), order.getCarrier());
    }

    private static String carrierKey(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    /** 授权、限流、平台故障、网络错误（整个店铺都会失败，与某一单、某个 SKU 无关） */
    private static boolean retryLater(BizException e) {
        return e instanceof ConnectorHttpException h ? h.statusCode() == 401 || h.statusCode() == 403 || h.statusCode() == 429 || h.statusCode() >= 500
                : "ecom.error.connectorIoError".equals(e.getMessageKey()) || "ecom.error.connectorAuthFailed".equals(e.getMessageKey());
    }

    private boolean alreadyShipped(ConnectorContext ctx, EcomOrder order, List<EcomOrderItem> items) {
        String url = ctx.baseUrl(INFO) + "/v3/orders/" + ConnectorSigns.enc(order.getPlatformOrderNo());
        JsonNode resp;
        try {
            resp = exec(ctx, h -> HttpJson.get(url, h, PLATFORM));
        } catch (BizException e) {
            return false;
        }
        Set<String> shipped = new HashSet<>();
        for (JsonNode line : resp.path("order").path("orderLines").path("orderLine")) {
            for (JsonNode st : line.path("orderLineStatuses").path("orderLineStatus")) {
                if (order.getTrackingNo().trim().equalsIgnoreCase(HttpJson.text(st.path("trackingInfo"), "trackingNumber"))) {
                    shipped.add(HttpJson.text(line, "lineNumber"));
                }
            }
        }
        return items.stream().allMatch(it -> shipped.contains(it.getPlatformLineId()));
    }

    // ---------------------------------------------------------------- 库存与商品

    /** 逐个 SKU 回传：某个 SKU 出错时继续回传其他的，最后汇总报错；授权、限流、网络错误时停止 */
    @Override
    public void pushInventory(ConnectorContext ctx, List<InventoryUpdate> updates) {
        String base = ctx.baseUrl(INFO);
        String shipNode = ctx.credentials().get("shipNode");
        List<String> failed = new ArrayList<>();
        for (InventoryUpdate u : updates) {
            int qty = u.intQty();
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("sku", u.sellerSku());
            body.put("quantity", Map.of("unit", "EACH", "amount", qty));
            String url = base + "/v3/inventory?sku=" + ConnectorSigns.enc(u.sellerSku()).replace("+", "%20")
                    + (shipNode == null ? "" : "&shipNode=" + ConnectorSigns.enc(shipNode));
            try {
                exec(ctx, h -> HttpJson.putJson(url, h, body, PLATFORM));
            } catch (BizException e) {
                if (retryLater(e)) {
                    throw e;
                }
                failed.add(u.sellerSku() + ": " + (e instanceof ConnectorHttpException h ? h.bodySummary() : e.getMessage()));
            }
        }
        if (!failed.isEmpty()) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(String.join("; ", failed)));
        }
    }

    @Override
    public List<ListingDraft> fetchListings(ConnectorContext ctx) {
        String base = ctx.baseUrl(INFO);
        List<ListingDraft> list = new ArrayList<>();
        String cursor = "*";
        for (int page = 0; ; page++) {
            if (page >= MAX_ITEM_PAGES) {
                ConnectorJson.warnPageLimit(PLATFORM, "items", MAX_ITEM_PAGES);
                break;
            }
            String url = base + "/v3/items?limit=" + ITEM_LIMIT + "&nextCursor=" + ConnectorSigns.enc(cursor);
            JsonNode resp = exec(ctx, h -> HttpJson.get(url, h, PLATFORM));
            JsonNode items = resp.path("ItemResponse");
            for (JsonNode it : items) {
                list.add(new ListingDraft(HttpJson.text(it, "sku"), HttpJson.text(it, "wpid"), null, HttpJson.text(it, "productName"),
                        null, HttpJson.decimal(it, "price", "amount"), HttpJson.text(it.path("price"), "currency"), null,
                        null, listingStatus(HttpJson.text(it, "publishedStatus"), HttpJson.text(it, "lifecycleStatus")), null, null));
            }
            int total = resp.path("totalItems").asInt(0);
            cursor = HttpJson.text(resp, "nextCursor");
            // 游标在各页之间可能不变，按累计条数判断是否取完
            if (items.isEmpty() || cursor == null || cursor.isBlank() || total > 0 && list.size() >= total) {
                break;
            }
        }
        return list;
    }

    /** RETIRED → DELETED；ARCHIVED → INACTIVE；PUBLISHED → ACTIVE；UNPUBLISHED → INACTIVE；STAGE / IN_PROGRESS / SYSTEM_PROBLEM → INCOMPLETE */
    static String listingStatus(String published, String lifecycle) {
        if ("RETIRED".equals(lifecycle)) {
            return ListingStatus.DELETED.name();
        }
        if ("ARCHIVED".equals(lifecycle)) {
            return ListingStatus.INACTIVE.name();
        }
        if (published == null) {
            return null;
        }
        return switch (published) {
            case "PUBLISHED" -> ListingStatus.ACTIVE.name();
            case "UNPUBLISHED" -> ListingStatus.INACTIVE.name();
            case "STAGE", "IN_PROGRESS", "SYSTEM_PROBLEM", "READY_TO_PUBLISH" -> ListingStatus.INCOMPLETE.name();
            default -> null;
        };
    }

    // ---------------------------------------------------------------- 工具

    private static String country(String c) {
        if (c == null) {
            return null;
        }
        return "USA".equalsIgnoreCase(c) ? "US" : c.toUpperCase(Locale.ROOT);
    }
}
