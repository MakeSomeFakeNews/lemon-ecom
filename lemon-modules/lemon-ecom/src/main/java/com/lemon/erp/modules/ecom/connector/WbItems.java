package com.lemon.erp.modules.ecom.connector;

import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Currency;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Wildberries 商品编码与价格的换算（订单、在线商品、刊登、评价、结算共用同一套规则，才能对应到同一个在线商品）。
 * <p>
 * 一张商品卡片（nmID）有一个卖家货号 vendorCode（article），卡片下可以有多个尺码，每个尺码有自己的 chrtID 和条码。
 * 货号在尺码之间相同，因此平台 SKU 规定为：没有尺码的商品 = 货号；有尺码的 = 「货号-尺码」（techSize）。
 * platformItemId = chrtID，parentItemId = nmID，回传库存按 chrtID
 */
public final class WbItems {

    /** 平台 SKU 的最大长度（ecom_listing.seller_sku） */
    private static final int SKU_MAX = 64;
    static final int BATCH = 1000;
    /** 没有尺码的商品：0；创建卡片时没有传尺码由平台自动填 A */
    private static final Set<String> NO_SIZE = Set.of("", "0", "A");

    private WbItems() {
    }

    /** 有实际意义的尺码，没有尺码时为 null */
    public static String size(String techSize) {
        String s = techSize == null ? "" : techSize.trim();
        return NO_SIZE.contains(s.toUpperCase(Locale.ROOT)) ? null : s;
    }

    /** 平台 SKU：货号，有尺码时为「货号-尺码」 */
    public static String sku(String vendorCode, String techSize) {
        if (vendorCode == null || vendorCode.isBlank()) {
            return null;
        }
        String code = vendorCode.trim();
        String size = size(techSize);
        String suffix = size == null ? "" : "-" + size;
        int room = Math.max(0, SKU_MAX - suffix.length());
        return (code.length() <= room ? code : code.substring(0, room)) + suffix;
    }

    /**
     * 一个尺码的当前价格
     *
     * @param price      折扣前价格（整数）
     * @param discounted 卖家折扣后的价格
     * @param discount   卖家折扣（%）
     * @param sizePrice  该商品可以按尺码分别定价
     */
    public record Price(long nmId, long chrtId, String vendorCode, String techSize, BigDecimal price, BigDecimal discounted, int discount,
                        String currency, boolean sizePrice) {
    }

    /** 按 nmID 批量查询尺码与价格（每次最多 1000 个），返回 chrtID → 价格；已删除的商品不在结果中 */
    public static Map<Long, Price> prices(WbApi api, Collection<Long> nmIds) {
        Map<Long, Price> out = new HashMap<>();
        List<Long> ids = List.copyOf(Set.copyOf(nmIds));
        for (int i = 0; i < ids.size(); i += BATCH) {
            JsonNode data = api.post(WbApi.Host.PRICES, "/api/v2/list/goods/filter", WbApi.Limit.PRICES,
                    Map.of("nmList", ids.subList(i, Math.min(ids.size(), i + BATCH)))).path("data");
            collect(data, out);
        }
        return out;
    }

    /** 全部商品的尺码与价格 */
    static Map<Long, Price> allPrices(WbApi api, int maxPages) {
        Map<Long, Price> out = new LinkedHashMap<>();
        for (int page = 0; page < maxPages; page++) {
            JsonNode data = api.get(WbApi.Host.PRICES, "/api/v2/list/goods/filter?limit=" + BATCH + "&offset=" + page * BATCH, WbApi.Limit.PRICES)
                    .path("data");
            int n = data.path("listGoods").size();
            collect(data, out);
            if (n < BATCH) {
                return out;
            }
        }
        ConnectorJson.warnPageLimit(WbApi.PLATFORM, "prices", maxPages);
        return out;
    }

    private static void collect(JsonNode data, Map<Long, Price> out) {
        for (JsonNode g : data.path("listGoods")) {
            for (JsonNode s : g.path("sizes")) {
                long chrt = s.path("sizeID").asLong();
                out.put(chrt, new Price(g.path("nmID").asLong(), chrt, ConnectorJson.str(g, "vendorCode"), ConnectorJson.str(s, "techSizeName"),
                        ConnectorJson.decimal(s, "price"), ConnectorJson.decimal(s, "discountedPrice"), g.path("discount").asInt(0),
                        ConnectorJson.str(g, "currencyIsoCode4217"), g.path("editableSizePrice").asBoolean(false)));
            }
        }
    }

    /** ISO 4217 数字代码（643）→ 字母代码（RUB），不认识的为 null */
    static String currency(JsonNode numeric) {
        int code = numeric == null ? 0 : numeric.asInt(0);
        // 同一个数字代码可能对应已停用的旧币种，现行的在前面
        List<String> found = new ArrayList<>();
        for (Currency c : Currency.getAvailableCurrencies()) {
            if (code > 0 && c.getNumericCode() == code) {
                found.add(c.getCurrencyCode());
            }
        }
        for (String known : List.of("RUB", "BYN", "KZT", "KGS", "AMD", "UZS", "CNY", "TRY", "AED", "GEL", "TJS", "USD", "EUR")) {
            if (found.contains(known)) {
                return known;
            }
        }
        return found.isEmpty() ? null : found.get(0);
    }

    /** 接口中乘以 100 的金额 → 元 */
    static BigDecimal cents(JsonNode node, String field) {
        BigDecimal v = ConnectorJson.decimal(node, field);
        return v == null ? null : v.movePointLeft(2).setScale(2, RoundingMode.HALF_UP);
    }

    public static String url(String nmId) {
        return nmId == null ? null : "https://www.wildberries.ru/catalog/" + nmId + "/detail.aspx";
    }
}
