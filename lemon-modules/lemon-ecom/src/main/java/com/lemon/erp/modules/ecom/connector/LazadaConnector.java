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
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Lazada Open Platform（https://open.lazada.com/apps/doc/doc）。
 * <p>
 * 授权（OAuth）：店铺填写 appKey、appSecret、region（SG / MY / TH / PH / VN / ID，决定业务接口地址，如 https://api.lazada.sg/rest），
 * 可选 shippingAllocateType（发货打包的分配方式，本地店铺 TFS、跨境店铺 NTFS，默认 TFS）。
 * 授权页 https://auth.lazada.com/oauth/authorize，回调带 code 与 state，由 https://auth.lazada.com/rest/auth/token/create 换取令牌，
 * 写入 accessToken、refreshToken、expiresAt（access_token 过期时间，Unix 秒）、refreshExpiresAt、country、sellerId、account；
 * 没有填写 region 时按授权返回的国家（跨境账号取 country_user_info 第一个国家）补上。过期前 10 分钟用 /auth/token/refresh 刷新
 * （refresh_token 一并更换，同一进程内并发刷新由 {@link TokenRefresher} 串行）。填写的 region 不在授权的国家中时报错。
 * <p>
 * 签名：系统参数 app_key、timestamp（毫秒）、sign_method=sha256、access_token 与业务参数一起按参数名排序，
 * 原文 = API 路径 + k1v1k2v2…，HMAC-SHA256(appSecret) 大写十六进制；GET 放查询串，POST 用表单。
 * <p>
 * 地址：店铺填写了自定义地址时，业务接口、令牌接口（{自定义地址}/auth/token/create）和授权页（{自定义地址}/oauth/authorize）都指向它；
 * Lazada 没有公开沙箱，联调用测试店铺（正式环境）。
 * <p>
 * 编码约定：在线商品 platformItemId 为 SkuId、parentItemId 为 item_id；订单明细没有父 ID 字段，平台商品 ID 仍为 {@code "itemId:skuId"}；
 * 回传库存按 parentItemId（ItemId）+ platformItemId（SkuId），兼容旧编码 {@code "itemId:skuId"}。订单行 ID 为 order_item_id；
 * Lazada 订单明细每行是一件商品（数量 1），同一 SKU 买多件会有多行。卖家 SKU 取 sku（SellerSku），为空取 shop_sku，仍为空取平台商品 ID。
 * 金额：单价 / 商品金额取 item_price，运费 shipping_amount（已扣运费折扣），折扣取卖家承担的 voucher_seller；币种取明细的 currency，缺少时按站点。
 * 价格含税，tax_amount 是其中的税额而不是另加的（平台公式：买家实付 = price − voucher + shipping_fee），不写入订单税额，否则合计会多算一次税。
 * 平台承担的 voucher_platform 不从合计中扣除（由平台补给卖家）。
 * 订单状态由各行状态汇总：任一行待付款为待付款，否则任一行待处理为待发货，其次已发货、已退货、已取消；待发货但买家申请取消等待处理的
 * （need_cancel_confirm / is_cancel_pending）按待付款处理，禁止出库但不关闭订单。部分行已取消时，取消的行不写入订单。
 * <p>
 * 订单分页：offset 最大 5000，且期间有订单更新时会错位；按更新时间升序，每页取完后用最后一张订单的更新时间作为下一页的 update_after
 * （同一秒的订单超过一页时才用 offset），重复的订单按订单号去重。
 * <p>
 * 发货：Lazada 只能使用平台分配的物流，开放接口不能写入 ERP 的运单号；回传发货按「打包 /order/fulfill/pack → 通知揽收 /order/package/rts」两步，
 * 返回 {@link ShipmentResultStatus#PLATFORM_MANAGED}，带回打包结果 / 订单行中的平台运单号（tracking_number / tracking_code）与承运商
 * （shipment_provider），由框架写入订单与包裹；订单行都已通知揽收 / 已发货时直接带回运单号。打包前先查 /order/shipment/providers/get：
 * shipping_allocate_type 以平台返回为准（授权信息填写了的优先），platform_default = 0（跨境店铺要自己选择中转仓）时按订单承运商匹配 provider_code，
 * 只有一个可选时直接使用。自配送（Seller Own Fleet）店铺的妥投回传、平台面单（/order/package/document/get）未实现。
 * <p>
 * 库存：用 /product/stock/sellable/update 更新可售数量；/product/price_quantity/update 的 Quantity 是总库存（含未付款锁定与待发货占用），
 * ERP 的可售数已经扣掉待发货订单，用它会重复扣减。多仓店铺更新在线商品记录的仓库（warehouseCode）。
 * <p>
 * 说明：按开放平台公开文档实现，尚未用真实店铺联调。需要真实账号联调确认：
 * <ul>
 *   <li>跨境店铺打包时 provider_code 的取值与默认中转仓</li>
 *   <li>stock/sellable/update 的 XML 中只填 SellerSku（没有 ItemId / SkuId）时是否能更新</li>
 *   <li>没有时区的时间（按服务器时区解析）是否出现</li>
 *   <li>voucher_seller 是否已包含卖家承担的 Lazada Bonus（voucher_seller_lpi）；跨境低价商品的消费税（如新加坡 GST）是否也含在 item_price 中</li>
 *   <li>官方仓发货（FBL）与自发货混在一张订单时框架只有一种配送方式：按自发货处理</li>
 * </ul>
 */
@Component
public class LazadaConnector implements ChannelConnector {

    static final String PLATFORM = "Lazada";
    static final String AUTH_BASE = "https://auth.lazada.com/rest";
    static final String AUTHORIZE_URL = "https://auth.lazada.com/oauth/authorize";
    static final Map<String, String> ENDPOINTS = Map.of(
            "SG", "https://api.lazada.sg/rest",
            "MY", "https://api.lazada.com.my/rest",
            "TH", "https://api.lazada.co.th/rest",
            "PH", "https://api.lazada.com.ph/rest",
            "VN", "https://api.lazada.vn/rest",
            "ID", "https://api.lazada.co.id/rest");
    private static final Map<String, String> CURRENCIES = Map.of(
            "SG", "SGD", "MY", "MYR", "TH", "THB", "PH", "PHP", "VN", "VND", "ID", "IDR");
    static final long REFRESH_AHEAD_SECONDS = 600;
    static final int ORDER_PAGE_SIZE = 100;
    static final int ITEMS_BATCH = 50;
    static final int PRODUCT_PAGE_SIZE = 50;
    /** 库存每次最多 50 个 SKU，平台建议 20 个 */
    static final int STOCK_BATCH = 20;
    static final int RTS_BATCH = 20;
    static final int MAX_OFFSET = 5000;
    static final int MAX_PAGES = 200;
    private static final DateTimeFormatter LAZADA_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss Z");
    private static final DateTimeFormatter LAZADA_TIME_NO_ZONE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String OWN_WAREHOUSE = "Own Warehouse";
    private static final Set<String> PACKABLE = Set.of("pending", "repacked");
    private static final String PACKED = "packed";
    /** 限流错误码：901 为接口请求过于频繁，ApiCallLimit / SellerCallLimit 为网关限流 */
    private static final Set<String> THROTTLED = Set.of("901", "ApiCallLimit", "SellerCallLimit");
    private static final Set<String> CANCELED = Set.of("canceled", "cancelled");
    /** 已通知揽收或之后的行状态：不再打包，只带回运单号 */
    private static final Set<String> SHIPPED_OR_LATER = Set.of("ready_to_ship", "ready_to_ship_pending", "shipping", "shipped", "delivered");

    private static final ConnectorInfo INFO = new ConnectorInfo(EcomPlatform.LAZADA, AuthType.OAUTH, List.of(
            CredentialField.text("appKey", "ecom.label.cred.appKey", true),
            CredentialField.secret("appSecret", "ecom.label.cred.appSecret"),
            CredentialField.text("region", "ecom.label.cred.lazada.region", true),
            CredentialField.text("shippingAllocateType", "ecom.label.cred.lazada.shippingAllocateType", false),
            CredentialField.token("accessToken", "ecom.label.cred.accessToken"),
            CredentialField.token("refreshToken", "ecom.label.cred.refreshToken"),
            CredentialField.oauthInfo("sellerId", "ecom.label.cred.lazada.sellerId"),
            CredentialField.cached("expiresAt", false),
            CredentialField.cached("refreshExpiresAt", false),
            CredentialField.cached("country", false),
            CredentialField.cached("account", false)),
            ENDPOINTS.get("SG"), null,
            EnumSet.of(ConnectorCapability.ORDERS, ConnectorCapability.SHIP_CONFIRM, ConnectorCapability.INVENTORY_PUSH,
                    ConnectorCapability.LISTINGS),
            "https://open.lazada.com/apps/doc/doc").withRedirectNote("ecom.text.connector.redirect.lazada");

    @Override
    public ConnectorInfo info() {
        return INFO;
    }

    // ---------------------------------------------------------------- 签名

    /** HMAC-SHA256(appSecret, apiPath + k1v1k2v2…) 大写十六进制（params 不含 sign） */
    static String sign(String appSecret, String apiPath, Map<String, String> params) {
        return ConnectorSigns.hmacSha256Hex(appSecret, apiPath + ConnectorSigns.concatSorted(new TreeMap<>(params))).toUpperCase();
    }

    private static TreeMap<String, String> signed(StoreCredentials c, String apiPath, Map<String, String> business, boolean withToken) {
        TreeMap<String, String> p = new TreeMap<>(business);
        p.put("app_key", c.require("appKey"));
        p.put("timestamp", String.valueOf(System.currentTimeMillis()));
        p.put("sign_method", "sha256");
        if (withToken) {
            p.put("access_token", c.require("accessToken"));
        }
        p.put("sign", sign(c.require("appSecret"), apiPath, p));
        return p;
    }

    // ---------------------------------------------------------------- 地址

    static String apiBase(ConnectorContext ctx) {
        if (ctx.baseUrlOverride() != null) {
            return ctx.baseUrlOverride();
        }
        String region = region(ctx.credentials());
        String url = region == null ? null : ENDPOINTS.get(region);
        if (url == null) {
            throw new BizException("ecom.error.connectorRegionUnsupported", PLATFORM, String.valueOf(region), String.join(" / ", ENDPOINTS.keySet()));
        }
        return url;
    }

    private static String authBase(ConnectorContext ctx) {
        return ctx.baseUrlOverride() != null ? ctx.baseUrlOverride() : AUTH_BASE;
    }

    private static String region(StoreCredentials c) {
        String r = c.get("region");
        return r == null ? null : r.toUpperCase();
    }

    // ---------------------------------------------------------------- 授权

    @Override
    public String authorizeUrl(ConnectorContext ctx, String redirectUri, String state) {
        String page = ctx.baseUrlOverride() != null ? ctx.baseUrlOverride() + "/oauth/authorize" : AUTHORIZE_URL;
        Map<String, String> q = new LinkedHashMap<>();
        q.put("response_type", "code");
        q.put("force_auth", "true");
        q.put("redirect_uri", redirectUri);
        q.put("client_id", ctx.credentials().require("appKey"));
        q.put("state", state);
        return page + "?" + ConnectorSigns.query(q);
    }

    @Override
    public OAuthResult exchangeCode(ConnectorContext ctx, Map<String, String> params, String redirectUri) {
        String code = params.get("code");
        if (code == null || code.isBlank()) {
            throw new BizException("ecom.error.connectorAuthFailed", PLATFORM, "code missing");
        }
        JsonNode resp = authCall(ctx, "/auth/token/create", Map.of("code", code));
        Map<String, String> creds = tokenFields(resp);
        String region = region(ctx.credentials());
        String country = HttpJson.text(resp, "country");
        JsonNode chosen = null;
        List<String> countries = new ArrayList<>();
        for (JsonNode u : resp.has("country_user_info") ? resp.path("country_user_info") : resp.path("country_user_info_list")) {
            String uc = HttpJson.text(u, "country");
            countries.add(uc);
            if (region == null ? chosen == null : region.equalsIgnoreCase(uc)) {
                chosen = u;
            }
        }
        if (chosen == null && !countries.isEmpty()) {
            throw new BizException("ecom.error.connectorAuthFailed", PLATFORM, "region " + region + " is not authorized, authorized: "
                    + String.join(", ", countries));
        }
        if (chosen != null) {
            country = HttpJson.text(chosen, "country");
        }
        String sellerId = chosen == null ? null : HttpJson.text(chosen, "seller_id");
        if (country != null) {
            creds.put("country", country);
            if (region == null && ENDPOINTS.containsKey(country.toUpperCase())) {
                creds.put("region", country.toUpperCase());
            }
        }
        if (sellerId != null) {
            creds.put("sellerId", sellerId);
        }
        String account = HttpJson.text(resp, "account");
        if (account != null) {
            creds.put("account", account);
        }
        return new OAuthResult(creds, sellerId);
    }

    @Override
    public void ensureToken(ConnectorContext ctx) {
        TokenRefresher.refresh(ctx, authBase(ctx), () -> tokenValid(ctx.credentials()),
                () -> tokenFields(authCall(ctx, "/auth/token/refresh", Map.of("refresh_token", ctx.credentials().require("refreshToken")))));
    }

    private static boolean tokenValid(StoreCredentials c) {
        return c.get("accessToken") != null
                && ConnectorJson.parseLong(c.get("expiresAt"), 0) - REFRESH_AHEAD_SECONDS > Instant.now().getEpochSecond();
    }

    private static JsonNode authCall(ConnectorContext ctx, String path, Map<String, String> business) {
        TreeMap<String, String> p = signed(ctx.credentials(), path, business, false);
        JsonNode resp = HttpJson.postForm(authBase(ctx) + path, Map.of(), ConnectorSigns.query(p), PLATFORM);
        if (!isOk(resp) || HttpJson.text(resp, "access_token") == null) {
            throw new BizException("ecom.error.connectorAuthFailed", PLATFORM, errorSummary(resp));
        }
        return resp;
    }

    private static Map<String, String> tokenFields(JsonNode resp) {
        long now = Instant.now().getEpochSecond();
        Map<String, String> m = new LinkedHashMap<>();
        m.put("accessToken", HttpJson.text(resp, "access_token"));
        String refresh = HttpJson.text(resp, "refresh_token");
        if (refresh != null) {
            m.put("refreshToken", refresh);
        }
        m.put("expiresAt", String.valueOf(now + resp.path("expires_in").asLong(0)));
        if (resp.has("refresh_expires_in")) {
            m.put("refreshExpiresAt", String.valueOf(now + resp.path("refresh_expires_in").asLong(0)));
        }
        return m;
    }

    // ---------------------------------------------------------------- 订单

    @Override
    public List<OrderDraft> fetchOrders(ConnectorContext ctx, LocalDateTime since) {
        ensureToken(ctx);
        String base = apiBase(ctx);
        StoreCredentials c = ctx.credentials();
        LocalDateTime after = (since == null ? LocalDateTime.now().minusDays(3) : since).withNano(0);
        int offset = 0;
        // 续拉位置：更新时间起点（服务器时区）|同一起点内的偏移量
        if (ctx.orderCursor() != null && ctx.orderCursor().indexOf('|') > 0) {
            int i = ctx.orderCursor().indexOf('|');
            after = LocalDateTime.parse(ctx.orderCursor().substring(0, i));
            offset = (int) ConnectorJson.parseLong(ctx.orderCursor().substring(i + 1), 0);
        }
        Map<String, JsonNode> orders = new LinkedHashMap<>();
        for (int page = 0; ; page++) {
            if (page >= MAX_PAGES || offset > MAX_OFFSET) {
                ConnectorJson.warnPageLimit(PLATFORM, "orders", MAX_PAGES);
                ctx.continueOrdersAt(after + "|" + Math.min(offset, MAX_OFFSET));
                break;
            }
            Map<String, String> q = new LinkedHashMap<>();
            q.put("update_after", after.atZone(ZoneId.systemDefault()).toOffsetDateTime().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME));
            q.put("sort_by", "updated_at");
            q.put("sort_direction", "ASC");
            q.put("offset", String.valueOf(offset));
            q.put("limit", String.valueOf(ORDER_PAGE_SIZE));
            JsonNode list = get(base, c, "/orders/get", q).path("data").path("orders");
            LocalDateTime last = null;
            for (JsonNode o : list) {
                orders.put(HttpJson.text(o, "order_id"), o);
                last = time(HttpJson.text(o, "updated_at"));
            }
            if (list.size() < ORDER_PAGE_SIZE) {
                break;
            }
            if (last != null && last.withNano(0).isAfter(after)) {
                after = last.withNano(0);
                offset = 0;
            } else {
                offset += list.size();
            }
        }
        Map<String, List<JsonNode>> itemsByOrder = new LinkedHashMap<>();
        List<String> ids = new ArrayList<>(orders.keySet());
        for (int i = 0; i < ids.size(); i += ITEMS_BATCH) {
            List<String> batch = ids.subList(i, Math.min(i + ITEMS_BATCH, ids.size()));
            JsonNode data = get(base, c, "/orders/items/get", Map.of("order_ids", "[" + String.join(",", batch) + "]")).path("data");
            for (JsonNode o : data) {
                List<JsonNode> items = itemsByOrder.computeIfAbsent(HttpJson.text(o, "order_id"), k -> new ArrayList<>());
                o.path("order_items").forEach(items::add);
            }
        }
        String region = region(c);
        List<OrderDraft> drafts = new ArrayList<>();
        orders.forEach((id, o) -> drafts.add(toDraft(ctx.store(), region, o, itemsByOrder.getOrDefault(id, List.of()))));
        return drafts;
    }

    static OrderDraft toDraft(EcomStore store, String region, JsonNode o, List<JsonNode> items) {
        OrderDraft d = new OrderDraft();
        d.setStoreId(store.getId());
        d.setPlatformOrderNo(HttpJson.text(o, "order_id"));
        d.setOrderTime(time(HttpJson.text(o, "created_at")));
        List<String> statuses = new ArrayList<>();
        o.path("statuses").forEach(s -> statuses.add(s.asString()));
        if (statuses.isEmpty()) {
            items.forEach(it -> statuses.add(HttpJson.text(it, "status")));
        }
        EcomOrderStatus status = orderStatus(statuses);
        boolean cancelPending = flag(o, "need_cancel_confirm") || flag(o, "is_cancel_pending");
        for (JsonNode it : items) {
            cancelPending |= itemStatus(HttpJson.text(it, "status")) == EcomOrderStatus.UNSHIPPED
                    && (flag(it, "need_cancel_confirm") || flag(it, "is_cancel_pending"));
        }
        // 买家申请取消、等待处理：不能发货，但取消可能被拒绝，不当作已取消
        d.setStatus(status == EcomOrderStatus.UNSHIPPED && cancelPending ? EcomOrderStatus.PENDING : status);
        d.setCancelRequested(status == EcomOrderStatus.UNSHIPPED && cancelPending);
        d.setBuyerName(ConnectorJson.join(HttpJson.text(o, "customer_first_name"), HttpJson.text(o, "customer_last_name")));
        d.setNote(ConnectorJson.firstNonBlank(HttpJson.text(o, "buyer_note"), HttpJson.text(o, "remarks")));
        JsonNode addr = o.path("address_shipping");
        d.setShipName(ConnectorJson.join(HttpJson.text(addr, "first_name"), HttpJson.text(addr, "last_name")));
        d.setShipPhone(HttpJson.text(addr, "phone"));
        d.setShipCountry(region != null ? region : HttpJson.text(addr, "country"));
        d.setShipState(HttpJson.text(addr, "address3"));
        d.setShipCity(ConnectorJson.firstNonBlank(HttpJson.text(addr, "address4"), HttpJson.text(addr, "city")));
        d.setShipPostcode(HttpJson.text(addr, "post_code"));
        d.setShipAddress(ConnectorJson.join(HttpJson.text(addr, "address1"), HttpJson.text(addr, "address2"), HttpJson.text(addr, "address5")));
        // 部分行已取消时只写入其余的行；整单取消时保留全部
        List<JsonNode> active = status == EcomOrderStatus.CANCELLED ? items
                : items.stream().filter(it -> !CANCELED.contains(String.valueOf(HttpJson.text(it, "status")).toLowerCase())).toList();
        boolean platform = !active.isEmpty();
        String currency = null;
        for (JsonNode it : active) {
            d.getLines().add(toLine(it));
            platform &= OWN_WAREHOUSE.equalsIgnoreCase(HttpJson.text(it, "shipping_type")) || flag(it, "is_fbl");
            if (d.getPaidTime() == null) {
                d.setPaidTime(ConnectorJson.unixAuto(it.path("payment_time")));
            }
            if (currency == null) {
                currency = HttpJson.text(it, "currency");
            }
            if (d.getShipBy() == null) {
                LocalDateTime promised = time(HttpJson.text(it, "promised_shipping_time"));
                d.setShipBy(promised != null ? promised : time(HttpJson.text(it, "sla_time_stamp")));
            }
        }
        d.setFulfillment(platform ? FulfillmentType.PLATFORM : FulfillmentType.SELLER);
        d.setCurrency(currency != null ? currency : region == null ? null : CURRENCIES.get(region));
        return d;
    }

    /** 平台的开关字段：true / "true" / 1 / "1" */
    private static boolean flag(JsonNode node, String field) {
        String v = HttpJson.text(node, field);
        return "1".equals(v) || "true".equalsIgnoreCase(v);
    }

    private static OrderDraft.Line toLine(JsonNode it) {
        OrderDraft.Line l = new OrderDraft.Line();
        l.setPlatformLineId(HttpJson.text(it, "order_item_id"));
        String productId = HttpJson.text(it, "product_id");
        String skuId = HttpJson.text(it, "sku_id");
        l.setPlatformItemId(productId == null ? skuId : skuId == null ? productId : productId + ":" + skuId);
        l.setSellerSku(ConnectorJson.firstNonBlank(HttpJson.text(it, "sku"), HttpJson.text(it, "shop_sku"), l.getPlatformItemId()));
        l.setTitle(ConnectorJson.join(HttpJson.text(it, "name"), HttpJson.text(it, "variation")));
        l.setQty(BigDecimal.ONE);
        BigDecimal price = ConnectorJson.decimal(it, "item_price");
        if (price == null) {
            price = ConnectorJson.decimal(it, "paid_price");
        }
        l.setPrice(price);
        l.setAmount(price);
        l.setShipping(ConnectorJson.decimal(it, "shipping_amount"));
        BigDecimal voucher = ConnectorJson.decimal(it, "voucher_seller");
        l.setDiscount(voucher != null && voucher.signum() > 0 ? voucher : null);
        return l;
    }

    /** 单行状态 */
    static EcomOrderStatus itemStatus(String s) {
        if (s == null) {
            return EcomOrderStatus.UNSHIPPED;
        }
        String v = s.toLowerCase();
        if (v.startsWith("return")) {
            return EcomOrderStatus.REFUNDED;
        }
        return switch (v) {
            case "unpaid" -> EcomOrderStatus.PENDING;
            case "shipping", "shipped", "delivered", "confirmed" -> EcomOrderStatus.SHIPPED;
            case "canceled", "cancelled", "failed", "failed_delivery", "shipped_back", "shipped_back_success",
                 "lost", "lost_by_3pl", "damaged_by_3pl" -> EcomOrderStatus.CANCELLED;
            // pending、packed、repacked、topack、toship、ready_to_ship、ready_to_ship_pending 等
            default -> EcomOrderStatus.UNSHIPPED;
        };
    }

    /** 多行状态汇总：待付款 &gt; 待发货 &gt; 已发货 &gt; 已退款 &gt; 已取消 */
    static EcomOrderStatus orderStatus(List<String> statuses) {
        Set<EcomOrderStatus> set = new HashSet<>();
        statuses.forEach(s -> set.add(itemStatus(s)));
        for (EcomOrderStatus s : List.of(EcomOrderStatus.PENDING, EcomOrderStatus.UNSHIPPED, EcomOrderStatus.SHIPPED,
                EcomOrderStatus.REFUNDED, EcomOrderStatus.CANCELLED)) {
            if (set.contains(s)) {
                return s;
            }
        }
        return EcomOrderStatus.UNSHIPPED;
    }

    // ---------------------------------------------------------------- 发货

    /**
     * 打包（pending / repacked 的行）后通知揽收（含已打包的包裹）；ERP 的运单号不会写到平台（Lazada 由平台分配物流单号），
     * 返回平台物流托管与平台运单号。明细有订单行 ID 时只处理这些行，否则处理整单；这些行都已通知揽收 / 已发货时只带回运单号
     */
    @Override
    public ShipmentResult confirmShipment(ConnectorContext ctx, EcomOrder order, List<EcomOrderItem> items) {
        ensureToken(ctx);
        String base = apiBase(ctx);
        StoreCredentials c = ctx.credentials();
        Set<String> wanted = new HashSet<>();
        for (EcomOrderItem it : items) {
            if (it.getPlatformLineId() != null) {
                wanted.add(it.getPlatformLineId());
            }
        }
        JsonNode remote = get(base, c, "/order/items/get", Map.of("order_id", order.getPlatformOrderNo())).path("data");
        List<Object> toPack = new ArrayList<>();
        Set<String> packages = new LinkedHashSet<>();
        Tracking tracking = new Tracking();
        boolean alreadyShipped = false;
        for (JsonNode it : remote) {
            String id = HttpJson.text(it, "order_item_id");
            if (id == null || (!wanted.isEmpty() && !wanted.contains(id))) {
                continue;
            }
            String status = HttpJson.text(it, "status");
            String st = status == null ? "" : status.toLowerCase();
            if (PACKABLE.contains(st)) {
                toPack.add(idValue(id));
            } else if (PACKED.equals(st) && HttpJson.text(it, "package_id") != null) {
                packages.add(HttpJson.text(it, "package_id"));
                tracking.collect(it);
            } else if (SHIPPED_OR_LATER.contains(st)) {
                alreadyShipped = true;
                tracking.collect(it);
            }
        }
        if (!toPack.isEmpty()) {
            Map<String, Object> req = new LinkedHashMap<>();
            req.put("pack_order_list", List.of(Map.of("order_id", idValue(order.getPlatformOrderNo()), "order_item_list", toPack)));
            req.put("delivery_type", "dropship");
            allocation(base, c, order, toPack, req);
            JsonNode resp = post(base, c, "/order/fulfill/pack", Map.of("packReq", HttpJson.MAPPER.writeValueAsString(req)));
            collectPackages(resp.path("result"), packages, tracking);
        }
        if (packages.isEmpty()) {
            if (alreadyShipped) {
                return ShipmentResult.platformManaged(tracking.number, tracking.provider);
            }
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, "no pending / packed items in order " + order.getPlatformOrderNo());
        }
        List<Map<String, String>> list = packages.stream().map(p -> Map.of("package_id", p)).toList();
        for (int i = 0; i < list.size(); i += RTS_BATCH) {
            Map<String, Object> req = Map.of("packages", list.subList(i, Math.min(i + RTS_BATCH, list.size())));
            JsonNode resp = post(base, c, "/order/package/rts", Map.of("readyToShipReq", HttpJson.MAPPER.writeValueAsString(req)));
            collectPackages(resp.path("result"), new LinkedHashSet<>(), tracking);
        }
        return ShipmentResult.platformManaged(tracking.number, tracking.provider);
    }

    /** 打包的分配方式与中转仓：以平台返回的为准，授权信息填写了分配方式的优先 */
    private static void allocation(String base, StoreCredentials c, EcomOrder order, List<Object> itemIds, Map<String, Object> req) {
        String json = HttpJson.MAPPER.writeValueAsString(Map.of("orders",
                List.of(Map.of("order_id", idValue(order.getPlatformOrderNo()), "order_item_ids", itemIds))));
        JsonNode result = post(base, c, "/order/shipment/providers/get", Map.of("getShipmentProvidersReq", json)).path("result");
        if (result.has("success") && !result.path("success").asBoolean(false)) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(result.toString()));
        }
        JsonNode data = result.path("data");
        String type = ConnectorJson.firstNonBlank(c.get("shippingAllocateType"), HttpJson.text(data, "shipping_allocate_type"), "TFS");
        req.put("shipping_allocate_type", type.toUpperCase());
        JsonNode providers = data.path("shipment_providers");
        if (!"0".equals(HttpJson.text(data, "platform_default")) || providers.isEmpty()) {
            return;
        }
        String carrier = order.getCarrier() == null ? "" : order.getCarrier().trim();
        String code = null;
        List<String> names = new ArrayList<>();
        for (JsonNode p : providers) {
            String name = HttpJson.text(p, "name");
            String providerCode = HttpJson.text(p, "provider_code");
            names.add(name);
            if (providers.size() == 1 || carrier.equalsIgnoreCase(name) || carrier.equalsIgnoreCase(providerCode)) {
                code = providerCode;
            }
        }
        if (code == null) {
            throw new BizException("ecom.error.connectorShippingProviderNotFound", PLATFORM, carrier, String.join(", ", names));
        }
        req.put("shipment_provider_code", code);
    }

    /** 平台分配的运单号与承运商（打包结果、订单行中的第一个） */
    private static final class Tracking {
        String number;
        String provider;

        void collect(JsonNode node) {
            if (number == null) {
                number = ConnectorJson.firstNonBlank(HttpJson.text(node, "tracking_number"), HttpJson.text(node, "tracking_code"));
            }
            if (provider == null) {
                provider = ConnectorJson.firstNonBlank(HttpJson.text(node, "shipment_provider"));
            }
        }
    }

    /** 检查 result.success 与每个包裹 / 行的 item_err_code，收集 package_id 与运单号 */
    private static void collectPackages(JsonNode result, Set<String> packages, Tracking tracking) {
        if (result.has("success") && !result.path("success").asBoolean(false)) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(result.toString()));
        }
        walk(result.path("data"), packages, tracking);
    }

    private static void walk(JsonNode node, Set<String> packages, Tracking tracking) {
        if (node.isArray()) {
            node.forEach(n -> walk(n, packages, tracking));
        } else if (node.isObject()) {
            if (node.has("item_err_code") && !"0".equals(node.path("item_err_code").asString())) {
                throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(node.toString()));
            }
            String pkg = HttpJson.text(node, "package_id");
            if (pkg != null && !pkg.isBlank()) {
                packages.add(pkg);
            }
            tracking.collect(node);
            node.properties().forEach(e -> {
                if (e.getValue().isContainer()) {
                    walk(e.getValue(), packages, tracking);
                }
            });
        }
    }

    // ---------------------------------------------------------------- 库存

    /**
     * /product/stock/sellable/update，XML payload；没有平台商品 ID 时只按 SellerSku 更新。
     * 一批中有 SKU 被拒绝时整批失败，改为逐个更新，其余 SKU 不受影响，最后一并报错
     */
    @Override
    public void pushInventory(ConnectorContext ctx, List<InventoryUpdate> updates) {
        ensureToken(ctx);
        String base = apiBase(ctx);
        PushErrors errors = new PushErrors(PLATFORM);
        for (int i = 0; i < updates.size(); i += STOCK_BATCH) {
            List<InventoryUpdate> batch = updates.subList(i, Math.min(i + STOCK_BATCH, updates.size()));
            PushErrors batchErrors = batch.size() == 1 ? errors : new PushErrors(PLATFORM);
            if (!batchErrors.run(batch.get(0).sellerSku(), () -> updateStock(base, ctx, batch)) && batch.size() > 1) {
                batch.forEach(u -> errors.run(u.sellerSku(), () -> updateStock(base, ctx, List.of(u))));
            }
        }
        errors.throwIfAny();
    }

    private static void updateStock(String base, ConnectorContext ctx, List<InventoryUpdate> updates) {
        post(base, ctx.credentials(), "/product/stock/sellable/update", Map.of("payload", stockPayload(updates)));
    }

    static String stockPayload(List<InventoryUpdate> updates) {
        StringBuilder sb = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?><Request><Product><Skus>");
        for (InventoryUpdate u : updates) {
            sb.append("<Sku>");
            String[] ids = u.parentAndChild();
            if (ids != null) {
                sb.append("<ItemId>").append(xml(ids[0])).append("</ItemId>");
                sb.append("<SkuId>").append(xml(ids[1])).append("</SkuId>");
            } else if (u.platformItemId() != null && !u.platformItemId().isBlank()) {
                sb.append("<ItemId>").append(xml(u.platformItemId().trim())).append("</ItemId>");
            }
            if (u.sellerSku() != null) {
                sb.append("<SellerSku>").append(xml(u.sellerSku())).append("</SellerSku>");
            }
            String qty = "<SellableQuantity>" + u.intQty() + "</SellableQuantity>";
            if (u.platformWarehouseId() != null && !u.platformWarehouseId().isBlank()) {
                sb.append("<MultiWarehouseInventories><MultiWarehouseInventory><WarehouseCode>").append(xml(u.platformWarehouseId()))
                        .append("</WarehouseCode>").append(qty).append("</MultiWarehouseInventory></MultiWarehouseInventories>");
            } else {
                sb.append(qty);
            }
            sb.append("</Sku>");
        }
        return sb.append("</Skus></Product></Request>").toString();
    }

    // ---------------------------------------------------------------- 商品

    @Override
    public List<ListingDraft> fetchListings(ConnectorContext ctx) {
        ensureToken(ctx);
        String base = apiBase(ctx);
        StoreCredentials c = ctx.credentials();
        String region = region(c);
        String currency = region == null ? null : CURRENCIES.get(region);
        List<ListingDraft> drafts = new ArrayList<>();
        int offset = 0;
        for (int page = 0; ; page++) {
            if (page >= MAX_PAGES) {
                ConnectorJson.warnPageLimit(PLATFORM, "products", MAX_PAGES);
                break;
            }
            Map<String, String> q = new LinkedHashMap<>();
            q.put("filter", "all");
            q.put("offset", String.valueOf(offset));
            q.put("limit", String.valueOf(PRODUCT_PAGE_SIZE));
            JsonNode data = get(base, c, "/products/get", q).path("data");
            JsonNode products = data.path("products");
            for (JsonNode p : products) {
                String itemId = HttpJson.text(p, "item_id");
                String title = HttpJson.text(p.path("attributes"), "name");
                String productStatus = HttpJson.text(p, "status");
                for (JsonNode s : p.path("skus")) {
                    String skuId = HttpJson.text(s, "SkuId");
                    String status = listingStatus(HttpJson.text(s, "Status"), productStatus);
                    String image = ConnectorJson.firstNonBlank(ConnectorJson.str(s, "Images", "0"), ConnectorJson.str(p, "images", "0"));
                    drafts.add(new ListingDraft(ConnectorJson.firstNonBlank(HttpJson.text(s, "SellerSku"), HttpJson.text(s, "ShopSku"), skuId, itemId),
                            skuId != null ? skuId : itemId, skuId != null ? itemId : null, title,
                            variant(s.path("saleProp")), ConnectorJson.decimal(s, "price"), currency, sellable(s), null, status,
                            image, HttpJson.text(s, "Url"), warehouse(s)));
                }
            }
            offset += products.size();
            int total = data.path("total_products").asInt(-1);
            if (products.size() < PRODUCT_PAGE_SIZE || (total >= 0 && offset >= total)) {
                break;
            }
        }
        return drafts;
    }

    /** 可售数量：各仓 sellableQuantity 合计，没有分仓信息时取 quantity */
    private static BigDecimal sellable(JsonNode sku) {
        BigDecimal qty = null;
        for (JsonNode w : sku.path("multiWarehouseInventories")) {
            qty = ConnectorJson.add(qty, ConnectorJson.decimal(w, "sellableQuantity"));
        }
        return qty != null ? qty : ConnectorJson.decimal(sku, "quantity");
    }

    /** 多仓店铺回传库存时要指定的仓库：有多个仓库时取第一个；只有一个时不指定 */
    private static Map<String, String> warehouse(JsonNode sku) {
        JsonNode list = sku.path("multiWarehouseInventories");
        String code = list.size() < 2 ? null : ConnectorJson.str(list.path(0), "warehouseCode");
        return code == null ? Map.of() : Map.of(ListingDraft.EXTRA_WAREHOUSE_ID, code);
    }

    private static String variant(JsonNode saleProp) {
        List<String> parts = new ArrayList<>();
        if (saleProp.isObject()) {
            saleProp.properties().forEach(e -> {
                if (!e.getValue().isNull() && !e.getValue().asString().isBlank()) {
                    parts.add(e.getValue().asString());
                }
            });
        }
        return parts.isEmpty() ? null : String.join(" / ", parts);
    }

    static String listingStatus(String skuStatus, String productStatus) {
        // 商品被下架、审核中、删除时 SKU 仍可能是 active，以商品状态为准
        String s = skuStatus == null || ("active".equalsIgnoreCase(skuStatus) && productStatus != null) ? productStatus : skuStatus;
        if (s == null) {
            return null;
        }
        ListingStatus st = switch (s.toLowerCase()) {
            case "active" -> ListingStatus.ACTIVE;
            case "inactive", "suspended" -> ListingStatus.INACTIVE;
            case "pending qc", "rejected", "draft" -> ListingStatus.INCOMPLETE;
            case "deleted" -> ListingStatus.DELETED;
            default -> null;
        };
        return st == null ? null : st.name();
    }

    // ---------------------------------------------------------------- HTTP

    private static JsonNode get(String base, StoreCredentials c, String path, Map<String, String> business) {
        TreeMap<String, String> p = signed(c, path, business, true);
        return check(HttpJson.get(base + path + "?" + ConnectorSigns.query(p), Map.of(), PLATFORM));
    }

    private static JsonNode post(String base, StoreCredentials c, String path, Map<String, String> business) {
        TreeMap<String, String> p = signed(c, path, business, true);
        return check(HttpJson.postForm(base + path, Map.of(), ConnectorSigns.query(p), PLATFORM));
    }

    private static JsonNode check(JsonNode resp) {
        if (!isOk(resp)) {
            if (THROTTLED.contains(HttpJson.text(resp, "code"))) {
                // 限流放在 200 响应体中，按 HTTP 429 抛出，上层据此保留续拉位置
                throw new ConnectorHttpException(PLATFORM, 429, Map.of(), errorSummary(resp));
            }
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, errorSummary(resp));
        }
        return resp;
    }

    private static boolean isOk(JsonNode resp) {
        String code = HttpJson.text(resp, "code");
        return code == null || "0".equals(code);
    }

    private static String errorSummary(JsonNode resp) {
        return HttpJson.abbreviate(HttpJson.text(resp, "code") + ": " + HttpJson.text(resp, "message")
                + (resp.has("detail") ? " " + resp.path("detail") : ""));
    }

    // ---------------------------------------------------------------- 工具

    /** "2014-10-21 12:29:08 +0800" → 系统默认时区；没有时区的按系统默认时区，ISO 8601 也接受 */
    static LocalDateTime time(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        try {
            return OffsetDateTime.parse(s.trim(), LAZADA_TIME).atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
        } catch (RuntimeException e) {
            LocalDateTime local = ConnectorJson.localTime(s, LAZADA_TIME_NO_ZONE, ZoneId.systemDefault());
            return local != null ? local : ConnectorJson.isoTime(s, ZoneId.systemDefault());
        }
    }

    /** 数字 ID 按数字传（Lazada 示例中 order_id、order_item_id 是数字） */
    private static Object idValue(String s) {
        try {
            return Long.valueOf(s.trim());
        } catch (NumberFormatException e) {
            return s;
        }
    }

    private static String xml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;");
    }

}
