package com.lemon.erp.modules.ecom.publish.connector;

import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.modules.ecom.connector.ConnectorContext;
import com.lemon.erp.modules.ecom.connector.ConnectorHttpException;
import com.lemon.erp.modules.ecom.connector.ConnectorJson;
import com.lemon.erp.modules.ecom.connector.ConnectorSigns;
import com.lemon.erp.modules.ecom.connector.HttpJson;
import com.lemon.erp.modules.ecom.connector.MercadoLibreConnector;
import com.lemon.erp.modules.ecom.connector.MercadoLibreGlobal;
import com.lemon.erp.modules.ecom.model.EcomPlatform;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 美客多 Mercado Libre 的刊登、改价与下架（Bearer accessToken，站点取授权信息 site，如 MLM / MLB）：
 * <ul>
 *   <li>类目：关键字 GET /sites/{site}/domain_discovery/search?q=（类目预测）；浏览 GET /sites/{site}/categories（顶级）与
 *       GET /categories/{id}（children_categories，没有下级的为叶子）；属性：GET /categories/{id}/attributes（tags.required 为必填，values 为可选值）</li>
 *   <li>发布：POST /items（title、category_id、price、currency_id、available_quantity、buying_mode、listing_type_id、condition、pictures、
 *       attributes（含 SELLER_SKU、GTIN / EMPTY_GTIN_REASON）、多变体时 variations[attribute_combinations、price、available_quantity、SELLER_SKU]），
 *       再 POST /items/{id}/description（plain_text，失败时商品已经创建，只提示不算发布失败）；返回刊登 ID、permalink 与变体 ID。
 *       卖家账号带 user_product_seller 标签（按规格定价的新模式，平台已逐步对全部卖家开通）时不能再提交 title 与 variations：
 *       每个规格创建一个独立的刊登，提交 family_name，规格属性放在 attributes 中，由平台归为同一商品族</li>
 *   <li>防重复：创建接口没有幂等键，发布前按 SELLER_SKU 查询（GET /users/{id}/items/search?seller_sku=），已有未关闭的刊登直接关联，不再创建，
 *       上次超时或只创建了一部分规格时重新发布不会重复</li>
 *   <li>改价：PUT /items/{id}（price）；有变体时提交 variations，必须列出全部变体 ID，没有列出的会被平台删除，且同一刊登的各变体价格必须相同
 *       （不同时平台返回错误）。开启了价格自动化的商品不能改价；下架：PUT /items/{id}（status = paused）</li>
 * </ul>
 * 跨境店铺（Global Selling，授权信息 site = CBT）的发布、改价、下架走另一套接口，见 {@link MercadoLibreGlobalPublish}；类目、属性接口相同（站点 CBT），
 * 关键字搜索用 GET /marketplace/domain_discovery/search?q=。以下说明只针对本地店铺：
 * 刊登类型取其他参数 listingTypeId（默认 gold_special），运费模式取其他参数 shippingMode（如 me2）。
 * <p>
 * 说明：按公开文档实现，尚未用真实账号联调。需要真实账号联调确认：
 * <ul>
 *   <li>部分站点 / 类目要求先匹配官方商品目录（catalog_product_id）才能刊登</li>
 *   <li>UPC 豁免时 EMPTY_GTIN_REASON 的取值</li>
 * </ul>
 */
@Component
public class MercadoLibrePublishConnector implements PublishConnector {

    static final String PLATFORM = "Mercado Libre";
    static final String API = "https://api.mercadolibre.com";

    @Override
    public EcomPlatform platform() {
        return EcomPlatform.MERCADO_LIBRE;
    }

    @Override
    public Set<PublishCapability> capabilities() {
        return EnumSet.of(PublishCapability.CATEGORIES, PublishCapability.ATTRIBUTES, PublishCapability.PUBLISH, PublishCapability.OFFLINE,
                PublishCapability.PRICE);
    }

    @Override
    public String note() {
        return "ecom.text.pub.note.mercadoLibre";
    }

    @Override
    public List<PlatformCategory> categories(ConnectorContext ctx, String parentId, String keyword) {
        String site = ctx.credentials().require("site").toUpperCase(Locale.ROOT);
        List<PlatformCategory> out = new ArrayList<>();
        if (keyword != null && !keyword.isBlank()) {
            for (JsonNode c : get(ctx, (MercadoLibreGlobal.is(ctx) ? "/marketplace/domain_discovery/search?q="
                    : "/sites/" + site + "/domain_discovery/search?limit=8&q=") + ConnectorSigns.enc(keyword.trim()))) {
                out.add(new PlatformCategory(HttpJson.text(c, "category_id"), HttpJson.text(c, "category_name"), null, true, HttpJson.text(c, "domain_name")));
            }
        } else if (parentId == null || parentId.isBlank()) {
            for (JsonNode c : get(ctx, "/sites/" + site + "/categories")) {
                out.add(new PlatformCategory(HttpJson.text(c, "id"), HttpJson.text(c, "name"), null, false, null));
            }
        } else {
            for (JsonNode c : get(ctx, "/categories/" + ConnectorSigns.enc(parentId)).path("children_categories")) {
                out.add(new PlatformCategory(HttpJson.text(c, "id"), HttpJson.text(c, "name"), parentId, isLeaf(ctx, HttpJson.text(c, "id")), null));
            }
        }
        return out;
    }

    private static boolean isLeaf(ConnectorContext ctx, String id) {
        try {
            JsonNode children = get(ctx, "/categories/" + ConnectorSigns.enc(id)).path("children_categories");
            return !children.isArray() || children.isEmpty();
        } catch (BizException e) {
            return false;
        }
    }

    @Override
    public List<PlatformAttribute> attributes(ConnectorContext ctx, String categoryId) {
        boolean global = MercadoLibreGlobal.is(ctx);
        List<PlatformAttribute> req = new ArrayList<>();
        List<PlatformAttribute> opt = new ArrayList<>();
        for (JsonNode a : get(ctx, "/categories/" + ConnectorSigns.enc(categoryId) + "/attributes")) {
            JsonNode tags = a.path("tags");
            String id = HttpJson.text(a, "id");
            if (tags.path("read_only").asBoolean(false)
                    || tags.path("hidden").asBoolean(false) && !(global && MercadoLibreGlobalPublish.shownWhenHidden(id))) {
                continue;
            }
            List<String> options = new ArrayList<>();
            for (JsonNode v : a.path("values")) {
                options.add(HttpJson.text(v, "name"));
            }
            boolean required = tags.path("required").asBoolean(false) || tags.path("catalog_required").asBoolean(false)
                    || global && (tags.path("new_required").asBoolean(false) || MercadoLibreGlobalPublish.packageAttribute(id));
            String type = String.valueOf(HttpJson.text(a, "value_type"));
            PlatformAttribute pa = new PlatformAttribute(id, HttpJson.text(a, "name"), required,
                    tags.path("multivalued").asBoolean(false) ? PlatformAttribute.MULTI : !options.isEmpty() ? PlatformAttribute.SELECT
                            : "number".equals(type) || "number_unit".equals(type) ? PlatformAttribute.NUMBER : PlatformAttribute.TEXT,
                    options, HttpJson.text(a, "hint"));
            (required ? req : opt).add(pa);
        }
        req.addAll(opt);
        return req;
    }

    @Override
    public PublishResult publish(ConnectorContext ctx, PublishPayload p) {
        if (p.categoryId() == null) {
            throw new BizException("ecom.error.pub.categoryRequired");
        }
        if (MercadoLibreGlobal.is(ctx)) {
            return new MercadoLibreGlobalPublish(ctx).publish(p);
        }
        JsonNode user = user(ctx);
        String userId = user == null ? null : HttpJson.text(user, "id");
        Map<String, JsonNode> existing = new LinkedHashMap<>();
        for (PublishSku s : p.skus()) {
            JsonNode item = existing(ctx, userId, s.sellerSku());
            if (item != null) {
                existing.put(s.sellerSku(), item);
            }
        }
        boolean separate = false;
        for (JsonNode t : user == null ? HttpJson.MAPPER.createArrayNode() : user.path("tags")) {
            separate |= "user_product_seller".equals(t.asString());
        }
        return separate ? publishSeparately(ctx, p, existing) : publishTogether(ctx, p, existing);
    }

    /** 一个刊登包含全部规格 */
    private static PublishResult publishTogether(ConnectorContext ctx, PublishPayload p, Map<String, JsonNode> existing) {
        PublishSku first = p.skus().get(0);
        JsonNode resp;
        String message = null;
        if (existing.isEmpty()) {
            Map<String, Object> item = common(p, first.price(), p.skus().stream().mapToInt(PublishSku::qty).sum());
            item.put("title", PublishSupport.cut(p.title(), 60));
            List<Map<String, Object>> attrs = attributes(p);
            if (!p.multiVariant()) {
                attrs.addAll(identity(p, first));
            }
            item.put("attributes", attrs);
            if (p.multiVariant()) {
                List<Map<String, Object>> variations = new ArrayList<>();
                for (PublishSku s : p.skus()) {
                    Map<String, Object> v = new LinkedHashMap<>();
                    v.put("attribute_combinations", variantAttributes(s, Map.of()));
                    v.put("price", s.price());
                    v.put("available_quantity", s.qty());
                    v.put("attributes", identity(p, s));
                    variations.add(v);
                }
                item.put("variations", variations);
            }
            resp = create(ctx, item);
            message = describe(ctx, HttpJson.text(resp, "id"), p);
        } else {
            resp = existing.values().iterator().next();
            message = "existing item " + HttpJson.text(resp, "id");
        }
        String itemId = HttpJson.text(resp, "id");
        Map<String, String> skuIds = new LinkedHashMap<>();
        if (p.multiVariant()) {
            // 按 SELLER_SKU 对应，返回中没有时按提交的顺序
            JsonNode variations = resp.path("variations");
            for (int i = 0; i < p.skus().size(); i++) {
                String sku = p.skus().get(i).sellerSku();
                String id = null;
                for (JsonNode v : variations) {
                    if (sku.equals(sellerSku(v))) {
                        id = HttpJson.text(v, "id");
                    }
                }
                if (id == null && existing.isEmpty() && i < variations.size()) {
                    id = HttpJson.text(variations.get(i), "id");
                }
                if (id != null) {
                    skuIds.put(sku, id);
                }
            }
        } else {
            skuIds.put(first.sellerSku(), itemId);
        }
        return PublishResult.success(itemId, HttpJson.text(resp, "permalink"), skuIds, Map.of(), message);
    }

    /** 按规格定价的新模式：每个规格一个刊登。中途失败时已创建的保留，重新发布时按 SKU 关联 */
    private static PublishResult publishSeparately(ConnectorContext ctx, PublishPayload p, Map<String, JsonNode> existing) {
        Map<String, String> attributeIds = attributeIds(ctx, p);
        Map<String, String> skuIds = new LinkedHashMap<>();
        String url = null;
        List<String> messages = new ArrayList<>();
        for (PublishSku s : p.skus()) {
            JsonNode resp = existing.get(s.sellerSku());
            if (resp == null) {
                Map<String, Object> item = common(p, s.price(), s.qty());
                item.put("family_name", PublishSupport.cut(p.title(), 60));
                List<Map<String, Object>> attrs = attributes(p);
                attrs.addAll(identity(p, s));
                if (p.multiVariant()) {
                    attrs.addAll(variantAttributes(s, attributeIds));
                }
                item.put("attributes", attrs);
                resp = create(ctx, item);
                String warning = describe(ctx, HttpJson.text(resp, "id"), p);
                if (warning != null) {
                    messages.add(warning);
                }
            } else {
                messages.add("existing item " + HttpJson.text(resp, "id"));
            }
            skuIds.put(s.sellerSku(), HttpJson.text(resp, "id"));
            url = url == null ? HttpJson.text(resp, "permalink") : url;
        }
        // 多规格时各规格是独立的刊登，没有共同的父 ID
        return PublishResult.success(p.multiVariant() ? null : skuIds.values().iterator().next(), url, skuIds, Map.of(),
                messages.isEmpty() ? null : String.join("; ", messages));
    }

    /** 类目属性的名称、ID（小写）→ ID；没有规格属性时不查 */
    static Map<String, String> attributeIds(ConnectorContext ctx, PublishPayload p) {
        Map<String, String> attributeIds = new LinkedHashMap<>();
        if (p.skus().stream().anyMatch(s -> !s.variantAttrs().isEmpty())) {
            for (JsonNode a : get(ctx, "/categories/" + ConnectorSigns.enc(p.categoryId()) + "/attributes")) {
                attributeIds.put(String.valueOf(HttpJson.text(a, "name")).toLowerCase(Locale.ROOT), HttpJson.text(a, "id"));
                attributeIds.put(String.valueOf(HttpJson.text(a, "id")).toLowerCase(Locale.ROOT), HttpJson.text(a, "id"));
            }
        }
        return attributeIds;
    }

    private static JsonNode create(ConnectorContext ctx, Map<String, Object> item) {
        JsonNode resp = HttpJson.postJson(base(ctx) + "/items", headers(ctx), item, PLATFORM);
        if (HttpJson.text(resp, "id") == null) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(resp.toString()));
        }
        return resp;
    }

    /** 写商品描述；商品已经创建，失败时返回提示 */
    private static String describe(ConnectorContext ctx, String itemId, PublishPayload p) {
        String text = description(p);
        if (text.isBlank()) {
            return null;
        }
        try {
            HttpJson.postJson(base(ctx) + "/items/" + ConnectorSigns.enc(itemId) + "/description", headers(ctx), Map.of("plain_text", text), PLATFORM);
            return null;
        } catch (BizException e) {
            return itemId + " description: " + e.getMessage();
        }
    }

    /** 刊登的公共字段（不含标题、属性） */
    private static Map<String, Object> common(PublishPayload p, BigDecimal price, int qty) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("category_id", p.categoryId());
        item.put("price", price);
        item.put("currency_id", p.currency());
        item.put("available_quantity", qty);
        item.put("buying_mode", "buy_it_now");
        item.put("listing_type_id", ConnectorJson.firstNonBlank(p.extra("listingTypeId"), "gold_special"));
        item.put("condition", "new");
        item.put("pictures", p.images().stream().map(u -> Map.of("source", u)).toList());
        if (p.extra("shippingMode") != null) {
            item.put("shipping", Map.of("mode", p.extra("shippingMode")));
        }
        return item;
    }

    private static List<Map<String, Object>> attributes(PublishPayload p) {
        List<Map<String, Object>> attrs = new ArrayList<>();
        p.attributes().forEach((k, v) -> {
            if (v != null && !v.isBlank()) {
                attrs.add(Map.of("id", k, "value_name", v.trim()));
            }
        });
        if (p.brand() != null && p.attribute("BRAND") == null) {
            attrs.add(Map.of("id", "BRAND", "value_name", p.brand()));
        }
        if (p.upcExempt()) {
            attrs.add(Map.of("id", "EMPTY_GTIN_REASON", "value_id", ConnectorJson.firstNonBlank(p.extra("emptyGtinReason"), "17055160")));
        }
        return attrs;
    }

    /** SKU 与条码 */
    static List<Map<String, Object>> identity(PublishPayload p, PublishSku s) {
        List<Map<String, Object>> attrs = new ArrayList<>();
        attrs.add(Map.of("id", "SELLER_SKU", "value_name", s.sellerSku()));
        if (!p.upcExempt() && s.barcode() != null && !s.barcode().isBlank()) {
            attrs.add(Map.of("id", "GTIN", "value_name", s.barcode().trim()));
        }
        return attrs;
    }

    /** 规格属性：类目中有的用属性 ID，没有的为自定义属性（name） */
    static List<Map<String, Object>> variantAttributes(PublishSku s, Map<String, String> attributeIds) {
        Map<String, String> attrs = s.variantAttrs().isEmpty() ? Map.of("Option", ConnectorJson.firstNonBlank(s.variantText(), s.sellerSku())) : s.variantAttrs();
        return attrs.entrySet().stream().map(e -> {
            String id = attributeIds.get(e.getKey().toLowerCase(Locale.ROOT));
            return Map.<String, Object>of(id == null ? "name" : "id", id == null ? e.getKey() : id, "value_name", e.getValue());
        }).toList();
    }

    /** 授权的卖家账号（ID 与标签），查不到时为 null */
    private static JsonNode user(ConnectorContext ctx) {
        try {
            return get(ctx, "/users/me");
        } catch (ConnectorHttpException e) {
            if (e.isNotFound()) {
                return null;
            }
            throw e;
        }
    }

    /** 该 SKU 已有的未关闭刊登，没有时为 null */
    private static JsonNode existing(ConnectorContext ctx, String userId, String sellerSku) {
        if (userId == null) {
            return null;
        }
        JsonNode ids = get(ctx, "/users/" + ConnectorSigns.enc(userId) + "/items/search?seller_sku=" + ConnectorSigns.enc(sellerSku)).path("results");
        for (JsonNode id : ids) {
            JsonNode item = get(ctx, "/items/" + ConnectorSigns.enc(id.asString()) + "?include_attributes=all");
            String status = HttpJson.text(item, "status");
            if (status != null && !"closed".equals(status) && !"inactive".equals(status)) {
                return item;
            }
        }
        return null;
    }

    private static String sellerSku(JsonNode variation) {
        for (JsonNode a : variation.path("attributes")) {
            if ("SELLER_SKU".equals(HttpJson.text(a, "id"))) {
                return HttpJson.text(a, "value_name");
            }
        }
        return null;
    }

    static String description(PublishPayload p) {
        StringBuilder sb = new StringBuilder();
        p.bullets().stream().filter(b -> b != null && !b.isBlank()).forEach(b -> sb.append("- ").append(b.trim()).append('\n'));
        if (p.description() != null) {
            sb.append(p.description());
        }
        return sb.toString();
    }

    @Override
    public void offline(ConnectorContext ctx, PublishPayload payload, List<ListingRef> refs) {
        if (MercadoLibreGlobal.is(ctx)) {
            new MercadoLibreGlobalPublish(ctx).offline(refs);
            return;
        }
        refs.stream().map(ListingRef::productId).filter(id -> id != null && !id.isBlank()).distinct()
                .forEach(id -> HttpJson.putJson(base(ctx) + "/items/" + ConnectorSigns.enc(id), headers(ctx), Map.of("status", "paused"), PLATFORM));
    }

    @Override
    public List<PriceResult> updatePrices(ConnectorContext ctx, List<PriceUpdate> updates) {
        if (MercadoLibreGlobal.is(ctx)) {
            return new MercadoLibreGlobalPublish(ctx).updatePrices(updates);
        }
        List<PriceResult> out = new ArrayList<>();
        Map<String, List<PriceUpdate>> byItem = new LinkedHashMap<>();
        for (PriceUpdate u : updates) {
            if (u.ref().productId() == null) {
                out.add(PriceResult.fail(u.sellerSku(), "item_id missing"));
            } else {
                byItem.computeIfAbsent(u.ref().productId(), k -> new ArrayList<>()).add(u);
            }
        }
        byItem.forEach((itemId, list) -> {
            try {
                String url = base(ctx) + "/items/" + ConnectorSigns.enc(itemId);
                Object body;
                if (list.get(0).ref().variantId() == null) {
                    body = Map.of("price", list.get(0).price());
                } else {
                    Map<String, BigDecimal> prices = new LinkedHashMap<>();
                    list.forEach(u -> prices.put(variationId(u.ref()), u.price()));
                    body = Map.of("variations", MercadoLibreConnector.variations(url, headers(ctx), prices, "price"));
                }
                HttpJson.putJson(url, headers(ctx), body, PLATFORM);
                list.forEach(u -> out.add(PriceResult.ok(u.sellerSku())));
            } catch (BizException e) {
                list.forEach(u -> out.add(PriceResult.fail(u.sellerSku(), e.getMessage())));
            }
        });
        return out;
    }

    /** 变体 ID（兼容旧编码「刊登 ID:变体 ID」） */
    private static String variationId(ListingRef ref) {
        String id = ref.variantId();
        String prefix = ref.productId() + ":";
        return id.startsWith(prefix) ? id.substring(prefix.length()) : id;
    }

    private static JsonNode get(ConnectorContext ctx, String path) {
        return HttpJson.get(base(ctx) + path, headers(ctx), PLATFORM);
    }

    static String base(ConnectorContext ctx) {
        return PublishSupport.baseUrl(ctx, API, null);
    }

    static Map<String, String> headers(ConnectorContext ctx) {
        return Map.of("Authorization", "Bearer " + ctx.credentials().require("accessToken"), "Accept", "application/json");
    }
}
