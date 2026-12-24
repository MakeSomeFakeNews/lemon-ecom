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
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.MissingResourceException;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 速卖通开放平台（openservice.aliexpress.com，协议与签名见 {@link AliExpressApi}）：
 * <ul>
 *   <li>授权（OAuth）：授权页 https://api-sg.aliexpress.com/oauth/authorize，授权码由 /auth/token/create 换取令牌，过期前 30 分钟用
 *       /auth/token/refresh 刷新；以前直接填写的 accessToken 仍可使用（不能自动刷新，过期后重新授权）</li>
 *   <li>订单：aliexpress.trade.seller.orderlist.get 按更新时间分页；接口默认不返回已结束的订单，FINISH 要单独查询（最多 30 天）。
 *       再用 aliexpress.trade.new.redefining.findorderbyid 取收货地址、运费、卖家应收金额与结束原因</li>
 *   <li>回传发货：aliexpress.solution.order.fulfill，物流服务编码按 aliexpress.logistics.redefining.listlogisticsservice 匹配；
 *       接口报错时查询订单，运单号已在平台上则视为成功（重复回传）</li>
 *   <li>在线商品：aliexpress.solution.product.list.get 按商品状态分页，再逐个 aliexpress.solution.product.info.get 取 SKU</li>
 *   <li>回传库存：有商品编码的 SKU 用 aliexpress.solution.batch.product.inventory.update（每次最多 20 个商品），
 *       没有商品编码的用 aliexpress.postproduct.redefining.editmutilpleskustocks（按 SKU ID）</li>
 * </ul>
 * 编码约定：在线商品与订单明细的 platformItemId 均为商品 ID（product_id），sellerSku 为商品编码 sku_code；没有编码的 SKU 用「商品 ID:SKU ID」
 * （如 1005001234:14:193;5:100014064），SKU ID 为属性组合，没有销售属性时为 {@code <none>}，同时保存在附加 ID（extra）skuId 中。
 * <p>
 * 时间：订单接口的查询条件与返回值都是美国太平洋时间（{@link #ORDER_ZONE}），换算到服务器时区。
 * <p>
 * 状态：付款前、风控中（RISK_CONTROL、RISK_CONTROL_HOLD）、买家申请取消待卖家确认（IN_CANCEL）记为待付款（不能审核、出库），
 * 卖家处理后随平台状态变化；FINISH 既是交易完成也是订单关闭，按 endReason 区分。
 * <p>
 * 金额：商品行为行合计；订单合计对齐平台的卖家应收（new_seller_order_amount，不含平台补贴的优惠），差额记为折扣。
 * <p>
 * 配送：子订单 send_goods_operator 全部为 WAREHOUSE_SEND_GOODS（平台仓发货）的为平台配送，其余（含半托管自发货 SEMI_CHOICE_SELF）为自发货；
 * 全托管由平台销售和发货，没有订单接口，不适用本连接器。海外托管（AE Local）店铺的发货要用 aliexpress.asf.local.supply.* 接口，尚未支持。
 * <p>
 * 说明：按开放平台公开文档实现，尚未用真实店铺联调。需要真实账号核对：
 * <ul>
 *   <li>send_goods_operator 在发货之前是否已有值；new_seller_order_amount 是否包含运费</li>
 *   <li>授权回调是否原样带回 state；限流、令牌失效的错误码</li>
 *   <li>aliexpress.solution.order.fulfill 是否适用于全部店铺类型（错误码见官方文档 -353、-357、-358 等）</li>
 * </ul>
 */
@Slf4j
@Component
public class AliExpressConnector implements ChannelConnector {

    static final String PLATFORM = AliExpressApi.PLATFORM;
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter TS_MINUTE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    /** 订单时间与订单查询条件的时区 */
    static final ZoneId ORDER_ZONE = ZoneId.of("America/Los_Angeles");
    static final int PAGE_SIZE = 50;
    static final int MAX_PAGES = 20;
    private static final int MAX_LISTING_PAGES = 100;
    /** 批量改库存每次的商品数上限 */
    private static final int INVENTORY_BATCH = 20;
    private static final int MAX_STOCK = 999_999;
    /** 已结束的订单最多查询的天数 */
    private static final int FINISH_DAYS = 30;
    /** 拉单的两段：进行中的全部状态、已结束 */
    private static final List<String> PHASES = List.of("OPEN", "FINISH");
    private static final String FINISH = "FINISH";
    private static final Set<String> COMPLETED_REASONS = Set.of("buyer_accept_goods", "buyer_accept_goods_timeout", "buyer_confirm_goods");
    private static final Set<String> SHIPPED_LOGISTICS = Set.of("SELLER_SEND_GOODS", "BUYER_ACCEPT_GOODS");
    private static final String WAREHOUSE_SEND = "WAREHOUSE_SEND_GOODS";
    /** 没有销售属性的 SKU 的 ID */
    private static final String NO_SKU = "<none>";
    /** 速卖通与 ISO 3166 不一致的国家代码（三位代码按 ISO 转换） */
    private static final Map<String, String> COUNTRIES = Map.of("UK", "GB", "KS", "XK", "SRB", "RS", "MNE", "ME");
    /** 商品状态 → 在线商品状态（按此顺序拉取） */
    private static final Map<String, ListingStatus> PRODUCT_STATUSES = new LinkedHashMap<>();

    static {
        PRODUCT_STATUSES.put("onSelling", ListingStatus.ACTIVE);
        PRODUCT_STATUSES.put("offline", ListingStatus.INACTIVE);
        PRODUCT_STATUSES.put("auditing", ListingStatus.INACTIVE);
        PRODUCT_STATUSES.put("editingRequired", ListingStatus.INCOMPLETE);
    }

    private static final ConnectorInfo INFO = new ConnectorInfo(EcomPlatform.ALIEXPRESS, AuthType.OAUTH, List.of(
            CredentialField.text("appKey", "ecom.label.cred.appKey", true),
            CredentialField.secret("appSecret", "ecom.label.cred.appSecret"),
            CredentialField.token("accessToken", "ecom.label.cred.accessToken"),
            CredentialField.token("refreshToken", "ecom.label.cred.refreshToken"),
            CredentialField.cached("expiresAt", false)),
            AliExpressApi.BASE, null, EnumSet.of(ConnectorCapability.ORDERS, ConnectorCapability.SHIP_CONFIRM,
                    ConnectorCapability.INVENTORY_PUSH, ConnectorCapability.LISTINGS),
            "https://openservice.aliexpress.com/doc/doc.htm").withRedirectNote("ecom.text.connector.redirect.aliexpress");

    @Override
    public ConnectorInfo info() {
        return INFO;
    }

    // ---------------------------------------------------------------- 授权

    @Override
    public String authorizeUrl(ConnectorContext ctx, String redirectUri, String state) {
        Map<String, String> q = new LinkedHashMap<>();
        q.put("response_type", "code");
        q.put("force_auth", "true");
        q.put("redirect_uri", redirectUri);
        q.put("client_id", ctx.credentials().require("appKey"));
        q.put("state", state);
        return AliExpressApi.root(ctx) + "/oauth/authorize?" + ConnectorSigns.query(q);
    }

    @Override
    public OAuthResult exchangeCode(ConnectorContext ctx, Map<String, String> params, String redirectUri) {
        String code = params.get("code");
        if (code == null || code.isBlank()) {
            throw new BizException("ecom.error.connectorAuthFailed", PLATFORM, "code missing");
        }
        JsonNode resp = AliExpressApi.auth(ctx, "/auth/token/create", Map.of("code", code));
        return new OAuthResult(AliExpressApi.tokenFields(resp),
                ConnectorJson.firstNonBlank(HttpJson.text(resp, "seller_id"), HttpJson.text(resp, "user_id")));
    }

    @Override
    public void ensureToken(ConnectorContext ctx) {
        AliExpressApi.ensureToken(ctx);
    }

    // ---------------------------------------------------------------- 订单

    @Override
    public List<OrderDraft> fetchOrders(ConnectorContext ctx, LocalDateTime since) {
        Map<String, OrderDraft> drafts = new LinkedHashMap<>();
        String[] cursor = ctx.orderCursor() == null ? new String[0] : ctx.orderCursor().split(":");
        int firstPhase = cursor.length == 2 ? Math.max(0, PHASES.indexOf(cursor[0])) : 0;
        int budget = MAX_PAGES;
        for (int phase = firstPhase; phase < PHASES.size(); phase++) {
            int page = phase == firstPhase && cursor.length == 2 ? (int) Math.max(1, ConnectorJson.parseLong(cursor[1], 1)) : 1;
            for (; ; page++) {
                if (budget-- <= 0) {
                    ConnectorJson.warnPageLimit(PLATFORM, "orders", MAX_PAGES);
                    // 期间有订单更新时分页会前移，续拉时重叠一页
                    ctx.continueOrdersAt(PHASES.get(phase) + ":" + Math.max(1, page - 1));
                    return new ArrayList<>(drafts.values());
                }
                int size;
                try {
                    size = fetchPage(ctx, since, PHASES.get(phase), page, drafts);
                } catch (ConnectorHttpException e) {
                    if (!AliExpressApi.rateLimited(e) || drafts.isEmpty()) {
                        throw e;
                    }
                    // 被限流：先保存已取到的，下次从这一页继续
                    ctx.continueOrdersAt(PHASES.get(phase) + ":" + page);
                    return new ArrayList<>(drafts.values());
                }
                // total_count 不含部分订单类型，只按本页条数判断是否拉完
                if (size < PAGE_SIZE) {
                    break;
                }
            }
        }
        return new ArrayList<>(drafts.values());
    }

    private static int fetchPage(ConnectorContext ctx, LocalDateTime since, String phase, int page, Map<String, OrderDraft> drafts) {
        LocalDateTime from = since;
        Map<String, Object> query = new LinkedHashMap<>();
        query.put("page_size", PAGE_SIZE);
        query.put("current_page", page);
        if (FINISH.equals(phase)) {
            LocalDateTime earliest = LocalDateTime.now().minusDays(FINISH_DAYS).plusHours(1);
            from = since.isBefore(earliest) ? earliest : since;
            query.put("order_status", FINISH);
        }
        query.put("modified_date_start", ConnectorJson.toZone(from, ORDER_ZONE).format(TS));
        JsonNode result = AliExpressApi.requireSuccess(AliExpressApi.call(ctx, "aliexpress.trade.seller.orderlist.get",
                Map.of("param_aeop_order_query", HttpJson.MAPPER.writeValueAsString(query))).path("result"));
        List<JsonNode> list = AliExpressApi.items(result.path("target_list"));
        for (JsonNode o : list) {
            String no = HttpJson.text(o, "order_id");
            drafts.put(no, toDraft(ctx.store(), o, orderDetail(ctx, no)));
        }
        return list.size();
    }

    private static JsonNode orderDetail(ConnectorContext ctx, String orderNo) {
        JsonNode target = AliExpressApi.call(ctx, "aliexpress.trade.new.redefining.findorderbyid",
                Map.of("param1", HttpJson.MAPPER.writeValueAsString(Map.of("order_id", idValue(orderNo))))).path("target");
        if (target.isMissingNode() || target.isNull() || target.isEmpty()) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, "order detail missing: " + orderNo);
        }
        return target;
    }

    static OrderDraft toDraft(EcomStore store, JsonNode o, JsonNode detail) {
        OrderDraft d = new OrderDraft();
        d.setStoreId(store.getId());
        d.setPlatformOrderNo(HttpJson.text(o, "order_id"));
        d.setOrderTime(time(HttpJson.text(o, "gmt_create")));
        d.setPaidTime(time(HttpJson.text(o, "gmt_pay_time")));
        Map<String, JsonNode> children = new LinkedHashMap<>();
        for (JsonNode child : AliExpressApi.items(detail.path("child_order_list"))) {
            children.put(ConnectorJson.firstNonBlank(HttpJson.text(child, "child_order_id"), HttpJson.text(child, "id")), child);
        }
        String platformStatus = ConnectorJson.firstNonBlank(HttpJson.text(detail, "order_status"), HttpJson.text(o, "order_status"));
        String logistics = ConnectorJson.firstNonBlank(HttpJson.text(detail, "logistics_status"), HttpJson.text(o, "logistics_status"));
        List<String> endReasons = new ArrayList<>();
        children.values().forEach(c -> endReasons.add(endReason(c)));
        endReasons.add(HttpJson.text(o, "end_reason"));
        endReasons.add(HttpJson.text(detail, "order_end_reason"));
        d.setStatus(status(platformStatus, logistics, endReasons));
        d.setCancelRequested("IN_CANCEL".equals(platformStatus));
        if (d.getStatus() == EcomOrderStatus.UNSHIPPED) {
            d.setShipBy(time(HttpJson.text(detail, "over_time_left")));
        }
        d.setNote(HttpJson.text(detail, "memo"));
        d.setBuyerName(HttpJson.text(o, "buyer_signer_fullname"));
        fillLines(d, o, detail, children, !FINISH.equals(platformStatus));
        fillAmounts(d, detail);
        fillAddress(d, detail.path("receipt_address"));
        return d;
    }

    private static void fillLines(OrderDraft d, JsonNode o, JsonNode detail, Map<String, JsonNode> children, boolean open) {
        boolean seller = false;
        for (JsonNode p : AliExpressApi.items(o.path("product_list"))) {
            JsonNode child = children.get(HttpJson.text(p, "child_id"));
            String reason = child == null ? null : endReason(child);
            if (open && reason != null && !COMPLETED_REASONS.contains(reason)) {
                // 订单仍在进行，这个子订单已经关闭：不再发货
                continue;
            }
            seller |= !WAREHOUSE_SEND.equals(ConnectorJson.firstNonBlank(HttpJson.text(child, "send_goods_operator"), HttpJson.text(p, "send_goods_operator")));
            OrderDraft.Line l = new OrderDraft.Line();
            l.setPlatformLineId(HttpJson.text(p, "child_id"));
            String productId = HttpJson.text(p, "product_id");
            l.setPlatformItemId(productId);
            l.setSellerSku(ConnectorJson.firstNonBlank(HttpJson.text(p, "sku_code"), productId + ":" + skuId(detail, productId)));
            l.setTitle(HttpJson.text(p, "product_name"));
            BigDecimal qty = HttpJson.decimal(p, "product_count");
            l.setQty(qty == null || qty.signum() <= 0 ? BigDecimal.ONE : qty);
            l.setPrice(HttpJson.decimal(p, "product_unit_price", "amount"));
            l.setAmount(HttpJson.decimal(p, "total_product_amount", "amount"));
            if (d.getCurrency() == null) {
                d.setCurrency(HttpJson.text(p.path("product_unit_price"), "currency_code"));
            }
            d.getLines().add(l);
        }
        if (d.getCurrency() == null) {
            d.setCurrency(HttpJson.text(o.path("pay_amount"), "currency_code"));
        }
        d.setFulfillment(seller || d.getLines().isEmpty() ? FulfillmentType.SELLER : FulfillmentType.PLATFORM);
    }

    /** 没有商品编码的 SKU：由订单中的销售属性拼出与在线商品一致的 SKU ID（属性 ID:值 ID，多个用分号分隔） */
    private static String skuId(JsonNode detail, String productId) {
        for (JsonNode ext : AliExpressApi.items(detail.path("child_order_ext_info_list"))) {
            if (productId == null || !productId.equals(HttpJson.text(ext, "product_id"))) {
                continue;
            }
            String id = AliExpressApi.items(parse(HttpJson.text(ext, "sku")).path("sku")).stream()
                    .filter(a -> HttpJson.text(a, "pId") != null)
                    .map(a -> HttpJson.text(a, "pId") + ":" + HttpJson.text(a, "pValueId")).collect(Collectors.joining(";"));
            return id.isEmpty() ? NO_SKU : id;
        }
        return NO_SKU;
    }

    /**
     * 运费、折扣：订单合计（商品 + 运费 − 折扣）对齐平台给出的卖家应收金额，平台没有给出时折扣取店铺优惠 promotion_fee。
     * 币种与商品行不同的金额不参与计算
     */
    private static void fillAmounts(OrderDraft d, JsonNode detail) {
        String currency = d.getCurrency();
        BigDecimal items = BigDecimal.ZERO;
        for (OrderDraft.Line l : d.getLines()) {
            if (l.getAmount() == null && l.getPrice() != null) {
                l.setAmount(l.getPrice().multiply(l.getQty()));
            }
            items = ConnectorJson.add(items, l.getAmount());
        }
        BigDecimal shipping = amount(detail.path("logistics_amount"), currency);
        d.setShippingAmount(shipping);
        BigDecimal receivable = amount(detail.path("new_seller_order_amount"), currency);
        if (receivable == null || receivable.signum() <= 0) {
            receivable = amount(detail.path("seller_order_amount"), currency);
        }
        BigDecimal discount = receivable != null && receivable.signum() > 0
                ? ConnectorJson.add(items, shipping).subtract(receivable) : amount(detail.path("promotion_fee"), currency);
        spreadDiscount(d.getLines(), items, discount);
    }

    /** 订单级折扣按行金额分摊，尾差计入最后一行 */
    static void spreadDiscount(List<OrderDraft.Line> lines, BigDecimal items, BigDecimal discount) {
        if (discount == null || discount.signum() == 0 || lines.isEmpty() || items.signum() <= 0) {
            return;
        }
        BigDecimal left = discount;
        for (int i = 0; i < lines.size(); i++) {
            OrderDraft.Line l = lines.get(i);
            BigDecimal part = i == lines.size() - 1 ? left
                    : discount.multiply(l.getAmount() == null ? BigDecimal.ZERO : l.getAmount()).divide(items, 2, RoundingMode.HALF_UP);
            l.setDiscount(part);
            left = left.subtract(part);
        }
    }

    private static BigDecimal amount(JsonNode money, String currency) {
        String c = HttpJson.text(money, "currency_code");
        if (c != null && currency != null && !c.equalsIgnoreCase(currency)) {
            return null;
        }
        return ConnectorJson.decimal(ConnectorJson.firstNonBlank(HttpJson.text(money, "amount"), HttpJson.text(money, "amount_str")));
    }

    private static void fillAddress(OrderDraft d, JsonNode addr) {
        d.setShipName(HttpJson.text(addr, "contact_person"));
        String mobile = HttpJson.text(addr, "mobile_no");
        d.setShipPhone(mobile != null && !mobile.isBlank() ? ConnectorJson.join(HttpJson.text(addr, "phone_country"), mobile)
                : ConnectorJson.join(HttpJson.text(addr, "phone_country"), HttpJson.text(addr, "phone_area"), HttpJson.text(addr, "phone_number")));
        d.setBuyerEmail(HttpJson.text(addr, "contact_email"));
        d.setShipCountry(country(HttpJson.text(addr, "country")));
        d.setShipState(HttpJson.text(addr, "province"));
        d.setShipCity(HttpJson.text(addr, "city"));
        d.setShipPostcode(HttpJson.text(addr, "zip"));
        d.setShipAddress(ConnectorJson.join(ConnectorJson.firstNonBlank(HttpJson.text(addr, "detail_address"), HttpJson.text(addr, "address")),
                HttpJson.text(addr, "address2")));
    }

    /** 速卖通国家代码 → ISO 3166 两位代码 */
    static String country(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        String c = code.trim().toUpperCase(Locale.ROOT);
        if (COUNTRIES.containsKey(c)) {
            return COUNTRIES.get(c);
        }
        if (c.length() == 3) {
            for (String iso : Locale.getISOCountries()) {
                try {
                    if (c.equals(new Locale.Builder().setRegion(iso).build().getISO3Country())) {
                        return iso;
                    }
                } catch (MissingResourceException ignored) {
                    // 没有三位代码的地区
                }
            }
        }
        return c;
    }

    private static String endReason(JsonNode child) {
        return HttpJson.text(parse(HttpJson.text(child, "extend_map")), "endReason");
    }

    /** 字段值中的 JSON 串，为空或不是 JSON 时为空对象 */
    private static JsonNode parse(String json) {
        if (json == null || json.isBlank()) {
            return HttpJson.MAPPER.createObjectNode();
        }
        try {
            return HttpJson.MAPPER.readTree(json);
        } catch (RuntimeException e) {
            return HttpJson.MAPPER.createObjectNode();
        }
    }

    /**
     * 订单状态。纠纷、冻结、资金处理中可能发生在发货前后，按物流状态区分：没有发货的不能继续发货
     *
     * @param logistics  物流状态 logistics_status
     * @param endReasons 各子订单与订单的结束原因（FINISH 时有值）
     */
    static EcomOrderStatus status(String s, String logistics, List<String> endReasons) {
        boolean shipped = logistics != null && SHIPPED_LOGISTICS.contains(logistics);
        if (s == null) {
            return shipped ? EcomOrderStatus.SHIPPED : EcomOrderStatus.UNSHIPPED;
        }
        return switch (s) {
            case "PLACE_ORDER_SUCCESS", "PAYMENT_PROCESSING", "WAIT_SELLER_EXAMINE_MONEY", "RISK_CONTROL", "RISK_CONTROL_HOLD", "IN_CANCEL" ->
                    EcomOrderStatus.PENDING;
            case "WAIT_SELLER_SEND_GOODS", "SELLER_PART_SEND_GOODS" -> EcomOrderStatus.UNSHIPPED;
            case "WAIT_BUYER_ACCEPT_GOODS" -> EcomOrderStatus.SHIPPED;
            case "FUND_PROCESSING", "IN_ISSUE", "IN_FROZEN" -> shipped ? EcomOrderStatus.SHIPPED : EcomOrderStatus.PENDING;
            case FINISH -> finished(shipped, endReasons);
            // 未列出的状态按待发货处理（不能把未知状态当作取消而关闭订单）
            default -> {
                log.warn("Unknown AliExpress order status {}", s);
                yield shipped ? EcomOrderStatus.SHIPPED : EcomOrderStatus.UNSHIPPED;
            }
        };
    }

    /** 已结束：有子订单正常收货为已发货，否则为关闭——发货前关闭为已取消，发货后关闭（拒收、纠纷退款等）为已退款 */
    private static EcomOrderStatus finished(boolean shipped, List<String> endReasons) {
        List<String> reasons = endReasons.stream().filter(r -> r != null && !r.isBlank()).toList();
        if (reasons.isEmpty() || reasons.stream().anyMatch(COMPLETED_REASONS::contains)) {
            return EcomOrderStatus.SHIPPED;
        }
        return shipped ? EcomOrderStatus.REFUNDED : EcomOrderStatus.CANCELLED;
    }

    /** 订单时间（{@link #ORDER_ZONE}，精确到秒或分钟）→ 服务器时区 */
    static LocalDateTime time(String s) {
        LocalDateTime t = ConnectorJson.localTime(s, TS, ORDER_ZONE);
        return t != null ? t : ConnectorJson.localTime(s, TS_MINUTE, ORDER_ZONE);
    }

    // ---------------------------------------------------------------- 发货

    @Override
    public ShipmentResult confirmShipment(ConnectorContext ctx, EcomOrder order, List<EcomOrderItem> items) {
        if (order.getFulfillment() == FulfillmentType.PLATFORM) {
            return ShipmentResult.skipped("shipped by AliExpress warehouse");
        }
        if (order.getCarrier() == null || order.getCarrier().isBlank() || order.getTrackingNo() == null || order.getTrackingNo().isBlank()) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, "carrier and tracking number are required");
        }
        Map<String, String> params = new LinkedHashMap<>();
        params.put("service_name", serviceName(ctx, order.getCarrier().trim()));
        params.put("logistics_no", order.getTrackingNo().trim());
        params.put("out_ref", order.getPlatformOrderNo());
        params.put("send_type", "all");
        try {
            JsonNode result = AliExpressApi.call(ctx, "aliexpress.solution.order.fulfill", params).path("result");
            if (!"true".equalsIgnoreCase(String.valueOf(HttpJson.text(result, "result_success")))) {
                throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(result.toString()));
            }
        } catch (BizException e) {
            // 上次已经提交成功（超时、重复点击）时平台会报错：运单号已在平台上就视为成功
            if (!trackingOnPlatform(ctx, order)) {
                throw e;
            }
        }
        return ShipmentResult.confirmed(order.getTrackingNo(), order.getCarrier());
    }

    private static boolean trackingOnPlatform(ConnectorContext ctx, EcomOrder order) {
        try {
            return AliExpressApi.items(orderDetail(ctx, order.getPlatformOrderNo()).path("logistic_info_list")).stream()
                    .anyMatch(l -> order.getTrackingNo().trim().equalsIgnoreCase(HttpJson.text(l, "logistics_no")));
        } catch (BizException e) {
            return false;
        }
    }

    /** 承运商 → 速卖通物流服务编码：按编码、显示名称、物流公司匹配（公司对应多个服务时不匹配） */
    private static String serviceName(ConnectorContext ctx, String carrier) {
        JsonNode resp = AliExpressApi.call(ctx, "aliexpress.logistics.redefining.listlogisticsservice", Map.of());
        List<JsonNode> services = AliExpressApi.items(resp.path("result_list"));
        for (String field : List.of("service_name", "display_name", "logistics_company")) {
            List<JsonNode> hit = services.stream().filter(s -> carrier.equalsIgnoreCase(HttpJson.text(s, field))).toList();
            if (hit.size() == 1) {
                return HttpJson.text(hit.get(0), "service_name");
            }
        }
        if (services.isEmpty()) {
            return carrier;
        }
        throw new BizException("ecom.error.connectorShippingProviderNotFound", PLATFORM, carrier, HttpJson.abbreviate(
                services.stream().map(s -> HttpJson.text(s, "service_name")).collect(Collectors.joining(", "))));
    }

    // ---------------------------------------------------------------- 在线商品与库存

    @Override
    public List<ListingDraft> fetchListings(ConnectorContext ctx) {
        String storeCurrency = ctx.store() == null ? null : ctx.store().getCurrency();
        List<ListingDraft> drafts = new ArrayList<>();
        for (Map.Entry<String, ListingStatus> st : PRODUCT_STATUSES.entrySet()) {
            for (int page = 1; ; page++) {
                if (page > MAX_LISTING_PAGES) {
                    ConnectorJson.warnPageLimit(PLATFORM, "products " + st.getKey(), MAX_LISTING_PAGES);
                    break;
                }
                String query = HttpJson.MAPPER.writeValueAsString(Map.of("current_page", page, "page_size", PAGE_SIZE,
                        "product_status_type", st.getKey()));
                JsonNode result = AliExpressApi.requireSuccess(AliExpressApi.call(ctx, "aliexpress.solution.product.list.get",
                        Map.of("aeop_a_e_product_list_query", query)).path("result"));
                List<JsonNode> list = AliExpressApi.items(result.path("aeop_a_e_product_display_d_t_o_list"));
                for (JsonNode p : list) {
                    JsonNode info = AliExpressApi.call(ctx, "aliexpress.solution.product.info.get",
                            Map.of("product_id", HttpJson.text(p, "product_id"))).path("result");
                    drafts.addAll(toListings(p, info, st.getValue(), storeCurrency));
                }
                if (list.isEmpty() || page >= result.path("total_page").asInt(page)) {
                    break;
                }
            }
        }
        return drafts;
    }

    private static List<ListingDraft> toListings(JsonNode summary, JsonNode info, ListingStatus status, String storeCurrency) {
        String productId = HttpJson.text(summary, "product_id");
        String title = HttpJson.text(summary, "subject");
        if (title == null) {
            title = HttpJson.text(info, "subject");
        }
        String image = firstImage(HttpJson.text(summary, "image_u_r_ls"));
        if (image == null) {
            image = firstImage(HttpJson.text(info, "image_u_r_ls"));
        }
        String productCurrency = HttpJson.text(info, "currency_code");
        if (productCurrency == null) {
            productCurrency = HttpJson.text(summary, "currency_code");
        }
        String url = productId == null ? null : "https://www.aliexpress.com/item/" + productId + ".html";
        List<ListingDraft> drafts = new ArrayList<>();
        for (JsonNode sku : AliExpressApi.items(info.path("aeop_ae_product_s_k_us"))) {
            String code = HttpJson.text(sku, "sku_code");
            String skuId = ConnectorJson.firstNonBlank(HttpJson.text(sku, "id"), NO_SKU);
            String sellerSku = code != null && !code.isBlank() ? code : productId + ":" + skuId;
            String currency = HttpJson.text(sku, "currency_code");
            BigDecimal qty = HttpJson.decimal(sku, "ipm_sku_stock");
            if (qty == null) {
                qty = HttpJson.decimal(sku, "s_k_u_available_stock");
            }
            // active = false：商品在售但这个 SKU 不可售
            ListingStatus skuStatus = status == ListingStatus.ACTIVE && "false".equalsIgnoreCase(HttpJson.text(sku, "active")) ? ListingStatus.INACTIVE : status;
            drafts.add(new ListingDraft(sellerSku, productId, null, title, variant(sku), HttpJson.decimal(sku, "sku_price"),
                    currency != null ? currency : productCurrency != null ? productCurrency : storeCurrency, qty,
                    FulfillmentType.SELLER.name(), skuStatus.name(), image, url, Map.of("skuId", skuId)));
        }
        if (drafts.isEmpty() && productId != null) {
            drafts.add(new ListingDraft(productId, productId, null, title, null, HttpJson.decimal(summary, "product_min_price"),
                    productCurrency != null ? productCurrency : storeCurrency, null, FulfillmentType.SELLER.name(), status.name(), image, url));
        }
        return drafts;
    }

    /** SKU 属性（颜色、尺码等）拼成变体名称：优先卖家自定义名称 */
    private static String variant(JsonNode sku) {
        List<String> parts = new ArrayList<>();
        for (JsonNode p : AliExpressApi.items(sku.path("aeop_s_k_u_property_list"))) {
            String name = ConnectorJson.firstNonBlank(HttpJson.text(p, "property_value_definition_name"), HttpJson.text(p, "sku_property_value"));
            if (name != null) {
                parts.add(name);
            }
        }
        return parts.isEmpty() ? null : String.join(" / ", parts);
    }

    private static String firstImage(String urls) {
        return urls == null ? null : ConnectorJson.firstNonBlank(urls.split(";"));
    }

    /** 全部批次都提交后，有失败的商品时抛出异常并列出原因（一个商品失败不影响其他商品） */
    @Override
    public void pushInventory(ConnectorContext ctx, List<InventoryUpdate> updates) {
        if (updates == null || updates.isEmpty()) {
            return;
        }
        Map<String, List<Map<String, Object>>> byCode = new LinkedHashMap<>();
        Map<String, Map<String, Object>> bySkuId = new LinkedHashMap<>();
        for (InventoryUpdate u : updates) {
            String productId = ConnectorJson.firstNonBlank(u.parentItemId(), u.platformItemId());
            if (productId == null) {
                throw new BizException("ecom.error.connectorItemIdMissing", u.sellerSku());
            }
            int qty = Math.min(MAX_STOCK, u.intQty());
            if (u.sellerSku() != null && u.sellerSku().startsWith(productId + ":")) {
                String skuId = ConnectorJson.firstNonBlank(u.extra("skuId"), u.sellerSku().substring(productId.length() + 1));
                bySkuId.computeIfAbsent(productId, k -> new LinkedHashMap<>()).put(skuId, qty);
            } else {
                Map<String, Object> sku = new LinkedHashMap<>();
                sku.put("sku_code", u.sellerSku());
                sku.put("inventory", qty);
                byCode.computeIfAbsent(productId, k -> new ArrayList<>()).add(sku);
            }
        }
        List<String> failures = new ArrayList<>();
        List<Map<String, Object>> products = new ArrayList<>();
        byCode.forEach((productId, skus) -> {
            Map<String, Object> p = new LinkedHashMap<>();
            p.put("product_id", idValue(productId));
            p.put("multiple_sku_update_list", skus);
            products.add(p);
        });
        for (int i = 0; i < products.size(); i += INVENTORY_BATCH) {
            List<Map<String, Object>> batch = products.subList(i, Math.min(products.size(), i + INVENTORY_BATCH));
            JsonNode resp = AliExpressApi.call(ctx, "aliexpress.solution.batch.product.inventory.update",
                    Map.of("mutiple_product_update_list", HttpJson.MAPPER.writeValueAsString(batch)));
            failures.addAll(batchFailures(resp).values());
        }
        bySkuId.forEach((productId, stocks) -> {
            JsonNode result = AliExpressApi.call(ctx, "aliexpress.postproduct.redefining.editmutilpleskustocks",
                    Map.of("product_id", productId, "sku_stocks", HttpJson.MAPPER.writeValueAsString(stocks))).path("result");
            if (!"true".equalsIgnoreCase(String.valueOf(HttpJson.text(result, "success")))) {
                failures.add(productId + " " + ConnectorJson.join(HttpJson.text(result, "error_code"), HttpJson.text(result, "error_message")));
            }
        });
        if (!failures.isEmpty()) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(String.join("; ", failures)));
        }
    }

    /**
     * 批量改库存、改价的失败明细：商品 ID → 错误；update_success 只有全部成功才为 true。整批失败（没有逐个明细）时键为空串
     */
    public static Map<String, String> batchFailures(JsonNode resp) {
        Map<String, String> out = new LinkedHashMap<>();
        if ("true".equalsIgnoreCase(String.valueOf(HttpJson.text(resp, "update_success")))) {
            return out;
        }
        for (JsonNode f : AliExpressApi.items(resp.path("update_failed_list"))) {
            String id = HttpJson.text(f, "product_id");
            if (id != null) {
                out.put(id, ConnectorJson.join(id, HttpJson.text(f, "error_code"), HttpJson.text(f, "error_message")));
            }
        }
        if (out.isEmpty()) {
            String msg = ConnectorJson.join(HttpJson.text(resp, "update_error_code"), HttpJson.text(resp, "update_error_message"));
            out.put("", msg == null ? HttpJson.abbreviate(resp.toString()) : msg);
        }
        return out;
    }

    /** 数字 ID 按数字传 */
    private static Object idValue(String id) {
        return !id.isEmpty() && id.length() < 19 && id.chars().allMatch(Character::isDigit) ? (Object) Long.valueOf(id) : id;
    }
}
