package com.lemon.erp.modules.ecom.publish.connector;

import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.modules.ecom.connector.ConnectorContext;
import com.lemon.erp.modules.ecom.connector.ConnectorHttpException;
import com.lemon.erp.modules.ecom.connector.ConnectorJson;
import com.lemon.erp.modules.ecom.connector.ConnectorSigns;
import com.lemon.erp.modules.ecom.connector.HttpJson;
import com.lemon.erp.modules.ecom.connector.MercadoLibreGlobal;
import com.lemon.erp.modules.ecom.connector.MercadoLibreGlobal.Account;
import com.lemon.erp.modules.ecom.connector.MercadoLibreGlobal.Marketplace;
import com.lemon.erp.modules.ecom.model.FulfillmentType;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * 美客多跨境店铺（Global Selling，站点 CBT）的刊登、改价与下架，由 {@link MercadoLibrePublishConnector} 在授权信息 site = CBT 时调用。
 * 账号、商品模式的说明见 {@link MercadoLibreGlobal}。
 * <ul>
 *   <li><b>站点</b>：一次发布到多个站点（sites_to_sell）。取其他参数 sites，没有时取店铺授权信息 cbtSites，都没有时为账号已开通的全部站点；
 *       配送方式为平台配送时发布到各站点的 fulfillment，自发货为 remote</li>
 *   <li><b>价格</b>：美元，按店铺的定价方式 cbtPricing 提交售价 price 或净收益 net_proceeds（平台不允许同时提交），各站点同价。
 *       平台仓（Full）刊登只能用售价；平台全托管账号只能用净收益（global_net_proceeds），且只能降价</li>
 *   <li><b>模式</b>：账号带 user_product_seller 标签或为全托管时，每个规格一个全局商品，提交 family_name，图片先上传取得 ID；
 *       否则为旧模式，一个全局商品带 variations，各规格必须同价。平台自 2026-07-31 起逐步关闭旧模式</li>
 *   <li><b>防重复</b>：创建接口没有幂等键，发布前按 SELLER_SKU 查询已有的全局商品，有则直接关联，并补上还没有发布的站点；
 *       部分站点失败时商品已经创建，算发布成功并提示失败的站点，再次发布只补缺少的站点</li>
 *   <li><b>改价</b>：逐个站点商品提交，范围为 cbtSites（为空为全部站点）；净收益方式跳过平台仓的站点商品。开启了价格自动化的商品，
 *       平台自 2026-12-24 起拒绝接口改价</li>
 *   <li><b>下架</b>：User Products 模式整个商品 status = paused；旧模式先暂停各站点商品，再暂停全局商品</li>
 * </ul>
 * 其他参数：sites（如 MLM,MLB）、listingTypeId（gold_special / gold_pro，默认由平台决定）、emptyGtinReason（类目 EMPTY_GTIN_REASON 的可选值）、
 * warrantyTypeId（如 6150835 无保修、2230279 工厂保修）、warrantyTime（如 90 days）。包裹尺寸重量（PACKAGE_*）平台要求必填，在类目属性中填写。
 * <p>
 * 说明：按公开文档实现，尚未用真实账号联调。<b>需要真实账号核对</b>：
 * <ul>
 *   <li>旧模式多规格时 variations 的位置：示例报文在最外层，常见问题中又说要放在 sites_to_sell 内，现在按示例</li>
 *   <li>User Products 模式按售价改价时 listing_sites 中的 price：文档的字段说明只给出 net_proceeds</li>
 *   <li>部分站点失败时创建接口的返回内容（按「没有出现在 site_items 中」判断）</li>
 * </ul>
 */
final class MercadoLibreGlobalPublish {

    private static final String PLATFORM = MercadoLibrePublishConnector.PLATFORM;
    private static final String CONDITION_NEW = "2230284";
    private static final String PACKAGE = "PACKAGE_";
    private static final int MAX_VARIATION_PICTURES = 10;

    private final ConnectorContext ctx;
    private final String base;
    private final Map<String, String> headers;
    private final String userId;
    private final Account account;
    private final boolean net;

    MercadoLibreGlobalPublish(ConnectorContext ctx) {
        this.ctx = ctx;
        this.base = MercadoLibrePublishConnector.base(ctx);
        this.headers = MercadoLibrePublishConnector.headers(ctx);
        String id = ConnectorJson.firstNonBlank(ctx.credentials().get("userId"), ctx.store().getSellerId());
        if (id == null) {
            throw new BizException("ecom.error.credentialMissing", "userId");
        }
        this.userId = id;
        this.account = MercadoLibreGlobal.account(base, headers, userId);
        this.net = account.managed() || MercadoLibreGlobal.netProceeds(ctx);
    }

    // ---------------------------------------------------------------- 类目

    /** 类目属性中要显示的隐藏属性：包裹尺寸重量（必填）与没有条码的原因 */
    static boolean shownWhenHidden(String attributeId) {
        return attributeId != null && (attributeId.startsWith(PACKAGE) || "EMPTY_GTIN_REASON".equals(attributeId));
    }

    static boolean packageAttribute(String attributeId) {
        return Set.of("PACKAGE_LENGTH", "PACKAGE_WIDTH", "PACKAGE_HEIGHT", "PACKAGE_WEIGHT").contains(attributeId);
    }

    // ---------------------------------------------------------------- 发布

    PublishResult publish(PublishPayload p) {
        requireUsd(p.currency());
        List<Marketplace> targets = account.managed() ? List.of() : targets(p);
        Map<String, JsonNode> existing = existing(p);
        return account.managed() || userProductSeller() ? publishUserProducts(p, targets, existing) : publishItem(p, targets, existing);
    }

    private static void requireUsd(String currency) {
        if (currency != null && !MercadoLibreGlobal.CURRENCY.equalsIgnoreCase(currency.trim())) {
            throw new BizException("ecom.error.pub.mercadoLibreUsd", currency);
        }
    }

    /** 要发布的站点用户：配送方式对应、在指定站点范围内的 */
    private List<Marketplace> targets(PublishPayload p) {
        boolean fulfillment = FulfillmentType.PLATFORM.name().equals(p.fulfillment());
        if (fulfillment && net) {
            throw new BizException("ecom.error.pub.mercadoLibreFullPrice");
        }
        List<Marketplace> available = account.marketplaces().stream().filter(m -> m.fulfillment() == fulfillment).toList();
        Set<String> wanted = sites(ConnectorJson.firstNonBlank(p.extra("sites"), ctx.credentials().get(MercadoLibreGlobal.SITES)));
        Set<String> missing = new TreeSet<>(wanted);
        available.forEach(m -> missing.remove(m.siteId()));
        if (available.isEmpty() || !missing.isEmpty()) {
            throw new BizException("ecom.error.pub.mercadoLibreSites", missing.isEmpty() ? "-" : String.join(", ", missing),
                    available.isEmpty() ? "-" : available.stream().map(Marketplace::siteId).distinct().collect(Collectors.joining(", ")));
        }
        return available.stream().filter(m -> wanted.isEmpty() || wanted.contains(m.siteId())).toList();
    }

    private static Set<String> sites(String text) {
        return PublishSupport.values(text).stream().map(s -> s.toUpperCase(Locale.ROOT)).collect(Collectors.toCollection(TreeSet::new));
    }

    private boolean userProductSeller() {
        for (JsonNode t : get("/users/me").path("tags")) {
            if ("user_product_seller".equals(t.asString()) || "user_products_seller".equals(t.asString())) {
                return true;
            }
        }
        return false;
    }

    /** 各 SKU 已有的、没有关闭的全局商品 */
    private Map<String, JsonNode> existing(PublishPayload p) {
        Map<String, JsonNode> items = new LinkedHashMap<>();
        Map<String, JsonNode> bySku = new LinkedHashMap<>();
        for (PublishSku s : p.skus()) {
            for (JsonNode id : get("/marketplace/users/" + ConnectorSigns.enc(userId) + "/items/search?seller_sku=" + ConnectorSigns.enc(s.sellerSku()))
                    .path("results")) {
                JsonNode item = items.computeIfAbsent(id.asString(), k -> MercadoLibreGlobal.item(base, headers, k));
                String status = ConnectorJson.str(item, "status");
                if (status != null && !"closed".equals(status) && !"inactive".equals(status) && !"deleted".equals(status)) {
                    bySku.put(s.sellerSku(), item);
                    break;
                }
            }
        }
        return bySku;
    }

    /** 旧模式：一个全局商品包含全部规格 */
    private PublishResult publishItem(PublishPayload p, List<Marketplace> targets, Map<String, JsonNode> existing) {
        PublishSku first = p.skus().get(0);
        String itemId;
        String message = null;
        if (existing.isEmpty()) {
            if (p.skus().stream().anyMatch(s -> !samePrice(s.price(), first.price()))) {
                throw new BizException("ecom.error.pub.mercadoLibreSamePrice");
            }
            Map<String, Object> item = common(p, first.price(), targets);
            item.put("title", PublishSupport.cut(p.title(), 60));
            item.put("pictures", p.images().stream().map(u -> Map.of("source", u)).toList());
            List<Map<String, Object>> attrs = attributes(p, !p.multiVariant());
            if (p.multiVariant()) {
                Map<String, String> attributeIds = attributeIds(p);
                item.put("variations", p.skus().stream().map(s -> variation(p, s, attributeIds)).toList());
            } else {
                attrs.addAll(identity(p, first));
                item.put("available_quantity", first.qty());
            }
            item.put("attributes", attrs);
            JsonNode resp = create("/global/items", item);
            itemId = ConnectorJson.str(resp, "item_id");
            message = missingSites(resp, targets);
        } else {
            itemId = ConnectorJson.str(existing.values().iterator().next(), "id");
            List<String> uncovered = p.skus().stream().map(PublishSku::sellerSku).filter(s -> !existing.containsKey(s)).toList();
            if (!uncovered.isEmpty()) {
                throw new BizException("ecom.error.pub.mercadoLibreMissingSku", itemId, String.join(", ", uncovered));
            }
            message = "existing item " + itemId + addSites("/global/items/" + ConnectorSigns.enc(itemId), existing.values().iterator().next(), p, targets);
        }
        Map<String, String> skuIds = new LinkedHashMap<>();
        if (!p.multiVariant()) {
            skuIds.put(first.sellerSku(), itemId);
        } else {
            message = variationIds(itemId, skuIds, message);
        }
        return PublishResult.success(itemId, null, skuIds, Map.of(), message);
    }

    /** 创建接口不返回变体 ID，按 SELLER_SKU 从商品中取；取不到时由同步在线商品补上 */
    private String variationIds(String itemId, Map<String, String> skuIds, String message) {
        try {
            for (JsonNode v : get("/items/" + ConnectorSigns.enc(itemId) + "?include_attributes=all").path("variations")) {
                for (JsonNode a : v.path("attributes")) {
                    if ("SELLER_SKU".equals(ConnectorJson.str(a, "id")) && ConnectorJson.str(a, "value_name") != null) {
                        skuIds.put(ConnectorJson.str(a, "value_name"), ConnectorJson.str(v, "id"));
                    }
                }
            }
            return message;
        } catch (BizException e) {
            return join(message, "variation ids: " + e.getMessage());
        }
    }

    /** User Products 模式：每个规格一个全局商品，family_name 与公共属性相同的由平台归为一族。中途失败时已创建的保留，重新发布时按 SKU 关联 */
    private PublishResult publishUserProducts(PublishPayload p, List<Marketplace> targets, Map<String, JsonNode> existing) {
        Map<String, String> attributeIds = attributeIds(p);
        List<Map<String, Object>> pictures = null;
        Map<String, String> skuIds = new LinkedHashMap<>();
        Map<String, Map<String, String>> extra = new LinkedHashMap<>();
        String message = null;
        for (PublishSku s : p.skus()) {
            JsonNode found = existing.get(s.sellerSku());
            String itemId;
            String userProduct;
            if (found != null) {
                itemId = ConnectorJson.str(found, "id");
                userProduct = MercadoLibreGlobal.userProductId(found);
                String path = userProduct == null ? "/global/items/" + ConnectorSigns.enc(itemId) : "/global/user-products/" + ConnectorSigns.enc(userProduct);
                message = join(message, "existing item " + itemId + addSites(path, found, p, targets));
            } else {
                pictures = pictures == null ? uploadPictures(p) : pictures;
                Map<String, Object> item = common(p, s.price(), targets);
                item.put("family_name", PublishSupport.cut(p.title(), 60));
                item.put("pictures", pictures);
                if (account.managed()) {
                    item.put("condition", "new");
                } else {
                    item.put("available_quantity", s.qty());
                }
                List<Map<String, Object>> attrs = attributes(p, true);
                attrs.addAll(identity(p, s));
                if (p.multiVariant()) {
                    attrs.addAll(variantAttributes(s, attributeIds));
                }
                item.put("attributes", attrs);
                JsonNode resp = create("/global/items", item);
                userProduct = MercadoLibreGlobal.siteless(ConnectorJson.firstNonBlank(ConnectorJson.str(resp, "siteless_user_product_id"),
                        ConnectorJson.str(resp, "parent_user_product_id")));
                // 全托管只返回 user product ID，全局商品 ID 由同步在线商品补上
                itemId = ConnectorJson.firstNonBlank(ConnectorJson.str(resp, "item_id"), userProduct);
                message = join(message, missingSites(resp, targets));
            }
            skuIds.put(s.sellerSku(), itemId);
            if (userProduct != null) {
                extra.put(s.sellerSku(), Map.of(MercadoLibreGlobal.EXTRA_USER_PRODUCT, userProduct));
            }
        }
        // 多规格时各规格是独立的商品，没有共同的父 ID
        return PublishResult.success(p.multiVariant() ? null : skuIds.values().iterator().next(), null, skuIds, extra, message);
    }

    private JsonNode create(String path, Object body) {
        JsonNode resp = HttpJson.postJson(base + path, headers, body, PLATFORM);
        if (ConnectorJson.str(resp, "item_id") == null && ConnectorJson.str(resp, "siteless_user_product_id") == null) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(resp.toString()));
        }
        return resp;
    }

    /** 没有创建成功的站点；一个站点都没有成功时报错（全局商品已创建，再次发布时补站点） */
    private static String missingSites(JsonNode resp, List<Marketplace> targets) {
        Set<String> created = new HashSet<>();
        resp.path("site_items").forEach(i -> created.add(ConnectorJson.str(i, "site_id")));
        List<String> missing = targets.stream().map(Marketplace::siteId).filter(s -> !created.contains(s)).toList();
        if (missing.isEmpty()) {
            return null;
        }
        String text = "not listed on " + String.join(", ", missing) + ": " + HttpJson.abbreviate(resp.toString());
        if (missing.size() == targets.size()) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, text);
        }
        return text;
    }

    /** 已有的全局商品补上还没有发布的站点，返回说明（没有要补的为空串） */
    private String addSites(String path, JsonNode item, PublishPayload p, List<Marketplace> targets) {
        Set<String> have = new HashSet<>();
        for (JsonNode m : item.path("marketplace_items")) {
            have.add(ConnectorJson.str(m, "site_id") + MercadoLibreGlobal.isFulfillment(account, m));
        }
        List<Marketplace> add = targets.stream().filter(m -> !have.contains(m.siteId() + m.fulfillment())).toList();
        if (add.isEmpty()) {
            return "";
        }
        BigDecimal price = p.skus().get(0).price();
        for (PublishSku s : p.skus()) {
            if (s.sellerSku().equals(sellerSku(item))) {
                price = s.price();
            }
        }
        JsonNode resp = HttpJson.postJson(base + path, headers, Map.of("sites_to_sell", sitesToSell(p, price, add)), PLATFORM);
        String missing = missingSites(resp, add);
        return ", sites added: " + add.stream().map(Marketplace::siteId).collect(Collectors.joining(", ")) + (missing == null ? "" : "; " + missing);
    }

    private static String sellerSku(JsonNode item) {
        for (JsonNode a : item.path("attributes")) {
            if ("SELLER_SKU".equals(ConnectorJson.str(a, "id"))) {
                return ConnectorJson.str(a, "value_name");
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- 报文

    /** 公共字段（不含标题、图片、属性、数量）；全托管账号不能提交站点、售价、币种 */
    private Map<String, Object> common(PublishPayload p, BigDecimal price, List<Marketplace> targets) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("category_id", p.categoryId());
        if (account.managed()) {
            item.put("global_net_proceeds", price);
        } else {
            item.put("sites_to_sell", sitesToSell(p, price, targets));
            item.put("currency_id", MercadoLibreGlobal.CURRENCY);
            if (!net) {
                item.put("price", price);
            }
        }
        String description = MercadoLibrePublishConnector.description(p);
        if (!description.isBlank()) {
            item.put("description", Map.of("plain_text", description));
        }
        List<Map<String, Object>> terms = new ArrayList<>();
        if (p.extra("warrantyTypeId") != null) {
            terms.add(Map.of("id", "WARRANTY_TYPE", "value_id", p.extra("warrantyTypeId")));
        }
        if (p.extra("warrantyTime") != null) {
            terms.add(Map.of("id", "WARRANTY_TIME", "value_name", p.extra("warrantyTime")));
        }
        if (!terms.isEmpty()) {
            item.put("sale_terms", terms);
        }
        return item;
    }

    private List<Map<String, Object>> sitesToSell(PublishPayload p, BigDecimal price, List<Marketplace> targets) {
        return targets.stream().map(m -> {
            Map<String, Object> site = new LinkedHashMap<>();
            site.put("site_id", m.siteId());
            site.put("logistic_type", m.logisticType());
            if (p.extra("listingTypeId") != null) {
                site.put("listing_type_id", p.extra("listingTypeId"));
            }
            site.put(net ? "net_proceeds" : "price", price);
            return site;
        }).toList();
    }

    private Map<String, Object> variation(PublishPayload p, PublishSku s, Map<String, String> attributeIds) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("attribute_combinations", variantAttributes(s, attributeIds));
        v.put("available_quantity", s.qty());
        if (!net) {
            v.put("price", s.price());
        }
        v.put("picture_ids", p.images().stream().limit(MAX_VARIATION_PICTURES).toList());
        List<Map<String, Object>> attrs = identity(p, s);
        p.attributes().forEach((k, value) -> {
            if (packageAttribute(k) && value != null && !value.isBlank()) {
                attrs.add(Map.of("id", k, "value_name", value.trim()));
            }
        });
        v.put("attributes", attrs);
        return v;
    }

    /** @param withPackage 包裹尺寸重量是否放在商品上（旧模式多规格时放在各变体上） */
    private static List<Map<String, Object>> attributes(PublishPayload p, boolean withPackage) {
        List<Map<String, Object>> attrs = new ArrayList<>();
        attrs.add(Map.of("id", "ITEM_CONDITION", "values", List.of(Map.of("id", CONDITION_NEW, "name", "New"))));
        p.attributes().forEach((k, v) -> {
            if (v != null && !v.isBlank() && !"ITEM_CONDITION".equals(k) && !"SELLER_SKU".equals(k) && (withPackage || !packageAttribute(k))) {
                attrs.add(Map.of("id", k, "value_name", v.trim()));
            }
        });
        if (p.brand() != null && !p.brand().isBlank() && p.attribute("BRAND") == null) {
            attrs.add(Map.of("id", "BRAND", "value_name", p.brand().trim()));
        }
        // 取值随类目不同，没有填写时不猜，由平台返回缺少的属性
        if (p.upcExempt() && p.extra("emptyGtinReason") != null && p.attribute("EMPTY_GTIN_REASON") == null) {
            attrs.add(Map.of("id", "EMPTY_GTIN_REASON", "value_name", p.extra("emptyGtinReason")));
        }
        return attrs;
    }

    private static List<Map<String, Object>> identity(PublishPayload p, PublishSku s) {
        return MercadoLibrePublishConnector.identity(p, s);
    }

    private static List<Map<String, Object>> variantAttributes(PublishSku s, Map<String, String> attributeIds) {
        return MercadoLibrePublishConnector.variantAttributes(s, attributeIds);
    }

    /** 类目属性的名称、ID（小写）→ ID；没有规格属性时不查 */
    private Map<String, String> attributeIds(PublishPayload p) {
        return MercadoLibrePublishConnector.attributeIds(ctx, p);
    }

    /** 图片先上传到平台，返回 pictures（User Products 模式只接受图片 ID） */
    private List<Map<String, Object>> uploadPictures(PublishPayload p) {
        List<Map<String, Object>> pictures = new ArrayList<>();
        for (String url : p.images()) {
            JsonNode resp = PublishSupport.multipart(base + "/pictures/items/upload", headers, "file", PublishSupport.fileName(url),
                    PublishSupport.download(url, PLATFORM), Map.of(), PLATFORM);
            String id = ConnectorJson.str(resp, "id");
            if (id == null) {
                throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(resp.toString()));
            }
            pictures.add(Map.of("id", id));
        }
        return pictures;
    }

    // ---------------------------------------------------------------- 下架

    void offline(List<ListingRef> refs) {
        List<String> errors = new ArrayList<>();
        Set<String> done = new HashSet<>();
        for (ListingRef ref : refs) {
            String userProduct = ref.extra(MercadoLibreGlobal.EXTRA_USER_PRODUCT);
            String id = userProduct != null ? userProduct : ref.productId();
            if (id == null || id.isBlank() || !done.add(id)) {
                continue;
            }
            if (userProduct != null) {
                attempt(errors, id, () -> MercadoLibreGlobal.updateUserProduct(base, headers, userProduct, Map.of("status", "paused")));
                continue;
            }
            attempt(errors, id, () -> {
                for (JsonNode child : MercadoLibreGlobal.item(base, headers, id).path("marketplace_items")) {
                    String childId = ConnectorJson.str(child, "item_id");
                    attempt(errors, childId, () -> MercadoLibreGlobal.updateItem(base, headers, childId, Map.of("status", "paused")));
                }
                MercadoLibreGlobal.updateItem(base, headers, id, Map.of("status", "paused"));
            });
        }
        if (!errors.isEmpty()) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(String.join("; ", errors)));
        }
    }

    /** 单个商品被平台拒绝时记下原因继续；授权、限流、平台故障直接抛出 */
    private static void attempt(List<String> errors, String what, Runnable call) {
        try {
            call.run();
        } catch (ConnectorHttpException e) {
            if (e.isUnauthorized() || e.statusCode() == 429 || e.statusCode() >= 500) {
                throw e;
            }
            errors.add(what + ": " + e.bodySummary());
        } catch (BizException e) {
            errors.add(what + ": " + e.getMessage());
        }
    }

    // ---------------------------------------------------------------- 改价

    List<PriceResult> updatePrices(List<PriceUpdate> updates) {
        List<PriceResult> out = new ArrayList<>();
        Map<String, List<PriceUpdate>> byItem = new LinkedHashMap<>();
        for (PriceUpdate u : updates) {
            String userProduct = u.ref().extra(MercadoLibreGlobal.EXTRA_USER_PRODUCT);
            if (userProduct != null) {
                out.addAll(apply(List.of(u), () -> priceUserProduct(userProduct, u.price())));
            } else if (u.ref().productId() == null || u.ref().productId().isBlank()) {
                out.add(PriceResult.fail(u.sellerSku(), "item_id missing"));
            } else {
                byItem.computeIfAbsent(u.ref().productId(), k -> new ArrayList<>()).add(u);
            }
        }
        byItem.forEach((itemId, list) -> out.addAll(apply(list, () -> priceItem(itemId, list))));
        return out;
    }

    private static List<PriceResult> apply(List<PriceUpdate> list, Runnable call) {
        try {
            list.forEach(u -> requireUsd(u.currency()));
            call.run();
            return list.stream().map(u -> PriceResult.ok(u.sellerSku())).toList();
        } catch (BizException e) {
            return list.stream().map(u -> PriceResult.fail(u.sellerSku(), e.getMessage())).toList();
        }
    }

    private void priceUserProduct(String userProduct, BigDecimal price) {
        if (account.managed()) {
            MercadoLibreGlobal.updateUserProduct(base, headers, userProduct, Map.of("global_net_proceeds", price));
            return;
        }
        List<Map<String, Object>> sites = new ArrayList<>();
        for (JsonNode global : get("/marketplace/user-products/" + ConnectorSigns.enc(userProduct) + "/mapping")) {
            for (JsonNode child : children(global.path("site_items"))) {
                sites.add(Map.of("listing_id", String.valueOf(ConnectorJson.str(child, "item_id")), net ? "net_proceeds" : "price", price));
            }
        }
        requireChildren(sites);
        MercadoLibreGlobal.updateUserProduct(base, headers, userProduct, Map.of("listing_sites", sites));
    }

    /** 旧模式：全局商品与各站点商品的价格分别保存，逐个提交；多规格时平台要求全部规格同价 */
    private void priceItem(String itemId, List<PriceUpdate> list) {
        BigDecimal price = list.get(0).price();
        JsonNode item = MercadoLibreGlobal.item(base, headers, itemId);
        Set<String> uncovered = new HashSet<>();
        item.path("variations").forEach(v -> uncovered.add(ConnectorJson.str(v, "id")));
        list.forEach(u -> uncovered.remove(u.ref().variantId()));
        if (!uncovered.isEmpty() || list.stream().anyMatch(u -> !samePrice(u.price(), price))) {
            throw new BizException("ecom.error.pub.mercadoLibreSamePrice");
        }
        List<JsonNode> children = children(item.path("marketplace_items"));
        requireChildren(children);
        if (!net && ctx.credentials().get(MercadoLibreGlobal.SITES) == null) {
            MercadoLibreGlobal.updateItem(base, headers, itemId, priceBody(item, price));
        }
        List<String> errors = new ArrayList<>();
        for (JsonNode child : children) {
            String childId = ConnectorJson.str(child, "item_id");
            attempt(errors, childId, () -> MercadoLibreGlobal.updateItem(base, headers, childId, net ? Map.of("net_proceeds", price)
                    : priceBody(item.path("variations").isEmpty() ? item : MercadoLibreGlobal.item(base, headers, childId), price)));
        }
        if (!errors.isEmpty()) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(String.join("; ", errors)));
        }
    }

    private static Map<String, Object> priceBody(JsonNode item, BigDecimal price) {
        List<Map<String, Object>> variations = new ArrayList<>();
        for (JsonNode v : item.path("variations")) {
            variations.add(Map.of("id", v.get("id"), "price", price));
        }
        return variations.isEmpty() ? Map.of("price", price) : Map.of("variations", variations);
    }

    /** 改价范围内的站点商品：店铺指定的站点；净收益方式不含平台仓的（平台不支持） */
    private List<JsonNode> children(JsonNode siteItems) {
        Set<String> wanted = sites(ctx.credentials().get(MercadoLibreGlobal.SITES));
        List<JsonNode> out = new ArrayList<>();
        for (JsonNode c : siteItems) {
            if ((wanted.isEmpty() || wanted.contains(ConnectorJson.str(c, "site_id"))) && !(net && MercadoLibreGlobal.isFulfillment(account, c))) {
                out.add(c);
            }
        }
        return out;
    }

    private static void requireChildren(List<?> children) {
        if (children.isEmpty()) {
            throw new BizException("ecom.error.pub.mercadoLibreNoSiteItem");
        }
    }

    private static boolean samePrice(BigDecimal a, BigDecimal b) {
        return a == null ? b == null : b != null && a.compareTo(b) == 0;
    }

    private static String join(String a, String b) {
        return ConnectorJson.joinWith("; ", a, b);
    }

    private JsonNode get(String path) {
        return HttpJson.get(base + path, headers, PLATFORM);
    }
}
