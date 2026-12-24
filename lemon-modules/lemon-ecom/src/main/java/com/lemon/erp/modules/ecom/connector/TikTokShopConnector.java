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
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * TikTok Shop Partner Center（Open API 202309 版本，https://partner.tiktokshop.com/docv2）。
 * <p>
 * 授权（OAuth）：店铺填写 appKey、appSecret、serviceId（服务市场里应用的 service_id），可选 warehouseId（回传库存的仓库，不填用默认仓）。
 * 卖家打开 https://services.tiktokshop.com/open/authorize?service_id=…&amp;state=… 授权，平台跳转到 Partner Center 中为应用配置的回调地址
 * （要配置成 ERP 的 /api/ecom/oauth/callback/tiktok，redirectUri 参数不会传给平台），带 code 与 state；
 * 由 GET https://auth.tiktok-shops.com/api/v2/token/get（grant_type=authorized_code）换取令牌，再调 /authorization/202309/shops 取 shop_cipher。
 * 写入 accessToken、refreshToken、accessTokenExpireIn（access_token 过期时间，Unix 秒，平台原值）、refreshTokenExpireIn、
 * shopCipher、shopId、sellerName、shopRegion；授权多个店铺时取授权信息中已有的 shopId 对应的店铺，否则取第一个。
 * 过期前 10 分钟用 /api/v2/token/refresh（grant_type=refresh_token）刷新（同一进程内并发刷新由 {@link TokenRefresher} 串行）。
 * <p>
 * 签名：查询参数去掉 sign、access_token 后按键排序拼 k+v，原文 = app_secret + path + 拼接串 + 请求体 JSON（非 multipart 时）+ app_secret，
 * HMAC-SHA256(app_secret) 小写十六进制；公共参数 app_key、timestamp（秒）、sign、shop_cipher，令牌放请求头 x-tts-access-token。
 * <p>
 * 地址：业务接口 https://open-api.tiktokglobalshop.com，令牌接口 https://auth.tiktok-shops.com，授权页 https://services.tiktokshop.com；
 * 店铺填写了自定义地址时三者都指向它（{自定义地址}/api/v2/token/get、{自定义地址}/open/authorize），便于用模拟服务器测试。
 * TikTok Shop 没有独立的沙箱域名：在 Partner Center 创建测试店铺（sandbox shop），接口地址与正式相同，因此沙箱地址与正式地址相同。
 * <p>
 * 版本：平台按接口分别发布版本，旧版本在新版本发布后至少保留 2 个月，下线前至少 2 个月在更新日志公告（docv2/page/api-versioning）。
 * 订单搜索 / 详情、发货、库存使用 202309（仍受支持，未公告下线），商品搜索使用 202502。
 * <p>
 * 编码约定：在线商品 platformItemId 为 sku_id、parentItemId 为 product_id（附加 ID warehouseId 为回传库存的仓库：
 * SKU 有授权信息中填写的仓库时取它，否则取 SKU 库存所在的第一个仓库）；
 * 订单明细没有父 ID 字段，平台商品 ID 仍为 {@code "productId:skuId"}；回传库存按 parentItemId + platformItemId，兼容旧编码 {@code "productId:skuId"}。
 * 订单行 ID 为 line_items[].id；TikTok 订单的每个 line item 是一件商品（数量 1）。卖家 SKU 取 seller_sku，为空取 sku_id，仍为空取平台商品 ID。
 * 金额：单价 / 商品金额取 original_price，折扣取卖家承担的 seller_discount（平台补贴不算卖家折扣），
 * 订单级的运费 payment.shipping_fee 与税 payment.tax 写入订单级运费 / 税；平台公式 total_amount = sub_total + shipping_fee + taxes，
 * 合计已经等于 sub_total + shipping_fee 时税含在价格中（跨境店铺 VAT），不再另加。已取消的行（display_status = CANCELLED）不写入，整单取消时保留。
 * 买家有未处理的取消申请（is_buyer_request_cancel）的待发货订单按待付款处理，禁止出库但不关闭订单。
 * FBT（FULFILLMENT_BY_TIKTOK）与 Tokopedia 仓（FULFILLMENT_BY_DILAYANI_TOKOPEDIA）为平台仓配送，回传发货时跳过。
 * 签名包含请求体：请求体先序列化一次，签名与发送用同一个字符串（{@link HttpJson#requestRaw}）。
 * <p>
 * 发货按订单的 shipping_type 与站点区分：
 * <ul>
 *   <li>卖家自选物流（SELLER）、US / UK / ES / IE / IT / DE / FR / JP：Mark Package As Shipped（POST /fulfillment/202309/orders/{order_id}/packages），
 *       虚拟捆绑（sub_item_info）按子商品提交 order_line_list</li>
 *   <li>卖家自选物流、其他站点（东南亚等）：上面的接口不开放，按平台包裹调 Ship Package（POST /fulfillment/202309/packages/{id}/ship）带 self_shipment</li>
 *   <li>平台物流（TIKTOK）：运单号由平台分配，不能回传 ERP 的运单号。已安排的包裹取回平台运单号；还没有安排的，授权信息填写了 shipMethod
 *       （pickup / dropoff）时调 Ship Package 安排（揽收取第一个可预约的时间段），没有填写时报错</li>
 * </ul>
 * 包裹是平台的（可能已拆单 / 与其他订单合单）：只发货包裹中的一部分行时报错，需要先在卖家中心拆分。已用同一运单号发货的行不重复提交。
 * 承运商为物流商 ID（纯数字）时直接使用，否则按订单的 delivery_option_id 查询可用物流商（欧盟站点带上仓库与买家国家），
 * 按名称（不区分大小写）匹配。
 * <p>
 * 说明：按 Partner Center 公开文档实现，尚未用真实店铺联调。需要真实账号联调确认：
 * <ul>
 *   <li>平台物流的面单（Get Package Shipping Document）未实现，框架没有平台面单的能力</li>
 *   <li>跨境店铺（VAT 站点）payment.tax 是否包含在 total_amount 之外</li>
 *   <li>SKU 库存中的 FBT 仓库不能提交（平台要求）：商品搜索不返回仓库类型，FBT 与自有仓并存时要在授权信息中填写自有仓的 warehouseId</li>
 * </ul>
 */
@Component
public class TikTokShopConnector implements ChannelConnector {

    static final String PLATFORM = "TikTok Shop";
    static final String API_BASE = "https://open-api.tiktokglobalshop.com";
    static final String AUTH_BASE = "https://auth.tiktok-shops.com";
    static final String AUTHORIZE_BASE = "https://services.tiktokshop.com";
    static final long REFRESH_AHEAD_SECONDS = 600;
    static final int PAGE_SIZE = 50;
    static final int PRODUCT_PAGE_SIZE = 100;
    /** 商品搜索的页码 × 每页数量不能超过 10000，超过时按创建时间分段 */
    static final int MAX_PRODUCTS = 10_000;
    /** 分段的起点：2020-01-01（平台上线之前） */
    static final long PRODUCT_EPOCH = 1_577_836_800L;
    static final String SEARCH_PRODUCTS = "/product/202502/products/search";
    static final int MAX_PAGES = 500;
    /** 平台仓配送：TikTok 仓、Tokopedia 仓 */
    private static final Set<String> PLATFORM_FULFILLMENT = Set.of("FULFILLMENT_BY_TIKTOK", "FULFILLMENT_BY_DILAYANI_TOKOPEDIA");
    /** 开放 Mark Package As Shipped 的站点 */
    private static final Set<String> MARK_SHIPPED_REGIONS = Set.of("US", "GB", "UK", "ES", "IE", "IT", "DE", "FR", "JP");
    private static final Set<String> EU = Set.of("ES", "IE", "IT", "DE", "FR", "NL", "BE", "AT", "GR", "PT", "PL", "CZ", "HU");
    private static final String SHIPPING_BY_TIKTOK = "TIKTOK";
    private static final String CANCELLED = "CANCELLED";
    private static final String TO_FULFILL = "TO_FULFILL";
    private static final String THROTTLED = "36009002";

    private static final ConnectorInfo INFO = new ConnectorInfo(EcomPlatform.TIKTOK, AuthType.OAUTH, List.of(
            CredentialField.text("appKey", "ecom.label.cred.appKey", true),
            CredentialField.secret("appSecret", "ecom.label.cred.appSecret"),
            CredentialField.text("serviceId", "ecom.label.cred.tiktok.serviceId", true),
            CredentialField.text("warehouseId", "ecom.label.cred.tiktok.warehouseId", false),
            CredentialField.text("shipMethod", "ecom.label.cred.shipMethod", false),
            CredentialField.token("accessToken", "ecom.label.cred.accessToken"),
            CredentialField.token("refreshToken", "ecom.label.cred.refreshToken"),
            CredentialField.token("shopCipher", "ecom.label.cred.tiktok.shopCipher"),
            CredentialField.oauthInfo("shopId", "ecom.label.cred.tiktok.shopId"),
            CredentialField.oauthInfo("sellerName", "ecom.label.cred.tiktok.sellerName"),
            CredentialField.cached("accessTokenExpireIn", false),
            CredentialField.cached("refreshTokenExpireIn", false),
            CredentialField.cached("shopRegion", false)),
            API_BASE, API_BASE,
            EnumSet.of(ConnectorCapability.ORDERS, ConnectorCapability.SHIP_CONFIRM, ConnectorCapability.INVENTORY_PUSH,
                    ConnectorCapability.LISTINGS),
            "https://partner.tiktokshop.com/docv2").withRedirectNote("ecom.text.connector.redirect.tiktok");

    @Override
    public ConnectorInfo info() {
        return INFO;
    }

    // ---------------------------------------------------------------- 签名

    /**
     * 签名：app_secret + path + 排序后的 k+v（不含 sign、access_token）+ body + app_secret，HMAC-SHA256(app_secret) 小写十六进制
     *
     * @param body 请求体 JSON 原文，GET / multipart 为 null
     */
    static String sign(String appSecret, String path, Map<String, String> query, String body) {
        TreeMap<String, String> sorted = new TreeMap<>(query);
        sorted.remove("sign");
        sorted.remove("access_token");
        String base = appSecret + path + ConnectorSigns.concatSorted(sorted) + (body == null ? "" : body) + appSecret;
        return ConnectorSigns.hmacSha256Hex(appSecret, base);
    }

    // ---------------------------------------------------------------- 授权

    @Override
    public String authorizeUrl(ConnectorContext ctx, String redirectUri, String state) {
        String base = ctx.baseUrlOverride() != null ? ctx.baseUrlOverride() : AUTHORIZE_BASE;
        Map<String, String> q = new LinkedHashMap<>();
        q.put("service_id", ctx.credentials().require("serviceId"));
        q.put("state", state);
        return base + "/open/authorize?" + ConnectorSigns.query(q);
    }

    @Override
    public OAuthResult exchangeCode(ConnectorContext ctx, Map<String, String> params, String redirectUri) {
        String code = params.get("code");
        if (code == null || code.isBlank()) {
            throw new BizException("ecom.error.connectorAuthFailed", PLATFORM, "code missing");
        }
        StoreCredentials c = ctx.credentials();
        Map<String, String> q = new LinkedHashMap<>();
        q.put("app_key", c.require("appKey"));
        q.put("app_secret", c.require("appSecret"));
        q.put("auth_code", code);
        q.put("grant_type", "authorized_code");
        Map<String, String> creds = tokenFields(tokenCall(ctx, "/api/v2/token/get", q));
        // 用新令牌查询授权的店铺，取 shop_cipher
        JsonNode shops = call(ctx, c, creds.get("accessToken"), "GET", "/authorization/202309/shops", new LinkedHashMap<>(), null, false)
                .path("shops");
        String wantedShop = c.get("shopId");
        JsonNode chosen = null;
        for (JsonNode s : shops) {
            if (chosen == null || (wantedShop != null && wantedShop.equals(HttpJson.text(s, "id")))) {
                chosen = s;
            }
        }
        if (chosen == null) {
            throw new BizException("ecom.error.connectorAuthFailed", PLATFORM, "no authorized shop");
        }
        creds.put("shopCipher", HttpJson.text(chosen, "cipher"));
        creds.put("shopId", HttpJson.text(chosen, "id"));
        String region = HttpJson.text(chosen, "region");
        if (region != null) {
            creds.put("shopRegion", region);
        }
        if (creds.get("sellerName") == null && HttpJson.text(chosen, "name") != null) {
            creds.put("sellerName", HttpJson.text(chosen, "name"));
        }
        return new OAuthResult(creds, creds.get("shopId"));
    }

    @Override
    public void ensureToken(ConnectorContext ctx) {
        TokenRefresher.refresh(ctx, ctx.baseUrl(INFO), () -> tokenValid(ctx.credentials()), () -> refreshToken(ctx));
    }

    private static boolean tokenValid(StoreCredentials c) {
        return c.get("accessToken") != null
                && ConnectorJson.parseLong(c.get("accessTokenExpireIn"), 0) - REFRESH_AHEAD_SECONDS > Instant.now().getEpochSecond();
    }

    private static Map<String, String> refreshToken(ConnectorContext ctx) {
        StoreCredentials c = ctx.credentials();
        Map<String, String> q = new LinkedHashMap<>();
        q.put("app_key", c.require("appKey"));
        q.put("app_secret", c.require("appSecret"));
        q.put("refresh_token", c.require("refreshToken"));
        q.put("grant_type", "refresh_token");
        return tokenFields(tokenCall(ctx, "/api/v2/token/refresh", q));
    }

    private static JsonNode tokenCall(ConnectorContext ctx, String path, Map<String, String> q) {
        String base = ctx.baseUrlOverride() != null ? ctx.baseUrlOverride() : AUTH_BASE;
        JsonNode resp = HttpJson.get(base + path + "?" + ConnectorSigns.query(q), Map.of(), PLATFORM);
        if (resp.path("code").asLong(-1) != 0 || HttpJson.text(resp.path("data"), "access_token") == null) {
            throw new BizException("ecom.error.connectorAuthFailed", PLATFORM, errorSummary(resp));
        }
        return resp.path("data");
    }

    private static Map<String, String> tokenFields(JsonNode data) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("accessToken", HttpJson.text(data, "access_token"));
        m.put("refreshToken", HttpJson.text(data, "refresh_token"));
        m.put("accessTokenExpireIn", HttpJson.text(data, "access_token_expire_in"));
        if (HttpJson.text(data, "refresh_token_expire_in") != null) {
            m.put("refreshTokenExpireIn", HttpJson.text(data, "refresh_token_expire_in"));
        }
        if (HttpJson.text(data, "seller_name") != null) {
            m.put("sellerName", HttpJson.text(data, "seller_name"));
        }
        return m;
    }

    // ---------------------------------------------------------------- 订单

    @Override
    public List<OrderDraft> fetchOrders(ConnectorContext ctx, LocalDateTime since) {
        ensureToken(ctx);
        long from = ConnectorJson.toUnixSeconds(since == null ? LocalDateTime.now().minusDays(3) : since);
        long to = Instant.now().getEpochSecond() + 1;
        // 续拉位置：更新时间上限（秒）|分页令牌。不传上限时平台按当前时间计算，翻页过程中查询范围会变
        String pageToken = null;
        if (ctx.orderCursor() != null) {
            int i = ctx.orderCursor().indexOf('|');
            to = i < 0 ? to : ConnectorJson.parseLong(ctx.orderCursor().substring(0, i), to);
            pageToken = ctx.orderCursor().substring(i + 1);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("update_time_ge", from);
        body.put("update_time_lt", to);
        List<OrderDraft> drafts = new ArrayList<>();
        int pages = 0;
        do {
            Map<String, String> q = new LinkedHashMap<>();
            q.put("page_size", String.valueOf(PAGE_SIZE));
            q.put("sort_field", "update_time");
            q.put("sort_order", "ASC");
            if (pageToken != null) {
                q.put("page_token", pageToken);
            }
            JsonNode data = shopCall(ctx, "POST", "/order/202309/orders/search", q, body);
            for (JsonNode o : data.path("orders")) {
                drafts.add(toDraft(ctx.store(), o));
            }
            pageToken = HttpJson.text(data, "next_page_token");
            pages++;
        } while (pageToken != null && !pageToken.isBlank() && pages < MAX_PAGES);
        if (pageToken != null && !pageToken.isBlank()) {
            ConnectorJson.warnPageLimit(PLATFORM, "orders", MAX_PAGES);
            ctx.continueOrdersAt(to + "|" + pageToken);
        }
        return drafts;
    }

    static OrderDraft toDraft(EcomStore store, JsonNode o) {
        OrderDraft d = new OrderDraft();
        d.setStoreId(store.getId());
        d.setPlatformOrderNo(HttpJson.text(o, "id"));
        d.setOrderTime(epochSeconds(o.path("create_time")));
        d.setPaidTime(epochSeconds(o.path("paid_time")));
        d.setShipBy(epochSeconds(o.path("rts_sla_time")));
        d.setDeliverBy(epochSeconds(o.path("delivery_due_time")));
        EcomOrderStatus status = status(HttpJson.text(o, "status"));
        // 买家申请取消、等待处理：不能发货，但取消可能被拒绝，不当作已取消
        d.setCancelRequested(status == EcomOrderStatus.UNSHIPPED && o.path("is_buyer_request_cancel").asBoolean(false));
        d.setStatus(d.isCancelRequested() ? EcomOrderStatus.PENDING : status);
        String fulfillment = HttpJson.text(o, "fulfillment_type");
        d.setFulfillment(fulfillment != null && PLATFORM_FULFILLMENT.contains(fulfillment) ? FulfillmentType.PLATFORM : FulfillmentType.SELLER);
        JsonNode payment = o.path("payment");
        d.setCurrency(HttpJson.text(payment, "currency"));
        d.setBuyerEmail(HttpJson.text(o, "buyer_email"));
        d.setNote(HttpJson.text(o, "buyer_message"));
        JsonNode addr = o.path("recipient_address");
        d.setShipName(HttpJson.text(addr, "name"));
        d.setBuyerName(HttpJson.text(addr, "name"));
        d.setShipPhone(HttpJson.text(addr, "phone_number"));
        d.setShipCountry(HttpJson.text(addr, "region_code"));
        d.setShipPostcode(HttpJson.text(addr, "postal_code"));
        Map<String, String> levels = new LinkedHashMap<>();
        for (JsonNode di : addr.path("district_info")) {
            levels.put(HttpJson.text(di, "address_level"), HttpJson.text(di, "address_name"));
        }
        d.setShipState(levels.get("L1"));
        d.setShipCity(levels.get("L3") != null ? levels.get("L3") : levels.get("L2"));
        String lines = ConnectorJson.join(HttpJson.text(addr, "address_line1"), HttpJson.text(addr, "address_line2"),
                HttpJson.text(addr, "address_line3"), HttpJson.text(addr, "address_line4"));
        d.setShipAddress(lines != null ? lines : HttpJson.text(addr, "full_address"));
        for (JsonNode li : o.path("line_items")) {
            // 部分取消：取消的行不再发货；整单取消时保留
            if (status != EcomOrderStatus.CANCELLED && CANCELLED.equals(HttpJson.text(li, "display_status"))) {
                continue;
            }
            d.getLines().add(toLine(li));
            if (d.getCurrency() == null) {
                d.setCurrency(HttpJson.text(li, "currency"));
            }
        }
        d.setShippingAmount(HttpJson.decimal(payment, "shipping_fee"));
        d.setTaxAmount(tax(payment));
        return d;
    }

    /** 另加的税额：合计已经等于 sub_total + shipping_fee 时税含在价格中，为 0 */
    private static BigDecimal tax(JsonNode payment) {
        BigDecimal tax = HttpJson.decimal(payment, "tax");
        BigDecimal total = HttpJson.decimal(payment, "total_amount");
        BigDecimal subTotal = HttpJson.decimal(payment, "sub_total");
        if (tax == null || tax.signum() <= 0 || total == null || subTotal == null) {
            return tax;
        }
        BigDecimal untaxed = ConnectorJson.add(subTotal, HttpJson.decimal(payment, "shipping_fee"));
        return total.compareTo(untaxed) == 0 ? BigDecimal.ZERO : tax;
    }

    private static OrderDraft.Line toLine(JsonNode li) {
        OrderDraft.Line l = new OrderDraft.Line();
        l.setPlatformLineId(HttpJson.text(li, "id"));
        String productId = HttpJson.text(li, "product_id");
        String skuId = HttpJson.text(li, "sku_id");
        l.setPlatformItemId(productId == null ? skuId : skuId == null ? productId : productId + ":" + skuId);
        l.setSellerSku(ConnectorJson.firstNonBlank(HttpJson.text(li, "seller_sku"), skuId, l.getPlatformItemId()));
        String skuName = HttpJson.text(li, "sku_name");
        String name = HttpJson.text(li, "product_name");
        l.setTitle(ConnectorJson.join(name, skuName));
        l.setQty(BigDecimal.ONE);
        BigDecimal original = HttpJson.decimal(li, "original_price");
        if (original == null) {
            original = HttpJson.decimal(li, "sale_price");
        }
        l.setPrice(original);
        l.setAmount(original);
        BigDecimal sellerDiscount = HttpJson.decimal(li, "seller_discount");
        l.setDiscount(sellerDiscount != null && sellerDiscount.signum() > 0 ? sellerDiscount : null);
        return l;
    }

    static EcomOrderStatus status(String s) {
        if (s == null) {
            return EcomOrderStatus.UNSHIPPED;
        }
        return switch (s) {
            // ON_HOLD：已付款但在买家可取消的冷静期内，还不能发货
            case "UNPAID", "ON_HOLD" -> EcomOrderStatus.PENDING;
            case "IN_TRANSIT", "DELIVERED", "COMPLETED" -> EcomOrderStatus.SHIPPED;
            case "CANCELLED" -> EcomOrderStatus.CANCELLED;
            // AWAITING_SHIPMENT、PARTIALLY_SHIPPING、AWAITING_COLLECTION 及未知状态
            default -> EcomOrderStatus.UNSHIPPED;
        };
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
            return ShipmentResult.skipped("FBT");
        }
        ensureToken(ctx);
        String orderId = order.getPlatformOrderNo();
        JsonNode detail = shopCall(ctx, "GET", "/order/202309/orders", new LinkedHashMap<>(Map.of("ids", orderId)), null)
                .path("orders").path(0);
        Set<String> wanted = new LinkedHashSet<>();
        items.stream().map(EcomOrderItem::getPlatformLineId).filter(id -> id != null && !id.isBlank()).forEach(wanted::add);
        List<JsonNode> lines = new ArrayList<>();
        for (JsonNode li : detail.path("line_items")) {
            if (!CANCELLED.equals(HttpJson.text(li, "display_status")) && (wanted.isEmpty() || wanted.contains(HttpJson.text(li, "id")))) {
                lines.add(li);
            }
        }
        if (lines.isEmpty()) {
            throw new BizException("ecom.error.connectorLineIdMissing", orderId);
        }
        if (SHIPPING_BY_TIKTOK.equals(HttpJson.text(detail, "shipping_type"))) {
            return platformShipment(ctx, order, detail, lines);
        }
        if (order.getTrackingNo() == null || order.getTrackingNo().isBlank()) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, "tracking number missing");
        }
        String tracking = order.getTrackingNo().trim();
        // 重复回传：这些行已经用同一运单号发货
        if (lines.stream().allMatch(li -> shipped(li) && tracking.equals(HttpJson.text(li, "tracking_number")))) {
            return ShipmentResult.confirmed(tracking, order.getCarrier());
        }
        String provider = shippingProviderId(ctx, order.getCarrier(), detail);
        String region = shopRegion(ctx.credentials(), detail);
        if (region == null || MARK_SHIPPED_REGIONS.contains(region)) {
            Map<String, Object> body = new LinkedHashMap<>();
            putLines(body, lines);
            body.put("tracking_number", tracking);
            body.put("shipping_provider_id", provider);
            JsonNode data = shopCall(ctx, "POST", "/fulfillment/202309/orders/" + ConnectorSigns.enc(orderId) + "/packages", new LinkedHashMap<>(), body);
            return ShipmentResult.confirmed(tracking, order.getCarrier()).withMessage(HttpJson.text(data.path("warning"), "message"));
        }
        Set<String> packages = openPackages(orderId, detail, lines);
        if (packages.isEmpty()) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, "order " + orderId + " is already shipped with another tracking number");
        }
        for (String packageId : packages) {
            shipPackage(ctx, packageId, Map.of("self_shipment", Map.of("tracking_number", tracking, "shipping_provider_id", provider)));
        }
        return ShipmentResult.confirmed(tracking, order.getCarrier());
    }

    /** 店铺站点：授权时保存的，没有时取收件国家（TikTok Shop 店铺只在本站点销售） */
    private static String shopRegion(StoreCredentials c, JsonNode order) {
        String region = ConnectorJson.firstNonBlank(c.get("shopRegion"), HttpJson.text(order.path("recipient_address"), "region_code"));
        return region == null ? null : region.toUpperCase(Locale.ROOT);
    }

    /** 该行已安排发货 */
    private static boolean shipped(JsonNode line) {
        String status = HttpJson.text(line, "package_status");
        return status != null && !TO_FULFILL.equals(status) && !CANCELLED.equals(status);
    }

    /** 普通行按行 ID 提交；含虚拟捆绑（一行由多个子商品组成）时必须逐个子商品提交 */
    private static void putLines(Map<String, Object> body, List<JsonNode> lines) {
        if (lines.stream().allMatch(li -> li.path("sub_item_info").isEmpty())) {
            body.put("order_line_item_ids", lines.stream().map(li -> HttpJson.text(li, "id")).toList());
            return;
        }
        List<Map<String, Object>> list = new ArrayList<>();
        for (JsonNode li : lines) {
            String id = HttpJson.text(li, "id");
            if (li.path("sub_item_info").isEmpty()) {
                list.add(Map.of("order_line_id", id));
            }
            for (JsonNode sub : li.path("sub_item_info")) {
                if (!CANCELLED.equals(HttpJson.text(sub, "display_status"))) {
                    list.add(Map.of("order_line_id", id, "sub_item_id", HttpJson.text(sub, "id")));
                }
            }
        }
        body.put("order_line_list", list);
    }

    /** 平台物流：未安排的包裹按 shipMethod 安排发货，带回平台分配的运单号与物流商 */
    private static ShipmentResult platformShipment(ConnectorContext ctx, EcomOrder order, JsonNode detail, List<JsonNode> lines) {
        String orderId = order.getPlatformOrderNo();
        List<JsonNode> current = lines;
        if (!lines.stream().allMatch(TikTokShopConnector::shipped)) {
            String method = ctx.credentials().get("shipMethod") == null ? "" : ctx.credentials().get("shipMethod").trim().toLowerCase(Locale.ROOT);
            if (method.isEmpty()) {
                throw new BizException("ecom.error.connectorShipmentNotArranged", PLATFORM, orderId);
            }
            for (String packageId : openPackages(orderId, detail, lines)) {
                shipPackage(ctx, packageId, handover(ctx, packageId, method));
            }
            // 运单号在安排发货后才返回
            Set<String> ids = new LinkedHashSet<>();
            lines.forEach(li -> ids.add(HttpJson.text(li, "id")));
            current = new ArrayList<>();
            for (JsonNode li : shopCall(ctx, "GET", "/order/202309/orders", new LinkedHashMap<>(Map.of("ids", orderId)), null)
                    .path("orders").path(0).path("line_items")) {
                if (ids.contains(HttpJson.text(li, "id"))) {
                    current.add(li);
                }
            }
        }
        for (JsonNode li : current) {
            String tracking = ConnectorJson.str(li, "tracking_number");
            if (tracking != null) {
                return ShipmentResult.platformManaged(tracking, HttpJson.text(li, "shipping_provider_name"));
            }
        }
        return ShipmentResult.platformManaged(null, null);
    }

    /** 这些行所在的、还没有安排发货的平台包裹；包裹中还有不在本次发货范围内的行时报错 */
    private static Set<String> openPackages(String orderId, JsonNode detail, List<JsonNode> lines) {
        Set<String> packages = new LinkedHashSet<>();
        Set<String> ids = new LinkedHashSet<>();
        for (JsonNode li : lines) {
            ids.add(HttpJson.text(li, "id"));
            if (!shipped(li)) {
                String packageId = ConnectorJson.str(li, "package_id");
                if (packageId == null) {
                    throw new BizException("ecom.error.connectorCallFailed", PLATFORM, "order " + orderId + " has no package yet");
                }
                packages.add(packageId);
            }
        }
        for (JsonNode li : detail.path("line_items")) {
            if (packages.contains(ConnectorJson.str(li, "package_id")) && !ids.contains(HttpJson.text(li, "id"))
                    && !CANCELLED.equals(HttpJson.text(li, "display_status"))) {
                throw new BizException("ecom.error.connectorCallFailed", PLATFORM, "package " + ConnectorJson.str(li, "package_id") + " of order " + orderId
                        + " contains other items, split the order in Seller Center first");
            }
        }
        return packages;
    }

    private static void shipPackage(ConnectorContext ctx, String packageId, Map<String, Object> body) {
        shopCall(ctx, "POST", "/fulfillment/202309/packages/" + ConnectorSigns.enc(packageId) + "/ship", new LinkedHashMap<>(), body);
    }

    private static Map<String, Object> handover(ConnectorContext ctx, String packageId, String method) {
        JsonNode slots = shopCall(ctx, "GET", "/fulfillment/202309/packages/" + ConnectorSigns.enc(packageId) + "/handover_time_slots",
                new LinkedHashMap<>(), null);
        if ("dropoff".equals(method) && slots.path("can_drop_off").asBoolean(false)) {
            return Map.of("handover_method", "DROP_OFF");
        }
        if ("pickup".equals(method) && slots.path("can_pickup").asBoolean(false)) {
            for (JsonNode s : slots.path("pickup_slots")) {
                // 平台字段拼写为 avaliable
                if (s.path("avaliable").asBoolean(false)) {
                    return Map.of("handover_method", "PICKUP", "pickup_slot",
                            Map.of("start_time", s.path("start_time").asLong(), "end_time", s.path("end_time").asLong()));
                }
            }
        }
        throw new BizException("ecom.error.connectorCallFailed", PLATFORM, "shipMethod " + method + " is not available for package " + packageId);
    }

    /** 承运商是纯数字时视为物流商 ID，否则在订单配送方式可用的物流商中按名称匹配 */
    private static String shippingProviderId(ConnectorContext ctx, String carrier, JsonNode order) {
        if (carrier != null && carrier.trim().matches("\\d{6,}")) {
            return carrier.trim();
        }
        String deliveryOptionId = HttpJson.text(order, "delivery_option_id");
        if (deliveryOptionId == null) {
            throw new BizException("ecom.error.connectorShippingProviderNotFound", PLATFORM, String.valueOf(carrier), "-");
        }
        Map<String, String> q = new LinkedHashMap<>();
        String region = shopRegion(ctx.credentials(), order);
        String buyer = HttpJson.text(order.path("recipient_address"), "region_code");
        if (region != null && EU.contains(region) && buyer != null) {
            // 欧盟同一配送方式对应多条跨境线路，发货仓按店铺所在国家
            q.put("warehouse_region", region);
            q.put("buyer_region", buyer.toUpperCase(Locale.ROOT));
        }
        JsonNode providers = shopCall(ctx, "GET", "/logistics/202309/delivery_options/" + ConnectorSigns.enc(deliveryOptionId) + "/shipping_providers",
                q, null).path("shipping_providers");
        List<String> names = new ArrayList<>();
        for (JsonNode p : providers) {
            String name = HttpJson.text(p, "name");
            if (name != null && carrier != null && name.trim().equalsIgnoreCase(carrier.trim())) {
                return HttpJson.text(p, "id");
            }
            names.add(name);
        }
        throw new BizException("ecom.error.connectorShippingProviderNotFound", PLATFORM, String.valueOf(carrier), String.join(", ", names));
    }

    // ---------------------------------------------------------------- 库存

    /**
     * 按商品分组调用 /product/202309/products/{product_id}/inventory/update：商品 ID 取 parentItemId、SKU ID 取 platformItemId
     * （兼容旧编码 "productId:skuId"）；仓库取在线商品附加 ID 的 warehouseId，其次授权信息 warehouseId，都没有时不传（只有一个仓库时允许）。
     * 不传 sku_warehouse_stock_update_mode：只更新列出的仓库，其他仓库不变、不解绑。
     * 平台在 code = 0 时仍可能在 data.errors 中返回部分 SKU 的失败，单个商品被拒绝时继续回传其余商品，最后一并报错
     */
    @Override
    public void pushInventory(ConnectorContext ctx, List<InventoryUpdate> updates) {
        ensureToken(ctx);
        String defaultWarehouse = ctx.credentials().get("warehouseId");
        Map<String, List<Map<String, Object>>> byProduct = new LinkedHashMap<>();
        for (InventoryUpdate u : updates) {
            String[] ids = u.parentAndChild();
            if (ids == null) {
                throw new BizException("ecom.error.connectorPlatformItemIdRequired", PLATFORM, u.sellerSku());
            }
            String warehouseId = u.platformWarehouseId() != null ? u.platformWarehouseId() : defaultWarehouse;
            Map<String, Object> inv = new LinkedHashMap<>();
            if (warehouseId != null) {
                inv.put("warehouse_id", warehouseId);
            }
            inv.put("quantity", u.intQty());
            Map<String, Object> sku = new LinkedHashMap<>();
            sku.put("id", ids[1]);
            sku.put("inventory", List.of(inv));
            byProduct.computeIfAbsent(ids[0], k -> new ArrayList<>()).add(sku);
        }
        PushErrors errors = new PushErrors(PLATFORM);
        byProduct.forEach((productId, skus) -> errors.run(productId, () -> {
            JsonNode data = shopCall(ctx, "POST", "/product/202309/products/" + ConnectorSigns.enc(productId) + "/inventory/update",
                    new LinkedHashMap<>(), Map.of("skus", skus));
            for (JsonNode f : data.path("errors")) {
                JsonNode detail = f.path("detail");
                List<String> reasons = new ArrayList<>();
                reasons.add(HttpJson.text(f, "message"));
                detail.path("extra_errors").forEach(x -> reasons.add(HttpJson.text(x, "message")));
                errors.add(productId + ":" + HttpJson.text(detail, "sku_id"), ConnectorJson.join(reasons.toArray(String[]::new)));
            }
        }));
        errors.throwIfAny();
    }

    // ---------------------------------------------------------------- 商品

    @Override
    public List<ListingDraft> fetchListings(ConnectorContext ctx) {
        ensureToken(ctx);
        List<ListingDraft> drafts = new ArrayList<>();
        searchProducts(ctx, PRODUCT_EPOCH, Instant.now().getEpochSecond(), drafts);
        return drafts;
    }

    /** 创建时间在 [from, to] 内的商品，超过平台可翻页的上限时对半分段 */
    private static void searchProducts(ConnectorContext ctx, long from, long to, List<ListingDraft> drafts) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "ALL");
        body.put("create_time_ge", from);
        body.put("create_time_le", to);
        String pageToken = null;
        int pages = 0;
        do {
            Map<String, String> q = new LinkedHashMap<>();
            q.put("page_size", String.valueOf(PRODUCT_PAGE_SIZE));
            if (pageToken != null) {
                q.put("page_token", pageToken);
            }
            JsonNode data = shopCall(ctx, "POST", SEARCH_PRODUCTS, q, body);
            if (pages == 0 && data.path("total_count").asLong(0) > MAX_PRODUCTS && to > from) {
                long middle = from + (to - from) / 2;
                searchProducts(ctx, from, middle, drafts);
                searchProducts(ctx, middle + 1, to, drafts);
                return;
            }
            for (JsonNode p : data.path("products")) {
                addListings(ctx.credentials().get("warehouseId"), p, drafts);
            }
            pageToken = ConnectorJson.str(data, "next_page_token");
            pages++;
        } while (pageToken != null && pages < MAX_PRODUCTS / PRODUCT_PAGE_SIZE);
        if (pageToken != null) {
            ConnectorJson.warnPageLimit(PLATFORM, "products", MAX_PRODUCTS / PRODUCT_PAGE_SIZE);
        }
    }

    private static void addListings(String defaultWarehouse, JsonNode p, List<ListingDraft> drafts) {
        String productId = HttpJson.text(p, "id");
        String status = listingStatus(HttpJson.text(p, "status"));
        String title = HttpJson.text(p, "title");
        for (JsonNode s : p.path("skus")) {
            String skuId = HttpJson.text(s, "id");
            JsonNode price = s.path("price");
            BigDecimal amount = HttpJson.decimal(price, "tax_exclusive_price");
            if (amount == null) {
                amount = HttpJson.decimal(price, "sale_price");
            }
            BigDecimal qty = null;
            String warehouse = null;
            for (JsonNode inv : s.path("inventory")) {
                qty = ConnectorJson.add(qty, HttpJson.decimal(inv, "quantity"));
                String id = HttpJson.text(inv, "warehouse_id");
                if (warehouse == null || (defaultWarehouse != null && defaultWarehouse.equals(id))) {
                    warehouse = id;
                }
            }
            Map<String, String> extra = new LinkedHashMap<>();
            extra.put(ListingDraft.EXTRA_WAREHOUSE_ID, warehouse);
            // 商品在售但该 SKU 已停用
            boolean deactivated = "DEACTIVATED".equals(HttpJson.text(s.path("status_info"), "status")) && ListingStatus.ACTIVE.name().equals(status);
            drafts.add(new ListingDraft(ConnectorJson.firstNonBlank(HttpJson.text(s, "seller_sku"), skuId, productId), skuId, productId, title,
                    null, amount, HttpJson.text(price, "currency"), qty, null, deactivated ? ListingStatus.INACTIVE.name() : status, null, null, extra));
        }
    }

    static String listingStatus(String s) {
        if (s == null) {
            return null;
        }
        ListingStatus st = switch (s) {
            case "ACTIVATE" -> ListingStatus.ACTIVE;
            case "SELLER_DEACTIVATED", "PLATFORM_DEACTIVATED", "FREEZE" -> ListingStatus.INACTIVE;
            case "DRAFT", "PENDING", "FAILED" -> ListingStatus.INCOMPLETE;
            case "DELETED" -> ListingStatus.DELETED;
            default -> null;
        };
        return st == null ? null : st.name();
    }

    // ---------------------------------------------------------------- HTTP

    /** 店铺接口：带 shop_cipher 与当前令牌，返回 data 节点 */
    private static JsonNode shopCall(ConnectorContext ctx, String method, String path, Map<String, String> query, Object body) {
        StoreCredentials c = ctx.credentials();
        return call(ctx, c, c.require("accessToken"), method, path, query, body, true);
    }

    private static JsonNode call(ConnectorContext ctx, StoreCredentials c, String token, String method, String path,
                                 Map<String, String> query, Object body, boolean shop) {
        Map<String, String> q = new LinkedHashMap<>(query);
        q.put("app_key", c.require("appKey"));
        q.put("timestamp", String.valueOf(Instant.now().getEpochSecond()));
        if (shop) {
            q.put("shop_cipher", c.require("shopCipher"));
        }
        // 请求体只序列化一次：签名原文与发送的报文逐字一致
        String json = body == null ? null : HttpJson.MAPPER.writeValueAsString(body);
        q.put("sign", sign(c.require("appSecret"), path, q, json));
        String url = ctx.baseUrl(INFO) + path + "?" + ConnectorSigns.query(q);
        Map<String, String> headers = Map.of("x-tts-access-token", token, "Content-Type", "application/json");
        JsonNode resp = json == null && "GET".equals(method)
                ? HttpJson.get(url, headers, PLATFORM)
                : HttpJson.requestRaw(method, url, headers, json, "application/json", PLATFORM);
        if (THROTTLED.equals(HttpJson.text(resp, "code"))) {
            // 限流码可能放在 200 响应体中，按 HTTP 429 抛出，上层据此保留续拉位置
            throw new ConnectorHttpException(PLATFORM, 429, Map.of(), errorSummary(resp));
        }
        if (resp.path("code").asLong(-1) != 0) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, errorSummary(resp));
        }
        return resp.path("data");
    }

    private static String errorSummary(JsonNode resp) {
        return HttpJson.abbreviate(HttpJson.text(resp, "code") + ": " + HttpJson.text(resp, "message"));
    }

    // ---------------------------------------------------------------- 工具

    static LocalDateTime epochSeconds(JsonNode v) {
        return ConnectorJson.unixSeconds(v);
    }
}
