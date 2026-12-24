package com.lemon.erp.modules.ecom.publish.connector;

import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.modules.ecom.connector.AliExpressApi;
import com.lemon.erp.modules.ecom.connector.AliExpressConnector;
import com.lemon.erp.modules.ecom.connector.ConnectorContext;
import com.lemon.erp.modules.ecom.connector.ConnectorJson;
import com.lemon.erp.modules.ecom.connector.HttpJson;
import com.lemon.erp.modules.ecom.model.EcomPlatform;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 速卖通开放平台的刊登与改价（协议、签名、令牌见 {@link AliExpressApi}）：
 * <ul>
 *   <li>类目：aliexpress.solution.seller.category.tree.query（category_id 为上级，0 为顶级，filter_no_permission = true 只列有权限的）</li>
 *   <li>属性：aliexpress.solution.product.schema.get 返回该类目商品的 JSON Schema，按 properties.category_attributes 列出属性
 *       （required 为必填，oneOf 的 title 为显示文字、const 为要提交的值 ID）</li>
 *   <li>发布：aliexpress.solution.schema.product.instance.post，按同一份 Schema 组织商品（category_attributes、sku_info_list[sku_attributes]），
 *       属性值从显示文字换成值 ID；SKU 属性值不在可选值中时占用一个可选值并用 alias 自定义名称。返回 product_id，之后进入平台审核</li>
 *   <li>改价：aliexpress.solution.batch.product.price.update（按商品分组，sku_code 定位，每次最多 20 个商品）。不带 discount_price 会清掉已有折扣价，
 *       所以先取商品当前折扣价一并提交；下架：aliexpress.postproduct.redefining.offlineaeproduct（product_ids 分号分隔）</li>
 * </ul>
 * 运费模板 ID 取运费模板，服务模板 ID 取退货政策（为空用 0 默认模板），包装重量 / 尺寸取属性或其他参数 gross_weight（kg）、
 * package_length / width / height（cm），计量单位取其他参数 product_unit（默认 100000015 件），语言取其他参数 locale（默认 en_US）。
 * <p>
 * 说明：按开放平台公开文档实现，尚未用真实店铺联调。需要真实账号核对：product.schema.get 返回的 schema 层级（属性值在 properties.value，
 * 多选在 value.items.oneOf）、SKU 属性是否都允许 alias；商品审核结果需要在卖家后台查看。
 */
@Component
public class AliExpressPublishConnector implements PublishConnector {

    static final String PLATFORM = AliExpressApi.PLATFORM;
    static final int PRICE_BATCH = 20;

    @Override
    public EcomPlatform platform() {
        return EcomPlatform.ALIEXPRESS;
    }

    @Override
    public Set<PublishCapability> capabilities() {
        return EnumSet.of(PublishCapability.CATEGORIES, PublishCapability.ATTRIBUTES, PublishCapability.PUBLISH, PublishCapability.OFFLINE,
                PublishCapability.PRICE);
    }

    @Override
    public String note() {
        return "ecom.text.pub.note.aliexpress";
    }

    // ---------------------------------------------------------------- 类目与属性

    @Override
    public List<PlatformCategory> categories(ConnectorContext ctx, String parentId, String keyword) {
        String parent = parentId == null || parentId.isBlank() ? "0" : parentId;
        JsonNode resp = AliExpressApi.call(ctx, "aliexpress.solution.seller.category.tree.query", Map.of("category_id", parent, "filter_no_permission", "true"));
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim().toLowerCase();
        List<PlatformCategory> out = new ArrayList<>();
        for (JsonNode c : AliExpressApi.items(resp.path("children_category_list"))) {
            String name = englishName(HttpJson.text(c, "multi_language_names"));
            if (name == null) {
                name = HttpJson.text(c, "children_category_id");
            }
            if (kw != null && !name.toLowerCase().contains(kw)) {
                continue;
            }
            out.add(new PlatformCategory(HttpJson.text(c, "children_category_id"), name, "0".equals(parent) ? null : parent,
                    c.path("is_leaf_category").asBoolean(false), null));
        }
        return out;
    }

    /** multi_language_names 是 JSON 串（{"en":"…","zh":"…"}），取英文，其次第一个 */
    static String englishName(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            JsonNode n = HttpJson.MAPPER.readTree(json);
            String en = HttpJson.text(n, "en");
            if (en != null) {
                return en;
            }
            for (Map.Entry<String, JsonNode> e : n.properties()) {
                return e.getValue().asString();
            }
            return null;
        } catch (RuntimeException e) {
            return json;
        }
    }

    @Override
    public List<PlatformAttribute> attributes(ConnectorContext ctx, String categoryId) {
        return parseSchema(schema(ctx, categoryId));
    }

    private static JsonNode schema(ConnectorContext ctx, String categoryId) {
        JsonNode result = AliExpressApi.requireSuccess(AliExpressApi.call(ctx, "aliexpress.solution.product.schema.get",
                Map.of("aliexpress_category_id", categoryId)).path("result"));
        String schema = HttpJson.text(result, "schema");
        if (schema == null) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(result.toString()));
        }
        return HttpJson.MAPPER.readTree(schema);
    }

    /** schema.properties.category_attributes：required 为必填，oneOf[].title 为可选值 */
    static List<PlatformAttribute> parseSchema(JsonNode schema) {
        JsonNode attrs = categoryAttributes(schema);
        Set<String> required = new HashSet<>();
        for (JsonNode r : attrs.path("required")) {
            required.add(r.asString());
        }
        List<PlatformAttribute> req = new ArrayList<>();
        List<PlatformAttribute> opt = new ArrayList<>();
        for (Map.Entry<String, JsonNode> e : attrs.path("properties").properties()) {
            JsonNode p = e.getValue();
            List<String> options = new ArrayList<>(options(p).keySet());
            PlatformAttribute a = new PlatformAttribute(e.getKey(), ConnectorJson.firstNonBlank(HttpJson.text(p, "title"), e.getKey()),
                    required.contains(e.getKey()), multi(p) ? PlatformAttribute.MULTI : options.isEmpty() ? PlatformAttribute.TEXT : PlatformAttribute.SELECT,
                    options, null);
            (a.required() ? req : opt).add(a);
        }
        req.addAll(opt);
        return req;
    }

    private static JsonNode categoryAttributes(JsonNode schema) {
        return schema.path("properties").path("category_attributes");
    }

    /** 属性允许多个值：value 为数组 */
    private static boolean multi(JsonNode property) {
        return "array".equals(HttpJson.text(property, "type")) || "array".equals(HttpJson.text(property.path("properties").path("value"), "type"));
    }

    /** 属性的可选值：显示文字 → 提交的值（const） */
    private static Map<String, String> options(JsonNode property) {
        JsonNode value = property.path("properties").path("value");
        JsonNode oneOf = value.path("oneOf").isArray() ? value.path("oneOf") : value.path("items").path("oneOf");
        Map<String, String> out = new LinkedHashMap<>();
        for (JsonNode o : oneOf) {
            String id = HttpJson.text(o, "const");
            String title = ConnectorJson.firstNonBlank(HttpJson.text(o, "title"), id);
            if (title != null) {
                out.putIfAbsent(title, id == null ? title : id);
            }
        }
        return out;
    }

    /** 显示文字（忽略大小写）或值 ID → 值 ID，不在可选值中时为 null */
    private static String optionId(Map<String, String> options, String text) {
        for (Map.Entry<String, String> e : options.entrySet()) {
            if (e.getKey().equalsIgnoreCase(text) || e.getValue().equals(text)) {
                return e.getValue();
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- 发布

    @Override
    public PublishResult publish(ConnectorContext ctx, PublishPayload p) {
        if (p.categoryId() == null) {
            throw new BizException("ecom.error.pub.categoryRequired");
        }
        JsonNode schema = schema(ctx, p.categoryId().trim());
        String locale = ConnectorJson.firstNonBlank(p.extra("locale"), "en_US");
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("category_id", Long.parseLong(p.categoryId().trim()));
        req.put("title_multi_language_list", List.of(Map.of("locale", locale, "title", PublishSupport.cut(p.title(), 128))));
        req.put("description_multi_language_list", List.of(Map.of("locale", locale,
                "module_list", List.of(Map.of("type", "html", "html", Map.of("content", TikTokPublishConnector.html(p)))))));
        req.put("locale", locale);
        req.put("product_units_type", ConnectorJson.firstNonBlank(p.extra("product_unit"), "100000015"));
        req.put("image_url_list", p.images().size() > 6 ? p.images().subList(0, 6) : p.images());
        Map<String, Object> attrs = categoryValues(schema, p);
        if (!attrs.isEmpty()) {
            req.put("category_attributes", attrs);
        }
        req.put("sku_info_list", skus(schema, p));
        req.put("inventory_deduction_strategy", ConnectorJson.firstNonBlank(p.extra("inventory_deduction_strategy"), "place_order_withhold"));
        req.put("package_weight", new BigDecimal(ConnectorJson.firstNonBlank(p.attribute("gross_weight"), p.extra("weight"), "0.5")));
        req.put("package_length", Integer.parseInt(ConnectorJson.firstNonBlank(p.attribute("package_length"), "10")));
        req.put("package_width", Integer.parseInt(ConnectorJson.firstNonBlank(p.attribute("package_width"), "10")));
        req.put("package_height", Integer.parseInt(ConnectorJson.firstNonBlank(p.attribute("package_height"), "10")));
        req.put("shipping_preparation_time", p.handlingDays() == null ? 7 : p.handlingDays());
        if (p.shippingTemplate() != null) {
            req.put("shipping_template_id", PublishSupport.values(p.shippingTemplate()).get(0));
        }
        req.put("service_template_id", p.returnPolicy() == null || p.returnPolicy().isBlank() ? "0" : p.returnPolicy().trim());
        JsonNode result = AliExpressApi.call(ctx, "aliexpress.solution.schema.product.instance.post",
                Map.of("product_instance_request", HttpJson.MAPPER.writeValueAsString(req))).path("result");
        String productId = HttpJson.text(result, "product_id");
        if (productId == null) {
            return PublishResult.failed(HttpJson.abbreviate(result.toString()));
        }
        Map<String, String> skuIds = new LinkedHashMap<>();
        p.skus().forEach(s -> skuIds.put(s.sellerSku(), productId));
        return PublishResult.success(productId, "https://www.aliexpress.com/item/" + productId + ".html", skuIds, Map.of(), null);
    }

    /** 类目属性：值换成平台的值 ID；没有填写品牌属性时按品牌名称匹配 Brand Name */
    private static Map<String, Object> categoryValues(JsonNode schema, PublishPayload p) {
        JsonNode properties = categoryAttributes(schema).path("properties");
        Map<String, Object> out = new LinkedHashMap<>();
        p.attributes().forEach((k, v) -> {
            if (v == null || v.isBlank() || k.startsWith("package_") || "gross_weight".equals(k)) {
                return;
            }
            JsonNode property = properties.path(k);
            Map<String, String> options = options(property);
            if (multi(property)) {
                out.put(k, Map.of("value", PublishSupport.values(v).stream().map(s -> submitValue(options, s)).toList()));
            } else {
                out.put(k, Map.of("value", submitValue(options, v.trim())));
            }
        });
        String brand = p.brand() == null || p.brand().isBlank() ? null : optionId(options(properties.path("Brand Name")), p.brand().trim());
        if (brand != null) {
            out.putIfAbsent("Brand Name", Map.of("value", brand));
        }
        return out;
    }

    private static String submitValue(Map<String, String> options, String text) {
        String id = optionId(options, text);
        return id == null ? text : id;
    }

    private static List<Map<String, Object>> skus(JsonNode schema, PublishPayload p) {
        JsonNode skuAttrs = schema.path("properties").path("sku_info_list").path("items").path("properties").path("sku_attributes").path("properties");
        // 属性名 → 属性值文字 → 值 ID：同一个值在各 SKU 上用同一个 ID，自定义值占用还没用到的可选值
        Map<String, Map<String, String>> used = new LinkedHashMap<>();
        for (PublishSku s : p.skus()) {
            s.variantAttrs().forEach((name, text) -> {
                String id = optionId(options(skuAttrs.path(name)), text);
                if (id != null) {
                    used.computeIfAbsent(name, k -> new LinkedHashMap<>()).put(text, id);
                }
            });
        }
        List<Map<String, Object>> skus = new ArrayList<>();
        for (PublishSku s : p.skus()) {
            Map<String, Object> sku = new LinkedHashMap<>();
            sku.put("sku_code", s.sellerSku());
            sku.put("inventory", s.qty());
            sku.put("price", s.price());
            Map<String, Object> attrs = new LinkedHashMap<>();
            s.variantAttrs().forEach((name, text) -> {
                Map<String, String> options = options(skuAttrs.path(name));
                Map<String, String> taken = used.computeIfAbsent(name, k -> new LinkedHashMap<>());
                String id = taken.get(text);
                if (id == null) {
                    id = options.values().stream().filter(o -> !taken.containsValue(o)).findFirst().orElseThrow(() ->
                            new BizException("ecom.error.connectorCallFailed", PLATFORM, "SKU attribute not supported by the category: " + name + " = " + text));
                    taken.put(text, id);
                }
                attrs.put(name, id.equals(optionId(options, text)) ? Map.of("value", id) : Map.of("alias", text, "value", id));
            });
            if (!attrs.isEmpty()) {
                sku.put("sku_attributes", attrs);
            }
            skus.add(sku);
        }
        return skus;
    }

    // ---------------------------------------------------------------- 下架与改价

    @Override
    public void offline(ConnectorContext ctx, PublishPayload payload, List<ListingRef> refs) {
        List<String> ids = refs.stream().map(ListingRef::productId).filter(id -> id != null && !id.isBlank()).distinct().toList();
        if (ids.isEmpty()) {
            return;
        }
        JsonNode result = AliExpressApi.call(ctx, "aliexpress.postproduct.redefining.offlineaeproduct", Map.of("product_ids", String.join(";", ids)))
                .path("result");
        if (!"true".equalsIgnoreCase(String.valueOf(HttpJson.text(result, "success"))) || !AliExpressApi.items(result.path("error_details")).isEmpty()) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(result.toString()));
        }
    }

    @Override
    public List<PriceResult> updatePrices(ConnectorContext ctx, List<PriceUpdate> updates) {
        Map<String, List<PriceUpdate>> byProduct = new LinkedHashMap<>();
        List<PriceResult> out = new ArrayList<>();
        for (PriceUpdate u : updates) {
            if (u.ref().productId() == null) {
                out.add(PriceResult.fail(u.sellerSku(), "product_id missing"));
            } else {
                byProduct.computeIfAbsent(u.ref().productId(), k -> new ArrayList<>()).add(u);
            }
        }
        List<String> productIds = new ArrayList<>(byProduct.keySet());
        for (int i = 0; i < productIds.size(); i += PRICE_BATCH) {
            List<String> batch = productIds.subList(i, Math.min(productIds.size(), i + PRICE_BATCH));
            List<Map<String, Object>> products = new ArrayList<>();
            List<PriceUpdate> all = new ArrayList<>();
            batch.forEach(id -> all.addAll(byProduct.get(id)));
            try {
                for (String id : batch) {
                    Map<String, BigDecimal> discounts = discountPrices(ctx, id);
                    products.add(Map.of("product_id", Long.parseLong(id), "multiple_sku_update_list",
                            byProduct.get(id).stream().map(u -> priceOf(u, discounts.get(u.sellerSku()))).toList()));
                }
                Map<String, String> failures = AliExpressConnector.batchFailures(AliExpressApi.call(ctx, "aliexpress.solution.batch.product.price.update",
                        Map.of("mutiple_product_update_list", HttpJson.MAPPER.writeValueAsString(products))));
                // 部分失败时只有失败的商品没有改价；没有逐个明细时整批失败
                all.forEach(u -> {
                    String msg = failures.getOrDefault(u.ref().productId(), failures.get(""));
                    out.add(msg == null ? PriceResult.ok(u.sellerSku()) : PriceResult.fail(u.sellerSku(), msg));
                });
            } catch (BizException | NumberFormatException e) {
                all.forEach(u -> out.add(PriceResult.fail(u.sellerSku(), e.getMessage())));
            }
        }
        return out;
    }

    private static Map<String, Object> priceOf(PriceUpdate u, BigDecimal discountPrice) {
        Map<String, Object> sku = new LinkedHashMap<>();
        sku.put("sku_code", u.sellerSku());
        sku.put("price", PublishSupport.money(u.price()));
        if (discountPrice != null && discountPrice.signum() > 0 && discountPrice.compareTo(u.price()) < 0) {
            sku.put("discount_price", PublishSupport.money(discountPrice));
        }
        return sku;
    }

    /** 商品各 SKU 当前的折扣价：商品编码 → 折扣价 */
    private static Map<String, BigDecimal> discountPrices(ConnectorContext ctx, String productId) {
        Map<String, BigDecimal> out = new LinkedHashMap<>();
        for (JsonNode sku : AliExpressApi.items(AliExpressApi.call(ctx, "aliexpress.solution.product.info.get", Map.of("product_id", productId))
                .path("result").path("aeop_ae_product_s_k_us"))) {
            BigDecimal price = HttpJson.decimal(sku, "sku_discount_price");
            if (price != null) {
                out.put(HttpJson.text(sku, "sku_code"), price);
            }
        }
        return out;
    }

}
