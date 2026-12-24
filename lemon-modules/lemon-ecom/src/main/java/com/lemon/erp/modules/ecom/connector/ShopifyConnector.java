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
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Shopify 独立站（Admin API，GraphQL，版本 {@link ShopifyGraphql#API_VERSION}，调用、令牌与限流见 {@link ShopifyGraphql}）。
 * 授权信息：shopDomain（xxx.myshopify.com）；老的自定义应用填 adminAccessToken，2026 年起在 Dev Dashboard 创建的应用填 clientId、clientSecret；
 * locationId（可选，回传库存的地点）。
 * 应用需要的权限（scopes）：read_orders（默认只能读 60 天内创建的订单，更早的还要 read_all_orders）、
 * read_merchant_managed_fulfillment_orders / write_merchant_managed_fulfillment_orders、read_products、read_inventory / write_inventory、
 * read_locations；另外要开通受保护的客户数据（protected customer data）才能取到收件人、电话、邮箱、地址。
 * <p>
 * 接口地址：店铺上填写了自定义地址时用它（测试指向模拟服务器），否则为 https://{shopDomain}。Shopify 没有沙箱环境，
 * 联调用免费的开发商店（development store），因此沙箱开关对本连接器不起作用。
 * <p>
 * 编码约定：
 * <ul>
 *   <li>platformOrderNo 为订单的数字 ID（legacyResourceId，回传发货时拼成 gid://shopify/Order/{id}）；订单名称（如 #1001）写入备注开头</li>
 *   <li>明细 platformLineId 为订单行（LineItem）的数字 ID，platformItemId 为变体（ProductVariant）数字 ID</li>
 *   <li>在线商品 platformItemId 为变体数字 ID、parentItemId 为商品（Product）数字 ID，附加 ID（extra）中保存
 *       variantId 与 inventoryItemId（回传库存的 inventorySetQuantities 需要库存项）。回传库存时按 extra.inventoryItemId；
 *       没有附加 ID 的旧在线商品沿用旧编码（platformItemId 即库存项 ID，也接受完整 gid）；都没有时按 sellerSku 查询变体取库存项</li>
 *   <li>sellerSku 取订单行 / 变体的 SKU；变体没有填 SKU 时退为变体数字 ID（在线商品与订单两边一致，便于在 ERP 中映射）；
 *       自定义商品（没有变体也没有 SKU）用商品名称</li>
 *   <li>回传库存的地点：在线商品附加 ID 中的 warehouseId（没有时）→ 授权信息 locationId → 店铺主地点</li>
 * </ul>
 * <b>金额</b>（店铺币种 shopMoney）：订单合计与 totalPriceSet 一致。优惠取 discountAllocations（含整单优惠的分摊，totalDiscountSet 不含整单优惠）；
 * 含税店铺（taxesIncluded，如欧洲、澳洲）的商品金额换算为不含税；税取订单级 totalTaxSet（含运费的税）；运费取 合计 − 商品 − 税 + 优惠，
 * 因此运费优惠、关税和附加费都在其中。未发完货的订单编辑过或部分退款后，按剩余件数（currentQuantity）和当前金额（currentTotalPriceSet）写入。
 * <p>
 * <b>拉取</b>：按 updated_at 增量、升序，Shopify 的分页最多取 25,000 个对象，达到单次页数上限时以最后一单的更新时间作为下一次的起点（而不是一直用同一个游标）。
 * <p>
 * 说明：查询语句已在 Shopify 公开的演示商店（shopify.dev 的 GraphQL 代理）用 {@link ShopifyGraphql#API_VERSION} 验证，变更语句按公开文档实现，
 * 尚未用真实开发商店联调。需要真实账号联调确认：
 * <ul>
 *   <li>分给第三方履约服务（fulfillment service）的配送单需要 *_third_party_fulfillment_orders 权限，没有权限时查不到这些配送单</li>
 *   <li>notifyCustomer = true（发货后 Shopify 给买家发通知）是否符合卖家习惯</li>
 *   <li>多地点库存：每个 SKU 只回传一个地点，多仓卖家需要为在线商品指定地点（附加 ID warehouseId）</li>
 * </ul>
 */
@Component
public class ShopifyConnector implements ChannelConnector {

    static final String PLATFORM = ShopifyGraphql.PLATFORM;
    /** 每页订单数：25 单 × 每单 20 行的查询成本约 150 点（单次查询上限 1000） */
    private static final int ORDER_PAGE_SIZE = 25;
    private static final int LINE_PAGE_SIZE = 20;
    private static final int LISTING_PAGE_SIZE = 100;
    private static final int MAX_PAGES = 200;
    /** 在线商品附加 ID：变体与库存项的数字 ID */
    static final String EXTRA_VARIANT_ID = "variantId";
    static final String EXTRA_INVENTORY_ITEM_ID = "inventoryItemId";
    private static final int INVENTORY_BATCH = 100;
    /** 货到付款的付款方式名称（paymentGatewayNames，如 Cash on Delivery (COD)） */
    private static final Pattern COD = Pattern.compile("cash[ _-]on[ _-]delivery|\\bcod\\b", Pattern.CASE_INSENSITIVE);
    private static final ConnectorInfo INFO = new ConnectorInfo(EcomPlatform.SHOPIFY, AuthType.KEYS, List.of(
            CredentialField.text("shopDomain", "ecom.label.cred.shopifyShopDomain", true),
            new CredentialField("adminAccessToken", "ecom.label.cred.shopifyAdminAccessToken", true, false, false),
            CredentialField.text("clientId", "ecom.label.cred.shopifyClientId", false),
            new CredentialField("clientSecret", "ecom.label.cred.shopifyClientSecret", true, false, false),
            CredentialField.text("locationId", "ecom.label.cred.shopifyLocationId", false),
            CredentialField.cached("accessToken", true),
            CredentialField.cached("accessTokenExpiresAt", false),
            CredentialField.cached("accessTokenOwner", false)),
            "https://{shopDomain}", null,
            EnumSet.of(ConnectorCapability.ORDERS, ConnectorCapability.SHIP_CONFIRM, ConnectorCapability.INVENTORY_PUSH,
                    ConnectorCapability.LISTINGS),
            "https://shopify.dev/docs/api/admin-graphql").withPerStoreBaseUrl();

    private static final String LINE_FIELDS = """
            pageInfo { hasNextPage endCursor }
            nodes {
              id sku name quantity currentQuantity
              originalUnitPriceSet { shopMoney { amount } }
              discountAllocations { allocatedAmountSet { shopMoney { amount } } }
              taxLines { priceSet { shopMoney { amount } } }
              variant { id sku }
            }""";

    static final String ORDERS_QUERY = """
            query Orders($first: Int!, $after: String, $query: String) {
              orders(first: $first, after: $after, query: $query, sortKey: UPDATED_AT) {
                pageInfo { hasNextPage endCursor }
                nodes {
                  id legacyResourceId name createdAt processedAt updatedAt cancelledAt
                  displayFinancialStatus displayFulfillmentStatus currencyCode email phone note taxesIncluded paymentGatewayNames
                  billingAddress { name }
                  shippingAddress { name company phone address1 address2 city province countryCodeV2 zip }
                  totalPriceSet { shopMoney { amount } }
                  currentTotalPriceSet { shopMoney { amount } }
                  totalTaxSet { shopMoney { amount } }
                  currentTotalTaxSet { shopMoney { amount } }
                  totalShippingPriceSet { shopMoney { amount } }
                  lineItems(first: %d) { %s }
                }
              }
            }""".formatted(LINE_PAGE_SIZE, LINE_FIELDS);

    static final String ORDER_LINES_QUERY = """
            query OrderLines($id: ID!, $after: String) {
              order(id: $id) { lineItems(first: %d, after: $after) { %s } }
            }""".formatted(LINE_PAGE_SIZE, LINE_FIELDS);

    static final String FULFILLMENT_ORDERS_QUERY = """
            query FulfillmentOrders($id: ID!) {
              order(id: $id) {
                fulfillments(first: 100) { id status trackingInfo(first: 10) { number } }
                fulfillmentOrders(first: 30) {
                  nodes {
                    id status
                    assignedLocation { location { id } }
                    supportedActions { action }
                    lineItems(first: 100) { nodes { id remainingQuantity lineItem { id } } }
                  }
                }
              }
            }""";

    static final String FULFILLMENT_LINES_QUERY = """
            query FulfillmentLines($id: ID!) {
              fulfillment(id: $id) { fulfillmentLineItems(first: 100) { nodes { quantity lineItem { id } } } }
            }""";

    static final String FULFILLMENT_CREATE = """
            mutation FulfillmentCreate($fulfillment: FulfillmentInput!) {
              fulfillmentCreate(fulfillment: $fulfillment) {
                fulfillment { id status }
                userErrors { field message }
              }
            }""";

    /** 2026-07 起必须带幂等键，且用 changeFromQuantity 代替 ignoreCompareQuantity（null 表示不比较当前数量） */
    static final String INVENTORY_SET = """
            mutation InventorySet($input: InventorySetQuantitiesInput!, $idempotencyKey: String!) {
              inventorySetQuantities(input: $input) @idempotent(key: $idempotencyKey) {
                inventoryAdjustmentGroup { id }
                userErrors { field message code }
              }
            }""";

    static final String VARIANT_BY_SKU = """
            query VariantBySku($query: String!) {
              productVariants(first: 10, query: $query) { nodes { sku inventoryItem { id } } }
            }""";

    static final String PRIMARY_LOCATION = "query { location { id } }";

    static final String VARIANTS_QUERY = """
            query Variants($first: Int!, $after: String) {
              shop { currencyCode myshopifyDomain }
              productVariants(first: $first, after: $after) {
                pageInfo { hasNextPage endCursor }
                nodes {
                  id legacyResourceId sku title price inventoryQuantity
                  image { url }
                  inventoryItem { id }
                  product { id legacyResourceId title status onlineStoreUrl featuredMedia { preview { image { url } } } }
                }
              }
            }""";

    @Override
    public ConnectorInfo info() {
        return INFO;
    }

    @Override
    public void ensureToken(ConnectorContext ctx) {
        ShopifyGraphql.ensureToken(ctx);
    }

    // ---------------------------------------------------------------- 订单

    @Override
    public List<OrderDraft> fetchOrders(ConnectorContext ctx, LocalDateTime since) {
        // 续拉位置：更新时间起点|游标（游标为空表示从起点的第一页开始）
        String from = ConnectorJson.toUtcIso(since);
        String after = null;
        String cursor = ctx.orderCursor();
        if (cursor != null) {
            int bar = cursor.indexOf('|');
            from = bar > 0 ? cursor.substring(0, bar) : from;
            after = ConnectorJson.firstNonBlank(cursor.substring(bar + 1));
        }
        String filter = "updated_at:>='" + from + "'";
        List<OrderDraft> drafts = new ArrayList<>();
        String lastUpdated = null;
        int pages = 0;
        do {
            Map<String, Object> vars = new HashMap<>();
            vars.put("first", ORDER_PAGE_SIZE);
            vars.put("after", after);
            vars.put("query", filter);
            JsonNode orders;
            List<OrderDraft> page = new ArrayList<>();
            try {
                orders = ShopifyGraphql.call(ctx, ORDERS_QUERY, vars).path("orders");
                for (JsonNode o : orders.path("nodes")) {
                    page.add(toDraft(ctx.store(), o, lines(ctx, o)));
                }
            } catch (ConnectorHttpException e) {
                if (drafts.isEmpty() || e.statusCode() != 429) {
                    throw e;
                }
                // 持续被限流：保留已取到的订单，下次从这一页继续
                ctx.continueOrdersAt(position(from, lastUpdated, after));
                return drafts;
            }
            drafts.addAll(page);
            for (JsonNode o : orders.path("nodes")) {
                lastUpdated = ConnectorJson.firstNonBlank(HttpJson.text(o, "updatedAt"), lastUpdated);
            }
            JsonNode pageInfo = orders.path("pageInfo");
            after = pageInfo.path("hasNextPage").asBoolean(false) ? HttpJson.text(pageInfo, "endCursor") : null;
            pages++;
        } while (after != null && pages < MAX_PAGES);
        if (after != null) {
            ConnectorJson.warnPageLimit(PLATFORM, "orders", MAX_PAGES);
            ctx.continueOrdersAt(position(from, lastUpdated, after));
        }
        return drafts;
    }

    /** 下一次的起点：最后一单的更新时间；与本次起点相同时（同一时刻大量订单）只能沿用游标 */
    private static String position(String from, String lastUpdated, String after) {
        return lastUpdated != null && !lastUpdated.equals(from) ? lastUpdated + "|" : from + "|" + after;
    }

    /** 订单的全部行（超过一页时继续取） */
    private static List<JsonNode> lines(ConnectorContext ctx, JsonNode o) {
        List<JsonNode> lines = new ArrayList<>();
        o.path("lineItems").path("nodes").forEach(lines::add);
        JsonNode page = o.path("lineItems").path("pageInfo");
        int pages = 0;
        while (page.path("hasNextPage").asBoolean(false) && pages++ < MAX_PAGES) {
            Map<String, Object> vars = new HashMap<>();
            vars.put("id", HttpJson.text(o, "id"));
            vars.put("after", HttpJson.text(page, "endCursor"));
            JsonNode more = ShopifyGraphql.call(ctx, ORDER_LINES_QUERY, vars).path("order").path("lineItems");
            more.path("nodes").forEach(lines::add);
            page = more.path("pageInfo");
        }
        return lines;
    }

    static OrderDraft toDraft(EcomStore store, JsonNode o, List<JsonNode> lines) {
        OrderDraft d = new OrderDraft();
        d.setStoreId(store.getId());
        String id = HttpJson.text(o, "legacyResourceId");
        d.setPlatformOrderNo(id == null ? ShopifyGraphql.numericId(HttpJson.text(o, "id")) : id);
        d.setOrderTime(time(HttpJson.text(o, "createdAt")));
        String financial = HttpJson.text(o, "displayFinancialStatus");
        if (financial != null && !"PENDING".equals(financial) && !"AUTHORIZED".equals(financial) && !"EXPIRED".equals(financial)
                && !"VOIDED".equals(financial)) {
            d.setPaidTime(time(HttpJson.text(o, "processedAt")));
        }
        boolean cod = false;
        for (JsonNode g : o.path("paymentGatewayNames")) {
            cod |= COD.matcher(g.asString()).find();
        }
        d.setStatus(status(HttpJson.text(o, "cancelledAt"), financial, HttpJson.text(o, "displayFulfillmentStatus"), cod));
        d.setFulfillment(FulfillmentType.SELLER);
        d.setCurrency(HttpJson.text(o, "currencyCode"));
        d.setBuyerEmail(HttpJson.text(o, "email"));
        JsonNode addr = o.path("shippingAddress");
        d.setShipName(HttpJson.text(addr, "name"));
        d.setBuyerName(ConnectorJson.firstNonBlank(HttpJson.text(o.path("billingAddress"), "name"), d.getShipName()));
        d.setShipPhone(ConnectorJson.firstNonBlank(HttpJson.text(addr, "phone"), HttpJson.text(o, "phone")));
        d.setShipCountry(HttpJson.text(addr, "countryCodeV2"));
        d.setShipState(HttpJson.text(addr, "province"));
        d.setShipCity(HttpJson.text(addr, "city"));
        d.setShipPostcode(HttpJson.text(addr, "zip"));
        d.setShipAddress(cut(ConnectorJson.join(HttpJson.text(addr, "company"), HttpJson.text(addr, "address1"), HttpJson.text(addr, "address2")), 255));
        d.setNote(cut(ConnectorJson.join(HttpJson.text(o, "name"), HttpJson.text(o, "note")), 255));

        // 还要发货的订单编辑过或部分退款：按剩余件数，去掉的行不再写入
        boolean open = d.getStatus() == EcomOrderStatus.UNSHIPPED || d.getStatus() == EcomOrderStatus.PENDING;
        boolean current = open && lines.stream().anyMatch(l -> currentQty(l) != l.path("quantity").asInt(0))
                && lines.stream().anyMatch(l -> currentQty(l) > 0);
        boolean taxesIncluded = o.path("taxesIncluded").asBoolean(false);
        for (JsonNode li : lines) {
            if (!current || currentQty(li) > 0) {
                d.getLines().add(toLine(li, current, taxesIncluded));
            }
        }
        setTotals(d, o, current, taxesIncluded);
        return d;
    }

    private static int currentQty(JsonNode li) {
        return li.path("currentQuantity").asInt(li.path("quantity").asInt(0));
    }

    /** 订单级税与运费：订单合计（商品 + 运费 + 税 − 优惠）与买家应付的 totalPriceSet 一致 */
    private static void setTotals(OrderDraft d, JsonNode o, boolean current, boolean taxesIncluded) {
        BigDecimal total = shopMoney(o, current ? "currentTotalPriceSet" : "totalPriceSet");
        BigDecimal tax = shopMoney(o, current ? "currentTotalTaxSet" : "totalTaxSet");
        BigDecimal goods = BigDecimal.ZERO;
        BigDecimal lineTax = BigDecimal.ZERO;
        for (OrderDraft.Line l : d.getLines()) {
            goods = goods.add(l.getAmount()).subtract(nz(l.getDiscount()));
            lineTax = lineTax.add(nz(l.getTax()));
        }
        d.setTaxAmount(tax);
        BigDecimal allTax = tax == null ? lineTax : tax;
        if (total == null) {
            BigDecimal shipping = shopMoney(o, "totalShippingPriceSet");
            d.setShippingAmount(shipping == null || !taxesIncluded ? shipping : shipping.subtract(allTax.subtract(lineTax)).max(BigDecimal.ZERO));
            return;
        }
        BigDecimal shipping = total.subtract(goods).subtract(allTax);
        if (shipping.signum() < 0 && !d.getLines().isEmpty()) {
            // 合计比商品 + 税还少（四舍五入、退款差额）：记为优惠
            OrderDraft.Line first = d.getLines().get(0);
            first.setDiscount(nz(first.getDiscount()).subtract(shipping));
            shipping = BigDecimal.ZERO;
        }
        d.setShippingAmount(shipping);
    }

    private static BigDecimal shopMoney(JsonNode o, String field) {
        return ConnectorJson.decimal(o, field, "shopMoney", "amount");
    }

    private static BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }

    /** @param current 按剩余件数写入（优惠、税按件数比例折算） */
    private static OrderDraft.Line toLine(JsonNode li, boolean current, boolean taxesIncluded) {
        OrderDraft.Line l = new OrderDraft.Line();
        String lineId = ShopifyGraphql.numericId(HttpJson.text(li, "id"));
        l.setPlatformLineId(lineId);
        JsonNode variant = li.path("variant");
        String variantId = ShopifyGraphql.numericId(HttpJson.text(variant, "id"));
        String name = HttpJson.text(li, "name");
        // 自定义商品、小费等没有变体也没有 SKU 的行用名称
        l.setSellerSku(cut(ConnectorJson.firstNonBlank(sku(HttpJson.text(li, "sku"), HttpJson.text(variant, "sku"), variantId), name, lineId), 64));
        l.setPlatformItemId(variantId);
        l.setTitle(cut(name, 255));
        int ordered = li.path("quantity").asInt(1);
        int qty = Math.max(1, current ? currentQty(li) : ordered);
        l.setQty(BigDecimal.valueOf(qty));
        BigDecimal discount = null;
        for (JsonNode a : li.path("discountAllocations")) {
            discount = ConnectorJson.add(discount, HttpJson.decimal(a, "allocatedAmountSet", "shopMoney", "amount"));
        }
        BigDecimal tax = null;
        for (JsonNode t : li.path("taxLines")) {
            tax = ConnectorJson.add(tax, HttpJson.decimal(t, "priceSet", "shopMoney", "amount"));
        }
        l.setDiscount(share(discount, qty, ordered));
        l.setTax(share(tax, qty, ordered));
        BigDecimal price = nz(HttpJson.decimal(li, "originalUnitPriceSet", "shopMoney", "amount"));
        BigDecimal amount = price.multiply(l.getQty()).setScale(2, RoundingMode.HALF_UP);
        if (taxesIncluded && l.getTax() != null) {
            amount = amount.subtract(l.getTax());
            price = amount.divide(l.getQty(), 4, RoundingMode.HALF_UP);
        }
        l.setPrice(price);
        l.setAmount(amount);
        return l;
    }

    private static BigDecimal share(BigDecimal amount, int qty, int ordered) {
        return amount == null || ordered <= 0 || qty >= ordered ? amount
                : amount.multiply(BigDecimal.valueOf(qty)).divide(BigDecimal.valueOf(ordered), 2, RoundingMode.HALF_UP);
    }

    static EcomOrderStatus status(String cancelledAt, String financial, String fulfillment) {
        return status(cancelledAt, financial, fulfillment, false);
    }

    /**
     * 状态：cancelledAt 不为空为已取消；财务状态 REFUNDED 为已退款；配送状态 FULFILLED、FULFILLMENT_NOT_REQUIRED（没有需要发货的商品）为已发货；
     * 未付款（PENDING、EXPIRED、VOIDED）为待付款，货到付款的 PENDING 除外（要先发货）；AUTHORIZED（已授权待扣款）、PARTIALLY_PAID 视为已付款；
     * 其余配送状态（UNFULFILLED、PARTIALLY_FULFILLED、IN_PROGRESS、ON_HOLD、SCHEDULED、OPEN、PENDING_FULFILLMENT、REQUEST_DECLINED、RESTOCKED）为待发货
     */
    static EcomOrderStatus status(String cancelledAt, String financial, String fulfillment, boolean cod) {
        if (cancelledAt != null) {
            return EcomOrderStatus.CANCELLED;
        }
        if ("REFUNDED".equals(financial)) {
            return EcomOrderStatus.REFUNDED;
        }
        if ("FULFILLED".equals(fulfillment) || "FULFILLMENT_NOT_REQUIRED".equals(fulfillment)) {
            return EcomOrderStatus.SHIPPED;
        }
        if ("PENDING".equals(financial) && !cod || "EXPIRED".equals(financial) || "VOIDED".equals(financial)) {
            return EcomOrderStatus.PENDING;
        }
        return EcomOrderStatus.UNSHIPPED;
    }

    // ---------------------------------------------------------------- 发货

    /** 按订单行回传，支持一张订单分多个包裹部分发货 */
    @Override
    public boolean partialShipment() {
        return true;
    }

    /**
     * 回传发货：查询订单的配送单（fulfillmentOrders），对可以发货的配送单（supportedActions 含 CREATE_FULFILLMENT）调用 fulfillmentCreate 并带上运单号。
     * 明细带 platformLineId 时只发这些订单行（数量取明细数量与剩余数量的较小值），否则发全部剩余数量。
     * 一次 fulfillmentCreate 只能包含同一地点的配送单，分在多个地点时每个地点各调用一次。
     * 重复回传：先减去该运单号已经发货的件数，都已发过时跳过；配送单都已关闭（在 Shopify 后台已发货）时也跳过
     */
    @Override
    public ShipmentResult confirmShipment(ConnectorContext ctx, EcomOrder order, List<EcomOrderItem> items) {
        Map<String, Integer> wanted = new LinkedHashMap<>();
        if (items != null) {
            for (EcomOrderItem it : items) {
                if (it.getPlatformLineId() != null) {
                    wanted.merge(ShopifyGraphql.numericId(it.getPlatformLineId()), it.getQty() == null ? 1 : Math.max(1, it.getQty().intValue()), Integer::sum);
                }
            }
        }
        boolean byLine = !wanted.isEmpty();
        JsonNode node = ShopifyGraphql.call(ctx, FULFILLMENT_ORDERS_QUERY, Map.of("id", ShopifyGraphql.gid("Order", order.getPlatformOrderNo()))).path("order");
        if (subtractShipped(ctx, node.path("fulfillments"), order.getTrackingNo(), wanted) && wanted.isEmpty()) {
            return ShipmentResult.skipped("already fulfilled with tracking number " + order.getTrackingNo());
        }
        JsonNode fos = node.path("fulfillmentOrders").path("nodes");
        Map<String, List<Map<String, Object>>> byLocation = new LinkedHashMap<>();
        Set<String> blocked = new LinkedHashSet<>();
        boolean anyOpen = false;
        for (JsonNode fo : fos) {
            String st = String.valueOf(HttpJson.text(fo, "status"));
            if ("CLOSED".equals(st) || "CANCELLED".equals(st)) {
                continue;
            }
            anyOpen = true;
            if (!canFulfill(fo, st)) {
                blocked.add(st);
                continue;
            }
            Map<String, Object> group = new LinkedHashMap<>();
            group.put("fulfillmentOrderId", HttpJson.text(fo, "id"));
            if (byLine) {
                List<Map<String, Object>> lines = take(fo, wanted);
                if (lines.isEmpty()) {
                    continue;
                }
                group.put("fulfillmentOrderLineItems", lines);
            }
            String location = HttpJson.text(fo.path("assignedLocation").path("location"), "id");
            byLocation.computeIfAbsent(String.valueOf(location), k -> new ArrayList<>()).add(group);
        }
        if (byLocation.isEmpty()) {
            if (!anyOpen && !fos.isEmpty()) {
                return ShipmentResult.skipped("fulfillment orders already closed");
            }
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, "no open fulfillment order for " + order.getPlatformOrderNo()
                    + (blocked.isEmpty() ? "" : ", fulfillment order status " + String.join(", ", blocked)));
        }
        Map<String, Object> tracking = new LinkedHashMap<>();
        if (order.getCarrier() != null) {
            tracking.put("company", order.getCarrier());
        }
        if (order.getTrackingNo() != null) {
            tracking.put("number", order.getTrackingNo());
        }
        for (List<Map<String, Object>> groups : byLocation.values()) {
            Map<String, Object> fulfillment = new LinkedHashMap<>();
            fulfillment.put("lineItemsByFulfillmentOrder", groups);
            fulfillment.put("trackingInfo", tracking);
            fulfillment.put("notifyCustomer", true);
            ShopifyGraphql.checkUserErrors(ShopifyGraphql.call(ctx, FULFILLMENT_CREATE, Map.of("fulfillment", fulfillment)).path("fulfillmentCreate"));
        }
        return ShipmentResult.confirmed(order.getTrackingNo(), order.getCarrier());
    }

    private static boolean canFulfill(JsonNode fo, String status) {
        JsonNode actions = fo.path("supportedActions");
        if (!actions.isArray()) {
            return "OPEN".equals(status) || "IN_PROGRESS".equals(status);
        }
        for (JsonNode a : actions) {
            if ("CREATE_FULFILLMENT".equals(HttpJson.text(a, "action"))) {
                return true;
            }
        }
        return false;
    }

    /** 从配送单中取出要发的行（wanted 相应减少） */
    private static List<Map<String, Object>> take(JsonNode fo, Map<String, Integer> wanted) {
        List<Map<String, Object>> lines = new ArrayList<>();
        for (JsonNode fl : fo.path("lineItems").path("nodes")) {
            String lineId = ShopifyGraphql.numericId(HttpJson.text(fl.path("lineItem"), "id"));
            int qty = Math.min(fl.path("remainingQuantity").asInt(0), wanted.getOrDefault(lineId, 0));
            if (qty > 0) {
                lines.add(Map.of("id", HttpJson.text(fl, "id"), "quantity", qty));
                wanted.merge(lineId, -qty, Integer::sum);
            }
        }
        return lines;
    }

    /**
     * 该运单号已经创建过发货（上次回传超时、或多地点只成功了一部分）时，从 wanted 中减去已发的件数
     *
     * @return 是否有使用该运单号的发货
     */
    private static boolean subtractShipped(ConnectorContext ctx, JsonNode fulfillments, String trackingNo, Map<String, Integer> wanted) {
        boolean found = false;
        if (trackingNo == null || trackingNo.isBlank()) {
            return false;
        }
        for (JsonNode f : fulfillments) {
            String st = HttpJson.text(f, "status");
            boolean same = false;
            for (JsonNode t : f.path("trackingInfo")) {
                same |= trackingNo.trim().equalsIgnoreCase(HttpJson.text(t, "number"));
            }
            if (!same || "CANCELLED".equals(st) || "ERROR".equals(st) || "FAILURE".equals(st)) {
                continue;
            }
            found = true;
            JsonNode lines = ShopifyGraphql.call(ctx, FULFILLMENT_LINES_QUERY, Map.of("id", HttpJson.text(f, "id")))
                    .path("fulfillment").path("fulfillmentLineItems").path("nodes");
            for (JsonNode l : lines) {
                int shipped = l.path("quantity").asInt(0);
                wanted.computeIfPresent(ShopifyGraphql.numericId(HttpJson.text(l.path("lineItem"), "id")), (k, v) -> v > shipped ? v - shipped : null);
            }
        }
        return found;
    }

    // ---------------------------------------------------------------- 库存

    /**
     * 回传可售库存：inventorySetQuantities（name = available，不比较当前数量），每批 100 个库存项；
     * 地点取在线商品附加 ID 的 warehouseId，其次授权信息中的 locationId，都没有时用店铺的主地点。
     * 一批中有一项出错时 Shopify 整批不生效：按 userErrors.field 中的下标去掉出错的项后重发其余的，最后汇总报错
     */
    @Override
    public void pushInventory(ConnectorContext ctx, List<InventoryUpdate> updates) {
        if (updates == null || updates.isEmpty()) {
            return;
        }
        String defaultLocation = ctx.credentials().get("locationId");
        List<String> failed = new ArrayList<>();
        List<Map<String, Object>> quantities = new ArrayList<>();
        List<String> skus = new ArrayList<>();
        for (InventoryUpdate u : updates) {
            String location = u.platformWarehouseId() != null ? u.platformWarehouseId() : defaultLocation;
            if (location == null) {
                location = HttpJson.text(ShopifyGraphql.call(ctx, PRIMARY_LOCATION, Map.of()).path("location"), "id");
                if (location == null) {
                    throw new BizException("ecom.error.connectorCallFailed", PLATFORM, "primary location not found");
                }
                defaultLocation = location;
            }
            String item = inventoryItemId(u);
            if (item == null) {
                item = inventoryItemBySku(ctx, u.sellerSku());
            }
            if (item == null) {
                failed.add(u.sellerSku() + ": variant not found");
                continue;
            }
            Map<String, Object> q = new LinkedHashMap<>();
            q.put("inventoryItemId", ShopifyGraphql.gid("InventoryItem", item));
            q.put("locationId", ShopifyGraphql.gid("Location", location));
            q.put("quantity", u.intQty());
            q.put("changeFromQuantity", null);
            quantities.add(q);
            skus.add(u.sellerSku());
        }
        for (int i = 0; i < quantities.size(); i += INVENTORY_BATCH) {
            int to = Math.min(quantities.size(), i + INVENTORY_BATCH);
            setQuantities(ctx, new ArrayList<>(quantities.subList(i, to)), new ArrayList<>(skus.subList(i, to)), failed);
        }
        if (!failed.isEmpty()) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(String.join("; ", failed)));
        }
    }

    private static void setQuantities(ConnectorContext ctx, List<Map<String, Object>> quantities, List<String> skus, List<String> failed) {
        while (!quantities.isEmpty()) {
            Map<String, Object> input = new LinkedHashMap<>();
            input.put("name", "available");
            input.put("reason", "correction");
            input.put("quantities", quantities);
            JsonNode payload = ShopifyGraphql.call(ctx, INVENTORY_SET, Map.of("input", input, "idempotencyKey", UUID.randomUUID().toString()))
                    .path("inventorySetQuantities");
            Map<Integer, String> bad = new TreeMap<>(Comparator.reverseOrder());
            for (JsonNode e : payload.path("userErrors")) {
                int index = errorIndex(e.path("field"));
                if (index >= 0 && index < quantities.size()) {
                    bad.putIfAbsent(index, HttpJson.text(e, "message"));
                }
            }
            if (bad.isEmpty()) {
                // 没有错误，或错误不针对某一项
                ShopifyGraphql.checkUserErrors(payload);
                return;
            }
            bad.forEach((index, message) -> {
                quantities.remove(index.intValue());
                failed.add(skus.remove(index.intValue()) + ": " + message);
            });
        }
    }

    /** userErrors.field（如 [input, quantities, 3, locationId]）中的下标，没有为 -1 */
    private static int errorIndex(JsonNode field) {
        for (JsonNode f : field) {
            String s = f.asString();
            if (!s.isEmpty() && s.length() < 6 && s.chars().allMatch(Character::isDigit)) {
                return Integer.parseInt(s);
            }
        }
        return -1;
    }

    /**
     * 库存项 ID：附加 ID 中的 inventoryItemId；没有附加 ID 的旧在线商品 platformItemId 即库存项 ID（或完整 gid）；
     * 有附加 ID 但没有库存项时返回 null（按 SKU 查询）
     */
    static String inventoryItemId(InventoryUpdate u) {
        String item = u.extra(EXTRA_INVENTORY_ITEM_ID);
        if (item != null) {
            return item;
        }
        String id = u.platformItemId();
        if (id == null || id.isBlank()) {
            return null;
        }
        if (id.startsWith("gid://")) {
            return id.contains("/InventoryItem/") ? id : null;
        }
        return u.extra().containsKey(EXTRA_VARIANT_ID) ? null : id.trim();
    }

    private static String inventoryItemBySku(ConnectorContext ctx, String sku) {
        if (sku == null || sku.isBlank()) {
            return null;
        }
        String filter = "sku:\"" + sku.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
        JsonNode nodes = ShopifyGraphql.call(ctx, VARIANT_BY_SKU, Map.of("query", filter)).path("productVariants").path("nodes");
        for (JsonNode n : nodes) {
            // 搜索按分词匹配，只认 SKU 完全一致的变体
            if (sku.trim().equalsIgnoreCase(String.valueOf(HttpJson.text(n, "sku")).trim())) {
                return HttpJson.text(n.path("inventoryItem"), "id");
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- 在线商品

    /** 在线商品：productVariants 分页（每页 100），一个变体一条；价格为店铺币种 */
    @Override
    public List<ListingDraft> fetchListings(ConnectorContext ctx) {
        List<ListingDraft> list = new ArrayList<>();
        String after = null;
        int pages = 0;
        do {
            Map<String, Object> vars = new HashMap<>();
            vars.put("first", LISTING_PAGE_SIZE);
            vars.put("after", after);
            JsonNode data = ShopifyGraphql.call(ctx, VARIANTS_QUERY, vars);
            String currency = HttpJson.text(data.path("shop"), "currencyCode");
            String domain = HttpJson.text(data.path("shop"), "myshopifyDomain");
            JsonNode variants = data.path("productVariants");
            for (JsonNode v : variants.path("nodes")) {
                list.add(toListing(v, currency, domain));
            }
            JsonNode pageInfo = variants.path("pageInfo");
            after = pageInfo.path("hasNextPage").asBoolean(false) ? HttpJson.text(pageInfo, "endCursor") : null;
            pages++;
        } while (after != null && pages < MAX_PAGES);
        if (after != null) {
            ConnectorJson.warnPageLimit(PLATFORM, "listings", MAX_PAGES);
        }
        return list;
    }

    private static ListingDraft toListing(JsonNode v, String currency, String domain) {
        JsonNode product = v.path("product");
        String variantId = HttpJson.text(v, "legacyResourceId");
        if (variantId == null) {
            variantId = ShopifyGraphql.numericId(HttpJson.text(v, "id"));
        }
        String productId = HttpJson.text(product, "legacyResourceId");
        if (productId == null) {
            productId = ShopifyGraphql.numericId(HttpJson.text(product, "id"));
        }
        String variantTitle = HttpJson.text(v, "title");
        String image = HttpJson.text(v.path("image"), "url");
        if (image == null) {
            image = HttpJson.text(product.path("featuredMedia").path("preview").path("image"), "url");
        }
        String url = HttpJson.text(product, "onlineStoreUrl");
        if (url == null && domain != null && productId != null) {
            url = "https://" + domain + "/admin/products/" + productId + (variantId == null ? "" : "/variants/" + variantId);
        }
        BigDecimal qty = HttpJson.decimal(v, "inventoryQuantity");
        Map<String, String> extra = new LinkedHashMap<>();
        extra.put(EXTRA_VARIANT_ID, variantId);
        extra.put(EXTRA_INVENTORY_ITEM_ID, ShopifyGraphql.numericId(HttpJson.text(v.path("inventoryItem"), "id")));
        return new ListingDraft(sku(HttpJson.text(v, "sku"), null, variantId), variantId, productId,
                HttpJson.text(product, "title"), "Default Title".equals(variantTitle) ? null : variantTitle,
                HttpJson.decimal(v, "price"), currency, qty, FulfillmentType.SELLER.name(),
                listingStatus(HttpJson.text(product, "status")), image, url, extra);
    }

    /** 商品状态 ACTIVE 在售，UNLISTED 只能用链接访问（仍可购买），ARCHIVED / DRAFT 下架 */
    static String listingStatus(String s) {
        if (s == null) {
            return null;
        }
        return switch (s) {
            case "ACTIVE", "UNLISTED" -> ListingStatus.ACTIVE.name();
            case "ARCHIVED", "DRAFT" -> ListingStatus.INACTIVE.name();
            default -> null;
        };
    }

    // ---------------------------------------------------------------- 工具

    private static String sku(String lineSku, String variantSku, String variantId) {
        String s = ConnectorJson.firstNonBlank(lineSku, variantSku);
        return s != null ? s : variantId;
    }

    private static LocalDateTime time(String iso) {
        return ConnectorJson.isoTime(iso);
    }
}
