package com.lemon.erp.modules.ecom.publish.connector;

import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.modules.ecom.connector.ConnectorContext;
import com.lemon.erp.modules.ecom.connector.ConnectorJson;
import com.lemon.erp.modules.ecom.connector.HttpJson;
import com.lemon.erp.modules.ecom.connector.ShopifyGraphql;
import com.lemon.erp.modules.ecom.model.EcomPlatform;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Shopify Admin GraphQL API（版本与调用见 {@link ShopifyGraphql}）的刊登与改价。Shopify 没有平台类目（商品类型、标签在属性中填写 productType、tags）：
 * <ul>
 *   <li>发布：productSet（synchronous = true，一次带上选项 productOptions、变体 variants（价格、条码、inventoryItem.sku、
 *       有默认地点 locationId 时带 inventoryQuantities）与图片 files），相当于 productCreate + productVariantsBulkCreate，返回商品 ID 与变体 ID。
 *       已发布过（有平台商品 ID）的带 identifier 更新原商品，不会重复创建</li>
 *   <li>上架到在线商店：API 创建的商品默认没有发布到任何销售渠道，新建后用 publishablePublish 发布到 Online Store；
 *       应用没有 read_publications / write_publications 权限或店铺没有在线商店时商品仍算创建成功，原因写入发布日志</li>
 *   <li>改价：productVariantsBulkUpdate（按商品分组，变体 ID 取在线商品的平台商品 ID / 附加信息 variantId）</li>
 *   <li>下架：productUpdate 把商品状态改为 DRAFT（从销售渠道下架，不删除）</li>
 * </ul>
 * 授权复用店铺的渠道授权（权限需含 write_products、write_inventory、read_publications、write_publications）。
 * <p>
 * 说明：按 Shopify 开发者文档实现，尚未用真实商店联调。需要真实账号联调确认：
 * <ul>
 *   <li>重新发布时 productSet 以提交的内容整体覆盖变体与图片：在 Shopify 后台另外添加的变体会被删除</li>
 *   <li>图片 originalSource 必须是 Shopify 能访问的公网地址，图片处理是异步的</li>
 * </ul>
 */
@Component
public class ShopifyPublishConnector implements PublishConnector {

    static final String ONLINE_STORE = "Online Store";
    static final String DEFAULT_OPTION = "Title";
    static final String DEFAULT_VALUE = "Default Title";

    static final String PRODUCT_SET = """
            mutation productSet($input: ProductSetInput!, $synchronous: Boolean!, $identifier: ProductSetIdentifiers) {
              productSet(synchronous: $synchronous, input: $input, identifier: $identifier) {
                product { id handle onlineStoreUrl variants(first: 100) { nodes { id sku inventoryItem { id } } } }
                userErrors { field message }
              }
            }""";
    static final String VARIANTS_UPDATE = """
            mutation productVariantsBulkUpdate($productId: ID!, $variants: [ProductVariantsBulkInput!]!) {
              productVariantsBulkUpdate(productId: $productId, variants: $variants) {
                productVariants { id price }
                userErrors { field message }
              }
            }""";
    static final String PRODUCT_UPDATE = """
            mutation productUpdate($product: ProductUpdateInput!) {
              productUpdate(product: $product) { product { id status } userErrors { field message } }
            }""";

    static final String PUBLICATIONS = """
            query publications { publications(first: 50, catalogType: APP) { nodes { id name } } }""";
    static final String PUBLISH = """
            mutation publishablePublish($id: ID!, $input: [PublicationInput!]!) {
              publishablePublish(id: $id, input: $input) { userErrors { field message } }
            }""";

    @Override
    public EcomPlatform platform() {
        return EcomPlatform.SHOPIFY;
    }

    @Override
    public Set<PublishCapability> capabilities() {
        return EnumSet.of(PublishCapability.PUBLISH, PublishCapability.OFFLINE, PublishCapability.PRICE);
    }

    @Override
    public int minImages() {
        return 0;
    }

    @Override
    public String note() {
        return "ecom.text.pub.note.shopify";
    }

    @Override
    public PublishResult publish(ConnectorContext ctx, PublishPayload p) {
        List<String> optionNames = new ArrayList<>();
        for (PublishSku s : p.skus()) {
            s.variantAttrs().keySet().forEach(k -> {
                if (!optionNames.contains(k) && optionNames.size() < 3) {
                    optionNames.add(k);
                }
            });
        }
        boolean single = !p.multiVariant() || optionNames.isEmpty() && p.skus().size() == 1;
        if (p.multiVariant() && optionNames.isEmpty()) {
            optionNames.add("Option");
        }
        if (single) {
            optionNames.clear();
            optionNames.add(DEFAULT_OPTION);
        }
        Map<String, List<String>> optionValues = new LinkedHashMap<>();
        optionNames.forEach(n -> optionValues.put(n, new ArrayList<>()));
        String location = ConnectorJson.firstNonBlank(p.extra("locationId"), ctx.credentials().get("locationId"));
        List<Map<String, Object>> variants = new ArrayList<>();
        for (PublishSku s : p.skus()) {
            List<Map<String, Object>> values = new ArrayList<>();
            for (String n : optionNames) {
                String v = single ? DEFAULT_VALUE : s.variantAttrs().isEmpty() ? ConnectorJson.firstNonBlank(s.variantText(), s.sellerSku())
                        : ConnectorJson.firstNonBlank(s.variantAttrs().get(n), "-");
                if (!optionValues.get(n).contains(v)) {
                    optionValues.get(n).add(v);
                }
                values.add(Map.of("optionName", n, "name", v));
            }
            Map<String, Object> variant = new LinkedHashMap<>();
            if (p.platformItemId() != null && s.platformSkuId() != null) {
                variant.put("id", ShopifyGraphql.gid("ProductVariant", s.platformSkuId()));
            }
            variant.put("optionValues", values);
            variant.put("price", PublishSupport.money(s.price()));
            variant.put("inventoryItem", Map.of("sku", s.sellerSku(), "tracked", true));
            if (s.barcode() != null && !s.barcode().isBlank()) {
                variant.put("barcode", s.barcode().trim());
            }
            if (location != null) {
                variant.put("inventoryQuantities", List.of(Map.of("locationId", ShopifyGraphql.gid("Location", location), "name", "available", "quantity", s.qty())));
            }
            variants.add(variant);
        }
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("title", p.title());
        input.put("descriptionHtml", TikTokPublishConnector.html(p));
        if (p.brand() != null && !p.brand().isBlank()) {
            input.put("vendor", p.brand());
        }
        String productType = ConnectorJson.firstNonBlank(p.attribute("productType"), p.categoryId());
        if (productType != null) {
            input.put("productType", productType);
        }
        if (p.attribute("tags") != null) {
            input.put("tags", PublishSupport.values(p.attribute("tags")));
        }
        input.put("status", "ACTIVE");
        input.put("productOptions", optionValues.entrySet().stream()
                .map(e -> Map.of("name", e.getKey(), "values", e.getValue().stream().map(v -> Map.of("name", v)).toList())).toList());
        input.put("variants", variants);
        if (!p.images().isEmpty()) {
            input.put("files", p.images().stream().map(u -> Map.of("originalSource", u, "contentType", "IMAGE")).toList());
        }
        Map<String, Object> vars = new LinkedHashMap<>();
        vars.put("input", input);
        vars.put("synchronous", true);
        if (p.platformItemId() != null) {
            vars.put("identifier", Map.of("id", ShopifyGraphql.gid("Product", p.platformItemId())));
        }
        JsonNode payload = call(ctx, PRODUCT_SET, vars).path("productSet");
        JsonNode product = payload.path("product");
        String productId = ShopifyGraphql.numericId(HttpJson.text(product, "id"));
        if (productId == null) {
            return PublishResult.failed("product id missing");
        }
        Map<String, String> skuIds = new LinkedHashMap<>();
        Map<String, Map<String, String>> extra = new LinkedHashMap<>();
        for (JsonNode v : product.path("variants").path("nodes")) {
            String sku = HttpJson.text(v, "sku");
            String variantId = ShopifyGraphql.numericId(HttpJson.text(v, "id"));
            if (sku != null) {
                skuIds.put(sku, variantId);
                Map<String, String> e = new LinkedHashMap<>();
                e.put("variantId", variantId);
                String inventoryItem = ShopifyGraphql.numericId(HttpJson.text(v.path("inventoryItem"), "id"));
                if (inventoryItem != null) {
                    e.put("inventoryItemId", inventoryItem);
                }
                extra.put(sku, e);
            }
        }
        String notPublished = p.platformItemId() == null ? publishToOnlineStore(ctx, productId) : null;
        return PublishResult.success(productId, HttpJson.text(product, "onlineStoreUrl"), skuIds, extra, notPublished);
    }

    /** 发布到 Online Store 渠道；商品已创建，发布失败不影响结果，返回原因（写入发布日志），成功为 null */
    private static String publishToOnlineStore(ConnectorContext ctx, String productId) {
        try {
            for (JsonNode n : call(ctx, PUBLICATIONS, Map.of()).path("publications").path("nodes")) {
                if (ONLINE_STORE.equalsIgnoreCase(HttpJson.text(n, "name"))) {
                    call(ctx, PUBLISH, Map.of("id", ShopifyGraphql.gid("Product", productId),
                            "input", List.of(Map.of("publicationId", HttpJson.text(n, "id")))));
                    return null;
                }
            }
            return "product created, but the store has no Online Store sales channel";
        } catch (BizException e) {
            return "product created, but not published to the Online Store: " + e.getMessage();
        }
    }

    @Override
    public void offline(ConnectorContext ctx, PublishPayload payload, List<ListingRef> refs) {
        List<String> ids = refs.stream().map(ListingRef::productId).filter(id -> id != null && !id.isBlank()).distinct().toList();
        for (String id : ids) {
            call(ctx, PRODUCT_UPDATE, Map.of("product", Map.of("id", ShopifyGraphql.gid("Product", id), "status", "DRAFT"))).path("productUpdate");
        }
    }

    @Override
    public List<PriceResult> updatePrices(ConnectorContext ctx, List<PriceUpdate> updates) {
        Map<String, List<PriceUpdate>> byProduct = new LinkedHashMap<>();
        List<PriceResult> out = new ArrayList<>();
        for (PriceUpdate u : updates) {
            if (u.ref().parentItemId() == null || variantId(u.ref()) == null) {
                out.add(PriceResult.fail(u.sellerSku(), "product / variant id missing"));
            } else {
                byProduct.computeIfAbsent(u.ref().parentItemId(), k -> new ArrayList<>()).add(u);
            }
        }
        byProduct.forEach((productId, list) -> {
            try {
                List<Map<String, Object>> variants = list.stream()
                        .map(u -> Map.<String, Object>of("id", ShopifyGraphql.gid("ProductVariant", variantId(u.ref())), "price", PublishSupport.money(u.price()))).toList();
                call(ctx, VARIANTS_UPDATE, Map.of("productId", ShopifyGraphql.gid("Product", productId), "variants", variants));
                list.forEach(u -> out.add(PriceResult.ok(u.sellerSku())));
            } catch (BizException e) {
                list.forEach(u -> out.add(PriceResult.fail(u.sellerSku(), e.getMessage())));
            }
        });
        return out;
    }

    private static String variantId(ListingRef ref) {
        return ConnectorJson.firstNonBlank(ref.extra("variantId"), ref.platformItemId());
    }

    // ---------------------------------------------------------------- 调用

    /** 调用 GraphQL：errors 或任一变更的 userErrors 不为空时抛出异常，返回 data */
    private static JsonNode call(ConnectorContext ctx, String query, Map<String, Object> variables) {
        JsonNode data = ShopifyGraphql.call(ctx, query, variables);
        data.properties().forEach(e -> ShopifyGraphql.checkUserErrors(e.getValue()));
        return data;
    }
}
