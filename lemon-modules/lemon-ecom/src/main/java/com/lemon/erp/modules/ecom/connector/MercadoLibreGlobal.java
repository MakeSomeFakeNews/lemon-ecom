package com.lemon.erp.modules.ecom.connector;

import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.modules.ecom.dto.OrderDraft;
import com.lemon.erp.modules.ecom.entity.EcomOrder;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.model.EcomOrderStatus;
import com.lemon.erp.modules.ecom.model.FulfillmentType;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 美客多跨境店铺 Mercado Libre Global Selling（站点 CBT，中国等海外卖家）：订单、发货、库存、在线商品。
 * 与本地店铺共用平台 {@code MERCADO_LIBRE}、连接器和令牌接口，授权信息 site = CBT 时 {@link MercadoLibreConnector} 转到这里；
 * 刊登、改价、下架在 publish/connector/MercadoLibreGlobalPublish。
 * 官方文档：<a href="https://global-selling.mercadolibre.com/devsite/api-docs">global-selling.mercadolibre.com/devsite</a>
 * <p>
 * <b>账号</b>：全局用户（global user，site_id = CBT）登录授权，下面有若干站点用户（marketplace user），每个对应「站点 + 物流方式」
 * （如墨西哥 remote、墨西哥 fulfillment）；全局用户的令牌可以操作全部站点用户。对应关系：GET /marketplace/users/{全局用户 ID}。
 * <p>
 * <b>一个跨境账号 = ERP 的一个店铺，覆盖全部站点</b>（店铺站点选「全球站」GLOBAL，币种 USD）。没有做成每个站点一个店铺，因为：
 * <ul>
 *   <li>平台只认最后一次换到的 refresh_token，且只能用一次。多个店铺各存一份授权时，任何一个刷新或重新授权都会让其他店铺失效</li>
 *   <li>库存在全局商品（CBT 开头）上，各站点共用一份；拆成多个店铺会用各自算出的数量互相覆盖</li>
 *   <li>同一个平台 SKU 在各站点是同一个全局商品，在线商品与物料只需映射一次；订单号在账号内唯一，一次查询取到全部站点，不会重复或遗漏</li>
 *   <li>各站点的商品价格、订单、佣金都以美元计，不存在按站点区分币种的需要</li>
 * </ul>
 * 代价：佣金率、店铺时区不能按站点设置；分站点的利润用利润报表的「国家」维度（收件国家）看。同一个账号不要在 ERP 中建两个店铺。
 * <p>
 * <b>订单</b>：GET /marketplace/orders/search（last_updated.from / .to，sort=updated_asc，每页 50 条，限 100 次 / 分钟），不带卖家条件，
 * 返回全部站点。结果按购物车合并：外层 id 可能是 pack_id，订单号取 orders 节点中的 id，再逐个 GET /marketplace/orders/{id}。
 * 偏移量只能到约 1000，一段时间内的结果更多时把时间段减半；续拉位置为下一段的起点（Unix 秒），取明细时被限流则保存已取到的，
 * 从最后一张订单的更新时间继续。文档没有说明默认是否包含已取消的订单，每段另按 order.status=cancelled 查一次。
 * 404（刚创建、还没有同步完成）和 451（买家账号已停用）的订单跳过并记日志。
 * <br>同一购物车的多个订单共用一个运单，仍按订单分别写入。平台仓配送按运单 logistic.type = fulfillment 或订单的站点用户为 fulfillment 判断
 * （还没有运单时也能确定）。状态映射与本地店铺相同（{@link MercadoLibreConnector#status}）。
 * <p>
 * <b>金额</b>：币种取订单的 currency_id（美元）。unit_price 为折后单价，商品金额 = unit_price × 数量，订单合计 = 商品金额，
 * 对应平台账单（billing/integration/group/ML/order/details）的 transaction_amount_usd。不计入合计的：
 * <ul>
 *   <li>税：平台明确说明跨境订单的 taxes / taxes_amount 不可信（为 0 或空），代扣税以账单为准</li>
 *   <li>买家支付的运费：平台没有说明是否归卖家</li>
 * </ul>
 * 佣金 sale_fee 是单件金额，卖家承担的国际运费在账单中扣除，都由结算单回写。
 * <p>
 * <b>发货</b>：me2（remote：drop_off / cross_docking）由平台生成面单和运单号，不能回传，返回平台物流托管并带回运单号；Fulfillment 跳过；
 * me1 / default（卖家自有物流）POST /marketplace/shipments/{id}/tracking 回传。最晚发货时间取 /sla，没有时取运单的 pay_before。
 * <p>
 * <b>商品与库存</b>：商品有两种模式，按每个商品判断（平台正在分批迁移，同一账号会并存）——
 * <ul>
 *   <li>旧模式：全局商品 CBT…，多规格在 variations 中（全局商品与站点商品的变体 ID 互不相同）。PUT /global/items/{CBT}，必须列出全部变体，
 *       没有列出的会被平台删除</li>
 *   <li>User Products 模式（标签 user_product_listing 或 family_name 有值）：每个规格一个全局商品，按 user_product_id 操作，
 *       PUT /global/user-products/{id}。ID 保存在在线商品附加信息 {@link #EXTRA_USER_PRODUCT}，有它时忽略父商品 ID
 *       （迁移前的父商品已被平台关闭）</li>
 * </ul>
 * 全部站点都由平台仓发货的商品记为平台仓配送，不回传库存。
 * <p>
 * 说明：按公开文档实现，尚未用真实账号联调。<b>需要真实账号核对</b>：
 * <ul>
 *   <li>买家支付的运费是否进入卖家的结算款（现在不计入订单合计）；平台出资的活动折扣下 unit_price 与账单是否一致</li>
 *   <li>订单搜索默认是否包含已取消的订单（多查一次不影响结果）；order.status 与 last_updated 能否组合</li>
 *   <li>User Products 商品直接提交 available_quantity：文档只说明 cross_docking 可用，其他物流方式可能要按仓库（locations）提交，
 *       平台拒绝时库存回传会报错</li>
 *   <li>GET /items?ids= 返回的全局商品是否带 user_product_listing 标签或 family_name</li>
 *   <li>me1 的 tracking_url 是否必填（现在提交 17TRACK 查询地址）</li>
 * </ul>
 */
@Slf4j
public final class MercadoLibreGlobal {

    /** 授权信息 site 的取值：跨境店铺 */
    public static final String SITE = "CBT";
    /** 跨境店铺的商品价格一律为美元 */
    public static final String CURRENCY = "USD";
    /** 授权信息：定价方式 {@link #PRICING_PRICE}（默认）/ {@link #PRICING_NET} */
    public static final String PRICING = "cbtPricing";
    public static final String PRICING_PRICE = "PRICE";
    public static final String PRICING_NET = "NET_PROCEEDS";
    /** 授权信息：刊登与改价的站点（逗号分隔，为空为全部已开通的站点） */
    public static final String SITES = "cbtSites";
    /** 在线商品附加信息：User Products 模式的商品 ID（U…） */
    public static final String EXTRA_USER_PRODUCT = "userProductId";
    public static final String FULFILLMENT = "fulfillment";
    static final String AUTH_DOMAIN = "https://global-selling.mercadolibre.com";
    private static final String PLATFORM = MercadoLibreConnector.PLATFORM;
    /** 平台全托管（MercadoLibre 定价、发货，只能填净收益） */
    private static final String MANAGED = "CBT CN Fulfillment Managed";
    private static final String USER_PRODUCT_TAG = "user_product_listing";
    private static final String CANCELLED = "cancelled";
    private static final String NO_SHIPPING = "no_shipping";
    private static final String TRACKING_URL = "https://t.17track.net/en#nums=";
    private static final int PAGE_SIZE = 50;
    /** 一个时间段最多的结果数，超过时把时间段减半 */
    static final int MAX_OFFSET = 1000;
    /** 一次同步最多取的订单数（每张订单另有 2 - 3 次请求），超过时下次继续 */
    static final int MAX_ORDERS = 1000;
    private static final int MAX_ITEM_PAGES = 2000;
    private static final int ITEMS_PER_MULTIGET = 20;
    /** 付款后等待平台创建运单的时间，超过后不再等 */
    private static final int SHIPMENT_CREATE_HOURS = 1;
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'-00:00'");

    /**
     * 站点用户：一个站点的一种物流方式
     *
     * @param logisticType remote 跨境直发 / fulfillment 平台仓
     * @param managed      平台全托管
     */
    public record Marketplace(String userId, String siteId, String logisticType, boolean managed) {
        public boolean fulfillment() {
            return FULFILLMENT.equals(logisticType);
        }
    }

    /** 全局用户及其站点用户 */
    public record Account(String userId, List<Marketplace> marketplaces) {

        public boolean managed() {
            return marketplaces.stream().anyMatch(Marketplace::managed);
        }

        /** 站点用户是否由平台仓发货 */
        public boolean fulfillment(String marketplaceUserId) {
            return marketplaces.stream().anyMatch(m -> m.userId().equals(marketplaceUserId) && m.fulfillment());
        }
    }

    private MercadoLibreGlobal() {
    }

    // ---------------------------------------------------------------- 账号

    /** 店铺是否为跨境店铺 */
    public static boolean is(ConnectorContext ctx) {
        return is(ctx.credentials());
    }

    static boolean is(StoreCredentials c) {
        return SITE.equalsIgnoreCase(c.get("site"));
    }

    /** ERP 中的售价是否为净收益（卖家到手金额，平台加上佣金、运费算出售价） */
    public static boolean netProceeds(ConnectorContext ctx) {
        return PRICING_NET.equalsIgnoreCase(ctx.credentials().get(PRICING));
    }

    /** 换取令牌后确认登录的是全局账号；只在明确不是时报错 */
    static void requireGlobalUser(String base, String accessToken) {
        String site;
        try {
            site = HttpJson.text(HttpJson.get(base + "/users/me", Map.of("Authorization", "Bearer " + accessToken, "Accept", "application/json"),
                    PLATFORM), "site_id");
        } catch (BizException e) {
            log.warn("Mercado Libre account check failed: {}", e.getMessage());
            return;
        }
        if (site != null && !SITE.equalsIgnoreCase(site)) {
            throw new BizException("ecom.error.mercadoLibreNotGlobal", site);
        }
    }

    /** 全局用户的站点用户列表，账号不是跨境账号时报错 */
    public static Account account(String base, Map<String, String> headers, String userId) {
        JsonNode u = HttpJson.get(base + "/marketplace/users/" + ConnectorSigns.enc(userId), headers, PLATFORM);
        String site = ConnectorJson.str(u, "site_id");
        if (site != null && !SITE.equalsIgnoreCase(site)) {
            throw new BizException("ecom.error.mercadoLibreNotGlobal", site);
        }
        List<Marketplace> list = new ArrayList<>();
        for (JsonNode m : u.path("marketplaces")) {
            list.add(new Marketplace(String.valueOf(ConnectorJson.str(m, "user_id")), String.valueOf(ConnectorJson.str(m, "site_id")),
                    ConnectorJson.str(m, "logistic_type"), MANAGED.equalsIgnoreCase(ConnectorJson.str(m, "business_model"))));
        }
        return new Account(userId, list);
    }

    // ---------------------------------------------------------------- 订单

    static List<OrderDraft> fetchOrders(ConnectorContext ctx, String base, Map<String, String> headers, String userId, LocalDateTime since) {
        Account account = account(base, headers, userId);
        long resumed = ConnectorJson.parseLong(ctx.orderCursor(), 0);
        Instant from = (resumed > 0 ? Instant.ofEpochSecond(resumed) : since.atZone(ZoneId.systemDefault()).toInstant()).truncatedTo(ChronoUnit.SECONDS);
        Instant end = Instant.now().truncatedTo(ChronoUnit.SECONDS).plusSeconds(1);
        Set<String> done = new LinkedHashSet<>();
        List<OrderDraft> drafts = new ArrayList<>();
        while (from.isBefore(end)) {
            if (done.size() >= MAX_ORDERS) {
                ctx.continueOrdersAt(String.valueOf(from.getEpochSecond()));
                break;
            }
            Window w = searchWindow(base, headers, from, end);
            Instant reached = from;
            try {
                // 已取消的先取：被限流中断时，续拉位置之前的订单必须全部取过
                for (String id : w.cancelled()) {
                    fetchOrder(ctx.store(), account, base, headers, id, done, drafts);
                }
                for (String id : w.orders()) {
                    Instant updated = fetchOrder(ctx.store(), account, base, headers, id, done, drafts);
                    // 搜索之后又更新过的订单不能作为续拉位置
                    if (updated != null && updated.isAfter(reached) && !updated.isAfter(w.to())) {
                        reached = updated;
                    }
                }
            } catch (ConnectorHttpException e) {
                if (e.statusCode() != 429 || drafts.isEmpty()) {
                    throw e;
                }
                ctx.continueOrdersAt(String.valueOf(reached.getEpochSecond()));
                break;
            }
            from = w.to();
        }
        return drafts;
    }

    /** 一段更新时间内的订单号：orders 按更新时间升序，cancelled 为已取消的 */
    private record Window(Instant to, List<String> orders, List<String> cancelled) {
    }

    private static Window searchWindow(String base, Map<String, String> headers, Instant from, Instant end) {
        Instant to = end;
        while (true) {
            long seconds = ChronoUnit.SECONDS.between(from, to);
            String query = base + "/marketplace/orders/search?last_updated.from=" + ConnectorSigns.enc(timestamp(from))
                    + "&last_updated.to=" + ConnectorSigns.enc(timestamp(to)) + "&sort=updated_asc&limit=" + PAGE_SIZE;
            JsonNode first = HttpJson.get(query + "&offset=0", headers, PLATFORM);
            if (total(first) > MAX_OFFSET && seconds > 1) {
                to = from.plusSeconds(seconds / 2);
                continue;
            }
            String cancelled = query + "&order.status=" + CANCELLED;
            return new Window(to, searchAll(query, headers, first),
                    searchAll(cancelled, headers, HttpJson.get(cancelled + "&offset=0", headers, PLATFORM)));
        }
    }

    /**
     * 翻完一个查询的全部页。翻页期间有订单被更新而离开这个时间段时，后面的结果会前移而漏掉，总数变少就再取一遍；
     * 返回的顺序以最后一遍为准，只在前一遍出现的放在最前面
     */
    private static List<String> searchAll(String query, Map<String, String> headers, JsonNode first) {
        List<String> ids = new ArrayList<>();
        int before = total(first);
        int after = readPages(query, headers, first, ids);
        if (after < before) {
            List<String> again = new ArrayList<>();
            readPages(query, headers, HttpJson.get(query + "&offset=0", headers, PLATFORM), again);
            ids.removeAll(again);
            ids.addAll(again);
        }
        return ids;
    }

    /** 返回最后一页给出的总数 */
    private static int readPages(String query, Map<String, String> headers, JsonNode first, List<String> ids) {
        JsonNode page = first;
        int offset = 0;
        while (true) {
            JsonNode results = page.path("results");
            for (JsonNode r : results) {
                boolean found = false;
                for (JsonNode o : r.path("orders")) {
                    String id = ConnectorJson.str(o, "id");
                    if (id != null) {
                        found = true;
                        if (!ids.contains(id)) {
                            ids.add(id);
                        }
                    }
                }
                String id = ConnectorJson.str(r, "id");
                if (!found && id != null && !ids.contains(id)) {
                    ids.add(id);
                }
            }
            offset += PAGE_SIZE;
            if (results.isEmpty() || offset >= total(page)) {
                return total(page);
            }
            page = HttpJson.get(query + "&offset=" + offset, headers, PLATFORM);
        }
    }

    private static int total(JsonNode page) {
        return page.path("paging").path("total").asInt(0);
    }

    private static String timestamp(Instant t) {
        return t.atOffset(ZoneOffset.UTC).format(TS);
    }

    /**
     * 取一张订单的明细与运单（已取过的跳过）
     *
     * @return 订单的更新时间，跳过时为 null
     */
    private static Instant fetchOrder(EcomStore store, Account account, String base, Map<String, String> headers, String id, Set<String> done,
                                      List<OrderDraft> drafts) {
        if (done.contains(id)) {
            return null;
        }
        JsonNode o;
        try {
            o = HttpJson.get(base + "/marketplace/orders/" + ConnectorSigns.enc(id), headers, PLATFORM);
        } catch (ConnectorHttpException e) {
            if (e.statusCode() == 404 || e.statusCode() == 451) {
                log.warn("Mercado Libre order {} is not available (HTTP {}), skipped", id, e.statusCode());
                done.add(id);
                return null;
            }
            throw e;
        }
        if (!shipmentPending(o)) {
            String shipmentId = ConnectorJson.str(o, "shipping", "id");
            JsonNode shipment = shipmentId == null || CANCELLED.equals(ConnectorJson.str(o, "status")) ? null : shipment(base, headers, shipmentId);
            OrderDraft d = toDraft(store, account, o, shipment);
            if (shipment != null && d.getStatus() == EcomOrderStatus.UNSHIPPED && d.getFulfillment() == FulfillmentType.SELLER) {
                LocalDateTime sla = MercadoLibreConnector.shipBy(base + "/marketplace", headers, shipmentId);
                d.setShipBy(sla != null ? sla : ConnectorJson.isoTime(ConnectorJson.str(shipment, "lead_time", "estimated_delivery_time", "pay_before")));
            }
            drafts.add(d);
        }
        done.add(id);
        LocalDateTime updated = ConnectorJson.isoTime(ConnectorJson.str(o, "last_updated"));
        return updated == null ? null : updated.atZone(ZoneId.systemDefault()).toInstant();
    }

    private static JsonNode shipment(String base, Map<String, String> headers, String id) {
        return MercadoLibreConnector.shipment(base + "/marketplace", headers, id);
    }

    /** 刚付款、平台还没有创建运单：下次同步再取 */
    private static boolean shipmentPending(JsonNode o) {
        if (ConnectorJson.str(o, "shipping", "id") != null || !"paid".equals(ConnectorJson.str(o, "status")) || MercadoLibreConnector.hasTag(o, NO_SHIPPING)) {
            return false;
        }
        LocalDateTime paid = ConnectorJson.isoTime(ConnectorJson.firstNonBlank(ConnectorJson.str(o, "date_closed"), ConnectorJson.str(o, "date_created")));
        return paid != null && paid.isAfter(LocalDateTime.now().minusHours(SHIPMENT_CREATE_HOURS));
    }

    static OrderDraft toDraft(EcomStore store, Account account, JsonNode o, JsonNode shipment) {
        OrderDraft d = new OrderDraft();
        d.setStoreId(store.getId());
        d.setPlatformOrderNo(ConnectorJson.str(o, "id"));
        d.setOrderTime(ConnectorJson.isoTime(ConnectorJson.str(o, "date_created")));
        d.setCurrency(ConnectorJson.firstNonBlank(ConnectorJson.str(o, "currency_id"), CURRENCY));
        d.setBuyerName(ConnectorJson.firstNonBlank(ConnectorJson.join(ConnectorJson.str(o, "buyer", "first_name"), ConnectorJson.str(o, "buyer", "last_name")),
                ConnectorJson.str(o, "buyer", "nickname")));
        for (JsonNode p : o.path("payments")) {
            LocalDateTime approved = "approved".equals(ConnectorJson.str(p, "status")) ? ConnectorJson.isoTime(ConnectorJson.str(p, "date_approved")) : null;
            if (approved != null && (d.getPaidTime() == null || approved.isBefore(d.getPaidTime()))) {
                d.setPaidTime(approved);
            }
        }
        boolean platform = account.fulfillment(ConnectorJson.str(o, "seller", "id"));
        if (shipment != null) {
            platform |= FULFILLMENT.equals(ConnectorJson.str(shipment, "logistic", "type"));
            JsonNode dest = shipment.path("destination");
            JsonNode addr = dest.path("shipping_address");
            d.setShipName(ConnectorJson.str(dest, "receiver_name"));
            d.setShipPhone(unmasked(ConnectorJson.str(dest, "receiver_phone")));
            d.setShipCountry(ConnectorJson.str(addr, "country", "id"));
            d.setShipState(ConnectorJson.str(addr, "state", "name"));
            d.setShipCity(ConnectorJson.str(addr, "city", "name"));
            d.setShipPostcode(ConnectorJson.str(addr, "zip_code"));
            d.setShipAddress(ConnectorJson.join(ConnectorJson.firstNonBlank(ConnectorJson.str(addr, "address_line"),
                            ConnectorJson.join(ConnectorJson.str(addr, "street_name"), ConnectorJson.str(addr, "street_number"))),
                    ConnectorJson.str(addr, "comment"), ConnectorJson.str(addr, "neighborhood", "name")));
            d.setDeliverBy(ConnectorJson.isoTime(ConnectorJson.str(shipment, "lead_time", "estimated_delivery_time", "date")));
            String taxId = ConnectorJson.str(dest, "receiver_identification", "number");
            if (taxId != null && selfShipping(shipment)) {
                // 只有卖家自己下物流单时才需要收件人税号
                d.setNote(ConnectorJson.firstNonBlank(ConnectorJson.str(dest, "receiver_identification", "type"), "Tax ID") + ": " + taxId);
            }
        }
        d.setFulfillment(platform ? FulfillmentType.PLATFORM : FulfillmentType.SELLER);
        EcomOrderStatus status = MercadoLibreConnector.status(ConnectorJson.str(o, "status"), shipment);
        d.setStatus(status == EcomOrderStatus.UNSHIPPED && MercadoLibreConnector.hasTag(o, "fraud_risk_detected") ? EcomOrderStatus.PENDING : status);
        for (JsonNode oi : o.path("order_items")) {
            d.getLines().add(toLine(oi));
        }
        return d;
    }

    private static OrderDraft.Line toLine(JsonNode oi) {
        JsonNode item = oi.path("item");
        String itemId = ConnectorJson.str(item, "id");
        String variationId = ConnectorJson.str(item, "variation_id");
        String platformItemId = variationId == null ? itemId : itemId + ":" + variationId;
        OrderDraft.Line l = new OrderDraft.Line();
        l.setPlatformItemId(platformItemId);
        l.setPlatformLineId(platformItemId);
        // 没有 SKU 时用全局商品 ID，与在线商品的规则一致；旧模式的变体 ID 与全局商品对不上，只能手工映射
        l.setSellerSku(ConnectorJson.firstNonBlank(ConnectorJson.str(item, "seller_sku"), ConnectorJson.str(item, "seller_custom_field"),
                variationId == null ? ConnectorJson.str(item, "parent_item_id") : null, platformItemId));
        l.setTitle(ConnectorJson.str(item, "title"));
        BigDecimal qty = ConnectorJson.decimal(oi, "quantity");
        l.setQty(qty == null || qty.signum() == 0 ? BigDecimal.ONE : qty);
        BigDecimal price = ConnectorJson.decimal(oi, "unit_price");
        // 平台没有返回单价时留空，不当成 0
        l.setPrice(price);
        l.setAmount(price == null ? null : price.multiply(l.getQty()).setScale(2, RoundingMode.HALF_UP));
        return l;
    }

    /** 平台遮盖的电话（XXXXXXX、****）不保存 */
    private static String unmasked(String phone) {
        return phone == null || phone.matches("[Xx*\\s-]+") ? null : phone;
    }

    // ---------------------------------------------------------------- 发货

    static ShipmentResult confirmShipment(String base, Map<String, String> headers, EcomOrder order) {
        JsonNode o = HttpJson.get(base + "/marketplace/orders/" + ConnectorSigns.enc(order.getPlatformOrderNo()), headers, PLATFORM);
        String shipmentId = ConnectorJson.str(o, "shipping", "id");
        if (shipmentId == null) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, "order " + order.getPlatformOrderNo() + " has no shipment");
        }
        String url = base + "/marketplace/shipments/" + ConnectorSigns.enc(shipmentId);
        JsonNode shipment = HttpJson.get(url, MercadoLibreConnector.shipmentHeaders(headers), PLATFORM);
        String type = ConnectorJson.str(shipment, "logistic", "type");
        if (FULFILLMENT.equals(type)) {
            return ShipmentResult.skipped("Fulfillment by Mercado Libre");
        }
        String current = ConnectorJson.str(shipment, "tracking_number");
        if (!selfShipping(shipment)) {
            return ShipmentResult.platformManaged(current,
                    ConnectorJson.firstNonBlank(ConnectorJson.str(shipment, "tracking_method"), ConnectorJson.str(shipment, "fm_carrier"))).withMessage(type);
        }
        String trackingNo = ConnectorJson.firstNonBlank(order.getTrackingNo());
        if (trackingNo == null) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, "tracking number missing");
        }
        String status = ConnectorJson.str(shipment, "status");
        if (CANCELLED.equals(status)) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, "shipment " + shipmentId + " is cancelled");
        }
        if (trackingNo.equals(current) && ("shipped".equals(status) || "delivered".equals(status))) {
            return ShipmentResult.confirmed(trackingNo, order.getCarrier());
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("tracking_id", trackingNo);
        body.put("tracking_url", TRACKING_URL + ConnectorSigns.enc(trackingNo));
        if (order.getCarrier() != null && !order.getCarrier().isBlank()) {
            body.put("carrier", order.getCarrier().trim());
        }
        HttpJson.postJson(url + "/tracking", MercadoLibreConnector.shipmentHeaders(headers), body, PLATFORM);
        return ShipmentResult.confirmed(trackingNo, order.getCarrier());
    }

    /** 卖家自有物流（me1） */
    private static boolean selfShipping(JsonNode shipment) {
        return "me1".equals(ConnectorJson.str(shipment, "logistic", "mode"));
    }

    // ---------------------------------------------------------------- 库存

    static void pushInventory(String base, Map<String, String> headers, List<InventoryUpdate> updates) {
        PushErrors errors = new PushErrors(PLATFORM);
        Map<String, Map<String, Integer>> byItem = new LinkedHashMap<>();
        for (InventoryUpdate u : updates) {
            String userProduct = u.extra(EXTRA_USER_PRODUCT);
            if (userProduct != null) {
                attempt(errors, u.sellerSku(), () -> updateUserProduct(base, headers, userProduct, Map.of("available_quantity", u.intQty())));
                continue;
            }
            String id = u.platformItemId();
            if (id == null || id.isBlank()) {
                errors.add(u.sellerSku(), "item id missing");
                continue;
            }
            String[] ids = u.parentAndChild();
            byItem.computeIfAbsent(ids == null ? id.trim() : ids[0], k -> new LinkedHashMap<>()).put(ids == null ? "" : ids[1], u.intQty());
        }
        byItem.forEach((itemId, qty) -> attempt(errors, itemId, () -> {
            Object body = qty.containsKey("") ? Map.of("available_quantity", qty.get(""))
                    : Map.of("variations", MercadoLibreConnector.variations(base + "/items/" + ConnectorSigns.enc(itemId), headers, qty, "available_quantity"));
            updateItem(base, headers, itemId, body);
        }));
        errors.throwIfAny();
    }

    /** 单个商品被平台拒绝时记下原因继续；授权、限流、平台故障、网络错误直接抛出 */
    private static void attempt(PushErrors errors, String what, Runnable call) {
        try {
            errors.run(what, call);
        } catch (ConnectorHttpException e) {
            if (e.isUnauthorized() || e.statusCode() == 429 || e.statusCode() >= 500) {
                throw e;
            }
            errors.add(what, e.bodySummary());
        }
    }

    /** 修改全局商品（CBT…）或站点商品（MLM… 等） */
    public static void updateItem(String base, Map<String, String> headers, String itemId, Object body) {
        HttpJson.putJson(base + "/global/items/" + ConnectorSigns.enc(itemId), headers, body, PLATFORM);
    }

    /** 修改 User Products 模式的商品；平台用 200 / 206 返回部分站点失败，这里识别后报错 */
    public static void updateUserProduct(String base, Map<String, String> headers, String userProductId, Object body) {
        JsonNode resp = HttpJson.putJson(base + "/global/user-products/" + ConnectorSigns.enc(userProductId), headers, body, PLATFORM);
        boolean failed = failed(resp);
        for (String part : List.of("listing_sites", "locations")) {
            for (JsonNode n : resp.path(part)) {
                failed |= failed(n);
            }
        }
        if (failed) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(resp.toString()));
        }
    }

    private static boolean failed(JsonNode n) {
        JsonNode success = n.path("success");
        JsonNode errors = n.path("errors");
        return success.isBoolean() && !success.asBoolean() || errors.isContainer() && !errors.isEmpty();
    }

    // ---------------------------------------------------------------- 在线商品

    static List<ListingDraft> fetchListings(ConnectorContext ctx, String base, Map<String, String> headers, String userId) {
        Account account = account(base, headers, userId);
        boolean anyFulfillment = account.marketplaces().stream().anyMatch(Marketplace::fulfillment);
        boolean allFulfillment = anyFulfillment && account.marketplaces().stream().allMatch(Marketplace::fulfillment);
        List<ListingDraft> listings = new ArrayList<>();
        List<String> ids = itemIds(base, headers, userId);
        for (int i = 0; i < ids.size(); i += ITEMS_PER_MULTIGET) {
            String joined = String.join(",", ids.subList(i, Math.min(ids.size(), i + ITEMS_PER_MULTIGET)));
            for (JsonNode entry : HttpJson.get(base + "/items?ids=" + ConnectorSigns.enc(joined) + "&include_attributes=all", headers, PLATFORM)) {
                if (entry.path("code").asInt(200) != 200) {
                    continue;
                }
                JsonNode item = entry.path("body");
                // 全局商品本身没有物流方式，账号同时有直发和平台仓时才需要逐个查它的站点商品
                String fulfillment = allFulfillment ? FulfillmentType.PLATFORM.name() : !anyFulfillment ? FulfillmentType.SELLER.name()
                        : fulfillment(base, headers, account, ConnectorJson.str(item, "id"));
                addListings(listings, item, fulfillment, !netProceeds(ctx) && !account.managed());
            }
        }
        return MercadoLibreConnector.preferActive(listings);
    }

    private static List<String> itemIds(String base, Map<String, String> headers, String userId) {
        List<String> ids = new ArrayList<>();
        String scrollId = null;
        for (int page = 0; ; page++) {
            if (page >= MAX_ITEM_PAGES) {
                ConnectorJson.warnPageLimit(PLATFORM, "global items", MAX_ITEM_PAGES);
                return ids;
            }
            JsonNode resp = HttpJson.get(base + "/marketplace/users/" + ConnectorSigns.enc(userId) + "/items/search?search_type=scan&limit=" + PAGE_SIZE
                    + (scrollId == null ? "" : "&scroll_id=" + ConnectorSigns.enc(scrollId)), headers, PLATFORM);
            JsonNode results = resp.path("results");
            results.forEach(n -> ids.add(n.asString()));
            scrollId = ConnectorJson.str(resp, "scroll_id");
            if (results.size() < PAGE_SIZE || scrollId == null) {
                return ids;
            }
        }
    }

    /** 站点商品全部由平台仓发货时为平台仓配送；查不到站点商品时为 null（保留原值） */
    private static String fulfillment(String base, Map<String, String> headers, Account account, String itemId) {
        JsonNode sites;
        try {
            sites = item(base, headers, itemId).path("marketplace_items");
        } catch (ConnectorHttpException e) {
            if (e.isNotFound()) {
                return null;
            }
            throw e;
        }
        if (sites.isEmpty()) {
            return null;
        }
        for (JsonNode s : sites) {
            if (!isFulfillment(account, s)) {
                return FulfillmentType.SELLER.name();
            }
        }
        return FulfillmentType.PLATFORM.name();
    }

    /** 商品详情（全局商品带 marketplace_items） */
    public static JsonNode item(String base, Map<String, String> headers, String itemId) {
        return HttpJson.get(base + "/marketplace/items/" + ConnectorSigns.enc(itemId), headers, PLATFORM);
    }

    /** 站点商品是否由平台仓发货：没有返回 logistic_type 时按站点用户判断 */
    public static boolean isFulfillment(Account account, JsonNode siteItem) {
        String type = ConnectorJson.str(siteItem, "logistic_type");
        return type != null ? FULFILLMENT.equals(type) : account.fulfillment(ConnectorJson.str(siteItem, "user_id"));
    }

    /** User Products 模式的商品 ID（U…），旧模式为 null */
    public static String userProductId(JsonNode item) {
        String id = ConnectorJson.str(item, "user_product_id");
        if (id == null || !MercadoLibreConnector.hasTag(item, USER_PRODUCT_TAG) && ConnectorJson.str(item, "family_name") == null) {
            return null;
        }
        return siteless(id);
    }

    /** CBTU123 → U123（两种写法平台都接受，统一保存不带站点的） */
    public static String siteless(String userProductId) {
        return userProductId != null && userProductId.startsWith(SITE + "U") ? userProductId.substring(SITE.length()) : userProductId;
    }

    /** @param withPrice 按净收益定价的店铺不能用平台的售价覆盖 ERP 中的净收益 */
    private static void addListings(List<ListingDraft> out, JsonNode item, String fulfillment, boolean withPrice) {
        String userProduct = userProductId(item);
        Map<String, String> extra = userProduct == null ? Map.of() : Map.of(EXTRA_USER_PRODUCT, userProduct);
        List<ListingDraft> drafts = new ArrayList<>();
        MercadoLibreConnector.addListings(drafts, item);
        for (ListingDraft d : drafts) {
            out.add(new ListingDraft(d.sellerSku(), d.platformItemId(), d.parentItemId(), d.title(), d.variant(), withPrice ? d.price() : null,
                    d.currency(), d.platformQty(), fulfillment, d.status(), d.imageUrl(), d.url(), extra));
        }
    }
}
