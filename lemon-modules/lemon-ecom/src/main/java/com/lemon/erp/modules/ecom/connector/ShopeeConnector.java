package com.lemon.erp.modules.ecom.connector;

import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.util.Decimals;
import com.lemon.erp.modules.ecom.dto.OrderDraft;
import com.lemon.erp.modules.ecom.entity.EcomOrder;
import com.lemon.erp.modules.ecom.entity.EcomOrderItem;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.model.EcomOrderStatus;
import com.lemon.erp.modules.ecom.model.EcomPlatform;
import com.lemon.erp.modules.ecom.model.FulfillmentType;
import com.lemon.erp.modules.ecom.model.ListingStatus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.math.RoundingMode;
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

/**
 * 虾皮 Shopee Open Platform v2（https://open.shopee.com/documents）。
 * <p>
 * 授权（OAuth）：店铺填写 partnerId、partnerKey（可选 region：SG / MY / TH / PH / VN / ID / TW / BR / MX / CO / CL，只用于生成商品链接），
 * 卖家打开 {@code /api/v2/shop/auth_partner} 授权后回调带 code 与 shop_id，由 {@code /api/v2/auth/token/get} 换取令牌，
 * 写入 shopId、accessToken（约 4 小时有效）、refreshToken、tokenExpireAt（access_token 过期时间，Unix 秒）。
 * 虾皮回调不会原样带回自定义参数，所以把框架的 state 拼进 redirect 地址的查询串。
 * 以主账号（main account）授权时回调带 main_account_id 而没有 shop_id，换令牌后取授权的店铺。
 * 每次调用前 {@link #ensureToken} 在过期前 30 分钟用 {@code /api/v2/auth/access_token/get} 刷新（refresh_token 有效 30 天、只能用一次，
 * 换到的新值一并保存；同一进程内并发刷新由 {@link TokenRefresher} 串行）。
 * <p>
 * 签名：HMAC-SHA256(partner_key, 原文) 小写十六进制；公共接口原文 = partner_id + path + timestamp，
 * 店铺接口原文 = partner_id + path + timestamp + access_token + shop_id，签名与公共参数都放在查询串。
 * <p>
 * 地址：正式 https://partner.shopeemobile.com，沙箱 https://partner.test-stable.shopeemobile.com；授权页、令牌接口与业务接口同一域名，
 * 店铺填写了自定义地址时全部指向它（测试用的模拟服务器）。
 * <p>
 * 编码约定：
 * <ul>
 *   <li>在线商品：无规格的商品 platformItemId 为 itemId（parentItemId 为空）；有规格（model）的 platformItemId 为 modelId、parentItemId 为 itemId。
 *       订单明细没有父 ID 字段，平台商品 ID 仍为 {@code "itemId"} / {@code "itemId:modelId"}；回传库存按 parentItemId + platformItemId，
 *       兼容旧编码 {@code "itemId:modelId"}，无规格按 model_id = 0 更新</li>
 *   <li>订单行 ID：{@code "order_item_id:model_id"}；捆绑优惠（bundle deal）的多个商品共用 order_item_id，用 {@code "line_item_id:model_id"}</li>
 *   <li>卖家 SKU：有规格的取 model_sku，为空取平台商品 ID {@code "itemId:modelId"}——item_sku 是整个商品的编码，
 *       多个规格共用，用它会把不同规格当成同一个 SKU；无规格的取 item_sku，为空取 itemId</li>
 * </ul>
 * 金额：单价取 model_original_price，商品金额 = 原价 × 数量，折扣 = (原价 − 折后价) × 数量。捆绑优惠的行折后价固定为 0（平台设计如此），
 * 折后小计改从 {@code payment/get_escrow_detail} 的 items[].discounted_price 取，取不到时按没有折扣。
 * 数量 = 购买数 − 已取消数（cancelled_qty），整行取消的行不写入。
 * 买家支付的运费只在结算（escrow）接口中，订单同步不写运费。
 * <p>
 * 状态：IN_CANCEL（买家申请取消、等卖家处理）与 PENDING（平台审核、暂不能发货）按待付款处理——禁止出库但不关闭订单，
 * 取消被拒绝后会回到待发货；TO_RETURN（退货处理中）仍为已发货，退款以退货单为准。
 * <p>
 * 发货：按 {@code order/get_order_detail} 的包裹（拆单时有多个 package_number）逐个处理，已安排发货的包裹不再重复安排。
 * 先查 {@code logistics/get_shipping_parameter}（只能对待安排的包裹调用）：需要非集成物流信息（info_needed 含 non_integrated）时
 * 用 {@code logistics/ship_order} 回传 ERP 的运单号；平台物流（SLS）的运单号在安排发货后由平台分配，
 * 授权信息填写了 shipMethod（pickup 上门揽收 / dropoff 自行寄件）时由 ERP 调 ship_order 安排：揽收取标记为揽收地址、其次默认地址，
 * 时间段取平台推荐的（recommended）；没有填写 shipMethod 时不代为安排，尚未在卖家中心安排的订单报错，避免 ERP 显示已发货而平台超时。
 * 之后用 {@code logistics/get_tracking_number} 取运单号（平台可能几分钟后才生成），返回 {@link ShipmentResultStatus#PLATFORM_MANAGED}。
 * 虾皮仓配送（fulfilled_by_shopee）的订单跳过，预售备货（advance_package）的订单由平台匹配，不安排发货。
 * <p>
 * 说明：按开放平台公开文档实现，尚未用真实店铺联调。需要真实账号联调确认：
 * <ul>
 *   <li>get_shipping_parameter 的 info_needed 结构；包裹 logistics_status 的全部取值（文档只公开了一部分，未知的按待安排处理，由平台校验）</li>
 *   <li>面单（create_shipping_document → get_shipping_document_result → download_shipping_document）未实现，框架没有平台面单的能力</li>
 *   <li>订单列表的 next_cursor 是否为偏移量：窗口内有订单更新时是否会错位</li>
 *   <li>折扣中平台补贴（shopee_discount）与卖家承担的部分只在结算接口中区分，订单同步按全部折扣计算</li>
 * </ul>
 */
@Slf4j
@Component
public class ShopeeConnector implements ChannelConnector {

    static final String PLATFORM = "Shopee";
    static final String PRODUCTION = "https://partner.shopeemobile.com";
    static final String SANDBOX = "https://partner.test-stable.shopeemobile.com";
    static final String AUTH_PATH = "/api/v2/shop/auth_partner";
    static final String TOKEN_PATH = "/api/v2/auth/token/get";
    static final String REFRESH_PATH = "/api/v2/auth/access_token/get";
    /** access_token 提前刷新的秒数 */
    static final long REFRESH_AHEAD_SECONDS = 1800;
    /** get_order_list 单次时间窗口最多 15 天 */
    static final long WINDOW_SECONDS = 15L * 24 * 3600;
    static final int ORDER_PAGE_SIZE = 100;
    static final int DETAIL_BATCH = 50;
    static final int ITEM_PAGE_SIZE = 100;
    static final int STOCK_BATCH = 50;
    /** 分页上限，防止平台返回异常时死循环 */
    static final int MAX_PAGES = 500;
    private static final String DETAIL_FIELDS = "buyer_user_id,buyer_username,recipient_address,item_list,pay_time,total_amount,"
            + "note,fulfillment_flag,shipping_carrier,package_list";
    private static final String FULFILLED_BY_SHOPEE = "fulfilled_by_shopee";
    private static final String BUNDLE_DEAL = "bundle_deal";
    /** 已安排发货（或之后）的包裹：不再安排，只取运单号 */
    private static final Set<String> ARRANGED = Set.of("LOGISTICS_REQUEST_CREATED", "LOGISTICS_PICKUP_DONE", "LOGISTICS_DELIVERY_DONE",
            "LOGISTICS_DELIVERY_FAILED", "LOGISTICS_LOST");
    private static final String PACKAGE_CANCELLED = "LOGISTICS_REQUEST_CANCELED";
    private static final String PICKUP = "pickup";
    private static final String DROPOFF = "dropoff";
    private static final Map<String, String> SHOP_DOMAINS = Map.ofEntries(
            Map.entry("SG", "shopee.sg"), Map.entry("MY", "shopee.com.my"), Map.entry("TH", "shopee.co.th"),
            Map.entry("PH", "shopee.ph"), Map.entry("VN", "shopee.vn"), Map.entry("ID", "shopee.co.id"),
            Map.entry("TW", "shopee.tw"), Map.entry("BR", "shopee.com.br"), Map.entry("MX", "shopee.com.mx"),
            Map.entry("CO", "shopee.com.co"), Map.entry("CL", "shopee.cl"));

    private static final ConnectorInfo INFO = new ConnectorInfo(EcomPlatform.SHOPEE, AuthType.OAUTH, List.of(
            CredentialField.text("partnerId", "ecom.label.cred.shopee.partnerId", true),
            CredentialField.secret("partnerKey", "ecom.label.cred.shopee.partnerKey"),
            CredentialField.text("region", "ecom.label.cred.shopee.region", false),
            CredentialField.text("shipMethod", "ecom.label.cred.shipMethod", false),
            CredentialField.oauthInfo("shopId", "ecom.label.cred.shopee.shopId"),
            CredentialField.token("accessToken", "ecom.label.cred.accessToken"),
            CredentialField.token("refreshToken", "ecom.label.cred.refreshToken"),
            CredentialField.cached("tokenExpireAt", false)),
            PRODUCTION, SANDBOX,
            EnumSet.of(ConnectorCapability.ORDERS, ConnectorCapability.SHIP_CONFIRM, ConnectorCapability.INVENTORY_PUSH,
                    ConnectorCapability.LISTINGS),
            "https://open.shopee.com/documents")
            .withRedirectNote("ecom.text.connector.redirect.shopee").withOrderWindowNote("ecom.text.connector.window.shopee");

    @Override
    public ConnectorInfo info() {
        return INFO;
    }

    // ---------------------------------------------------------------- 签名

    /** 签名：HMAC-SHA256(partner_key, partner_id + path + timestamp [+ access_token + shop_id])，小写十六进制 */
    static String sign(String partnerKey, String partnerId, String path, long timestamp, String accessToken, String shopId) {
        String base = partnerId + path + timestamp + (accessToken == null ? "" : accessToken) + (shopId == null ? "" : shopId);
        return ConnectorSigns.hmacSha256Hex(partnerKey, base);
    }

    /** 公共参数查询串（公共接口不带 access_token、shop_id） */
    private static String commonQuery(StoreCredentials c, String path, boolean shop) {
        String partnerId = c.require("partnerId");
        long ts = nowSeconds();
        Map<String, String> q = new LinkedHashMap<>();
        q.put("partner_id", partnerId);
        q.put("timestamp", String.valueOf(ts));
        String token = null;
        String shopId = null;
        if (shop) {
            token = c.require("accessToken");
            shopId = c.require("shopId");
            q.put("access_token", token);
            q.put("shop_id", shopId);
        }
        q.put("sign", sign(c.require("partnerKey"), partnerId, path, ts, token, shopId));
        return ConnectorSigns.query(q);
    }

    // ---------------------------------------------------------------- 授权

    @Override
    public String authorizeUrl(ConnectorContext ctx, String redirectUri, String state) {
        StoreCredentials c = ctx.credentials();
        String redirect = redirectUri + (redirectUri.contains("?") ? "&" : "?") + "state=" + ConnectorSigns.enc(state);
        return ctx.baseUrl(INFO) + AUTH_PATH + "?" + commonQuery(c, AUTH_PATH, false) + "&redirect=" + ConnectorSigns.enc(redirect);
    }

    @Override
    public OAuthResult exchangeCode(ConnectorContext ctx, Map<String, String> params, String redirectUri) {
        StoreCredentials c = ctx.credentials();
        String code = params.get("code");
        String shopId = params.get("shop_id");
        String mainAccountId = params.get("main_account_id");
        if (code == null || (shopId == null && mainAccountId == null)) {
            throw new BizException("ecom.error.connectorAuthFailed", PLATFORM, "code / shop_id missing");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", code);
        if (shopId != null) {
            body.put("shop_id", parseLong(shopId));
        } else {
            body.put("main_account_id", parseLong(mainAccountId));
        }
        body.put("partner_id", parseLong(c.require("partnerId")));
        JsonNode resp = HttpJson.postJson(ctx.baseUrl(INFO) + TOKEN_PATH + "?" + commonQuery(c, TOKEN_PATH, false), Map.of(), body, PLATFORM);
        checkAuth(resp);
        if (shopId == null) {
            shopId = authorizedShop(resp, c.get("shopId"));
        }
        Map<String, String> creds = tokenFields(resp);
        creds.put("shopId", shopId);
        return new OAuthResult(creds, shopId);
    }

    /** 主账号授权：授权信息中已有的店铺在授权范围内时取它，否则只授权了一个店铺时取该店铺 */
    private static String authorizedShop(JsonNode resp, String current) {
        List<String> shops = new ArrayList<>();
        resp.path("shop_id_list").forEach(s -> shops.add(s.asString()));
        if (current != null && shops.contains(current)) {
            return current;
        }
        if (shops.size() != 1) {
            throw new BizException("ecom.error.connectorAuthFailed", PLATFORM, "main account authorized " + shops.size()
                    + " shops, sign in with the shop account to authorize one shop");
        }
        return shops.get(0);
    }

    @Override
    public void ensureToken(ConnectorContext ctx) {
        TokenRefresher.refresh(ctx, ctx.baseUrl(INFO), () -> tokenValid(ctx.credentials()), () -> refreshToken(ctx));
    }

    private static boolean tokenValid(StoreCredentials c) {
        return c.get("accessToken") != null && ConnectorJson.parseLong(c.get("tokenExpireAt"), 0) - REFRESH_AHEAD_SECONDS > nowSeconds();
    }

    private static Map<String, String> refreshToken(ConnectorContext ctx) {
        StoreCredentials c = ctx.credentials();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("refresh_token", c.require("refreshToken"));
        body.put("partner_id", parseLong(c.require("partnerId")));
        body.put("shop_id", parseLong(c.require("shopId")));
        JsonNode resp = HttpJson.postJson(ctx.baseUrl(INFO) + REFRESH_PATH + "?" + commonQuery(c, REFRESH_PATH, false), Map.of(), body, PLATFORM);
        checkAuth(resp);
        return tokenFields(resp);
    }

    private static Map<String, String> tokenFields(JsonNode resp) {
        String access = HttpJson.text(resp, "access_token");
        String refresh = HttpJson.text(resp, "refresh_token");
        if (access == null || refresh == null) {
            throw new BizException("ecom.error.connectorAuthFailed", PLATFORM, "access_token missing");
        }
        Map<String, String> m = new LinkedHashMap<>();
        m.put("accessToken", access);
        m.put("refreshToken", refresh);
        m.put("tokenExpireAt", String.valueOf(nowSeconds() + resp.path("expire_in").asLong(14400)));
        return m;
    }

    private static void checkAuth(JsonNode resp) {
        String error = HttpJson.text(resp, "error");
        if (error != null && !error.isBlank()) {
            throw new BizException("ecom.error.connectorAuthFailed", PLATFORM, HttpJson.abbreviate(error + ": " + HttpJson.text(resp, "message")));
        }
    }

    // ---------------------------------------------------------------- 订单

    @Override
    public List<OrderDraft> fetchOrders(ConnectorContext ctx, LocalDateTime since) {
        ensureToken(ctx);
        String base = ctx.baseUrl(INFO);
        StoreCredentials c = ctx.credentials();
        long now = nowSeconds();
        long from = ConnectorJson.toUnixSeconds(since == null ? LocalDateTime.now().minusDays(3) : since);
        Set<String> orderSns = new LinkedHashSet<>();
        int pages = 0;
        // 续拉位置：窗口起点（秒）|窗口终点（秒）|窗口内游标。终点一并保存：游标只在同一个查询范围内有效
        String resumeCursor = "";
        long resumeEnd = 0;
        if (ctx.orderCursor() != null) {
            String[] p = ctx.orderCursor().split("\\|", 3);
            from = ConnectorJson.parseLong(p[0], from);
            if (p.length == 3) {
                resumeEnd = ConnectorJson.parseLong(p[1], 0);
                resumeCursor = p[2];
            }
        }
        String next = null;
        long start = from;
        while (start < now && next == null) {
            long end = resumeEnd > start ? resumeEnd : Math.min(start + WINDOW_SECONDS, now);
            String cursor = resumeCursor;
            resumeEnd = 0;
            resumeCursor = "";
            boolean more = true;
            while (more && pages < MAX_PAGES) {
                Map<String, String> q = new LinkedHashMap<>();
                q.put("time_range_field", "update_time");
                q.put("time_from", String.valueOf(start));
                q.put("time_to", String.valueOf(end));
                q.put("page_size", String.valueOf(ORDER_PAGE_SIZE));
                q.put("cursor", cursor);
                q.put("response_optional_fields", "order_status");
                q.put("request_order_status_pending", "true");
                JsonNode resp = get(base, c, "/api/v2/order/get_order_list", ConnectorSigns.query(q));
                for (JsonNode o : resp.path("order_list")) {
                    String sn = HttpJson.text(o, "order_sn");
                    if (sn != null) {
                        orderSns.add(sn);
                    }
                }
                cursor = HttpJson.text(resp, "next_cursor");
                more = resp.path("more").asBoolean(false) && cursor != null && !cursor.isEmpty();
                pages++;
            }
            if (more) {
                next = start + "|" + end + "|" + cursor;
            }
            start = end;
        }
        if (next != null) {
            ConnectorJson.warnPageLimit(PLATFORM, "orders", MAX_PAGES);
            ctx.continueOrdersAt(next);
        }
        List<OrderDraft> drafts = new ArrayList<>();
        List<String> all = new ArrayList<>(orderSns);
        for (int i = 0; i < all.size(); i += DETAIL_BATCH) {
            List<String> batch = all.subList(i, Math.min(i + DETAIL_BATCH, all.size()));
            String q = "order_sn_list=" + ConnectorSigns.enc(String.join(",", batch)) + "&request_order_status_pending=true"
                    + "&response_optional_fields=" + ConnectorSigns.enc(DETAIL_FIELDS);
            JsonNode resp = get(base, c, "/api/v2/order/get_order_detail", q);
            for (JsonNode o : resp.path("order_list")) {
                OrderDraft d = toDraft(ctx.store(), o);
                if (d.getStatus() != EcomOrderStatus.CANCELLED && hasBundle(o)) {
                    bundlePrices(base, c, o, d);
                }
                drafts.add(d);
            }
        }
        return drafts;
    }

    /** 捆绑优惠的行：平台固定返回折后价 0 */
    private static boolean isBundle(JsonNode it) {
        BigDecimal discounted = HttpJson.decimal(it, "model_discounted_price");
        return BUNDLE_DEAL.equals(HttpJson.text(it, "promotion_type")) && (discounted == null || discounted.signum() == 0);
    }

    private static boolean hasBundle(JsonNode order) {
        for (JsonNode it : order.path("item_list")) {
            if (isBundle(it)) {
                return true;
            }
        }
        return false;
    }

    /** 捆绑优惠行的折扣：从订单结算明细取折后小计；没有权限或还没有结算明细时保持没有折扣，不影响同步 */
    private static void bundlePrices(String base, StoreCredentials c, JsonNode order, OrderDraft d) {
        JsonNode income;
        try {
            income = get(base, c, "/api/v2/payment/get_escrow_detail", "order_sn=" + ConnectorSigns.enc(d.getPlatformOrderNo())).path("order_income");
        } catch (BizException e) {
            if (!PushErrors.rejected(e)) {
                throw e;
            }
            log.warn("{} order {} has bundle deal items but its escrow detail is not available: {}", PLATFORM, d.getPlatformOrderNo(), e.getMessage());
            return;
        }
        Map<String, BigDecimal> subtotals = new LinkedHashMap<>();
        for (JsonNode it : income.path("items")) {
            BigDecimal subtotal = HttpJson.decimal(it, "discounted_price");
            if (subtotal != null) {
                subtotals.put(HttpJson.text(it, "line_item_id") + ":" + it.path("model_id").asLong(0), subtotal);
            }
        }
        Map<String, OrderDraft.Line> lines = new LinkedHashMap<>();
        d.getLines().forEach(l -> lines.put(l.getPlatformLineId(), l));
        for (JsonNode it : order.path("item_list")) {
            BigDecimal subtotal = isBundle(it) ? subtotals.get(lineId(it)) : null;
            OrderDraft.Line l = subtotal == null ? null : lines.get(lineId(it));
            BigDecimal bought = HttpJson.decimal(it, "model_quantity_purchased");
            if (l == null || l.getAmount() == null || bought == null || bought.signum() <= 0) {
                continue;
            }
            // 小计按购买数量，部分取消后按剩余数量折算
            BigDecimal paid = subtotal.multiply(l.getQty()).divide(bought, 4, RoundingMode.HALF_UP);
            BigDecimal discount = l.getAmount().subtract(paid);
            l.setDiscount(discount.signum() > 0 ? discount : null);
        }
    }

    static OrderDraft toDraft(EcomStore store, JsonNode o) {
        OrderDraft d = new OrderDraft();
        d.setStoreId(store.getId());
        d.setPlatformOrderNo(HttpJson.text(o, "order_sn"));
        d.setOrderTime(epochSeconds(o.path("create_time")));
        d.setPaidTime(epochSeconds(o.path("pay_time")));
        d.setShipBy(epochSeconds(o.path("ship_by_date")));
        d.setStatus(status(HttpJson.text(o, "order_status")));
        d.setCancelRequested("IN_CANCEL".equals(HttpJson.text(o, "order_status")));
        d.setFulfillment(FULFILLED_BY_SHOPEE.equals(HttpJson.text(o, "fulfillment_flag")) ? FulfillmentType.PLATFORM : FulfillmentType.SELLER);
        d.setCurrency(HttpJson.text(o, "currency"));
        d.setBuyerName(HttpJson.text(o, "buyer_username"));
        d.setNote(HttpJson.text(o, "message_to_seller"));
        JsonNode addr = o.path("recipient_address");
        d.setShipName(HttpJson.text(addr, "name"));
        d.setShipPhone(HttpJson.text(addr, "phone"));
        d.setShipCountry(ConnectorJson.firstNonBlank(HttpJson.text(addr, "region"), HttpJson.text(o, "region")));
        d.setShipState(HttpJson.text(addr, "state"));
        d.setShipCity(HttpJson.text(addr, "city"));
        d.setShipPostcode(HttpJson.text(addr, "zipcode"));
        String full = HttpJson.text(addr, "full_address");
        d.setShipAddress(full != null && !full.isBlank() ? full : ConnectorJson.join(HttpJson.text(addr, "town"), HttpJson.text(addr, "district")));
        // 部分取消：只保留还要发货的数量，整行取消的行不写入；整单取消时保留原数量
        for (JsonNode it : o.path("item_list")) {
            BigDecimal bought = quantity(it);
            BigDecimal remaining = bought.subtract(Decimals.nz(HttpJson.decimal(it, "cancelled_qty")));
            if (d.getStatus() == EcomOrderStatus.CANCELLED) {
                d.getLines().add(toLine(it, bought));
            } else if (remaining.signum() > 0) {
                d.getLines().add(toLine(it, remaining));
            }
        }
        return d;
    }

    private static BigDecimal quantity(JsonNode it) {
        BigDecimal qty = HttpJson.decimal(it, "model_quantity_purchased");
        return qty == null || qty.signum() <= 0 ? BigDecimal.ONE : qty;
    }

    private static String lineId(JsonNode it) {
        String id = BUNDLE_DEAL.equals(HttpJson.text(it, "promotion_type")) ? HttpJson.text(it, "line_item_id") : null;
        return ConnectorJson.firstNonBlank(id, HttpJson.text(it, "order_item_id"), HttpJson.text(it, "item_id")) + ":" + it.path("model_id").asLong(0);
    }

    /** 卖家 SKU：有规格时不能用 item_sku（多个规格共用） */
    private static String sellerSku(String modelSku, String itemSku, String itemId, long modelId) {
        return modelId == 0 ? ConnectorJson.firstNonBlank(modelSku, itemSku, itemId) : ConnectorJson.firstNonBlank(modelSku, itemKey(itemId, modelId));
    }

    private static OrderDraft.Line toLine(JsonNode it, BigDecimal qty) {
        OrderDraft.Line l = new OrderDraft.Line();
        String itemId = HttpJson.text(it, "item_id");
        long modelId = it.path("model_id").asLong(0);
        l.setPlatformItemId(itemKey(itemId, modelId));
        l.setPlatformLineId(lineId(it));
        l.setSellerSku(sellerSku(HttpJson.text(it, "model_sku"), HttpJson.text(it, "item_sku"), itemId, modelId));
        l.setTitle(ConnectorJson.join(HttpJson.text(it, "item_name"), HttpJson.text(it, "model_name")));
        l.setQty(qty);
        BigDecimal original = HttpJson.decimal(it, "model_original_price");
        BigDecimal discounted = HttpJson.decimal(it, "model_discounted_price");
        if (original == null) {
            original = discounted;
        }
        l.setPrice(original);
        if (original != null) {
            l.setAmount(original.multiply(l.getQty()));
            if (discounted != null && !isBundle(it) && original.compareTo(discounted) > 0) {
                l.setDiscount(original.subtract(discounted).multiply(l.getQty()));
            }
        }
        return l;
    }

    static EcomOrderStatus status(String s) {
        if (s == null) {
            return EcomOrderStatus.UNSHIPPED;
        }
        return switch (s) {
            // PENDING：平台审核中；IN_CANCEL：买家申请取消、等待处理，都不能发货，但可能回到待发货，不能当作已取消
            case "UNPAID", "INVOICE_PENDING", "PENDING", "IN_CANCEL" -> EcomOrderStatus.PENDING;
            // TO_RETURN：退货处理中，还没有退款
            case "SHIPPED", "TO_CONFIRM_RECEIVE", "COMPLETED", "TO_RETURN" -> EcomOrderStatus.SHIPPED;
            case "CANCELLED" -> EcomOrderStatus.CANCELLED;
            // READY_TO_SHIP、PROCESSED、RETRY_SHIP 及未知状态
            default -> EcomOrderStatus.UNSHIPPED;
        };
    }

    // ---------------------------------------------------------------- 发货

    /** 按包裹安排发货：非集成物流回传 ERP 运单号（CONFIRMED），平台物流取平台运单号（PLATFORM_MANAGED）；已安排的包裹不重复安排 */
    @Override
    public ShipmentResult confirmShipment(ConnectorContext ctx, EcomOrder order, List<EcomOrderItem> items) {
        if (order.getFulfillment() == FulfillmentType.PLATFORM) {
            return ShipmentResult.skipped(FULFILLED_BY_SHOPEE);
        }
        ensureToken(ctx);
        String base = ctx.baseUrl(INFO);
        JsonNode detail = get(base, ctx.credentials(), "/api/v2/order/get_order_detail", "order_sn_list=" + ConnectorSigns.enc(order.getPlatformOrderNo())
                + "&response_optional_fields=" + ConnectorSigns.enc("package_list,fulfillment_flag")).path("order_list").path(0);
        if (FULFILLED_BY_SHOPEE.equals(HttpJson.text(detail, "fulfillment_flag"))) {
            return ShipmentResult.skipped(FULFILLED_BY_SHOPEE);
        }
        boolean advance = detail.path("advance_package").asBoolean(false);
        List<String[]> packages = new ArrayList<>();
        for (JsonNode p : detail.path("package_list")) {
            packages.add(new String[]{ConnectorJson.str(p, "package_number"), HttpJson.text(p, "logistics_status")});
        }
        packages.removeIf(p -> PACKAGE_CANCELLED.equals(p[1]));
        if (packages.isEmpty()) {
            packages.add(new String[]{null, null});
        }
        boolean platform = false;
        String tracking = null;
        for (String[] p : packages) {
            if (!advance && (p[1] == null || !ARRANGED.contains(p[1])) && arrange(ctx, base, order, p[0])) {
                continue;
            }
            platform = true;
            String no = trackingNumber(ctx, base, order, p[0]);
            tracking = tracking == null ? no : tracking;
        }
        return platform ? ShipmentResult.platformManaged(tracking, null) : ShipmentResult.confirmed(order.getTrackingNo(), order.getCarrier());
    }

    /** 平台运单号，还没有生成（安排发货后可能要几分钟）、物流渠道不提供时为 null */
    private static String trackingNumber(ConnectorContext ctx, String base, EcomOrder order, String packageNo) {
        try {
            return ConnectorJson.str(get(base, ctx.credentials(), "/api/v2/logistics/get_tracking_number", packageQuery(order, packageNo)), "tracking_number");
        } catch (BizException e) {
            if (!PushErrors.rejected(e)) {
                throw e;
            }
            log.warn("{} order {} has no tracking number yet: {}", PLATFORM, order.getPlatformOrderNo(), e.getMessage());
            return null;
        }
    }

    private static String packageQuery(EcomOrder order, String packageNo) {
        return "order_sn=" + ConnectorSigns.enc(order.getPlatformOrderNo()) + (packageNo == null ? "" : "&package_number=" + ConnectorSigns.enc(packageNo));
    }

    /**
     * 安排一个包裹发货
     *
     * @return true 为非集成物流（使用 ERP 的运单号），false 为平台物流（运单号由平台分配）
     */
    private static boolean arrange(ConnectorContext ctx, String base, EcomOrder order, String packageNo) {
        JsonNode param = get(base, ctx.credentials(), "/api/v2/logistics/get_shipping_parameter", packageQuery(order, packageNo));
        JsonNode needed = param.path("info_needed");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("order_sn", order.getPlatformOrderNo());
        if (packageNo != null) {
            body.put("package_number", packageNo);
        }
        boolean canPickup = needed.path(PICKUP).isArray();
        boolean canDropoff = needed.path(DROPOFF).isArray();
        boolean nonIntegrated = needed.path("non_integrated").isArray() || (!canPickup && !canDropoff);
        if (nonIntegrated) {
            body.put("non_integrated", Map.of("tracking_number", requireTracking(order)));
        } else {
            String method = ctx.credentials().get("shipMethod") == null ? "" : ctx.credentials().get("shipMethod").trim().toLowerCase(Locale.ROOT);
            if (method.isEmpty()) {
                // 刚在卖家中心安排、状态还没有更新的包裹已经有运单号
                if (trackingNumber(ctx, base, order, packageNo) != null) {
                    return false;
                }
                throw new BizException("ecom.error.connectorShipmentNotArranged", PLATFORM, order.getPlatformOrderNo());
            }
            if (PICKUP.equals(method) && canPickup) {
                body.put(PICKUP, pickup(param.path(PICKUP), needed.path(PICKUP), order));
            } else if (DROPOFF.equals(method) && canDropoff) {
                body.put(DROPOFF, dropoff(param.path(DROPOFF), needed.path(DROPOFF), order));
            } else {
                throw new BizException("ecom.error.connectorCallFailed", PLATFORM, "shipMethod " + method + " is not available for " + order.getPlatformOrderNo()
                        + ", available: " + ConnectorJson.joinWith(", ", canPickup ? PICKUP : null, canDropoff ? DROPOFF : null));
            }
        }
        post(base, ctx.credentials(), "/api/v2/logistics/ship_order", body);
        return nonIntegrated;
    }

    private static String requireTracking(EcomOrder order) {
        if (order.getTrackingNo() == null || order.getTrackingNo().isBlank()) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, "tracking number missing");
        }
        return order.getTrackingNo().trim();
    }

    private static boolean contains(JsonNode array, String... values) {
        for (JsonNode v : array) {
            for (String s : values) {
                if (s.equals(v.asString())) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 上门揽收：地址取标记为 pickup_address 的，其次 default_address，再次第一个；时间段取平台推荐的，其次第一个，平台没有给时间段时不传 */
    private static Map<String, Object> pickup(JsonNode pickup, JsonNode needed, EcomOrder order) {
        Map<String, Object> m = new LinkedHashMap<>();
        JsonNode chosen = null;
        int best = -1;
        for (JsonNode a : pickup.path("address_list")) {
            int rank = contains(a.path("address_flag"), "pickup_address") ? 2 : contains(a.path("address_flag"), "default_address") ? 1 : 0;
            if (rank > best) {
                best = rank;
                chosen = a;
            }
        }
        if (chosen != null) {
            m.put("address_id", chosen.path("address_id").asLong());
            JsonNode slot = null;
            for (JsonNode t : chosen.path("time_slot_list")) {
                if (slot == null || contains(t.path("flags"), "recommended")) {
                    slot = t;
                }
            }
            if (slot != null && HttpJson.text(slot, "pickup_time_id") != null) {
                m.put("pickup_time_id", HttpJson.text(slot, "pickup_time_id"));
            }
        } else if (contains(needed, "address_id")) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, "no pickup address for " + order.getPlatformOrderNo());
        }
        if (contains(needed, "tracking_number", "tracking_no")) {
            m.put("tracking_number", requireTracking(order));
        }
        return m;
    }

    /** 自行寄件：平台没有要求参数时传空对象；要求选择网点而网点不唯一、要求寄件人姓名等 ERP 没有的信息时报错，到卖家中心安排 */
    private static Map<String, Object> dropoff(JsonNode dropoff, JsonNode needed, EcomOrder order) {
        Map<String, Object> m = new LinkedHashMap<>();
        if (contains(needed, "tracking_number", "tracking_no")) {
            m.put("tracking_number", requireTracking(order));
        } else if (contains(needed, "sender_real_name")) {
            throw new BizException("ecom.error.connectorShipmentNotArranged", PLATFORM, order.getPlatformOrderNo());
        }
        if (contains(needed, "branch_id")) {
            if (dropoff.path("branch_list").size() != 1) {
                throw new BizException("ecom.error.connectorShipmentNotArranged", PLATFORM, order.getPlatformOrderNo());
            }
            m.put("branch_id", dropoff.path("branch_list").path(0).path("branch_id").asLong());
        }
        if (contains(needed, "slug")) {
            if (dropoff.path("slug_list").size() != 1) {
                throw new BizException("ecom.error.connectorShipmentNotArranged", PLATFORM, order.getPlatformOrderNo());
            }
            m.put("slug", HttpJson.text(dropoff.path("slug_list").path(0), "slug"));
        }
        return m;
    }

    // ---------------------------------------------------------------- 库存

    /**
     * 按 itemId 分组调用 update_stock（每次最多 50 个规格）；多仓店铺带上在线商品记录的 location_id，其他仓的库存不变。
     * 单个商品被平台拒绝（删除、活动锁定库存等）时继续回传其余商品，最后一并报错
     */
    @Override
    public void pushInventory(ConnectorContext ctx, List<InventoryUpdate> updates) {
        ensureToken(ctx);
        Map<Long, List<Map<String, Object>>> byItem = new LinkedHashMap<>();
        for (InventoryUpdate u : updates) {
            if (u.platformItemId() == null || u.platformItemId().isBlank()) {
                throw new BizException("ecom.error.connectorPlatformItemIdRequired", PLATFORM, u.sellerSku());
            }
            String[] pc = u.parentAndChild();
            long[] ids = pc != null ? new long[]{parseLong(pc[0]), parseLong(pc[1])} : parseItemKey(u.platformItemId());
            int stock = u.intQty();
            Map<String, Object> model = new LinkedHashMap<>();
            model.put("model_id", ids[1]);
            Map<String, Object> sellerStock = new LinkedHashMap<>();
            if (u.platformWarehouseId() != null && !u.platformWarehouseId().isBlank()) {
                sellerStock.put("location_id", u.platformWarehouseId());
            }
            sellerStock.put("stock", stock);
            model.put("seller_stock", List.of(sellerStock));
            byItem.computeIfAbsent(ids[0], k -> new ArrayList<>()).add(model);
        }
        String base = ctx.baseUrl(INFO);
        PushErrors errors = new PushErrors(PLATFORM);
        for (Map.Entry<Long, List<Map<String, Object>>> e : byItem.entrySet()) {
            List<Map<String, Object>> models = e.getValue();
            for (int i = 0; i < models.size(); i += STOCK_BATCH) {
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("item_id", e.getKey());
                body.put("stock_list", models.subList(i, Math.min(i + STOCK_BATCH, models.size())));
                String item = String.valueOf(e.getKey());
                errors.run(item, () -> {
                    for (JsonNode f : post(base, ctx.credentials(), "/api/v2/product/update_stock", body).path("failure_list")) {
                        errors.add(itemKey(item, f.path("model_id").asLong(0)), HttpJson.text(f, "failed_reason"));
                    }
                });
            }
        }
        errors.throwIfAny();
    }

    // ---------------------------------------------------------------- 商品

    @Override
    public List<ListingDraft> fetchListings(ConnectorContext ctx) {
        ensureToken(ctx);
        String base = ctx.baseUrl(INFO);
        StoreCredentials c = ctx.credentials();
        List<String> itemIds = new ArrayList<>();
        int offset = 0;
        for (int page = 0; ; page++) {
            if (page >= MAX_PAGES) {
                ConnectorJson.warnPageLimit(PLATFORM, "items", MAX_PAGES);
                break;
            }
            String q = "offset=" + offset + "&page_size=" + ITEM_PAGE_SIZE
                    + "&item_status=NORMAL&item_status=UNLIST&item_status=BANNED&item_status=REVIEWING";
            JsonNode resp = get(base, c, "/api/v2/product/get_item_list", q);
            for (JsonNode it : resp.path("item")) {
                itemIds.add(HttpJson.text(it, "item_id"));
            }
            if (!resp.path("has_next_page").asBoolean(false)) {
                break;
            }
            int next = resp.path("next_offset").asInt(offset + ITEM_PAGE_SIZE);
            if (next <= offset) {
                break;
            }
            offset = next;
        }
        String domain = c.get("region") == null ? null : SHOP_DOMAINS.get(c.get("region").toUpperCase());
        List<ListingDraft> drafts = new ArrayList<>();
        for (int i = 0; i < itemIds.size(); i += DETAIL_BATCH) {
            List<String> batch = itemIds.subList(i, Math.min(i + DETAIL_BATCH, itemIds.size()));
            JsonNode resp = get(base, c, "/api/v2/product/get_item_base_info", "item_id_list=" + ConnectorSigns.enc(String.join(",", batch)));
            for (JsonNode item : resp.path("item_list")) {
                String itemId = HttpJson.text(item, "item_id");
                String title = HttpJson.text(item, "item_name");
                String status = listingStatus(HttpJson.text(item, "item_status"));
                String image = ConnectorJson.str(item, "image", "image_url_list", "0");
                String url = domain == null ? null : "https://" + domain + "/product/" + c.get("shopId") + "/" + itemId;
                if (item.path("has_model").asBoolean(false)) {
                    JsonNode models = get(base, c, "/api/v2/product/get_model_list", "item_id=" + ConnectorSigns.enc(itemId));
                    JsonNode tiers = models.path("tier_variation");
                    for (JsonNode m : models.path("model")) {
                        long modelId = m.path("model_id").asLong(0);
                        JsonNode price = m.path("price_info").path(0);
                        String modelStatus = "MODEL_UNAVAILABLE".equals(HttpJson.text(m, "model_status")) && ListingStatus.ACTIVE.name().equals(status)
                                ? ListingStatus.INACTIVE.name() : status;
                        drafts.add(new ListingDraft(sellerSku(HttpJson.text(m, "model_sku"), HttpJson.text(item, "item_sku"), itemId, modelId),
                                modelId == 0 ? itemId : String.valueOf(modelId), modelId == 0 ? null : itemId,
                                title, variant(m, tiers), HttpJson.decimal(price, "current_price"), HttpJson.text(price, "currency"),
                                HttpJson.decimal(m, "stock_info_v2", "summary_info", "total_available_stock"), null, modelStatus, image, url,
                                stockLocation(m)));
                    }
                } else {
                    JsonNode price = item.path("price_info").path(0);
                    drafts.add(new ListingDraft(ConnectorJson.firstNonBlank(HttpJson.text(item, "item_sku"), itemId), itemId, null, title, null,
                            HttpJson.decimal(price, "current_price"), HttpJson.text(price, "currency"),
                            HttpJson.decimal(item, "stock_info_v2", "summary_info", "total_available_stock"), null, status, image, url,
                            stockLocation(item)));
                }
            }
        }
        return drafts;
    }

    /** 多仓店铺（seller_stock 有多个仓位）回传库存时要指定的 location_id：第一个可售的仓位；单仓店铺不需要 */
    private static Map<String, String> stockLocation(JsonNode node) {
        JsonNode stocks = node.path("stock_info_v2").path("seller_stock");
        if (stocks.size() < 2) {
            return Map.of();
        }
        for (JsonNode s : stocks) {
            String id = ConnectorJson.str(s, "location_id");
            if (id != null && s.path("if_saleable").asBoolean(true)) {
                return Map.of(ListingDraft.EXTRA_WAREHOUSE_ID, id);
            }
        }
        return Map.of();
    }

    /** 规格名称：model_name，没有时按 tier_index 取 tier_variation 的选项拼接 */
    private static String variant(JsonNode model, JsonNode tiers) {
        String name = HttpJson.text(model, "model_name");
        if (name != null && !name.isBlank()) {
            return name;
        }
        List<String> parts = new ArrayList<>();
        JsonNode index = model.path("tier_index");
        for (int i = 0; i < index.size(); i++) {
            String option = HttpJson.text(tiers.path(i).path("option_list").path(index.path(i).asInt()), "option");
            if (option != null) {
                parts.add(option);
            }
        }
        return parts.isEmpty() ? null : String.join(" / ", parts);
    }

    static String listingStatus(String s) {
        if (s == null) {
            return null;
        }
        ListingStatus status = switch (s) {
            case "NORMAL" -> ListingStatus.ACTIVE;
            case "UNLIST", "BANNED" -> ListingStatus.INACTIVE;
            case "REVIEWING" -> ListingStatus.INCOMPLETE;
            case "DELETED", "SELLER_DELETE", "SHOPEE_DELETE" -> ListingStatus.DELETED;
            default -> null;
        };
        return status == null ? null : status.name();
    }

    // ---------------------------------------------------------------- HTTP

    private static JsonNode get(String base, StoreCredentials c, String path, String query) {
        String url = base + path + "?" + commonQuery(c, path, true) + (query == null || query.isEmpty() ? "" : "&" + query);
        return check(HttpJson.get(url, Map.of(), PLATFORM));
    }

    private static JsonNode post(String base, StoreCredentials c, String path, Object body) {
        return check(HttpJson.postJson(base + path + "?" + commonQuery(c, path, true), Map.of(), body, PLATFORM));
    }

    /** error 不为空时抛出异常，返回 response 节点 */
    private static JsonNode check(JsonNode resp) {
        String error = HttpJson.text(resp, "error");
        if (error != null && !error.isBlank()) {
            if ("error_rate_limit".equals(error)) {
                // 限流放在 200 响应体中，按 HTTP 429 抛出，上层据此保留续拉位置
                throw new ConnectorHttpException(PLATFORM, 429, Map.of(), HttpJson.abbreviate(error + ": " + HttpJson.text(resp, "message")));
            }
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(error + ": " + HttpJson.text(resp, "message")));
        }
        return resp.path("response");
    }

    // ---------------------------------------------------------------- 工具

    static String itemKey(String itemId, long modelId) {
        return modelId == 0 ? itemId : itemId + ":" + modelId;
    }

    /** "itemId" 或 "itemId:modelId" → [itemId, modelId]（无规格 modelId = 0） */
    static long[] parseItemKey(String key) {
        int i = key.indexOf(':');
        if (i < 0) {
            return new long[]{parseLong(key), 0};
        }
        return new long[]{parseLong(key.substring(0, i)), parseLong(key.substring(i + 1))};
    }

    private static long parseLong(String s) {
        try {
            return Long.parseLong(s.trim());
        } catch (NumberFormatException e) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, "invalid id: " + s);
        }
    }

    private static long nowSeconds() {
        return Instant.now().getEpochSecond();
    }

    /** Unix 秒 → 系统默认时区的本地时间，0 或缺失为 null */
    static LocalDateTime epochSeconds(JsonNode v) {
        return ConnectorJson.unixSeconds(v);
    }

}
