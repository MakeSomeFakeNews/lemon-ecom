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
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Ozon Seller API（https://api-seller.ozon.ru）：请求头 Client-Id、Api-Key（卖家后台「设置 → API 密钥」生成），全部为 POST + JSON。
 * 授权信息：clientId、apiKey、warehouseId（FBS 仓库 ID，回传库存时必填，在卖家后台「物流 → 仓库」或 /v1/warehouse/list 查看）。
 * <ul>
 *   <li>订单：FBS / rFBS（卖家仓发货）POST /v4/posting/fbs/list，FBO（Ozon 仓配送，映射为 PLATFORM）POST /v3/posting/fbo/list
 *       （旧的 /v3/posting/fbs/list、/v2/posting/fbo/list 官方公告 2026-08-31 停用，之后返回 400 obsolete method）。按 since / to 过滤，每页最多 100 条，
 *       postings、has_next、cursor 在响应最外层，用 cursor 翻页（没有 offset）。一个 Ozon 订单可能拆成多个货件（posting），
 *       本连接器以货件号 posting_number 作为平台订单号，发货、取消都按货件进行</li>
 *   <li>发货：先查 POST /v3/posting/fbs/get，待备货的调 POST /v4/posting/fbs/ship 备货（全部商品装一个包裹）。备货是异步的，返回 200 不代表成功，
 *       再次查询货件状态确认（substatus = ship_failed 为失败）；已备货的不重复备货，所以重新回传是安全的。
 *       Ozon 或其合作物流配送的（tpl_integration_type = ozon / aggregator / hybryd）运单由平台生成，返回平台物流托管与平台运单号；
 *       卖家自己配送的（non_integrated、3pl_tracking）再用 POST /v2/fbs/posting/tracking-number/set 回传运单号，
 *       non_integrated 另调 POST /v2/fbs/posting/delivering 改为运输中。FBO 货件跳过</li>
 *   <li>库存：POST /v2/products/stocks（offer_id + warehouse_id，每次最多 100 条），仓库取在线商品附加 ID 的 warehouseId，其次授权信息 warehouseId；
 *       stock 为扣除已预留后的可售数，同一商品 + 仓库 30 秒内只能更新一次</li>
 *   <li>在线商品：POST /v3/product/list（last_id 分页）+ POST /v3/product/info/list（按 product_id 批量取详情）。
 *       visibility = ALL 不含已归档的商品，另取一遍 ARCHIVED，否则归档后本地一直显示在售</li>
 * </ul>
 * 编码约定：明细 sellerSku 为卖家货号 offer_id（Ozon 必填，无退路）；platformItemId 与 platformLineId 均为 Ozon SKU（products[].sku，
 * 备货接口的 product_id 即 SKU；货件中没有独立的行 ID）；在线商品的 platformItemId 为 Ozon SKU、parentItemId 为 product_id。回传库存只按 offer_id。
 * <p>
 * 金额为商品单价（products[].price 对象 {amount, currency}）× 数量，币种为店铺的结算币种（跨境店铺通常为 CNY 或 USD，本土店铺为 RUB）；时间为 UTC。
 * 收件国家是名称（Россия、Беларусь 等，不是代码），换算为两位代码。
 * 注意：列表按货件开始处理的时间过滤，不按更新时间（last_changed_status_date 必须与 since / to 一起传，FBO 会忽略它），
 * 因此声明回看 {@value #LOOKBACK_HOURS} 小时（{@link ConnectorInfo#lookbackHours()}）以更新状态；FBS 另按状态查询最近 {@value #CANCEL_LOOKBACK_DAYS} 天
 * 创建、近期被取消的货件，避免备货期较长时漏掉买家取消。
 * <p>
 * 沙箱：Ozon Seller API 没有公开的沙箱环境，联调用真实店铺（或 Ozon 提供的测试账号），因此沙箱地址为空。API 密钥有效期 180 天，到期要重新生成。
 * 说明：按 Ozon Seller API 公开文档实现，尚未用真实店铺联调。需要真实账号联调确认：
 * <ul>
 *   <li>游标的有效时间；FBS 的 last_changed_status_date 是否生效（不生效时只是多取一些已取消的货件）</li>
 *   <li>多箱商品（is_multibox）、需要填写原产国 / 诚信标志的商品备货前要在卖家后台补充信息，否则备货被拒绝</li>
 *   <li>跨境店铺价格的币种与金额精度</li>
 * </ul>
 */
@Component
public class OzonConnector implements ChannelConnector {

    static final String PLATFORM = "Ozon";
    private static final String GATEWAY = "https://api-seller.ozon.ru";
    private static final int POSTING_PAGE_SIZE = 100;
    private static final int LISTING_PAGE_SIZE = 1000;
    private static final int STOCK_BATCH = 100;
    /** 一次同步最多取的货件页数，超过时下次从游标继续 */
    private static final int MAX_PAGES = 100;
    /** 定时同步额外回看的小时数（货件列表只能按创建时间过滤） */
    static final int LOOKBACK_HOURS = 168;
    /** 查询近期取消的 FBS 货件时，按创建时间往前的天数 */
    static final int CANCEL_LOOKBACK_DAYS = 60;
    /** 备货后查询结果的次数与间隔（毫秒） */
    private static final int SHIP_CHECKS = 5;
    private static final long SHIP_CHECK_INTERVAL = 1000;
    /** 卖家自己配送、由卖家登记运单号的货件（tpl_integration_type） */
    private static final Set<String> SELF_TRACKED = Set.of("non_integrated", "3pl_tracking");
    private static final Map<String, String> COUNTRY_CODES = countryCodes();
    private static final ConnectorInfo INFO = new ConnectorInfo(EcomPlatform.OZON, AuthType.KEYS, List.of(
            CredentialField.text("clientId", "ecom.label.cred.ozonClientId", true),
            CredentialField.secret("apiKey", "ecom.label.cred.ozonApiKey"),
            CredentialField.text("warehouseId", "ecom.label.cred.ozonWarehouseId", false)),
            GATEWAY, null,
            EnumSet.of(ConnectorCapability.ORDERS, ConnectorCapability.SHIP_CONFIRM, ConnectorCapability.INVENTORY_PUSH,
                    ConnectorCapability.LISTINGS),
            "https://docs.ozon.ru/api/seller/")
            .withOrderWindowNote("ecom.text.connector.window.ozon").withLookbackHours(LOOKBACK_HOURS);

    @Override
    public ConnectorInfo info() {
        return INFO;
    }

    // ---------------------------------------------------------------- 订单

    /** 拉取的阶段，续拉位置为「阶段|游标」 */
    private enum Stage {
        /** FBS / rFBS 新货件 */
        FBS("/v4/posting/fbs/list"),
        /** 近期被取消的 FBS 货件 */
        CANCELLED("/v4/posting/fbs/list"),
        FBO("/v3/posting/fbo/list");

        private final String path;

        Stage(String path) {
            this.path = path;
        }
    }

    @Override
    public List<OrderDraft> fetchOrders(ConnectorContext ctx, LocalDateTime since) {
        String base = ctx.baseUrl(INFO);
        Map<String, String> headers = headers(ctx.credentials());
        LocalDateTime now = LocalDateTime.now().plusMinutes(1);
        // 同一货件在后面的阶段再次取到时以后取到的为准
        Map<String, OrderDraft> drafts = new LinkedHashMap<>();
        Stage from = Stage.FBS;
        String cursor = null;
        String resumed = ctx.orderCursor();
        if (resumed != null && resumed.indexOf('|') > 0) {
            String name = resumed.substring(0, resumed.indexOf('|'));
            String value = resumed.substring(resumed.indexOf('|') + 1);
            for (Stage s : Stage.values()) {
                // 纯数字是旧接口的偏移量，新接口不能用，从头取
                if (s.name().equalsIgnoreCase(name) && (value.isEmpty() || !value.chars().allMatch(Character::isDigit))) {
                    from = s;
                    cursor = value.isEmpty() ? null : value;
                }
            }
        }
        int pages = 0;
        for (Stage stage : Stage.values()) {
            if (stage.ordinal() < from.ordinal()) {
                continue;
            }
            while (true) {
                if (pages++ >= MAX_PAGES) {
                    ConnectorJson.warnPageLimit(PLATFORM, stage.name() + " postings", MAX_PAGES);
                    ctx.continueOrdersAt(stage.name().toLowerCase(Locale.ROOT) + "|" + (cursor == null ? "" : cursor));
                    return new ArrayList<>(drafts.values());
                }
                JsonNode resp = HttpJson.postJson(base + stage.path, headers, listBody(stage, since, now, cursor), PLATFORM);
                JsonNode postings = resp.path("postings");
                if (!postings.isArray()) {
                    throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(resp.toString()));
                }
                for (JsonNode p : postings) {
                    OrderDraft d = toDraft(ctx.store(), p, stage == Stage.FBO ? FulfillmentType.PLATFORM : FulfillmentType.SELLER);
                    drafts.put(d.getPlatformOrderNo(), d);
                }
                if (!resp.path("has_next").asBoolean(false)) {
                    break;
                }
                String next = ConnectorJson.str(resp, "cursor");
                if (next == null || next.equals(cursor)) {
                    // 还有数据却没有新游标：不能当成已取完
                    throw new BizException("ecom.error.connectorCallFailed", PLATFORM, stage.path + ": has_next without a new cursor");
                }
                cursor = next;
            }
            cursor = null;
        }
        return new ArrayList<>(drafts.values());
    }

    private static Map<String, Object> listBody(Stage stage, LocalDateTime since, LocalDateTime to, String cursor) {
        Map<String, Object> filter = new LinkedHashMap<>();
        filter.put("since", utc(stage == Stage.CANCELLED ? since.minusDays(CANCEL_LOOKBACK_DAYS) : since));
        filter.put("to", utc(to));
        if (stage == Stage.CANCELLED) {
            filter.put("statuses", List.of("cancelled"));
            filter.put("last_changed_status_date", Map.of("from", utc(since), "to", utc(to)));
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("filter", filter);
        body.put("limit", POSTING_PAGE_SIZE);
        body.put("sort_dir", "ASC");
        if (cursor != null && !cursor.isEmpty()) {
            body.put("cursor", cursor);
        }
        body.put("with", Map.of("analytics_data", true, "financial_data", false));
        return body;
    }

    private static OrderDraft toDraft(EcomStore store, JsonNode p, FulfillmentType fulfillment) {
        OrderDraft d = new OrderDraft();
        d.setStoreId(store.getId());
        d.setPlatformOrderNo(HttpJson.text(p, "posting_number"));
        String created = HttpJson.text(p, "created_at");
        d.setOrderTime(time(created == null ? HttpJson.text(p, "in_process_at") : created));
        d.setPaidTime(time(HttpJson.text(p, "in_process_at")));
        d.setStatus(status(HttpJson.text(p, "status")));
        d.setFulfillment(fulfillment);
        d.setShipBy(time(HttpJson.text(p, "shipment_date")));
        JsonNode addressee = p.path("addressee");
        JsonNode customer = p.path("customer");
        d.setShipName(ConnectorJson.firstNonBlank(HttpJson.text(addressee, "name"), HttpJson.text(customer, "name")));
        d.setShipPhone(ConnectorJson.firstNonBlank(HttpJson.text(addressee, "phone"), HttpJson.text(customer, "phone")));
        d.setBuyerName(HttpJson.text(customer, "name"));
        JsonNode address = customer.path("address");
        JsonNode analytics = p.path("analytics_data");
        d.setShipCountry(country(HttpJson.text(address, "country")));
        d.setShipState(ConnectorJson.firstNonBlank(HttpJson.text(address, "region"), HttpJson.text(analytics, "region")));
        d.setShipCity(ConnectorJson.firstNonBlank(HttpJson.text(address, "city"), HttpJson.text(analytics, "city")));
        d.setShipPostcode(HttpJson.text(address, "zip_code"));
        d.setShipAddress(HttpJson.text(address, "address_tail"));
        d.setNote(HttpJson.text(p, "order_number"));
        for (JsonNode it : p.path("products")) {
            OrderDraft.Line l = new OrderDraft.Line();
            String sku = HttpJson.text(it, "sku");
            l.setPlatformLineId(sku);
            l.setPlatformItemId(sku);
            l.setSellerSku(HttpJson.text(it, "offer_id"));
            l.setTitle(HttpJson.text(it, "name"));
            BigDecimal qty = HttpJson.decimal(it, "quantity");
            l.setQty(qty == null || qty.signum() <= 0 ? BigDecimal.ONE : qty);
            BigDecimal price = HttpJson.decimal(it, "price", "amount");
            // 平台没有返回单价时留空，不当成 0
            l.setPrice(price);
            l.setAmount(price == null ? null : price.multiply(l.getQty()).setScale(2, RoundingMode.HALF_UP));
            if (d.getCurrency() == null) {
                d.setCurrency(ConnectorJson.str(it, "price", "currency"));
            }
            d.getLines().add(l);
        }
        return d;
    }

    /** 国家名称（俄文 / 英文 / 中文）或代码 → 两位代码；没有国家时为俄罗斯，不认识的返回 null 由人工补充 */
    static String country(String name) {
        if (name == null || name.isBlank()) {
            return "RU";
        }
        String v = name.trim();
        return v.length() == 2 && v.chars().allMatch(c -> c < 128) ? v.toUpperCase(Locale.ROOT) : COUNTRY_CODES.get(v.toLowerCase(Locale.ROOT));
    }

    private static Map<String, String> countryCodes() {
        Map<String, String> m = new HashMap<>();
        for (String code : Locale.getISOCountries()) {
            Locale c = new Locale.Builder().setRegion(code).build();
            for (String lang : List.of("ru", "en", "zh")) {
                m.put(c.getDisplayCountry(Locale.forLanguageTag(lang)).toLowerCase(Locale.ROOT), code);
            }
        }
        // 常用的其他写法
        m.put("российская федерация", "RU");
        m.put("белоруссия", "BY");
        m.put("республика беларусь", "BY");
        m.put("республика казахстан", "KZ");
        m.put("кыргызстан", "KG");
        m.put("республика узбекистан", "UZ");
        return m;
    }

    /**
     * 货件状态：
     * <ul>
     *   <li>awaiting_verification 已创建、awaiting_registration 等待登记、acceptance_in_progress 验收中、awaiting_approve 等待确认 → 待付款（还不能发货）</li>
     *   <li>awaiting_packaging 待备货、awaiting_deliver 待发运、arbitration 仲裁、not_accepted 分拣中心没有收到（要随下一批重新交货或取消）→ 待发货</li>
     *   <li>delivering、driver_pickup、sent_by_seller、delivered、client_arbitration 配送中与买家的争议 → 已发货</li>
     *   <li>cancelled、cancelled_from_split_pending（拆单后的原货件）→ 已取消</li>
     * </ul>
     * 不认识的状态按待发货
     */
    static EcomOrderStatus status(String s) {
        if (s == null) {
            return EcomOrderStatus.UNSHIPPED;
        }
        return switch (s) {
            case "awaiting_verification", "awaiting_registration", "acceptance_in_progress", "awaiting_approve" -> EcomOrderStatus.PENDING;
            case "delivering", "driver_pickup", "sent_by_seller", "delivered", "client_arbitration" -> EcomOrderStatus.SHIPPED;
            case "cancelled", "cancelled_from_split_pending" -> EcomOrderStatus.CANCELLED;
            default -> EcomOrderStatus.UNSHIPPED;
        };
    }

    // ---------------------------------------------------------------- 发货

    /**
     * 备货并回传运单号：按货件当前状态决定要做的步骤，已完成的不重复做（失败后可以重新回传）。
     * 备货的商品与件数取货件本身（买家取消了部分商品时与本地明细不同），查不到时取本地明细
     */
    @Override
    public ShipmentResult confirmShipment(ConnectorContext ctx, EcomOrder order, List<EcomOrderItem> items) {
        if (order.getFulfillment() == FulfillmentType.PLATFORM) {
            return ShipmentResult.skipped("FBO");
        }
        String base = ctx.baseUrl(INFO);
        Map<String, String> headers = headers(ctx.credentials());
        String no = order.getPlatformOrderNo();
        JsonNode posting = posting(base, headers, no);
        EcomOrderStatus before = status(HttpJson.text(posting, "status"));
        if (before == EcomOrderStatus.CANCELLED || before == EcomOrderStatus.PENDING) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, "posting " + no + " is " + HttpJson.text(posting, "status"));
        }
        if (awaitingPackaging(posting)) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("packages", List.of(Map.of("products", shipProducts(posting, no, items))));
            body.put("posting_number", no);
            HttpJson.postJson(base + "/v4/posting/fbs/ship", headers, body, PLATFORM);
            posting = awaitShipped(base, headers, no);
            if (posting == null) {
                return ShipmentResult.retryLater("posting " + no + " is still being packed by Ozon");
            }
        }
        String integration = ConnectorJson.str(posting, "tpl_integration_type");
        if (integration == null || !SELF_TRACKED.contains(integration)) {
            return ShipmentResult.platformManaged(ConnectorJson.str(posting, "tracking_number"),
                    ConnectorJson.str(posting, "delivery_method", "tpl_provider"));
        }
        if (order.getTrackingNo() == null || order.getTrackingNo().isBlank()) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, "tracking number missing");
        }
        String trackingNo = order.getTrackingNo().trim();
        if (!trackingNo.equals(ConnectorJson.str(posting, "tracking_number"))) {
            checkResults(HttpJson.postJson(base + "/v2/fbs/posting/tracking-number/set", headers,
                    Map.of("tracking_numbers", List.of(Map.of("posting_number", no, "tracking_number", trackingNo))), PLATFORM));
        }
        if ("non_integrated".equals(integration) && status(HttpJson.text(posting, "status")) != EcomOrderStatus.SHIPPED) {
            checkResults(HttpJson.postJson(base + "/v2/fbs/posting/delivering", headers, Map.of("posting_number", List.of(no)), PLATFORM));
        }
        return ShipmentResult.confirmed(trackingNo, order.getCarrier());
    }

    private static JsonNode posting(String base, Map<String, String> headers, String no) {
        JsonNode result = HttpJson.postJson(base + "/v3/posting/fbs/get", headers, Map.of("posting_number", no), PLATFORM).path("result");
        if (HttpJson.text(result, "status") == null) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, "posting " + no + " not found");
        }
        return result;
    }

    private static boolean awaitingPackaging(JsonNode posting) {
        return "awaiting_packaging".equals(HttpJson.text(posting, "status"));
    }

    /** 备货是异步的：等货件离开待备货状态；ship_failed 时报错，一直没有完成时返回 null（由框架稍后自动再回传，会接着处理） */
    private static JsonNode awaitShipped(String base, Map<String, String> headers, String no) {
        for (int i = 0; i < SHIP_CHECKS; i++) {
            if (i > 0) {
                try {
                    HttpJson.sleeper.sleep(SHIP_CHECK_INTERVAL);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new BizException("ecom.error.connectorIoError", PLATFORM, e.getMessage());
                }
            }
            JsonNode posting = posting(base, headers, no);
            if (!awaitingPackaging(posting)) {
                return posting;
            }
            if ("ship_failed".equals(HttpJson.text(posting, "substatus"))) {
                throw new BizException("ecom.error.connectorCallFailed", PLATFORM, "posting " + no + " is still awaiting_packaging, substatus ship_failed");
            }
        }
        return null;
    }

    /** 备货的商品：Ozon SKU → 件数（同一 SKU 合并） */
    private static List<Map<String, Object>> shipProducts(JsonNode posting, String no, List<EcomOrderItem> items) {
        Map<Long, Integer> qty = new LinkedHashMap<>();
        for (JsonNode p : posting.path("products")) {
            if (p.hasNonNull("sku")) {
                qty.merge(p.path("sku").asLong(), Math.max(1, p.path("quantity").asInt(1)), Integer::sum);
            }
        }
        if (qty.isEmpty()) {
            for (EcomOrderItem it : items) {
                String sku = it.getPlatformItemId() != null ? it.getPlatformItemId() : it.getPlatformLineId();
                long id = ConnectorJson.parseLong(sku, 0);
                if (id <= 0) {
                    throw new BizException("ecom.error.connectorLineIdMissing", no);
                }
                qty.merge(id, it.getQty() == null ? 1 : Math.max(1, it.getQty().intValue()), Integer::sum);
            }
        }
        List<Map<String, Object>> products = new ArrayList<>();
        qty.forEach((sku, n) -> products.add(Map.of("product_id", sku, "quantity", n)));
        return products;
    }

    /** result 数组中逐个货件的结果，有失败的报错 */
    private static void checkResults(JsonNode resp) {
        for (JsonNode r : resp.path("result")) {
            if (!r.path("result").asBoolean(false)) {
                throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(r.toString()));
            }
        }
    }

    // ---------------------------------------------------------------- 库存

    @Override
    public void pushInventory(ConnectorContext ctx, List<InventoryUpdate> updates) {
        if (updates == null || updates.isEmpty()) {
            return;
        }
        String base = ctx.baseUrl(INFO);
        Map<String, String> headers = headers(ctx.credentials());
        String defaultWarehouse = ctx.credentials().get("warehouseId");
        List<String> failures = new ArrayList<>();
        for (int i = 0; i < updates.size(); i += STOCK_BATCH) {
            List<Map<String, Object>> stocks = new ArrayList<>();
            for (InventoryUpdate u : updates.subList(i, Math.min(updates.size(), i + STOCK_BATCH))) {
                Map<String, Object> s = new LinkedHashMap<>();
                s.put("offer_id", u.sellerSku());
                s.put("stock", u.intQty());
                s.put("warehouse_id", warehouseId(u.platformWarehouseId() != null ? u.platformWarehouseId() : defaultWarehouse));
                stocks.add(s);
            }
            JsonNode resp = HttpJson.postJson(base + "/v2/products/stocks", headers, Map.of("stocks", stocks), PLATFORM);
            Set<String> returned = new HashSet<>();
            for (JsonNode r : resp.path("result")) {
                returned.add(HttpJson.text(r, "offer_id"));
                if (!r.path("updated").asBoolean(false)) {
                    failures.add(HttpJson.text(r, "offer_id") + ":" + r.path("errors").toString());
                }
            }
            // 没有返回结果的不能当成已更新
            stocks.stream().map(s -> String.valueOf(s.get("offer_id"))).filter(o -> !returned.contains(o)).forEach(o -> failures.add(o + ":no result"));
        }
        if (!failures.isEmpty()) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(String.join("; ", failures)));
        }
    }

    // ---------------------------------------------------------------- 在线商品

    @Override
    public List<ListingDraft> fetchListings(ConnectorContext ctx) {
        String base = ctx.baseUrl(INFO);
        Map<String, String> headers = headers(ctx.credentials());
        List<ListingDraft> list = new ArrayList<>();
        // 先取已归档的，同一货号重新上架后以在售的为准
        fetchListings(base, headers, "ARCHIVED", list);
        fetchListings(base, headers, "ALL", list);
        return list;
    }

    private static void fetchListings(String base, Map<String, String> headers, String visibility, List<ListingDraft> list) {
        String lastId = "";
        for (int page = 0; ; page++) {
            if (page >= MAX_PAGES) {
                ConnectorJson.warnPageLimit(PLATFORM, visibility + " products", MAX_PAGES);
                return;
            }
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("filter", Map.of("visibility", visibility));
            body.put("last_id", lastId);
            body.put("limit", LISTING_PAGE_SIZE);
            JsonNode result = HttpJson.postJson(base + "/v3/product/list", headers, body, PLATFORM).path("result");
            List<Long> ids = new ArrayList<>();
            for (JsonNode it : result.path("items")) {
                if (it.hasNonNull("product_id")) {
                    ids.add(it.path("product_id").asLong());
                }
            }
            if (ids.isEmpty()) {
                return;
            }
            JsonNode info = HttpJson.postJson(base + "/v3/product/info/list", headers, Map.of("product_id", ids), PLATFORM);
            JsonNode items = info.has("items") ? info.path("items") : info.path("result").path("items");
            for (JsonNode p : items) {
                list.add(toListing(p));
            }
            lastId = HttpJson.text(result, "last_id");
            if (lastId == null || lastId.isEmpty() || ids.size() < LISTING_PAGE_SIZE) {
                return;
            }
        }
    }

    private static ListingDraft toListing(JsonNode p) {
        String sku = HttpJson.text(p, "sku");
        if (sku == null || "0".equals(sku)) {
            for (JsonNode s : p.path("sources")) {
                sku = HttpJson.text(s, "sku");
                if (sku != null) {
                    break;
                }
            }
        }
        BigDecimal qty = BigDecimal.ZERO;
        boolean fbo = false;
        boolean fbs = false;
        for (JsonNode s : p.path("stocks").path("stocks")) {
            BigDecimal present = HttpJson.decimal(s, "present");
            BigDecimal reserved = HttpJson.decimal(s, "reserved");
            if (present != null) {
                qty = qty.add(reserved == null ? present : present.subtract(reserved));
            }
            if ("fbo".equals(HttpJson.text(s, "source"))) {
                fbo = true;
            } else {
                fbs = true;
            }
        }
        String fulfillment = fbo && !fbs ? FulfillmentType.PLATFORM.name() : FulfillmentType.SELLER.name();
        return new ListingDraft(HttpJson.text(p, "offer_id"), sku, HttpJson.text(p, "id"), HttpJson.text(p, "name"), null,
                HttpJson.decimal(p, "price"), HttpJson.text(p, "currency_code"), qty, fulfillment, listingStatus(p),
                image(p), sku == null ? null : "https://www.ozon.ru/product/" + sku);
    }

    /** 归档为下架；未创建成功或审核 / 校验失败为信息不完整；其余在售 */
    static String listingStatus(JsonNode p) {
        if (p.path("is_archived").asBoolean(false) || p.path("is_autoarchived").asBoolean(false) || p.path("archived").asBoolean(false)) {
            return ListingStatus.INACTIVE.name();
        }
        JsonNode st = p.path("statuses");
        if (!st.isMissingNode() && (!st.path("is_created").asBoolean(true) || "failed".equals(HttpJson.text(st, "validation_status"))
                || "failed_moderation".equals(HttpJson.text(st, "status")))) {
            return ListingStatus.INCOMPLETE.name();
        }
        return ListingStatus.ACTIVE.name();
    }

    private static String image(JsonNode p) {
        JsonNode primary = p.path("primary_image");
        if (primary.isArray() && !primary.isEmpty()) {
            return primary.get(0).asString();
        }
        String s = primary.isString() ? primary.asString() : null;
        if (s != null && !s.isBlank()) {
            return s;
        }
        JsonNode images = p.path("images");
        return images.isArray() && !images.isEmpty() ? images.get(0).asString() : null;
    }

    // ---------------------------------------------------------------- 工具

    /** FBS 仓库 ID（数字），没有时提示在授权信息中填写 */
    private static long warehouseId(String v) {
        if (v == null || v.isBlank()) {
            throw new BizException("ecom.error.credentialMissing", "warehouseId");
        }
        try {
            return Long.parseLong(v.trim());
        } catch (NumberFormatException e) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, "warehouseId must be numeric: " + v);
        }
    }

    private static Map<String, String> headers(StoreCredentials c) {
        return Map.of("Client-Id", c.require("clientId"), "Api-Key", c.require("apiKey"), "Accept", "application/json");
    }

    private static String utc(LocalDateTime t) {
        return ConnectorJson.toUtcIso(t);
    }

    private static LocalDateTime time(String iso) {
        return ConnectorJson.isoTime(iso);
    }
}
