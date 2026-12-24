package com.lemon.erp.modules.ecom.publish.connector;

import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.modules.ecom.connector.ConnectorContext;
import com.lemon.erp.modules.ecom.connector.ConnectorJson;
import com.lemon.erp.modules.ecom.connector.HttpJson;
import com.lemon.erp.modules.ecom.connector.TemuApi;
import com.lemon.erp.modules.ecom.model.EcomPlatform;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.math.RoundingMode;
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
 * Temu 开放平台的刊登与改价（本土店铺，协议见 {@link TemuApi}）：
 * <ul>
 *   <li>类目：bg.local.goods.cats.get（parentCatId，0 为顶级；leaf 为叶子）；属性：bg.local.goods.template.get（goodsProperties 为商品属性，
 *       goodsSpecProperties 为平台预设规格，userInputParentSpecList 为可以自定义值的规格）。属性键为 refPid</li>
 *   <li>图片：bg.local.goods.image.upload（按图片地址上传到 Temu 图片空间）</li>
 *   <li>发布：bg.local.goods.add。规格按「规格名 = 值」换成规格 ID：预设规格取模板中的 specId（同时写入 goodsProperties），
 *       自定义规格由 bg.local.goods.spec.id.get 生成；Temu 要求每个 SKU 至少一个规格，没有变体的商品用「1 PC」。发布后平台审核、核价</li>
 *   <li>改价：bg.local.goods.priceorder.change.sku.price（申报价，生成调价单，只对白名单店铺开放）；
 *       下架：bg.local.goods.sale.status.set（onsale = 0）</li>
 * </ul>
 * 包装重量、尺寸取属性或其他参数 gross_weight（kg）、package_length / width / height（cm），美国站换算为磅、英寸，其他站点为克、厘米。
 * 价格为申报价，日元、韩元、捷克克朗、匈牙利福林为整数。
 * <p>
 * 按官方文档实现，尚未用真实店铺联调。需要真实账号核对：有父子关系的属性（showType = 1）按父属性取值必填，这里只列为选填；
 * 跨境半托管店铺的商品接口不同，全托管店铺不能刊登。
 */
@Component
public class TemuPublishConnector implements PublishConnector {

    static final String PLATFORM = TemuApi.PLATFORM;
    private static final Set<String> INTEGER_PRICE = Set.of("JPY", "KRW", "CZK", "HUF");
    /** 没有变体时使用的规格：优先选这些规格名 */
    private static final List<String> SINGLE_SPECS = List.of("quantity", "style", "model");
    private static final String SINGLE_VALUE = "1 PC";
    private static final BigDecimal KG_TO_LB = new BigDecimal("2.2046226");
    private static final BigDecimal CM_PER_INCH = new BigDecimal("2.54");

    @Override
    public EcomPlatform platform() {
        return EcomPlatform.TEMU;
    }

    @Override
    public Set<PublishCapability> capabilities() {
        return EnumSet.of(PublishCapability.CATEGORIES, PublishCapability.ATTRIBUTES, PublishCapability.PUBLISH, PublishCapability.OFFLINE,
                PublishCapability.PRICE);
    }

    @Override
    public String note() {
        return "ecom.text.pub.note.temu";
    }

    // ---------------------------------------------------------------- 类目与属性

    @Override
    public List<PlatformCategory> categories(ConnectorContext ctx, String parentId, String keyword) {
        String parent = parentId == null || parentId.isBlank() ? "0" : parentId;
        JsonNode result = TemuApi.call(ctx, "bg.local.goods.cats.get", Map.of("parentCatId", Long.parseLong(parent)));
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim().toLowerCase(Locale.ROOT);
        List<PlatformCategory> out = new ArrayList<>();
        for (JsonNode c : result.path("goodsCatsList")) {
            String name = String.valueOf(HttpJson.text(c, "catName"));
            // availableStatus：0 可用，1 不可用
            if (c.path("availableStatus").asInt(0) == 0 && (kw == null || name.toLowerCase(Locale.ROOT).contains(kw))) {
                out.add(new PlatformCategory(HttpJson.text(c, "catId"), name, "0".equals(parent) ? null : parent, c.path("leaf").asBoolean(false), null));
            }
        }
        return out;
    }

    @Override
    public List<PlatformAttribute> attributes(ConnectorContext ctx, String categoryId) {
        List<PlatformAttribute> req = new ArrayList<>();
        List<PlatformAttribute> opt = new ArrayList<>();
        for (JsonNode a : template(ctx, Long.parseLong(categoryId.trim())).path("templateInfo").path("goodsProperties")) {
            if (a.path("isSale").asBoolean(false)) {
                continue;
            }
            List<String> options = new ArrayList<>();
            for (JsonNode v : a.path("values")) {
                options.add(HttpJson.text(v, "value"));
            }
            boolean required = a.path("required").asBoolean(false) && a.path("showType").asInt(0) == 0;
            boolean multi = a.path("chooseMaxNum").asInt(1) > 1;
            PlatformAttribute pa = new PlatformAttribute(HttpJson.text(a, "refPid"), HttpJson.text(a, "name"), required,
                    options.isEmpty() ? PlatformAttribute.TEXT : multi ? PlatformAttribute.MULTI : PlatformAttribute.SELECT, options, null);
            (required ? req : opt).add(pa);
        }
        req.addAll(opt);
        return req;
    }

    private static JsonNode template(ConnectorContext ctx, long catId) {
        return TemuApi.call(ctx, "bg.local.goods.template.get", Map.of("catId", catId));
    }

    // ---------------------------------------------------------------- 发布

    @Override
    public PublishResult publish(ConnectorContext ctx, PublishPayload p) {
        if (p.categoryId() == null) {
            throw new BizException("ecom.error.pub.categoryRequired");
        }
        long catId = Long.parseLong(p.categoryId().trim());
        JsonNode template = template(ctx, catId);
        List<Map<String, Object>> properties = properties(template, p);
        Specs specs = new Specs(ctx, catId, template, properties);
        List<List<Object>> specIds = p.skus().stream().map(s -> specs.ids(s.variantAttrs())).toList();
        List<String> images = new ArrayList<>();
        for (String url : p.images()) {
            String uploaded = HttpJson.text(TemuApi.call(ctx, "bg.local.goods.image.upload", Map.of("fileUrl", url)), "url");
            if (uploaded == null) {
                throw new BizException("ecom.error.connectorCallFailed", PLATFORM, "bg.local.goods.image.upload: url missing");
            }
            images.add(uploaded);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        Map<String, Object> basic = new LinkedHashMap<>();
        basic.put("goodsName", PublishSupport.cut(p.title(), 500));
        basic.put("catId", catId);
        basic.put("outGoodsSn", p.multiVariant() ? p.parentSku() : p.skus().get(0).sellerSku());
        if (p.extra("importDesignation") != null) {
            basic.put("importDesignation", p.extra("importDesignation"));
        }
        basic.put("goodsGallery", Map.of("goodsCarouselImage", images));
        body.put("goodsBasic", basic);
        if (p.description() != null && !p.description().isBlank()) {
            body.put("goodsDesc", p.description());
        }
        if (!p.bullets().isEmpty()) {
            body.put("bulletPoints", p.bullets());
        }
        body.put("goodsProperty", Map.of("goodsProperties", properties));
        Map<String, Object> promise = new LinkedHashMap<>();
        if (p.shippingTemplate() != null) {
            promise.put("costTemplateId", p.shippingTemplate());
        }
        promise.put("fulfillmentType", 1);
        promise.put("shipmentLimitDay", p.handlingDays() == null ? 2 : p.handlingDays());
        body.put("goodsServicePromise", promise);
        List<Map<String, Object>> skus = new ArrayList<>();
        for (int i = 0; i < p.skus().size(); i++) {
            PublishSku s = p.skus().get(i);
            Map<String, Object> sku = new LinkedHashMap<>();
            sku.put("outSkuSn", s.sellerSku());
            // listPriceType 1：不提供建议零售价
            sku.put("price", Map.of("listPriceType", 1, "basePrice", price(s.price(), p.currency())));
            sku.put("quantity", s.qty());
            sku.put("specIdList", specIds.get(i));
            sku.put("images", images);
            sku.putAll(packageInfo(ctx, p));
            skus.add(sku);
        }
        body.put("skuList", skus);
        JsonNode result = TemuApi.call(ctx, "bg.local.goods.add", body);
        String goodsId = HttpJson.text(result, "goodsId");
        if (goodsId == null) {
            return PublishResult.failed(HttpJson.abbreviate(result.toString()));
        }
        Map<String, String> skuIds = new LinkedHashMap<>();
        for (JsonNode s : result.path("skuInfoList")) {
            skuIds.put(HttpJson.text(s, "outSkuSn"), HttpJson.text(s, "skuId"));
        }
        List<String> warnings = new ArrayList<>();
        result.path("warnings").forEach(w -> warnings.add(String.valueOf(HttpJson.text(w, "message"))));
        return PublishResult.success(goodsId, null, skuIds, Map.of(), warnings.isEmpty() ? null : HttpJson.abbreviate(String.join("; ", warnings)));
    }

    /** 商品属性：按模板补上 templatePid、refPid 与属性值 ID（vid），不在可选值中的按自定义文字提交 */
    private static List<Map<String, Object>> properties(JsonNode template, PublishPayload p) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (JsonNode a : template.path("templateInfo").path("goodsProperties")) {
            String value = p.attribute(String.valueOf(HttpJson.text(a, "refPid")));
            if (value == null || a.path("isSale").asBoolean(false)) {
                continue;
            }
            boolean multi = a.path("chooseMaxNum").asInt(1) > 1;
            for (String text : multi ? PublishSupport.values(value) : List.of(value)) {
                out.add(property(a, text));
            }
        }
        return out;
    }

    private static Map<String, Object> property(JsonNode a, String text) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (String f : List.of("pid", "templatePid", "refPid")) {
            if (a.hasNonNull(f)) {
                m.put(f, a.path(f).asLong());
            }
        }
        JsonNode v = value(a, text);
        if (v != null) {
            m.put("vid", v.path("vid").asLong());
        }
        m.put("value", text);
        return m;
    }

    private static JsonNode value(JsonNode property, String text) {
        for (JsonNode v : property.path("values")) {
            if (text.equalsIgnoreCase(HttpJson.text(v, "value"))) {
                return v;
            }
        }
        return null;
    }

    /** 规格名、值 → 规格 ID；同一个值只查一次 */
    private static final class Specs {
        private final ConnectorContext ctx;
        private final long catId;
        private final JsonNode template;
        private final List<Map<String, Object>> properties;
        private final Map<String, Object> ids = new HashMap<>();

        Specs(ConnectorContext ctx, long catId, JsonNode template, List<Map<String, Object>> properties) {
            this.ctx = ctx;
            this.catId = catId;
            this.template = template;
            this.properties = properties;
        }

        List<Object> ids(Map<String, String> variantAttrs) {
            Map<String, String> attrs = variantAttrs.isEmpty() ? Map.of(singleSpec(), SINGLE_VALUE) : variantAttrs;
            List<Object> out = new ArrayList<>();
            attrs.forEach((name, text) -> out.add(ids.computeIfAbsent(name + "=" + text, k -> id(name, text))));
            return out;
        }

        private Object id(String name, String text) {
            for (JsonNode spec : template.path("templateInfo").path("goodsSpecProperties")) {
                JsonNode v = name.equalsIgnoreCase(HttpJson.text(spec, "name")) ? value(spec, text) : null;
                if (v != null && v.hasNonNull("specId")) {
                    // 预设规格同时是商品的销售属性
                    Map<String, Object> m = property(spec, text);
                    m.put("parentSpecId", spec.path("parentSpecId").asLong());
                    m.put("specId", v.path("specId").asLong());
                    properties.add(m);
                    return v.path("specId").asLong();
                }
            }
            List<String> names = new ArrayList<>();
            for (JsonNode parent : template.path("userInputParentSpecList")) {
                names.add(HttpJson.text(parent, "parentSpecName"));
                if (name.equalsIgnoreCase(HttpJson.text(parent, "parentSpecName"))) {
                    return TemuApi.call(ctx, "bg.local.goods.spec.id.get", Map.of("catId", catId,
                            "parentSpecId", parent.path("parentSpecId").asLong(), "childSpecName", text)).path("specId").asLong();
                }
            }
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(
                    "variation not supported by the category: " + name + " = " + text + ", available: " + names));
        }

        private String singleSpec() {
            List<String> names = new ArrayList<>();
            template.path("userInputParentSpecList").forEach(s -> names.add(String.valueOf(HttpJson.text(s, "parentSpecName"))));
            for (String prefer : SINGLE_SPECS) {
                for (String n : names) {
                    if (prefer.equalsIgnoreCase(n)) {
                        return n;
                    }
                }
            }
            return names.isEmpty() ? SINGLE_SPECS.get(0) : names.get(0);
        }
    }

    private static Map<String, Object> packageInfo(ConnectorContext ctx, PublishPayload p) {
        boolean us = "US".equalsIgnoreCase(ConnectorJson.firstNonBlank(ctx.credentials().get("region"), "US"));
        BigDecimal kg = new BigDecimal(ConnectorJson.firstNonBlank(p.attribute("gross_weight"), p.extra("weight"), "0.5"));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("weight", measure(us ? kg.multiply(KG_TO_LB) : kg.movePointRight(3)));
        m.put("weightUnit", us ? "lb" : "g");
        for (String side : List.of("length", "width", "height")) {
            BigDecimal cm = new BigDecimal(ConnectorJson.firstNonBlank(p.attribute("package_" + side), "10"));
            m.put(side, measure(us ? cm.divide(CM_PER_INCH, 4, RoundingMode.HALF_UP) : cm));
        }
        m.put("volumeUnit", us ? "in" : "cm");
        return m;
    }

    /** 重量、尺寸保留一位小数，向上取整，最小 0.1 */
    private static String measure(BigDecimal v) {
        return v.setScale(1, RoundingMode.CEILING).max(new BigDecimal("0.1")).toPlainString();
    }

    private static Map<String, Object> price(BigDecimal price, String currency) {
        String c = currency == null ? "USD" : currency.trim().toUpperCase(Locale.ROOT);
        return Map.of("amount", price.setScale(INTEGER_PRICE.contains(c) ? 0 : 2, RoundingMode.HALF_UP).toPlainString(), "currency", c);
    }

    // ---------------------------------------------------------------- 下架与改价

    @Override
    public void offline(ConnectorContext ctx, PublishPayload payload, List<ListingRef> refs) {
        for (String id : refs.stream().map(ListingRef::productId).filter(id -> id != null && !id.isBlank()).distinct().toList()) {
            JsonNode result = TemuApi.call(ctx, "bg.local.goods.sale.status.set", Map.of("goodsId", Long.parseLong(id), "onsale", 0, "operationType", 1));
            if (!result.path("success").asBoolean(true)) {
                throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(id + " " + result));
            }
        }
    }

    @Override
    public List<PriceResult> updatePrices(ConnectorContext ctx, List<PriceUpdate> updates) {
        Map<String, List<PriceUpdate>> byGoods = new LinkedHashMap<>();
        List<PriceResult> out = new ArrayList<>();
        for (PriceUpdate u : updates) {
            if (u.ref().parentItemId() == null || u.ref().platformItemId() == null) {
                out.add(PriceResult.fail(u.sellerSku(), "goodsId / skuId missing"));
            } else {
                byGoods.computeIfAbsent(u.ref().parentItemId(), k -> new ArrayList<>()).add(u);
            }
        }
        byGoods.forEach((goodsId, list) -> {
            try {
                List<Map<String, Object>> skus = list.stream().map(u -> Map.<String, Object>of("skuId", Long.parseLong(u.ref().platformItemId()),
                        "newSupplierPrice", price(u.price(), u.currency()))).toList();
                JsonNode result = TemuApi.call(ctx, "bg.local.goods.priceorder.change.sku.price", Map.of("goodsId", Long.parseLong(goodsId),
                        "changeSkuPriceDTOList", List.of(Map.of("skuChangePriceBaseDTOList", skus))));
                Set<String> failed = new HashSet<>();
                result.path("failedSkuList").forEach(id -> failed.add(id.asString()));
                JsonNode reasons = result.path("failedSkuReasonMap");
                list.forEach(u -> {
                    String skuId = u.ref().platformItemId();
                    out.add(failed.contains(skuId)
                            ? PriceResult.fail(u.sellerSku(), ConnectorJson.firstNonBlank(HttpJson.text(reasons, skuId), "price change rejected"))
                            : PriceResult.ok(u.sellerSku()));
                });
            } catch (BizException | NumberFormatException e) {
                list.forEach(u -> out.add(PriceResult.fail(u.sellerSku(), e.getMessage())));
            }
        });
        return out;
    }
}
