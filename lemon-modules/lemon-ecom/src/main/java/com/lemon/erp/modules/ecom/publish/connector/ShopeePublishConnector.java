package com.lemon.erp.modules.ecom.publish.connector;

import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.modules.ecom.connector.ConnectorContext;
import com.lemon.erp.modules.ecom.connector.ConnectorJson;
import com.lemon.erp.modules.ecom.connector.ConnectorSigns;
import com.lemon.erp.modules.ecom.connector.HttpJson;
import com.lemon.erp.modules.ecom.connector.StoreCredentials;
import com.lemon.erp.modules.ecom.model.EcomPlatform;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 虾皮 Shopee Open Platform v2 的刊登与改价：
 * <ul>
 *   <li>类目：GET /api/v2/product/get_category（language = en，全量返回，按上级 ID 或关键字过滤）；
 *       属性：GET /api/v2/product/get_attribute_tree?category_id_list=（list[].attribute_tree，mandatory 为必填，attribute_value_list 为可选值；
 *       旧接口 get_attributes 已从开放平台移除）</li>
 *   <li>图片：先把每张图片下载后上传到图片空间 POST /api/v2/media_space/upload_image（multipart，字段 image，商户级签名
 *       HMAC-SHA256(partner_key, partner_id + path + timestamp)），取 image_info.image_id</li>
 *   <li>发布：POST /api/v2/product/add_item（item_name、description、original_price、seller_stock、weight、image.image_id_list、category_id、
 *       attribute_list、brand、logistic_info、condition、days_to_ship）；多变体时再调 POST /api/v2/product/init_tier_variation
 *       建立规格（standardise_tier_variation，最多两层，按变体属性名分层；平台要求新建商品 5 秒后再调用，失败时删除刚建的商品）与 model（model_sku、original_price、seller_stock），之后新增规格用 add_model。
 *       下拉类属性要提交 value_id：发布时重新查询类目属性，按值的名称换成 value_id，找不到的按自定义值（value_id = 0）提交</li>
 *   <li>下架：POST /api/v2/product/unlist_item；改价：POST /api/v2/product/update_price（price_list 按 model_id，单品为 0，
 *       failure_list 中为失败的规格）</li>
 * </ul>
 * 授权复用店铺的渠道授权（partnerId、partnerKey、shopId、accessToken），令牌由调用方先用 {@code ShopeeConnector.ensureToken} 刷新。
 * 物流渠道 logistic_id 取运费模板（多个用逗号分隔），重量（kg）取属性 / 其他参数中的 weight（默认 0.5），品牌 ID 取其他参数 brandId（没有时按 0 + 品牌名称）。
 * <p>
 * 说明：按开放平台公开文档实现，尚未用真实店铺联调。需要真实账号联调确认：
 * <ul>
 *   <li>可搜索的属性值（support_search_value）要另调 search_attribute_value_list，这里没有列出候选值，按自定义值提交</li>
 *   <li>upload_image 的返回结构（image_info.image_id 或 image_info_list）与图片尺寸要求（至少 500 × 500）</li>
 *   <li>standardise_tier_variation 自定义规格不传 variation_id 时是否接受（文档标为非必填）</li>
 *   <li>运费模板为空时平台要求 logistic_info（必填），由平台报错</li>
 * </ul>
 */
@Slf4j
@Component
public class ShopeePublishConnector implements PublishConnector {

    static final String PLATFORM = "Shopee";
    static final String PRODUCTION = "https://partner.shopeemobile.com";
    static final String SANDBOX = "https://partner.test-stable.shopeemobile.com";
    static final String CATEGORY = "/api/v2/product/get_category";
    static final String ATTRIBUTES = "/api/v2/product/get_attribute_tree";
    static final String UPLOAD_IMAGE = "/api/v2/media_space/upload_image";
    static final String ADD_ITEM = "/api/v2/product/add_item";
    static final String INIT_TIER = "/api/v2/product/init_tier_variation";
    static final String UNLIST = "/api/v2/product/unlist_item";
    static final String UPDATE_PRICE = "/api/v2/product/update_price";
    static final String DELETE_ITEM = "/api/v2/product/delete_item";
    static final String DEFAULT_WEIGHT = "0.5";
    static final int BATCH = 50;
    /** 平台要求新建商品后至少等 5 秒再建立规格（测试中改为 0） */
    static volatile long variationDelayMillis = 6000;
    /** 属性的输入方式（attribute_info.input_type） */
    private static final Set<Integer> MULTI_INPUT = Set.of(4, 5);
    /** 属性值的类型（attribute_info.input_validation_type）：1 整数、3 小数 */
    private static final Set<Integer> NUMBER_INPUT = Set.of(1, 3);
    private static final Pattern VALUE_WITH_UNIT = Pattern.compile("([0-9]+(?:\\.[0-9]+)?)\\s*(\\D.*)");

    @Override
    public EcomPlatform platform() {
        return EcomPlatform.SHOPEE;
    }

    @Override
    public Set<PublishCapability> capabilities() {
        return EnumSet.of(PublishCapability.CATEGORIES, PublishCapability.ATTRIBUTES, PublishCapability.PUBLISH, PublishCapability.OFFLINE,
                PublishCapability.PRICE);
    }

    // ---------------------------------------------------------------- 类目与属性

    @Override
    public List<PlatformCategory> categories(ConnectorContext ctx, String parentId, String keyword) {
        JsonNode resp = get(ctx, CATEGORY, "language=en");
        Map<String, JsonNode> byId = new HashMap<>();
        for (JsonNode c : resp.path("category_list")) {
            byId.put(HttpJson.text(c, "category_id"), c);
        }
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim().toLowerCase(Locale.ROOT);
        String parent = parentId == null || parentId.isBlank() ? "0" : parentId;
        List<PlatformCategory> out = new ArrayList<>();
        for (JsonNode c : resp.path("category_list")) {
            boolean leaf = !c.path("has_children").asBoolean(false);
            String name = name(c);
            if (kw != null ? leaf && name.toLowerCase(Locale.ROOT).contains(kw) : parent.equals(HttpJson.text(c, "parent_category_id"))) {
                String pid = HttpJson.text(c, "parent_category_id");
                out.add(new PlatformCategory(HttpJson.text(c, "category_id"), name, "0".equals(pid) ? null : pid, leaf, path(c, byId)));
            }
        }
        return out;
    }

    private static String name(JsonNode c) {
        return ConnectorJson.firstNonBlank(HttpJson.text(c, "display_category_name"), HttpJson.text(c, "original_category_name"),
                HttpJson.text(c, "category_id"));
    }

    private static String path(JsonNode c, Map<String, JsonNode> byId) {
        List<String> names = new ArrayList<>();
        JsonNode cur = c;
        for (int i = 0; cur != null && i < 10; i++) {
            names.add(0, name(cur));
            cur = byId.get(HttpJson.text(cur, "parent_category_id"));
        }
        return String.join(" > ", names);
    }

    @Override
    public List<PlatformAttribute> attributes(ConnectorContext ctx, String categoryId) {
        List<PlatformAttribute> req = new ArrayList<>();
        List<PlatformAttribute> opt = new ArrayList<>();
        for (JsonNode a : rawAttributes(ctx, categoryId)) {
            List<String> options = new ArrayList<>();
            for (JsonNode v : a.path("attribute_value_list")) {
                options.add(valueName(v));
            }
            JsonNode info = a.path("attribute_info");
            String input = MULTI_INPUT.contains(info.path("input_type").asInt(0)) ? PlatformAttribute.MULTI
                    : !options.isEmpty() ? PlatformAttribute.SELECT
                    : NUMBER_INPUT.contains(info.path("input_validation_type").asInt(0)) && info.path("attribute_unit_list").isEmpty()
                    ? PlatformAttribute.NUMBER : PlatformAttribute.TEXT;
            List<String> units = new ArrayList<>();
            info.path("attribute_unit_list").forEach(u -> units.add(u.asString()));
            PlatformAttribute pa = new PlatformAttribute(HttpJson.text(a, "attribute_id"),
                    ConnectorJson.firstNonBlank(HttpJson.text(a, "name"), HttpJson.text(a, "attribute_id")),
                    a.path("mandatory").asBoolean(false), input, options, units.isEmpty() ? null : String.join(" / ", units));
            (pa.required() ? req : opt).add(pa);
        }
        req.addAll(opt);
        return req;
    }

    /** 类目的属性（get_attribute_tree，旧接口 get_attributes 已下线），不展开依赖上级取值的子属性 */
    private JsonNode rawAttributes(ConnectorContext ctx, String categoryId) {
        return get(ctx, ATTRIBUTES, "category_id_list=" + ConnectorSigns.enc(categoryId) + "&language=en").path("list").path(0).path("attribute_tree");
    }

    private static String valueName(JsonNode v) {
        String name = ConnectorJson.firstNonBlank(HttpJson.text(v, "name"), HttpJson.text(v, "value_id"));
        String unit = ConnectorJson.str(v, "value_unit");
        return unit == null ? name : name + " " + unit;
    }

    // ---------------------------------------------------------------- 发布

    @Override
    public PublishResult publish(ConnectorContext ctx, PublishPayload p) {
        if (p.categoryId() == null) {
            throw new BizException("ecom.error.pub.categoryRequired");
        }
        List<String> imageIds = new ArrayList<>();
        for (String url : p.images()) {
            imageIds.add(uploadImage(ctx, url));
        }
        PublishSku first = p.skus().get(0);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("item_name", p.title());
        body.put("description", description(p));
        body.put("original_price", first.price());
        body.put("seller_stock", List.of(Map.of("stock", p.skus().stream().mapToInt(PublishSku::qty).sum())));
        body.put("weight", new BigDecimal(ConnectorJson.firstNonBlank(p.attribute("weight"), p.extra("weight"), DEFAULT_WEIGHT)));
        if (!p.multiVariant()) {
            body.put("item_sku", first.sellerSku());
        }
        body.put("image", Map.of("image_id_list", imageIds));
        body.put("category_id", parseLong(p.categoryId()));
        List<Map<String, Object>> attrs = attributeList(ctx, p);
        if (!attrs.isEmpty()) {
            body.put("attribute_list", attrs);
        }
        Map<String, Object> brand = new LinkedHashMap<>();
        brand.put("brand_id", parseLong(ConnectorJson.firstNonBlank(p.extra("brandId"), "0")));
        brand.put("original_brand_name", p.brand() == null || p.brand().isBlank() ? "No Brand" : p.brand());
        body.put("brand", brand);
        List<Map<String, Object>> logistics = new ArrayList<>();
        for (String id : PublishSupport.values(p.shippingTemplate())) {
            logistics.add(Map.of("logistic_id", parseLong(id), "enabled", true));
        }
        if (!logistics.isEmpty()) {
            body.put("logistic_info", logistics);
        }
        body.put("condition", "NEW");
        body.put("item_status", "NORMAL");
        if (p.handlingDays() != null) {
            body.put("pre_order", Map.of("is_pre_order", p.handlingDays() > 3, "days_to_ship", p.handlingDays()));
        }
        JsonNode resp = post(ctx, ADD_ITEM, body);
        String itemId = HttpJson.text(resp, "item_id");
        if (itemId == null) {
            return PublishResult.failed("item_id missing");
        }
        Map<String, String> skuIds = new LinkedHashMap<>();
        if (p.multiVariant()) {
            try {
                skuIds.putAll(initTiers(ctx, itemId, p));
            } catch (BizException e) {
                // 规格没有建立时删除刚创建的商品，否则平台上留下一个单规格商品，重新发布又会重复创建
                deleteItem(ctx, itemId);
                throw e;
            }
        } else {
            skuIds.put(first.sellerSku(), itemId);
        }
        return PublishResult.success(itemId, null, skuIds, Map.of(), null);
    }

    private static void deleteItem(ConnectorContext ctx, String itemId) {
        try {
            post(ctx, DELETE_ITEM, Map.of("item_id", parseLong(itemId)));
        } catch (BizException e) {
            log.warn("{} item {} was created without variations and could not be deleted: {}", PLATFORM, itemId, e.getMessage());
        }
    }

    private static String description(PublishPayload p) {
        StringBuilder sb = new StringBuilder();
        for (String b : p.bullets()) {
            if (b != null && !b.isBlank()) {
                sb.append("- ").append(b.trim()).append('\n');
            }
        }
        if (p.description() != null) {
            if (!sb.isEmpty()) {
                sb.append('\n');
            }
            sb.append(p.description());
        }
        return sb.isEmpty() ? p.title() : sb.toString();
    }

    /** 属性：键为 attribute_id，值的名称按类目属性换成 value_id（找不到为自定义值 0） */
    private List<Map<String, Object>> attributeList(ConnectorContext ctx, PublishPayload p) {
        List<Map<String, Object>> out = new ArrayList<>();
        Map<String, Map<String, Long>> valueIds = new HashMap<>();
        Map<String, List<String>> units = new HashMap<>();
        boolean any = p.attributes().keySet().stream().anyMatch(k -> k.chars().allMatch(Character::isDigit));
        if (any) {
            for (JsonNode a : rawAttributes(ctx, p.categoryId())) {
                Map<String, Long> names = new HashMap<>();
                for (JsonNode v : a.path("attribute_value_list")) {
                    names.put(valueName(v).toLowerCase(Locale.ROOT), v.path("value_id").asLong(0));
                }
                List<String> unitList = new ArrayList<>();
                a.path("attribute_info").path("attribute_unit_list").forEach(u -> unitList.add(u.asString()));
                units.put(HttpJson.text(a, "attribute_id"), unitList);
                valueIds.put(HttpJson.text(a, "attribute_id"), names);
            }
        }
        p.attributes().forEach((k, v) -> {
            if (v == null || v.isBlank() || !k.chars().allMatch(Character::isDigit)) {
                return;
            }
            List<Map<String, Object>> values = new ArrayList<>();
            for (String s : PublishSupport.values(v)) {
                long id = valueIds.getOrDefault(k, Map.of()).getOrDefault(s.toLowerCase(Locale.ROOT), 0L);
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("value_id", id);
                if (id == 0) {
                    customValue(m, s, units.getOrDefault(k, List.of()));
                }
                values.add(m);
            }
            out.add(Map.of("attribute_id", Long.parseLong(k), "attribute_value_list", values));
        });
        return out;
    }

    /** 自定义值；带单位的属性把「10 kg」拆成值与单位，没有写单位时取平台的第一个单位 */
    private static void customValue(Map<String, Object> m, String value, List<String> units) {
        String name = value;
        if (!units.isEmpty()) {
            Matcher matcher = VALUE_WITH_UNIT.matcher(value.trim());
            String unit = matcher.matches() ? matcher.group(2).trim() : null;
            String matched = units.stream().filter(u -> u.equalsIgnoreCase(unit)).findFirst().orElse(null);
            if (matched != null) {
                name = matcher.group(1);
            }
            m.put("value_unit", matched != null ? matched : units.get(0));
        }
        m.put("original_value_name", name);
    }

    /** 建立规格：按变体属性名分层（最多两层），返回 model_sku → model_id */
    private Map<String, String> initTiers(ConnectorContext ctx, String itemId, PublishPayload p) {
        List<String> names = new ArrayList<>();
        for (PublishSku s : p.skus()) {
            for (String k : s.variantAttrs().keySet()) {
                if (!names.contains(k) && names.size() < 2) {
                    names.add(k);
                }
            }
        }
        if (names.isEmpty()) {
            names.add("Option");
        }
        List<List<String>> options = new ArrayList<>();
        names.forEach(n -> options.add(new ArrayList<>()));
        List<Map<String, Object>> models = new ArrayList<>();
        for (PublishSku s : p.skus()) {
            List<Integer> index = new ArrayList<>();
            for (int i = 0; i < names.size(); i++) {
                String v = s.variantAttrs().isEmpty() ? ConnectorJson.firstNonBlank(s.variantText(), s.sellerSku()) : s.variantAttrs().get(names.get(i));
                v = v == null || v.isBlank() ? "-" : v.trim();
                int idx = options.get(i).indexOf(v);
                if (idx < 0) {
                    options.get(i).add(v);
                    idx = options.get(i).size() - 1;
                }
                index.add(idx);
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("tier_index", index);
            m.put("original_price", s.price());
            m.put("model_sku", s.sellerSku());
            m.put("seller_stock", List.of(Map.of("stock", s.qty())));
            models.add(m);
        }
        List<Map<String, Object>> tiers = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            tiers.add(Map.of("variation_name", names.get(i), "variation_option_list",
                    options.get(i).stream().map(o -> Map.of("variation_option_name", o)).toList()));
        }
        pause();
        JsonNode resp = post(ctx, INIT_TIER, Map.of("item_id", Long.parseLong(itemId), "standardise_tier_variation", tiers, "model", models));
        Map<String, String> out = new LinkedHashMap<>();
        for (JsonNode m : resp.path("model")) {
            String sku = HttpJson.text(m, "model_sku");
            if (sku != null) {
                out.put(sku, HttpJson.text(m, "model_id"));
            }
        }
        return out;
    }

    private static void pause() {
        try {
            Thread.sleep(variationDelayMillis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BizException("ecom.error.connectorIoError", PLATFORM, "interrupted");
        }
    }

    private String uploadImage(ConnectorContext ctx, String url) {
        StoreCredentials c = ctx.credentials();
        String partnerId = c.require("partnerId");
        long ts = Instant.now().getEpochSecond();
        Map<String, String> q = new LinkedHashMap<>();
        q.put("partner_id", partnerId);
        q.put("timestamp", String.valueOf(ts));
        q.put("sign", ConnectorSigns.hmacSha256Hex(c.require("partnerKey"), partnerId + UPLOAD_IMAGE + ts));
        JsonNode resp = check(PublishSupport.multipart(base(ctx) + UPLOAD_IMAGE + "?" + ConnectorSigns.query(q), Map.of(), "image",
                PublishSupport.fileName(url), PublishSupport.download(url, PLATFORM), Map.of(), PLATFORM));
        String id = ConnectorJson.firstNonBlank(HttpJson.text(resp.path("image_info"), "image_id"),
                HttpJson.text(resp.path("image_info_list").path(0).path("image_info"), "image_id"));
        if (id == null) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, "image_id missing");
        }
        // 图片 ID 是十六进制字符串，不是数字
        return id;
    }

    // ---------------------------------------------------------------- 下架与改价

    @Override
    public void offline(ConnectorContext ctx, PublishPayload payload, List<ListingRef> refs) {
        List<Map<String, Object>> items = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (ListingRef r : refs) {
            String id = r.productId();
            if (id != null && seen.add(id)) {
                items.add(Map.of("item_id", parseLong(id), "unlist", true));
            }
        }
        for (int i = 0; i < items.size(); i += BATCH) {
            JsonNode resp = post(ctx, UNLIST, Map.of("item_list", items.subList(i, Math.min(items.size(), i + BATCH))));
            for (JsonNode f : resp.path("failure_list")) {
                throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(f.toString()));
            }
        }
    }

    @Override
    public List<PriceResult> updatePrices(ConnectorContext ctx, List<PriceUpdate> updates) {
        Map<String, List<PriceUpdate>> byItem = new LinkedHashMap<>();
        List<PriceResult> out = new ArrayList<>();
        for (PriceUpdate u : updates) {
            if (u.ref().productId() == null) {
                out.add(PriceResult.fail(u.sellerSku(), "item_id missing"));
            } else {
                byItem.computeIfAbsent(u.ref().productId(), k -> new ArrayList<>()).add(u);
            }
        }
        byItem.forEach((itemId, all) -> {
            for (int i = 0; i < all.size(); i += BATCH) {
                updateItemPrices(ctx, itemId, all.subList(i, Math.min(all.size(), i + BATCH)), out);
            }
        });
        return out;
    }

    private static void updateItemPrices(ConnectorContext ctx, String itemId, List<PriceUpdate> list, List<PriceResult> out) {
        try {
            List<Map<String, Object>> prices = new ArrayList<>();
            for (PriceUpdate u : list) {
                String model = u.ref().variantId();
                prices.add(Map.of("model_id", model == null ? 0L : parseLong(model), "original_price", u.price()));
            }
            JsonNode resp = post(ctx, UPDATE_PRICE, Map.of("item_id", parseLong(itemId), "price_list", prices));
            Map<String, String> failed = new HashMap<>();
            for (JsonNode f : resp.path("failure_list")) {
                failed.put(HttpJson.text(f, "model_id"), HttpJson.text(f, "failed_reason"));
            }
            for (PriceUpdate u : list) {
                String model = u.ref().variantId() == null ? "0" : u.ref().variantId();
                out.add(failed.containsKey(model) ? PriceResult.fail(u.sellerSku(), failed.get(model)) : PriceResult.ok(u.sellerSku()));
            }
        } catch (BizException e) {
            list.forEach(u -> out.add(PriceResult.fail(u.sellerSku(), e.getMessage())));
        }
    }

    // ---------------------------------------------------------------- HTTP

    private static String base(ConnectorContext ctx) {
        return PublishSupport.baseUrl(ctx, PRODUCTION, SANDBOX);
    }

    private static String commonQuery(StoreCredentials c, String path) {
        String partnerId = c.require("partnerId");
        String token = c.require("accessToken");
        String shopId = c.require("shopId");
        long ts = Instant.now().getEpochSecond();
        Map<String, String> q = new LinkedHashMap<>();
        q.put("partner_id", partnerId);
        q.put("timestamp", String.valueOf(ts));
        q.put("access_token", token);
        q.put("shop_id", shopId);
        q.put("sign", ConnectorSigns.hmacSha256Hex(c.require("partnerKey"), partnerId + path + ts + token + shopId));
        return ConnectorSigns.query(q);
    }

    private static JsonNode get(ConnectorContext ctx, String path, String query) {
        String url = base(ctx) + path + "?" + commonQuery(ctx.credentials(), path) + (query == null || query.isEmpty() ? "" : "&" + query);
        return check(HttpJson.get(url, Map.of(), PLATFORM));
    }

    private static JsonNode post(ConnectorContext ctx, String path, Object body) {
        return check(HttpJson.postJson(base(ctx) + path + "?" + commonQuery(ctx.credentials(), path), Map.of(), body, PLATFORM));
    }

    private static JsonNode check(JsonNode resp) {
        String error = HttpJson.text(resp, "error");
        if (error != null && !error.isBlank()) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(error + ": " + HttpJson.text(resp, "message")));
        }
        return resp.path("response");
    }

    private static long parseLong(String s) {
        try {
            return Long.parseLong(s.trim());
        } catch (NumberFormatException e) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, "invalid id: " + s);
        }
    }
}
