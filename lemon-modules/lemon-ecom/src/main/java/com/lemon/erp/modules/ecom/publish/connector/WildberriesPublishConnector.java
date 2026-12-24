package com.lemon.erp.modules.ecom.publish.connector;

import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.i18n.Messages;
import com.lemon.erp.modules.ecom.connector.ConnectorContext;
import com.lemon.erp.modules.ecom.connector.ConnectorJson;
import com.lemon.erp.modules.ecom.connector.HttpJson;
import com.lemon.erp.modules.ecom.connector.InventoryUpdate;
import com.lemon.erp.modules.ecom.connector.WbApi;
import com.lemon.erp.modules.ecom.connector.WbApi.Host;
import com.lemon.erp.modules.ecom.connector.WbApi.Limit;
import com.lemon.erp.modules.ecom.connector.WbApiException;
import com.lemon.erp.modules.ecom.connector.WbItems;
import com.lemon.erp.modules.ecom.connector.WildberriesConnector;
import com.lemon.erp.modules.ecom.model.EcomPlatform;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Wildberries（野莓）的刊登与改价。文档：https://dev.wildberries.cn/docs/openapi/item-management
 * <ul>
 *   <li>类目：GET /content/v2/object/parent/all（父类目，ID 前加 P）→ /content/v2/object/all（子类目，叶子，可按名称搜索）；
 *       属性：GET /content/v2/object/charcs/{子类目}（charcType：1 文字数组、4 数字、0 不使用；existNamedField 的由卡片自己的字段提交，不列出），
 *       另列出必填的包装长宽高（厘米）与毛重（千克）。属性名称按界面语言返回，属性值应填俄文</li>
 *   <li>卡片与规格：一张卡片一个货号 vendorCode，卡片下可以有多个尺码；颜色等其他规格各建一张卡片，合并为一组（最多 30 张）。
 *       规格属性名为 尺码 / size / размер 的作为尺码，这时平台 SKU 要写成「货号-尺码」，与同步商品的编码规则（{@link WbItems#sku}）一致；
 *       其他规格的平台 SKU 就是货号</li>
 *   <li>发布：POST /content/v2/cards/upload（已有同组卡片时用 /upload/add 加入，货号已存在时用 /cards/update 整张覆盖，保留原有的尺码、条码与证书）。
 *       平台异步建卡：定时查询卡片是否出现、POST /content/v2/cards/error/list 是否有错误；建成后用 POST /content/v3/media/save 按链接上传图片，
 *       再设置售价，都完成才算成功。新卡片最长 30 分钟后才能设置价格和库存，超过 {@value #TIMEOUT_MINUTES} 分钟没有完成按失败处理，修改后可以重试</li>
 *   <li>改价：POST /api/v2/upload/task（按商品）或 /upload/task/size（可按尺码定价的商品），异步，查询 /api/v2/history/tasks 与 /history/goods/task 的结果。
 *       平台保存的是折扣前价格（整数）和折扣率：保留原有折扣率，把售价换算成折扣前价格，除不尽时按最接近的整数并在结果中说明实际售价。
 *       新价低于平台的隔离阈值时价格不会生效，按失败返回平台的说明</li>
 *   <li>下架：平台没有下架接口。移入回收站后只要还有库存就会继续销售，且 30 天后自动删除，因此下架为把全部 FBS 仓库的库存清零；
 *       平台仓（FBW）中的库存不能通过接口下架，要在后台处理</li>
 * </ul>
 * 需要真实账号核对：俄罗斯尺码 wbSize（目前与 techSize 相同）、中国账号建卡需要的证书（documents）、尺码与卡片价格对新卡片生效的时间。
 */
@Component
public class WildberriesPublishConnector implements PublishConnector {

    static final int TIMEOUT_MINUTES = 90;
    private static final String PARENT = "P";
    private static final int SUBJECT_PAGE = 1000;
    private static final int TITLE_MAX = 60;
    private static final int MAX_CARDS = 30;
    private static final int MAX_IMAGES = 30;
    private static final int PRICE_BATCH = 1000;
    private static final int PRICE_CHECKS = 8;
    private static final long PRICE_CHECK_INTERVAL = 1500;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final Set<String> SIZE_NAMES = Set.of("size", "размер", "尺码", "尺寸", "techsize"); // i18n-ignore 规格属性名
    private static final List<String> DIMENSIONS = List.of("length", "width", "height", "weightBrutto");
    private static final List<String> DOCUMENT_FIELDS = List.of("id", "type", "number", "productNumber", "tradeName", "applicant", "startDate",
            "endDate", "isEndless");

    @Override
    public EcomPlatform platform() {
        return EcomPlatform.WILDBERRIES;
    }

    @Override
    public Set<PublishCapability> capabilities() {
        return EnumSet.of(PublishCapability.CATEGORIES, PublishCapability.ATTRIBUTES, PublishCapability.PUBLISH, PublishCapability.OFFLINE,
                PublishCapability.PRICE);
    }

    @Override
    public String note() {
        return "ecom.text.pub.note.wildberries";
    }

    // ---------------------------------------------------------------- 类目与属性

    /** 平台支持俄、英、中文 */
    private static String locale() {
        String lang = LocaleContextHolder.getLocale().getLanguage();
        return Locale.CHINESE.getLanguage().equals(lang) || "ru".equals(lang) ? lang : "en";
    }

    @Override
    public List<PlatformCategory> categories(ConnectorContext ctx, String parentId, String keyword) {
        WbApi api = WbApi.of(ctx);
        boolean search = keyword != null && !keyword.isBlank();
        List<PlatformCategory> out = new ArrayList<>();
        if (!search && (parentId == null || parentId.isBlank())) {
            for (JsonNode c : api.get(Host.CONTENT, "/content/v2/object/parent/all?locale=" + locale(), Limit.CONTENT).path("data")) {
                String name = ConnectorJson.str(c, "name");
                out.add(new PlatformCategory(PARENT + ConnectorJson.str(c, "id"), name, null, false, name));
            }
            return out;
        }
        for (int offset = 0; ; offset += SUBJECT_PAGE) {
            JsonNode data = api.get(Host.CONTENT, "/content/v2/object/all" + WbApi.query(WbApi.params("locale", locale(), "limit", SUBJECT_PAGE,
                    "offset", offset, "name", search ? keyword.trim() : null, "parentID", search ? null : parentId.substring(PARENT.length()))),
                    Limit.CONTENT).path("data");
            for (JsonNode c : data) {
                String name = ConnectorJson.str(c, "subjectName");
                out.add(new PlatformCategory(ConnectorJson.str(c, "subjectID"), name, PARENT + ConnectorJson.str(c, "parentID"), true,
                        ConnectorJson.joinWith(" > ", ConnectorJson.str(c, "parentName"), name)));
            }
            if (data.size() < SUBJECT_PAGE) {
                return out;
            }
        }
    }

    @Override
    public List<PlatformAttribute> attributes(ConnectorContext ctx, String categoryId) {
        List<PlatformAttribute> required = new ArrayList<>();
        List<PlatformAttribute> optional = new ArrayList<>();
        for (String d : DIMENSIONS) {
            required.add(new PlatformAttribute(d, dimensionName(d), true, PlatformAttribute.NUMBER, List.of(), null));
        }
        for (JsonNode a : charcs(WbApi.of(ctx), categoryId, locale()).values()) {
            boolean must = a.path("required").asBoolean(false);
            int max = a.path("maxCount").asInt(0);
            String type = a.path("charcType").asInt() == 4 ? PlatformAttribute.NUMBER : max == 1 ? PlatformAttribute.TEXT : PlatformAttribute.MULTI;
            (must ? required : optional).add(new PlatformAttribute(ConnectorJson.str(a, "charcID"), ConnectorJson.str(a, "name"), must, type, List.of(),
                    ConnectorJson.joinWith(" ", ConnectorJson.str(a, "unitName"), max > 1 ? "≤ " + max : null)));
        }
        required.addAll(optional);
        return required;
    }

    private static String dimensionName(String key) {
        String messageKey = "ecom.label.wb.dim." + key;
        return Messages.get(messageKey);
    }

    /** 要在 characteristics 中提交的属性定义 */
    private static Map<Long, JsonNode> charcs(WbApi api, String categoryId, String locale) {
        Map<Long, JsonNode> out = new LinkedHashMap<>();
        for (JsonNode a : api.get(Host.CONTENT, "/content/v2/object/charcs/" + subject(categoryId) + "?locale=" + locale, Limit.CONTENT).path("data")) {
            if (a.path("charcType").asInt(0) != 0 && !a.path("existNamedField").asBoolean(false)) {
                out.put(a.path("charcID").asLong(), a);
            }
        }
        return out;
    }

    private static long subject(String categoryId) {
        long id = ConnectorJson.parseLong(categoryId, 0);
        if (id <= 0) {
            throw new BizException("ecom.error.pub.wbCategoryInvalid", String.valueOf(categoryId));
        }
        return id;
    }

    // ---------------------------------------------------------------- 发布

    /** 要建的一张卡片：货号与它的尺码（没有尺码时键为空串） */
    private record Card(String vendorCode, Map<String, PublishSku> sizes) {
    }

    private static List<Card> group(PublishPayload p) {
        Map<String, Card> cards = new LinkedHashMap<>();
        for (PublishSku s : p.skus()) {
            String size = WbItems.size(s.variantAttrs().entrySet().stream().filter(e -> isSize(e.getKey())).map(Map.Entry::getValue).findFirst().orElse(null));
            String code = s.sellerSku();
            if (size != null) {
                if (!code.endsWith("-" + size) || code.length() == size.length() + 1) {
                    throw new BizException("ecom.error.pub.wbSizeSku", code, size);
                }
                code = code.substring(0, code.length() - size.length() - 1);
            }
            cards.computeIfAbsent(code, k -> new Card(k, new LinkedHashMap<>())).sizes().put(size == null ? "" : size, s);
        }
        return new ArrayList<>(cards.values());
    }

    private static boolean isSize(String name) {
        return SIZE_NAMES.contains(name.trim().toLowerCase(Locale.ROOT));
    }

    @Override
    public PublishResult publish(ConnectorContext ctx, PublishPayload p) {
        WbApi api = WbApi.of(ctx);
        long subject = subject(p.categoryId());
        List<Card> cards = group(p);
        if (cards.size() > MAX_CARDS) {
            throw new BizException("ecom.error.pub.wbTooManyCards", MAX_CARDS);
        }
        if (p.title() != null && p.title().length() > TITLE_MAX) {
            throw new BizException("ecom.error.pub.wbTitleTooLong", TITLE_MAX);
        }
        Map<String, Object> dimensions = dimensions(p);
        Map<Long, JsonNode> definitions = charcs(api, p.categoryId(), "ru");
        // 起点往前一分钟：平台与本机时钟可能有偏差
        String ref = String.valueOf(Instant.now().getEpochSecond() - 60);
        Map<String, JsonNode> existing = findCards(api, cards);
        List<Map<String, Object>> create = new ArrayList<>();
        List<Map<String, Object>> update = new ArrayList<>();
        for (Card c : cards) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("vendorCode", c.vendorCode());
            body.put("title", p.title());
            body.put("description", description(p));
            if (p.brand() != null && !p.brand().isBlank()) {
                body.put("brand", p.brand().trim());
            }
            body.put("dimensions", dimensions);
            body.put("characteristics", characteristics(api, p, c, definitions));
            JsonNode old = existing.get(c.vendorCode());
            body.put("kizMarked", "true".equalsIgnoreCase(p.extra("kizMarked")) || old != null && old.path("kizMarked").asBoolean(false));
            body.put("sizes", sizes(p, c, old));
            if (old == null) {
                create.add(body);
            } else {
                body.put("nmID", old.path("nmID").asLong());
                if (old.path("documents").isObject()) {
                    body.put("documents", documents(old.path("documents")));
                }
                update.add(body);
            }
        }
        if (!update.isEmpty()) {
            api.post(Host.CONTENT, "/content/v2/cards/update", Limit.CARD_UPLOAD, update);
            for (JsonNode old : existing.values()) {
                saveImages(api, old, p);
            }
        }
        if (!create.isEmpty()) {
            if (existing.isEmpty()) {
                api.post(Host.CONTENT, "/content/v2/cards/upload", Limit.CARD_UPLOAD, List.of(Map.of("subjectID", subject, "variants", create)));
            } else {
                api.post(Host.CONTENT, "/content/v2/cards/upload/add", Limit.CARD_UPLOAD,
                        Map.of("imtID", existing.values().iterator().next().path("imtID").asLong(), "cardsToAdd", create));
            }
        }
        return PublishResult.pending(ref, "vendorCode " + String.join(", ", cards.stream().map(Card::vendorCode).toList()));
    }

    private static String description(PublishPayload p) {
        List<String> parts = new ArrayList<>(p.bullets());
        if (p.description() != null && !p.description().isBlank()) {
            // 平台只支持纯文本
            parts.add(p.description().replaceAll("(?i)<br\\s*/?>|</p>|</li>", "\n").replaceAll("<[^>]+>", "").replace("&nbsp;", " ").trim());
        }
        return String.join("\n", parts);
    }

    private static Map<String, Object> dimensions(PublishPayload p) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String d : DIMENSIONS) {
            BigDecimal v = ConnectorJson.decimal(ConnectorJson.firstNonBlank(p.attribute(d), p.extra(d)));
            if (v == null || v.signum() <= 0) {
                throw new BizException("ecom.error.pub.wbDimensionRequired", dimensionName(d));
            }
            // 长宽高为整数厘米（向上取整），毛重最多三位小数
            out.put(d, "weightBrutto".equals(d) ? v.setScale(3, RoundingMode.HALF_UP) : v.setScale(0, RoundingMode.CEILING).intValueExact());
        }
        return out;
    }

    private static List<Map<String, Object>> characteristics(WbApi api, PublishPayload p, Card card, Map<Long, JsonNode> definitions) {
        Map<Long, String> values = new LinkedHashMap<>();
        p.attributes().forEach((k, v) -> {
            long id = ConnectorJson.parseLong(k, 0);
            if (id > 0 && v != null && !v.isBlank()) {
                values.put(id, v);
            }
        });
        card.sizes().values().iterator().next().variantAttrs().forEach((k, v) -> {
            if (v != null && !v.isBlank() && !isSize(k)) {
                values.put(idOf(api, p.categoryId(), k, definitions), v);
            }
        });
        List<Map<String, Object>> out = new ArrayList<>();
        values.forEach((id, v) -> {
            JsonNode def = definitions.get(id);
            if (def == null) {
                return;
            }
            if (def.path("charcType").asInt() == 4) {
                BigDecimal n = ConnectorJson.decimal(v);
                if (n == null) {
                    throw new BizException("ecom.error.pub.wbNumberRequired", ConnectorJson.str(def, "name"), v);
                }
                out.add(Map.of("id", id, "value", n));
            } else {
                out.add(Map.of("id", id, "value", def.path("maxCount").asInt(0) == 1 ? List.of(v.trim()) : PublishSupport.values(v)));
            }
        });
        return out;
    }

    /** 规格属性名（ID，或俄、中、英文名称）对应的属性 ID；找不到时报错，否则同组的卡片没有区别会被平台拒绝 */
    private static Long idOf(WbApi api, String categoryId, String name, Map<Long, JsonNode> definitions) {
        String wanted = name.trim();
        for (String locale : new String[]{null, "zh", "en"}) {
            for (Map.Entry<Long, JsonNode> e : (locale == null ? definitions : charcs(api, categoryId, locale)).entrySet()) {
                if (wanted.equals(String.valueOf(e.getKey())) || wanted.equalsIgnoreCase(ConnectorJson.str(e.getValue(), "name"))) {
                    return e.getKey();
                }
            }
        }
        throw new BizException("ecom.error.pub.wbVariantUnknown", name);
    }

    /** 尺码：更新时原有的尺码与条码都要带上（整张覆盖），平台不允许删除已有条码 */
    private static List<Map<String, Object>> sizes(PublishPayload p, Card card, JsonNode old) {
        List<Map<String, Object>> out = new ArrayList<>();
        Set<String> done = new LinkedHashSet<>();
        for (JsonNode s : old == null ? List.<JsonNode>of() : old.path("sizes")) {
            String size = WbItems.size(ConnectorJson.str(s, "techSize"));
            Set<String> barcodes = new LinkedHashSet<>();
            s.path("skus").forEach(b -> barcodes.add(b.asString()));
            PublishSku sku = card.sizes().get(size == null ? "" : size);
            if (sku != null) {
                done.add(size == null ? "" : size);
                addBarcode(barcodes, p, sku);
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("chrtID", s.path("chrtID").asLong());
            m.put("techSize", s.path("techSize").asString());
            m.put("wbSize", s.path("wbSize").asString());
            m.put("skus", barcodes);
            out.add(m);
        }
        card.sizes().forEach((size, sku) -> {
            if (!done.contains(size)) {
                Set<String> barcodes = new LinkedHashSet<>();
                addBarcode(barcodes, p, sku);
                Map<String, Object> m = new LinkedHashMap<>();
                if (!size.isEmpty()) {
                    m.put("techSize", size);
                    m.put("wbSize", size);
                }
                // 没有条码时由平台生成
                if (!barcodes.isEmpty()) {
                    m.put("skus", barcodes);
                }
                out.add(m);
            }
        });
        return out;
    }

    private static void addBarcode(Set<String> barcodes, PublishPayload p, PublishSku sku) {
        if (!p.upcExempt() && sku.barcode() != null && !sku.barcode().isBlank()) {
            barcodes.add(sku.barcode().trim());
        }
    }

    private static Map<String, Object> documents(JsonNode old) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (JsonNode d : old.path("items")) {
            Map<String, Object> m = new LinkedHashMap<>();
            DOCUMENT_FIELDS.stream().filter(d::hasNonNull).forEach(f -> m.put(f, d.get(f)));
            items.add(m);
        }
        return Map.of("items", items, "excludeDocuments", old.path("excludeDocuments").asBoolean(false));
    }

    /** 按货号查找卡片（接口按货号、nmID、条码模糊搜索，只取货号完全相同的） */
    private static Map<String, JsonNode> findCards(WbApi api, List<Card> cards) {
        Map<String, JsonNode> out = new LinkedHashMap<>();
        for (Card c : cards) {
            JsonNode found = api.post(Host.CONTENT, "/content/v2/get/cards/list", Limit.CONTENT, Map.of("settings", Map.of(
                    "cursor", Map.of("limit", 100), "filter", Map.of("textSearch", c.vendorCode(), "withPhoto", -1)))).path("cards");
            for (JsonNode f : found) {
                if (c.vendorCode().equals(ConnectorJson.str(f, "vendorCode"))) {
                    out.put(c.vendorCode(), f);
                }
            }
        }
        return out;
    }

    private static void saveImages(WbApi api, JsonNode card, PublishPayload p) {
        if (!p.images().isEmpty()) {
            api.post(Host.CONTENT, "/content/v3/media/save", Limit.CONTENT, Map.of("nmId", card.path("nmID").asLong(),
                    "data", p.images().subList(0, Math.min(p.images().size(), MAX_IMAGES))));
        }
    }

    @Override
    public PublishResult checkPublish(ConnectorContext ctx, PublishPayload p, String ref) {
        WbApi api = WbApi.of(ctx);
        long started = ConnectorJson.parseLong(ref, 0);
        boolean timeout = Instant.now().getEpochSecond() - started > TIMEOUT_MINUTES * 60L;
        List<Card> cards = group(p);
        String error = cardErrors(api, cards, started);
        if (error != null) {
            return PublishResult.failed(error);
        }
        Map<String, JsonNode> found = findCards(api, cards);
        if (found.size() < cards.size()) {
            return waiting(ref, timeout, "ecom.text.pub.wbCardPending");
        }
        boolean uploading = false;
        for (JsonNode card : found.values()) {
            if (!p.images().isEmpty() && card.path("photos").isEmpty()) {
                if (!timeout) {
                    saveImages(api, card, p);
                }
                uploading = true;
            }
        }
        if (uploading) {
            return waiting(ref, timeout, "ecom.text.pub.wbImagePending");
        }
        Map<String, String> skuIds = new LinkedHashMap<>();
        Map<String, Map<String, String>> extra = new LinkedHashMap<>();
        List<PriceUpdate> prices = new ArrayList<>();
        Set<Long> nmIds = new LinkedHashSet<>();
        for (Card c : cards) {
            JsonNode card = found.get(c.vendorCode());
            String nm = ConnectorJson.str(card, "nmID");
            nmIds.add(card.path("nmID").asLong());
            for (JsonNode s : card.path("sizes")) {
                String size = WbItems.size(ConnectorJson.str(s, "techSize"));
                PublishSku sku = c.sizes().get(size == null ? "" : size);
                if (sku == null) {
                    continue;
                }
                String chrt = ConnectorJson.str(s, "chrtID");
                skuIds.put(sku.sellerSku(), chrt);
                extra.put(sku.sellerSku(), Map.of("nmId", nm, "imtId", String.valueOf(ConnectorJson.str(card, "imtID")),
                        "barcode", String.valueOf(ConnectorJson.str(s, "skus", "0"))));
                if (sku.price() != null) {
                    prices.add(new PriceUpdate(new ListingRef(sku.sellerSku(), chrt, nm, Map.of()), sku.price(), p.currency()));
                }
            }
        }
        if (skuIds.size() < p.skus().size()) {
            // 更新时新增的尺码还没有出现
            return waiting(ref, timeout, "ecom.text.pub.wbCardPending");
        }
        if (!prices.isEmpty()) {
            Map<Long, WbItems.Price> current = WbItems.prices(api, nmIds);
            if (!skuIds.values().stream().allMatch(c -> current.containsKey(ConnectorJson.parseLong(c, 0)))) {
                return waiting(ref, timeout, "ecom.text.pub.wbPricePending");
            }
            List<PriceResult> failed = updatePrices(api, prices, current).stream().filter(r -> !r.success()).toList();
            if (!failed.isEmpty()) {
                return PublishResult.failed(PublishSupport.cut(Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.pub.wbPriceFailed",
                        String.join("; ", failed.stream().map(r -> r.sellerSku() + ": " + r.message()).toList())), 1500));
            }
        }
        // 每张卡片的 nmID 不同：多张卡片时不返回统一的商品 ID，由同步商品补上所属商品
        String nmId = nmIds.size() == 1 ? String.valueOf(nmIds.iterator().next()) : null;
        return PublishResult.success(nmId, WbItems.url(String.valueOf(nmIds.iterator().next())), skuIds, extra, null);
    }

    private static PublishResult waiting(String ref, boolean timeout, String key) {
        String text = Messages.get(Messages.DEFAULT_LOCALE, key);
        return timeout ? PublishResult.failed(Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.pub.wbTimeout", TIMEOUT_MINUTES, text))
                : PublishResult.pending(ref, text);
    }

    /** 提交之后平台记录的建卡错误（按货号），没有为 null */
    private static String cardErrors(WbApi api, List<Card> cards, long since) {
        List<String> out = new ArrayList<>();
        JsonNode items = api.post(Host.CONTENT, "/content/v2/cards/error/list?locale=" + locale(), Limit.CARD_ERRORS,
                Map.of("cursor", Map.of("limit", 100), "order", Map.of("ascending", false))).path("data").path("items");
        for (JsonNode batch : items) {
            String at = ConnectorJson.str(batch, "updatedAt");
            if (at == null || OffsetDateTime.parse(at).toEpochSecond() < since) {
                continue;
            }
            for (Card c : cards) {
                JsonNode errors = batch.path("errors").path(c.vendorCode());
                if (!errors.isEmpty()) {
                    List<String> texts = new ArrayList<>();
                    errors.forEach(e -> texts.add(e.asString()));
                    out.add(c.vendorCode() + ": " + String.join(", ", texts));
                }
            }
        }
        return out.isEmpty() ? null : PublishSupport.cut(String.join("; ", out), 1500);
    }

    // ---------------------------------------------------------------- 下架与改价

    @Override
    public void offline(ConnectorContext ctx, PublishPayload payload, List<ListingRef> refs) {
        WildberriesConnector.clearStocks(ctx, refs.stream().map(r -> new InventoryUpdate(r.sellerSku(), r.platformItemId(), BigDecimal.ZERO)).toList());
    }

    @Override
    public List<PriceResult> updatePrices(ConnectorContext ctx, List<PriceUpdate> updates) {
        try {
            WbApi api = WbApi.of(ctx);
            Set<Long> nmIds = new LinkedHashSet<>();
            updates.forEach(u -> nmIds.add(nmId(u.ref())));
            nmIds.remove(0L);
            return updatePrices(api, updates, nmIds.isEmpty() ? Map.of() : WbItems.prices(api, nmIds));
        } catch (BizException e) {
            return updates.stream().map(u -> PriceResult.fail(u.sellerSku(), e.getMessage())).toList();
        }
    }

    private static long nmId(ListingRef r) {
        return ConnectorJson.parseLong(ConnectorJson.firstNonBlank(r.parentItemId(), r.extra("nmId")), 0);
    }

    /** 一个要提交的价格：按尺码定价时 chrtId 不为 0 */
    private record Change(long nmId, long chrtId, long price, List<String> skus, String message) {
    }

    private static List<PriceResult> updatePrices(WbApi api, List<PriceUpdate> updates, Map<Long, WbItems.Price> current) {
        Map<String, PriceResult> results = new LinkedHashMap<>();
        Map<Long, Change> byItem = new LinkedHashMap<>();
        Map<Long, Change> bySize = new LinkedHashMap<>();
        for (PriceUpdate u : updates) {
            WbItems.Price now = current.get(ConnectorJson.parseLong(u.ref().platformItemId(), 0));
            if (now == null || now.price() == null) {
                results.put(u.sellerSku(), PriceResult.fail(u.sellerSku(), text("ecom.text.pub.wbPriceNotFound")));
                continue;
            }
            if (u.currency() != null && now.currency() != null && !now.currency().equalsIgnoreCase(u.currency().trim())) {
                results.put(u.sellerSku(), PriceResult.fail(u.sellerSku(), Messages.get("ecom.error.wb.currencyMismatch", now.currency(), u.currency())));
                continue;
            }
            // 保留折扣率：折扣前价格 = 售价 ÷ (1 − 折扣)，取整数
            BigDecimal keep = HUNDRED.subtract(BigDecimal.valueOf(Math.min(99, Math.max(0, now.discount()))));
            long price = u.price().multiply(HUNDRED).divide(keep, 0, RoundingMode.HALF_UP).longValueExact();
            BigDecimal actual = BigDecimal.valueOf(price).multiply(keep).divide(HUNDRED, 2, RoundingMode.HALF_UP);
            String message = actual.compareTo(u.price()) == 0 ? null : text("ecom.text.pub.wbPriceRounded", actual.toPlainString(), price, now.discount());
            if (price <= 0) {
                results.put(u.sellerSku(), PriceResult.fail(u.sellerSku(), text("ecom.text.pub.wbPriceInteger")));
                continue;
            }
            if (now.price().compareTo(BigDecimal.valueOf(price)) == 0) {
                results.put(u.sellerSku(), new PriceResult(u.sellerSku(), true, message));
                continue;
            }
            Map<Long, Change> target = now.sizePrice() ? bySize : byItem;
            long key = now.sizePrice() ? now.chrtId() : now.nmId();
            Change same = target.get(key);
            if (same != null && same.price() != price) {
                results.put(u.sellerSku(), PriceResult.fail(u.sellerSku(), text("ecom.text.pub.wbPriceShared")));
                continue;
            }
            if (same == null) {
                target.put(key, new Change(now.nmId(), now.sizePrice() ? now.chrtId() : 0, price, new ArrayList<>(List.of(u.sellerSku())), message));
            } else {
                same.skus().add(u.sellerSku());
            }
        }
        submit(api, "/api/v2/upload/task", new ArrayList<>(byItem.values()), results);
        submit(api, "/api/v2/upload/task/size", new ArrayList<>(bySize.values()), results);
        return updates.stream().map(u -> results.get(u.sellerSku())).toList();
    }

    private static void submit(WbApi api, String path, List<Change> changes, Map<String, PriceResult> results) {
        for (int i = 0; i < changes.size(); i += PRICE_BATCH) {
            List<Change> batch = changes.subList(i, Math.min(changes.size(), i + PRICE_BATCH));
            List<Map<String, Object>> data = batch.stream().map(c -> c.chrtId() == 0 ? WbApi.params("nmID", c.nmId(), "price", c.price())
                    : WbApi.params("nmID", c.nmId(), "sizeID", c.chrtId(), "price", c.price())).toList();
            Map<Long, String> errors;
            String pending = null;
            try {
                long id = api.post(Host.PRICES, path, Limit.PRICES, Map.of("data", data)).path("data").path("id").asLong(0);
                int status = awaitTask(api, id);
                if (status == 0) {
                    pending = text("ecom.text.pub.wbPriceProcessing", String.valueOf(id));
                }
                errors = status == 3 || status == 0 ? Map.of() : taskErrors(api, id, status);
            } catch (WbApiException e) {
                if (e.isRateLimited()) {
                    throw e;
                }
                errors = new HashMap<>();
                for (Change c : batch) {
                    errors.put(key(c), e.bodySummary());
                }
            }
            for (Change c : batch) {
                String error = errors.get(key(c));
                String message = ConnectorJson.joinWith("; ", c.message(), pending);
                c.skus().forEach(s -> results.put(s, error == null ? new PriceResult(s, true, message) : PriceResult.fail(s, error)));
            }
        }
    }

    private static long key(Change c) {
        return c.chrtId() == 0 ? c.nmId() : c.chrtId();
    }

    /** 改价任务状态：3 全部成功、4 已取消、5 部分失败、6 全部失败，仍在处理为 0 */
    private static int awaitTask(WbApi api, long id) {
        for (int i = 0; i < PRICE_CHECKS; i++) {
            WbApi.sleep(i == 0 ? PRICE_CHECK_INTERVAL / 3 : PRICE_CHECK_INTERVAL);
            int status = api.get(Host.PRICES, "/api/v2/history/tasks?uploadID=" + id, Limit.PRICES).path("data").path("status").asInt(0);
            if (status >= 3) {
                return status;
            }
        }
        return 0;
    }

    /** 没有更新的商品（按尺码定价的为 chrtID）→ 原因 */
    private static Map<Long, String> taskErrors(WbApi api, long id, int status) {
        Map<Long, String> out = new HashMap<>();
        for (int offset = 0; ; offset += PRICE_BATCH) {
            JsonNode goods = api.get(Host.PRICES, "/api/v2/history/goods/task?limit=" + PRICE_BATCH + "&offset=" + offset + "&uploadID=" + id, Limit.PRICES)
                    .path("data").path("historyGoods");
            for (JsonNode g : goods) {
                if (g.path("status").asInt() != 2) {
                    String reason = ConnectorJson.firstNonBlank(ConnectorJson.str(g, "errorText"), "status " + g.path("status").asInt());
                    out.put(g.path("nmID").asLong(), HttpJson.abbreviate(reason));
                    if (g.path("sizeID").asLong(0) != 0) {
                        out.put(g.path("sizeID").asLong(), HttpJson.abbreviate(reason));
                    }
                }
            }
            if (goods.size() < PRICE_BATCH) {
                break;
            }
        }
        if (out.isEmpty()) {
            throw new BizException("ecom.error.connectorCallFailed", WbApi.PLATFORM, "price task " + id + " status " + status);
        }
        return out;
    }

    private static String text(String key, Object... args) {
        return Messages.get(key, args);
    }
}
