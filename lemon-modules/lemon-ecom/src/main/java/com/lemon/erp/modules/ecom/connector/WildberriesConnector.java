package com.lemon.erp.modules.ecom.connector;

import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.i18n.Messages;
import com.lemon.erp.modules.ecom.connector.WbApi.Host;
import com.lemon.erp.modules.ecom.connector.WbApi.Limit;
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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

/**
 * Wildberries（野莓）卖家接口：令牌、域名、限流见 {@link WbApi}，商品编码规则见 {@link WbItems}。
 * 授权信息：apiToken（卖家后台「设置 → API 集成」创建，勾选 内容、价格与折扣、订单仓库 Marketplace、统计；评价与问题、买家聊天、财务按需勾选），
 * warehouseId（FBS 卖家仓库 ID，只有一个 FBS 仓库时可不填）。
 * <ul>
 *   <li><b>订单粒度</b>：平台的一个装配任务（assembly order）固定是一件商品，买家同一购物车买多件会产生多个任务（orderUid 相同）。
 *       每个任务各自贴标、各自进供货单、可以单独取消，因此本地一个任务一张订单，不按购物车合并。平台订单号取 rid（统计、结算、退货、聊天接口中的 srid，
 *       FBS 与 FBW 通用，结算明细据此对应订单），装配任务号存在订单行的 platformLineId 和订单备注中</li>
 *   <li>FBS（卖家仓发货）：GET /api/v3/orders/new 新任务 + GET /api/v3/orders（按创建时间，每次最多 30 天、1000 条，next 翻页）+
 *       POST /api/v3/orders/status 查状态（每次最多 1000 个）。只能按创建时间过滤，定时同步回看 {@value #LOOKBACK_HOURS} 小时更新状态</li>
 *   <li>FBW（平台仓）：GET /api/v1/supplier/orders 与 /sales（统计接口，flag = 0 按更新时间，每 30 分钟更新一次，保留 90 天，按 srid 去重）。
 *       没有收件信息。平台没有「已发货」状态，也有相当比例的订单被买家拒收：买断（saleID 为 S 开头）后才记为已发货并从平台仓出库，之前为待发货</li>
 *   <li>价格：取卖家折扣后的价格，与结算报告的 retailPriceWithDisc 同一口径——统计接口的 priceWithDisc；还没有统计数据的新任务取 salePrice，
 *       外币销售时按平台给出的 convertedPrice ÷ price 换算成卖家币种。两者都没有时金额记 0，下次同步补上（不用买家实付价代替）。
 *       装配任务的金额为实际金额 × 100，币种为 ISO 4217 数字代码；统计接口没有币种字段，按店铺币种，店铺币种要与卖家后台的结算币种一致（测试授权时核对）</li>
 *   <li>发货：平台按供货单交货。回传发货时把任务加入系统建的、属性相同（仓库、是否跨境、货物尺寸类型、是否 B2B）的未交付供货单，没有时新建；
 *       加入后任务变为「装配中」。不自动交付：一批订单装完后在「野莓供货单」页面交付（交付后不能再加入，缺少标识码时列出任务号和原因）</li>
 *   <li>库存：PUT /api/v3/stocks/{仓库}（chrtId + amount，每次最多 1000 条）。409 中指出的商品剔除后重推其余商品</li>
 *   <li>在线商品：POST /content/v2/get/cards/list（updatedAt + nmID 游标，每页 100），价格另查。平台没有「下架」状态：回收站中的为下架，
 *       有库存的为在售；没有库存的不返回状态，保留本地状态（系统下架的方式就是清零库存，不能因为同步又变回在售）</li>
 * </ul>
 * 没有接入的模式：DBS（卖家自己配送）、DBW、EDBS、到店自提。这些模式中国门户没有开放，俄罗斯本地卖家要在后台处理。
 * <p>
 * 沙箱：marketplace-api-sandbox 等，要用测试令牌，没有统计接口，只同步 FBS 订单。
 * 说明：按官方 OpenAPI 文件（2026-12）实现，尚未用真实店铺联调。需要真实账号核对：
 * <ul>
 *   <li>中国卖家 salePrice 的币种与换算结果、统计接口价格的币种，与结算报告是否一致</li>
 *   <li>库存接口返回 409 时同一批中其他商品是否已更新（目前全部重推，结果相同）</li>
 *   <li>统计接口单次返回的行数上限（文档为「约 8 万行」）</li>
 * </ul>
 */
@Component
public class WildberriesConnector implements ChannelConnector {

    static final int LOOKBACK_HOURS = 168;
    static final ZoneId MOSCOW = ZoneId.of("Europe/Moscow");
    static final String OPEN_SUPPLIES = "openSupplies";
    /** 系统建的供货单名称的开头 */
    public static final String SUPPLY_PREFIX = "LEMON-";
    private static final int PAGE = 1000;
    private static final int MAX_PAGES = 200;
    private static final int CARD_PAGE = 100;
    private static final int MAX_CARD_PAGES = 1000;
    /** 装配任务列表一次查询的最大天数 */
    private static final int WINDOW_DAYS = 30;
    /** 统计接口单次约 8 万行为上限，达到该行数时继续取下一段 */
    private static final int REPORT_FULL = 70_000;
    private static final int SIZE_CACHE_MAX = 200_000;
    private static final String WB_WAREHOUSE = "Склад WB";
    private static final int FBS_DELIVERY = 1;
    private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    /** chrtID → techSize（创建后不变，全平台唯一） */
    private static final Map<Long, String> SIZES = new ConcurrentHashMap<>();
    private static final Set<String> WB_CANCELLED = Set.of("canceled", "canceled_by_client", "declined_by_client", "defect", "canceled_by_carrier");
    private static final Set<String> WB_MOVING = Set.of("sorted", "sold", "ready_for_pickup", "postponed_delivery", "accepted_by_carrier",
            "sent_to_carrier", "delivering_by_carrier");
    private static final ConnectorInfo INFO = new ConnectorInfo(EcomPlatform.WILDBERRIES, AuthType.KEYS, List.of(
            CredentialField.secret("apiToken", "ecom.label.cred.wbApiToken"),
            CredentialField.text("warehouseId", "ecom.label.cred.wbWarehouseId", false),
            CredentialField.cached(OPEN_SUPPLIES, false)),
            "https://marketplace-api.wildberries.ru", "https://marketplace-api-sandbox.wildberries.ru",
            EnumSet.of(ConnectorCapability.ORDERS, ConnectorCapability.SHIP_CONFIRM, ConnectorCapability.INVENTORY_PUSH, ConnectorCapability.LISTINGS),
            "https://dev.wildberries.cn/docs/openapi/api-information")
            .withOrderWindowNote("ecom.text.connector.window.wildberries").withLookbackHours(LOOKBACK_HOURS);

    @Override
    public ConnectorInfo info() {
        return INFO;
    }

    /** 令牌不能刷新，只检查是否过期 */
    @Override
    public void ensureToken(ConnectorContext ctx) {
        WbApi.of(ctx);
    }

    /** 检查令牌的类别与读写权限、仓库接口、价格币种与店铺币种是否一致 */
    @Override
    public void test(ConnectorContext ctx) {
        WbApi api = WbApi.of(ctx);
        api.requireScopes(requiredScopes(api));
        if (api.claims() != null && api.claims().readOnly()) {
            throw new BizException("ecom.error.connectorAuthFailed", WbApi.PLATFORM, Messages.get("ecom.text.wb.readOnlyToken"));
        }
        api.get(Host.MARKETPLACE, "/api/v3/warehouses", Limit.MARKETPLACE);
        JsonNode goods = api.get(Host.PRICES, "/api/v2/list/goods/filter?limit=1&offset=0", Limit.PRICES).path("data").path("listGoods");
        String currency = ConnectorJson.str(goods.path(0), "currencyIsoCode4217");
        String expected = ctx.store().getCurrency();
        if (currency != null && expected != null && !currency.equalsIgnoreCase(expected.trim())) {
            throw new BizException("ecom.error.wb.currencyMismatch", currency, expected);
        }
    }

    private static WbToken.Scope[] requiredScopes(WbApi api) {
        return api.sandbox() ? new WbToken.Scope[]{WbToken.Scope.MARKETPLACE, WbToken.Scope.CONTENT, WbToken.Scope.PRICES}
                : new WbToken.Scope[]{WbToken.Scope.MARKETPLACE, WbToken.Scope.CONTENT, WbToken.Scope.PRICES, WbToken.Scope.STATISTICS};
    }

    // ---------------------------------------------------------------- 订单

    @Override
    public List<OrderDraft> fetchOrders(ConnectorContext ctx, LocalDateTime since) {
        WbApi api = WbApi.of(ctx);
        api.requireScopes(requiredScopes(api));
        LocalDateTime now = LocalDateTime.now().plusMinutes(1);
        // 装配任务：先取列表，再用新任务覆盖（只有新任务接口给出卖家价格 salePrice）
        Map<Long, JsonNode> tasks = new LinkedHashMap<>();
        for (LocalDateTime from = since; from.isBefore(now); from = from.plusDays(WINDOW_DAYS)) {
            LocalDateTime to = from.plusDays(WINDOW_DAYS);
            listTasks(api, from, to.isAfter(now) ? now : to).forEach(o -> tasks.put(o.path("id").asLong(), o));
        }
        for (JsonNode o : api.get(Host.MARKETPLACE, "/api/v3/orders/new", Limit.MARKETPLACE).path("orders")) {
            tasks.put(o.path("id").asLong(), o);
        }
        Map<Long, JsonNode> statuses = statuses(api, new ArrayList<>(tasks.keySet()));

        Map<String, JsonNode> reported = new LinkedHashMap<>();
        Map<String, JsonNode> sales = new LinkedHashMap<>();
        if (!api.sandbox()) {
            // 统计接口被限流时先保存已取到的装配任务，本轮记为没有拉完：下次仍从同一起点取，不会漏掉平台仓订单
            if (!report(api, "/api/v1/supplier/orders", Limit.ORDERS_REPORT, since, reported)
                    | !report(api, "/api/v1/supplier/sales", Limit.SALES_REPORT, since, sales)) {
                ctx.continueOrdersAt("reports");
            }
        }

        Map<Long, String> sizes = sizes(api, tasks.values(), reported);
        Map<String, OrderDraft> drafts = new LinkedHashMap<>();
        tasks.forEach((id, o) -> {
            OrderDraft d = toDraft(ctx.store(), o, statuses.get(id), reported.get(ConnectorJson.str(o, "rid")), sizes);
            drafts.put(d.getPlatformOrderNo(), d);
        });
        reported.forEach((srid, r) -> {
            boolean platform = WB_WAREHOUSE.equals(ConnectorJson.str(r, "warehouseType"));
            // 卖家仓的订单以装配任务为准；回看范围之外的只用统计数据更新取消
            if (!drafts.containsKey(srid) && (platform || r.path("isCancel").asBoolean(false))) {
                drafts.put(srid, reportDraft(ctx.store(), r, platform, sales.get(srid)));
            }
        });
        // 本次只有销售记录的平台仓订单（下单较早）：更新为已发货
        sales.forEach((srid, r) -> {
            if (!drafts.containsKey(srid) && WB_WAREHOUSE.equals(ConnectorJson.str(r, "warehouseType"))) {
                drafts.put(srid, reportDraft(ctx.store(), r, true, r));
            }
        });
        return new ArrayList<>(drafts.values());
    }

    private static List<JsonNode> listTasks(WbApi api, LocalDateTime from, LocalDateTime to) {
        List<JsonNode> out = new ArrayList<>();
        long next = 0;
        for (int page = 0; page < MAX_PAGES; page++) {
            JsonNode resp = api.get(Host.MARKETPLACE, "/api/v3/orders" + WbApi.query(WbApi.params("limit", PAGE, "next", next,
                    "dateFrom", ConnectorJson.toUnixSeconds(from), "dateTo", ConnectorJson.toUnixSeconds(to))), Limit.MARKETPLACE);
            JsonNode orders = resp.path("orders");
            if (!orders.isArray()) {
                throw new BizException("ecom.error.connectorCallFailed", WbApi.PLATFORM, HttpJson.abbreviate(resp.toString()));
            }
            orders.forEach(out::add);
            long following = resp.path("next").asLong(0);
            if (orders.size() < PAGE || following == 0) {
                return out;
            }
            if (following == next) {
                break;
            }
            next = following;
        }
        // 翻不完时不能当成已取全
        throw new BizException("ecom.error.connectorCallFailed", WbApi.PLATFORM, "/api/v3/orders: too many pages");
    }

    private static Map<Long, JsonNode> statuses(WbApi api, List<Long> ids) {
        Map<Long, JsonNode> out = new HashMap<>();
        for (int i = 0; i < ids.size(); i += PAGE) {
            for (JsonNode s : api.post(Host.MARKETPLACE, "/api/v3/orders/status", Limit.MARKETPLACE,
                    Map.of("orders", ids.subList(i, Math.min(ids.size(), i + PAGE)))).path("orders")) {
                out.put(s.path("id").asLong(), s);
            }
        }
        return out;
    }

    /**
     * 统计接口：lastChangeDate 晚于 since 的行，同一 srid 取最新的一行
     *
     * @return 是否取完，被限流时为 false
     */
    private static boolean report(WbApi api, String path, Limit limit, LocalDateTime since, Map<String, JsonNode> out) {
        String from = ConnectorJson.toZone(since, MOSCOW).withNano(0).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        try {
            for (int page = 0; page < MAX_PAGES; page++) {
                JsonNode rows = api.get(Host.STATISTICS, path + WbApi.query(WbApi.params("dateFrom", from, "flag", 0)), limit);
                if (!rows.isArray()) {
                    return true;
                }
                String last = null;
                for (JsonNode r : rows) {
                    String srid = ConnectorJson.str(r, "srid");
                    if (srid != null) {
                        out.put(srid, r);
                    }
                    last = ConnectorJson.str(r, "lastChangeDate");
                }
                if (rows.size() < REPORT_FULL || last == null || last.equals(from)) {
                    return true;
                }
                from = last;
            }
            return false;
        } catch (WbApiException e) {
            if (e.isRateLimited()) {
                return false;
            }
            throw e;
        }
    }

    /** 各装配任务的尺码：装配任务只有 chrtID，尺码取统计数据、缓存，仍没有的按 nmID 批量查价格接口 */
    private static Map<Long, String> sizes(WbApi api, Iterable<JsonNode> tasks, Map<String, JsonNode> reported) {
        if (SIZES.size() > SIZE_CACHE_MAX) {
            SIZES.clear();
        }
        Map<Long, String> out = new HashMap<>();
        Set<Long> unknown = new HashSet<>();
        for (JsonNode o : tasks) {
            long chrt = o.path("chrtId").asLong();
            JsonNode r = reported.get(ConnectorJson.str(o, "rid"));
            String size = r != null && r.hasNonNull("techSize") ? r.path("techSize").asString() : SIZES.get(chrt);
            if (size == null) {
                unknown.add(o.path("nmId").asLong());
            } else {
                out.put(chrt, size);
            }
        }
        if (!unknown.isEmpty()) {
            WbItems.prices(api, unknown).forEach((chrt, p) -> {
                String size = p.techSize() == null ? "" : p.techSize();
                SIZES.put(chrt, size);
                out.putIfAbsent(chrt, size);
            });
        }
        return out;
    }

    /** 装配任务 → 订单 */
    private static OrderDraft toDraft(EcomStore store, JsonNode o, JsonNode status, JsonNode reported, Map<Long, String> sizes) {
        String id = ConnectorJson.str(o, "id");
        OrderDraft d = new OrderDraft();
        d.setStoreId(store.getId());
        d.setPlatformOrderNo(ConnectorJson.firstNonBlank(ConnectorJson.str(o, "rid"), id));
        d.setFulfillment(FulfillmentType.SELLER);
        d.setOrderTime(ConnectorJson.isoTime(ConnectorJson.str(o, "createdAt")));
        d.setPaidTime(d.getOrderTime());
        d.setStatus(status == null ? null : status(ConnectorJson.str(status, "supplierStatus"), ConnectorJson.str(status, "wbStatus")));
        d.setShipBy(endOfDay(ConnectorJson.str(o, "sellerDate")));
        d.setDeliverBy(endOfDay(ConnectorJson.str(o, "ddate")));
        // 只有土耳其卖家的跨境订单有买家地址；其他订单交到平台的收货点，城市、街道留空（按「平台没有返回收件地址」处理）
        d.setShipAddress(ConnectorJson.str(o, "address", "fullAddress"));
        if (reported != null) {
            region(d, reported);
        }
        List<String> offices = new ArrayList<>();
        o.path("offices").forEach(x -> offices.add(x.asString()));
        d.setNote(Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.wb.orderNote", id, offices.isEmpty() ? "-" : String.join(", ", offices),
                ConnectorJson.firstNonBlank(ConnectorJson.str(o, "comment"), "-")));

        String article = ConnectorJson.str(o, "article");
        String chrt = ConnectorJson.str(o, "chrtId");
        String size = sizes.get(o.path("chrtId").asLong());
        OrderDraft.Line l = new OrderDraft.Line();
        l.setPlatformLineId(id);
        l.setPlatformItemId(chrt);
        // 查不到尺码（商品已删除）时不能猜是哪个尺码：带上 chrtID，在线商品匹配不到，由人工处理
        l.setSellerSku(size != null ? WbItems.sku(article, size) : cut(article + "#" + chrt));
        l.setTitle(title(reported, article));
        l.setQty(BigDecimal.ONE);
        String converted = WbItems.currency(o.get("convertedCurrencyCode"));
        d.setCurrency(converted);
        BigDecimal price = reportPrice(reported);
        if (price == null) {
            price = sellerPrice(o);
        }
        l.setPrice(price);
        l.setAmount(price);
        d.getLines().add(l);
        return d;
    }

    /** 新任务的卖家价格（折扣后），换算为卖家币种；没有时为 0 */
    static BigDecimal sellerPrice(JsonNode o) {
        BigDecimal sale = WbItems.cents(o, "salePrice");
        if (sale == null) {
            return BigDecimal.ZERO;
        }
        if (o.path("currencyCode").asInt(0) == o.path("convertedCurrencyCode").asInt(0)) {
            return sale;
        }
        BigDecimal price = WbItems.cents(o, "price");
        BigDecimal convertedPrice = WbItems.cents(o, "convertedPrice");
        if (price == null || price.signum() <= 0 || convertedPrice == null) {
            return BigDecimal.ZERO;
        }
        return sale.multiply(convertedPrice).divide(price, 2, RoundingMode.HALF_UP);
    }

    /** 统计接口的卖家价格；0 表示平台还没有算好，当作没有 */
    private static BigDecimal reportPrice(JsonNode reported) {
        BigDecimal v = reported == null ? null : ConnectorJson.decimal(reported, "priceWithDisc");
        return v == null || v.signum() <= 0 ? null : v.setScale(2, RoundingMode.HALF_UP);
    }

    /** 统计数据 → 订单：平台仓订单，或回看范围之外被取消的卖家仓订单 */
    private static OrderDraft reportDraft(EcomStore store, JsonNode r, boolean platform, JsonNode sale) {
        OrderDraft d = new OrderDraft();
        String srid = ConnectorJson.str(r, "srid");
        d.setStoreId(store.getId());
        d.setPlatformOrderNo(srid);
        d.setFulfillment(platform ? FulfillmentType.PLATFORM : FulfillmentType.SELLER);
        d.setOrderTime(ConnectorJson.isoTime(ConnectorJson.str(r, "date"), MOSCOW));
        d.setPaidTime(d.getOrderTime());
        d.setStatus(sale != null ? EcomOrderStatus.SHIPPED : r.path("isCancel").asBoolean(false) ? EcomOrderStatus.CANCELLED : EcomOrderStatus.UNSHIPPED);
        region(d, r);
        d.setNote(platform ? ConnectorJson.str(r, "warehouseName") : null);
        OrderDraft.Line l = new OrderDraft.Line();
        l.setPlatformLineId(srid);
        l.setSellerSku(WbItems.sku(ConnectorJson.str(r, "supplierArticle"), ConnectorJson.str(r, "techSize")));
        l.setTitle(title(r, ConnectorJson.str(r, "supplierArticle")));
        l.setQty(BigDecimal.ONE);
        BigDecimal price = reportPrice(r);
        price = price == null ? reportPrice(sale) : price;
        l.setPrice(price == null ? BigDecimal.ZERO : price);
        l.setAmount(l.getPrice());
        d.getLines().add(l);
        return d;
    }

    private static void region(OrderDraft d, JsonNode r) {
        String country = ConnectorJson.str(r, "countryName");
        d.setShipCountry(country == null ? null : OzonConnector.country(country));
        d.setShipState(cut(ConnectorJson.str(r, "regionName")));
    }

    private static String title(JsonNode r, String article) {
        String name = r == null ? null : ConnectorJson.joinWith(" ", ConnectorJson.str(r, "brand"), ConnectorJson.str(r, "subject"));
        return name == null ? article : name + " " + article;
    }

    private static String cut(String s) {
        return s == null || s.length() <= 64 ? s : s.substring(0, 64);
    }

    private static LocalDateTime endOfDay(String dmy) {
        try {
            return dmy == null ? null : ConnectorJson.isoTime(LocalDate.parse(dmy, DMY).atTime(LocalTime.of(23, 59, 59)).toString(), MOSCOW);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /**
     * 装配任务状态 = 卖家状态 supplierStatus（new 新任务、confirm 装配中、complete 已交付、cancel 卖家取消、cancel_carrier 承运商取消）+
     * 平台状态 wbStatus（waiting 未收到、sorted 已分拣、sold 已买断、canceled 卖家取消、canceled_by_client 买家拒收、declined_by_client 买家一小时内取消、
     * defect 因瑕疵取消、ready_for_pickup 待取货、postponed_delivery 延期配送、accepted_by_carrier / sent_to_carrier / delivering_by_carrier 承运中、
     * canceled_by_carrier 承运商取消）。已交付后被买家拒收也返回已取消，本地已发货的订单不会因此回退
     */
    static EcomOrderStatus status(String supplier, String wb) {
        if ("cancel".equals(supplier) || "cancel_carrier".equals(supplier) || wb != null && WB_CANCELLED.contains(wb)) {
            return EcomOrderStatus.CANCELLED;
        }
        if ("complete".equals(supplier) || wb != null && WB_MOVING.contains(wb)) {
            return EcomOrderStatus.SHIPPED;
        }
        return EcomOrderStatus.UNSHIPPED;
    }

    // ---------------------------------------------------------------- 发货

    /** 把装配任务加入供货单：已在供货单中、已交付的不重复处理，所以可以重新回传 */
    @Override
    public ShipmentResult confirmShipment(ConnectorContext ctx, EcomOrder order, List<EcomOrderItem> items) {
        if (order.getFulfillment() == FulfillmentType.PLATFORM) {
            return ShipmentResult.skipped("FBW");
        }
        WbApi api = WbApi.of(ctx);
        long id = items == null || items.isEmpty() ? 0 : ConnectorJson.parseLong(items.get(0).getPlatformLineId(), 0);
        if (id <= 0) {
            throw new BizException("ecom.error.connectorLineIdMissing", order.getPlatformOrderNo());
        }
        JsonNode status = statuses(api, List.of(id)).get(id);
        if (status == null) {
            throw new BizException("ecom.error.wb.taskNotFound", String.valueOf(id));
        }
        if (status(ConnectorJson.str(status, "supplierStatus"), ConnectorJson.str(status, "wbStatus")) == EcomOrderStatus.CANCELLED) {
            throw new BizException("ecom.error.wb.taskCancelled", String.valueOf(id));
        }
        // 没有按任务号查询的接口：按下单时间前后几分钟查出任务的仓库、类型与所在供货单
        JsonNode task = listTasks(api, order.getOrderTime().minusMinutes(5), order.getOrderTime().plusMinutes(5)).stream()
                .filter(o -> o.path("id").asLong() == id).findFirst().orElse(null);
        String tracking = task == null ? null : ConnectorJson.str(task, "trackNumber");
        if (!"new".equals(ConnectorJson.str(status, "supplierStatus"))) {
            return ShipmentResult.platformManaged(tracking, WbApi.PLATFORM);
        }
        if (task == null) {
            throw new BizException("ecom.error.wb.taskNotFound", String.valueOf(id));
        }
        String group = task.path("warehouseId").asString() + "|" + task.path("crossBorderType").asString() + "|" + task.path("cargoType").asString()
                + "|" + task.path("options").path("isB2B").asBoolean(false);
        // 供货单记录要先读后写：同一店铺同时回传多张订单时独占，避免各建一张供货单、互相覆盖
        ctx.exclusive(() -> joinSupply(ctx, api, group, id));
        return ShipmentResult.platformManaged(tracking, WbApi.PLATFORM);
    }

    /** 加入该属性的未交付供货单，没有时新建并记下 */
    private static void joinSupply(ConnectorContext ctx, WbApi api, String group, long id) {
        Map<String, String> open = openSupplies(ctx);
        String supply = open.get(group);
        if (supply == null || !addToSupply(api, supply, id, false)) {
            supply = ConnectorJson.str(api.post(Host.MARKETPLACE, "/api/v3/supplies", Limit.MARKETPLACE,
                    Map.of("name", SUPPLY_PREFIX + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")))), "id");
            if (supply == null) {
                throw new BizException("ecom.error.connectorCallFailed", WbApi.PLATFORM, "supply not created");
            }
            try {
                addToSupply(api, supply, id, true);
            } catch (WbApiException e) {
                deleteEmptySupply(api, supply);
                throw e;
            }
            open.put(group, supply);
            ctx.updateCredentials(Map.of(OPEN_SUPPLIES, HttpJson.MAPPER.writeValueAsString(open)));
        }
    }

    private static Map<String, String> openSupplies(ConnectorContext ctx) {
        Map<String, String> out = new LinkedHashMap<>();
        String saved = ctx.credentials().get(OPEN_SUPPLIES);
        if (saved != null) {
            try {
                HttpJson.MAPPER.readTree(saved).properties().forEach(e -> out.put(e.getKey(), e.getValue().asString()));
            } catch (RuntimeException e) {
                return new LinkedHashMap<>();
            }
        }
        return out;
    }

    /** 加入供货单；strict 为 false 时，供货单已交付、已删除或不能加入返回 false（改用新的供货单） */
    private static boolean addToSupply(WbApi api, String supply, long id, boolean strict) {
        try {
            if (!strict && api.get(Host.MARKETPLACE, "/api/v3/supplies/" + supply, Limit.MARKETPLACE).path("done").asBoolean(false)) {
                return false;
            }
            api.patch(Host.MARKETPLACE, "/api/marketplace/v3/supplies/" + supply + "/orders", Limit.MARKETPLACE, Map.of("orders", List.of(id)));
            return true;
        } catch (WbApiException e) {
            if (!strict && (e.isNotFound() || e.statusCode() == 409)) {
                return false;
            }
            throw e;
        }
    }

    /** 任务不能加入时删除刚建的空供货单，删除失败不影响原来的错误 */
    private static void deleteEmptySupply(WbApi api, String supply) {
        try {
            api.delete(Host.MARKETPLACE, "/api/v3/supplies/" + supply, Limit.MARKETPLACE);
        } catch (BizException ignored) {
            // 留在平台后台，可以手工删除
        }
    }

    // ---------------------------------------------------------------- 库存

    @Override
    public void pushInventory(ConnectorContext ctx, List<InventoryUpdate> updates) {
        PushErrors errors = new PushErrors(WbApi.PLATFORM);
        pushInventoryBatch(ctx, updates).failures().forEach(errors::add);
        errors.throwIfAny();
    }

    @Override
    public InventoryPushResult pushInventoryBatch(ConnectorContext ctx, List<InventoryUpdate> updates) {
        if (updates == null || updates.isEmpty()) {
            return InventoryPushResult.ok();
        }
        WbApi api = WbApi.of(ctx);
        Map<String, String> failures = new LinkedHashMap<>();
        String defaultWarehouse = ctx.credentials().get("warehouseId");
        Map<Long, Map<Long, InventoryUpdate>> byWarehouse = new LinkedHashMap<>();
        for (InventoryUpdate u : updates) {
            long chrt = ConnectorJson.parseLong(u.platformItemId(), 0);
            if (chrt <= 0) {
                failures.put(u.sellerSku(), Messages.get("ecom.text.wb.chrtMissing"));
                continue;
            }
            if (u.platformWarehouseId() == null && defaultWarehouse == null) {
                defaultWarehouse = onlyWarehouse(api);
            }
            long wh = ConnectorJson.parseLong(u.platformWarehouseId() != null ? u.platformWarehouseId() : defaultWarehouse, 0);
            if (wh <= 0) {
                throw new BizException("ecom.error.credentialMissing", "warehouseId");
            }
            byWarehouse.computeIfAbsent(wh, k -> new LinkedHashMap<>()).put(chrt, u);
        }
        byWarehouse.forEach((wh, map) -> putStocks(api, wh, map, (sku, reason) -> failures.merge(sku, reason, (a, b) -> a + "; " + b)));
        return new InventoryPushResult(failures);
    }

    /** 没有指定仓库时，只有一个 FBS 仓库的取它；多个时提示选择 */
    private static String onlyWarehouse(WbApi api) {
        List<String> ids = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (JsonNode w : fbsWarehouses(api)) {
            ids.add(w.path("id").asString());
            names.add(w.path("id").asString() + " " + w.path("name").asString());
        }
        if (ids.size() != 1) {
            throw new BizException("ecom.error.wb.warehouseChoose", ids.isEmpty() ? "-" : String.join(", ", names));
        }
        return ids.get(0);
    }

    private static List<JsonNode> fbsWarehouses(WbApi api) {
        List<JsonNode> out = new ArrayList<>();
        for (JsonNode w : api.get(Host.MARKETPLACE, "/api/v3/warehouses", Limit.MARKETPLACE)) {
            if (w.path("deliveryType").asInt(FBS_DELIVERY) == FBS_DELIVERY && !w.path("isDeleting").asBoolean(false)) {
                out.add(w);
            }
        }
        return out;
    }

    /** 更新一个仓库的库存：平台指出有问题的商品记下原因，其余重推 */
    private static void putStocks(WbApi api, long warehouse, Map<Long, InventoryUpdate> updates, BiConsumer<String, String> onRejected) {
        List<Long> all = new ArrayList<>(updates.keySet());
        for (int i = 0; i < all.size(); i += WbItems.BATCH) {
            List<Long> batch = new ArrayList<>(all.subList(i, Math.min(all.size(), i + WbItems.BATCH)));
            while (!batch.isEmpty()) {
                try {
                    api.put(Host.MARKETPLACE, "/api/v3/stocks/" + warehouse, Limit.STOCKS, Map.of("stocks", batch.stream()
                            .map(c -> Map.of("chrtId", c, "amount", updates.get(c).intQty())).toList()));
                    break;
                } catch (WbApiException e) {
                    Set<Long> rejected = new HashSet<>();
                    if (e.statusCode() == 409) {
                        for (JsonNode group : e.body()) {
                            for (JsonNode x : group.path("data")) {
                                long chrt = x.path("chrtId").asLong();
                                if (batch.contains(chrt) && rejected.add(chrt)) {
                                    onRejected.accept(updates.get(chrt).sellerSku(), ConnectorJson.str(group, "code") + " " + ConnectorJson.str(group, "message"));
                                }
                            }
                        }
                    }
                    if (rejected.isEmpty()) {
                        throw e;
                    }
                    batch.removeAll(rejected);
                }
            }
        }
    }

    /** 把商品在全部 FBS 仓库的库存清零（下架），平台仓中的库存不受影响 */
    public static void clearStocks(ConnectorContext ctx, List<InventoryUpdate> items) {
        WbApi api = WbApi.of(ctx);
        List<JsonNode> warehouses = fbsWarehouses(api);
        if (warehouses.isEmpty()) {
            throw new BizException("ecom.error.wb.noFbsWarehouse");
        }
        Map<Long, InventoryUpdate> zero = new LinkedHashMap<>();
        for (InventoryUpdate u : items) {
            long chrt = ConnectorJson.parseLong(u.platformItemId(), 0);
            if (chrt > 0) {
                zero.put(chrt, new InventoryUpdate(u.sellerSku(), u.platformItemId(), BigDecimal.ZERO));
            }
        }
        PushErrors errors = new PushErrors(WbApi.PLATFORM);
        warehouses.forEach(w -> putStocks(api, w.path("id").asLong(), zero, errors::add));
        errors.throwIfAny();
    }

    // ---------------------------------------------------------------- 在线商品

    @Override
    public List<ListingDraft> fetchListings(ConnectorContext ctx) {
        WbApi api = WbApi.of(ctx);
        Map<Long, WbItems.Price> prices = WbItems.allPrices(api, MAX_PAGES);
        List<JsonNode> cards = cards(api, "/content/v2/get/cards/list", "updatedAt", true);
        List<Long> chrts = new ArrayList<>();
        cards.forEach(c -> c.path("sizes").forEach(s -> chrts.add(s.path("chrtID").asLong())));
        List<JsonNode> warehouses = fbsWarehouses(api);
        Map<Long, BigDecimal> stocks = new HashMap<>();
        for (JsonNode w : warehouses) {
            for (int i = 0; i < chrts.size(); i += WbItems.BATCH) {
                for (JsonNode s : api.post(Host.MARKETPLACE, "/api/v3/stocks/" + w.path("id").asString(), Limit.STOCKS,
                        Map.of("chrtIds", chrts.subList(i, Math.min(chrts.size(), i + WbItems.BATCH)))).path("stocks")) {
                    stocks.merge(s.path("chrtId").asLong(), BigDecimal.valueOf(s.path("amount").asLong()), BigDecimal::add);
                }
            }
        }
        List<ListingDraft> out = new ArrayList<>();
        // 先放回收站中的：删除后用同一货号重建的以现有卡片为准
        for (JsonNode c : cards(api, "/content/v2/get/cards/trash", "trashedAt", false)) {
            c.path("sizes").forEach(s -> out.add(toListing(c, s, null, null, null, ListingStatus.INACTIVE.name())));
        }
        String fulfillment = warehouses.isEmpty() ? FulfillmentType.PLATFORM.name() : null;
        for (JsonNode c : cards) {
            for (JsonNode s : c.path("sizes")) {
                long chrt = s.path("chrtID").asLong();
                BigDecimal qty = warehouses.isEmpty() ? null : stocks.getOrDefault(chrt, BigDecimal.ZERO);
                // 只用平台仓的店铺没有卖家仓库存可看，按在售
                String status = qty == null || qty.signum() > 0 ? ListingStatus.ACTIVE.name() : null;
                out.add(toListing(c, s, prices.get(chrt), qty, fulfillment, status));
            }
        }
        return out;
    }

    /** 商品卡片（游标分页）；time 为游标中的时间字段 */
    private static List<JsonNode> cards(WbApi api, String path, String time, boolean filter) {
        List<JsonNode> out = new ArrayList<>();
        Map<String, Object> cursor = new LinkedHashMap<>(Map.of("limit", CARD_PAGE));
        for (int page = 0; page < MAX_CARD_PAGES; page++) {
            Map<String, Object> settings = new LinkedHashMap<>();
            settings.put("sort", Map.of("ascending", true));
            if (filter) {
                settings.put("filter", Map.of("withPhoto", -1));
            }
            settings.put("cursor", cursor);
            JsonNode resp = api.post(Host.CONTENT, path, Limit.CONTENT, Map.of("settings", settings));
            JsonNode cards = resp.path("cards");
            cards.forEach(out::add);
            JsonNode c = resp.path("cursor");
            if (cards.isEmpty() || c.path("total").asInt(cards.size()) < CARD_PAGE) {
                return out;
            }
            cursor = new LinkedHashMap<>(Map.of("limit", CARD_PAGE, time, c.path(time).asString(), "nmID", c.path("nmID").asLong()));
        }
        ConnectorJson.warnPageLimit(WbApi.PLATFORM, path, MAX_CARD_PAGES);
        return out;
    }

    private static ListingDraft toListing(JsonNode card, JsonNode size, WbItems.Price price, BigDecimal qty, String fulfillment, String status) {
        String nm = ConnectorJson.str(card, "nmID");
        String techSize = ConnectorJson.str(size, "techSize");
        Map<String, String> extra = new LinkedHashMap<>();
        extra.put("barcode", ConnectorJson.str(size, "skus", "0"));
        extra.put("imtId", ConnectorJson.str(card, "imtID"));
        return new ListingDraft(WbItems.sku(ConnectorJson.str(card, "vendorCode"), techSize), ConnectorJson.str(size, "chrtID"), nm,
                ConnectorJson.firstNonBlank(ConnectorJson.str(card, "title"), ConnectorJson.str(card, "subjectName")), WbItems.size(techSize),
                price == null ? null : price.discounted(), price == null ? null : price.currency(), qty, fulfillment, status,
                ConnectorJson.str(card, "photos", "0", "big"), WbItems.url(nm), extra);
    }
}
