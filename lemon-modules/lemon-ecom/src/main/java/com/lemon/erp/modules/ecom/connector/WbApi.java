package com.lemon.erp.modules.ecom.connector;

import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.i18n.Messages;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.JsonNode;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Wildberries（野莓）接口调用，订单、刊登、客服、结算的连接器共用。
 * <ul>
 *   <li>文档：俄罗斯门户 https://dev.wildberries.ru、中国门户 https://dev.wildberries.cn（OpenAPI 文件 /api/swagger/yaml/en/03-orders-fbs.yaml 等）</li>
 *   <li>授权：请求头 Authorization 放 API 令牌（不加 Bearer）。令牌有效期 180 天</li>
 *   <li>域名：每个分类一个域名。中国注册的卖家账号（令牌的 c = cn）用 *.wildberries.cn，其他用 *.wildberries.ru
 *       （官方 2026-09-17 公告：中国账号应改用 .cn，继续用 .ru 以后可能受限）。店铺填写了自定义地址时全部指向它。
 *       沙箱只有商品内容、价格、订单仓库、评价四类（xxx-sandbox），要用测试令牌</li>
 *   <li>限流：令牌桶，每类接口的间隔不同（{@link Limit}），订单仓库类接口返回 4XX 时按 10 次计。响应头 X-Ratelimit-Remaining 为 0 时
 *       先等一个间隔再发下一次；429 时按 X-Ratelimit-Retry（秒）等待后重试，等待超过 {@link Limit#maxWaitMillis} 时抛出 429，
 *       在此期间不再请求平台（提前重试仍会 429）。基础令牌（没有服务密钥）的统计接口 2～3 小时一次，应使用个人令牌</li>
 *   <li>错误：非 2xx 抛 {@link WbApiException}；商品内容、价格、评价接口 200 响应中 error = true 也按失败处理。平台的俄文错误原样保留</li>
 * </ul>
 */
@Slf4j
public final class WbApi {

    public static final String PLATFORM = "Wildberries";
    private static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
    /** 结算明细一次最多 10 万行，给足时间 */
    private static final Duration TIMEOUT = Duration.ofSeconds(180);
    private static final int MAX_RETRIES = 3;
    private static final long SANDBOX_INTERVAL = 1000;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    /** 令牌 + 接口分类 → 可以发下一次请求的时间（毫秒） */
    private static final Map<String, Long> NEXT = new ConcurrentHashMap<>();

    /** 接口分类（域名前缀）与是否有沙箱 */
    public enum Host {
        CONTENT("content-api", true), PRICES("discounts-prices-api", true), MARKETPLACE("marketplace-api", true),
        FEEDBACKS("feedbacks-api", true), STATISTICS("statistics-api", false), FINANCE("finance-api", false), CHAT("buyer-chat-api", false);

        private final String prefix;
        private final boolean sandbox;

        Host(String prefix, boolean sandbox) {
            this.prefix = prefix;
            this.sandbox = sandbox;
        }
    }

    /**
     * 限流分类（个人令牌的间隔）
     */
    public enum Limit {
        MARKETPLACE(200, 30_000), STOCKS(200, 30_000), CONTENT(600, 30_000), CARD_UPLOAD(6_000, 30_000), CARD_ERRORS(6_000, 30_000),
        PRICES(600, 30_000), FEEDBACKS(334, 30_000), CHAT(1_000, 30_000), ORDERS_REPORT(60_000, 65_000), SALES_REPORT(60_000, 65_000),
        FINANCE_LIST(60_000, 65_000), FINANCE_DETAIL(60_000, 65_000);

        private final long intervalMillis;
        private final long maxWaitMillis;

        Limit(long intervalMillis, long maxWaitMillis) {
            this.intervalMillis = intervalMillis;
            this.maxWaitMillis = maxWaitMillis;
        }
    }

    private final String token;
    private final WbToken claims;
    private final boolean sandbox;
    private final String override;

    private WbApi(ConnectorContext ctx) {
        this.token = ctx.credentials().require("apiToken");
        this.claims = WbToken.parse(token);
        this.sandbox = ctx.sandbox();
        this.override = ctx.baseUrlOverride();
        if (claims != null && claims.expired(LocalDateTime.now())) {
            throw new BizException("ecom.error.connectorAuthFailed", PLATFORM, Messages.get("ecom.text.wb.tokenExpired", claims.expireTime().format(DAY)));
        }
    }

    /** 令牌已过期时直接报错 */
    public static WbApi of(ConnectorContext ctx) {
        return new WbApi(ctx);
    }

    public boolean sandbox() {
        return sandbox;
    }

    /** 令牌内容，不是 JWT 时为 null */
    public WbToken claims() {
        return claims;
    }

    /** 令牌有没有某个类别的权限；无法解析令牌时当作有（由平台判断） */
    public boolean allowed(WbToken.Scope scope) {
        return claims == null || claims.has(scope);
    }

    /** 缺少必需的令牌类别时提示要勾选哪些 */
    public void requireScopes(WbToken.Scope... scopes) {
        List<String> missing = new ArrayList<>();
        for (WbToken.Scope s : scopes) {
            if (!allowed(s)) {
                String key = "ecom.label.wb.scope." + s.name();
                missing.add(Messages.get(key));
            }
        }
        if (!missing.isEmpty()) {
            throw new BizException("ecom.error.connectorAuthFailed", PLATFORM, Messages.get("ecom.text.wb.scopeMissing", String.join(", ", missing)));
        }
    }

    // ---------------------------------------------------------------- 请求

    public JsonNode get(Host host, String path, Limit limit) {
        return send("GET", host, path, limit, null, null);
    }

    public JsonNode post(Host host, String path, Limit limit, Object body) {
        return send("POST", host, path, limit, HttpJson.MAPPER.writeValueAsString(body), "application/json");
    }

    public JsonNode put(Host host, String path, Limit limit, Object body) {
        return send("PUT", host, path, limit, HttpJson.MAPPER.writeValueAsString(body), "application/json");
    }

    /** PATCH，body 为空时不带请求体 */
    public JsonNode patch(Host host, String path, Limit limit, Object body) {
        return send("PATCH", host, path, limit, body == null ? null : HttpJson.MAPPER.writeValueAsString(body), "application/json");
    }

    public JsonNode delete(Host host, String path, Limit limit) {
        return send("DELETE", host, path, limit, null, null);
    }

    /** multipart/form-data，只有文字字段（发送买家聊天消息） */
    public JsonNode postFields(Host host, String path, Limit limit, Map<String, String> fields) {
        String boundary = "----lemon" + UUID.randomUUID().toString().replace("-", "");
        StringBuilder sb = new StringBuilder();
        fields.forEach((k, v) -> sb.append("--").append(boundary).append("\r\nContent-Disposition: form-data; name=\"").append(k)
                .append("\"\r\n\r\n").append(v).append("\r\n"));
        sb.append("--").append(boundary).append("--\r\n");
        return send("POST", host, path, limit, sb.toString(), "multipart/form-data; boundary=" + boundary);
    }

    /** 等待异步任务的结果（测试中不真正休眠） */
    public static void sleep(long millis) {
        try {
            HttpJson.sleeper.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BizException("ecom.error.connectorIoError", PLATFORM, e.getMessage());
        }
    }

    /** 查询串：值为空的参数去掉 */
    public static String query(Map<String, ?> params) {
        StringBuilder sb = new StringBuilder();
        params.forEach((k, v) -> {
            if (v != null) {
                sb.append(sb.isEmpty() ? '?' : '&').append(k).append('=').append(URLEncoder.encode(String.valueOf(v), StandardCharsets.UTF_8));
            }
        });
        return sb.toString();
    }

    public static Map<String, Object> params(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], kv[i + 1]);
        }
        return m;
    }

    String url(Host host, String path) {
        if (override != null) {
            return override + path;
        }
        if (sandbox && !host.sandbox) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, Messages.get("ecom.text.wb.noSandbox"));
        }
        return "https://" + host.prefix + (sandbox ? "-sandbox" : "") + ".wildberries." + (claims != null && claims.china() ? "cn" : "ru") + path;
    }

    /** 204 等没有内容的响应返回空对象 */
    private JsonNode send(String method, Host host, String path, Limit limit, String body, String contentType) {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url(host, path))).timeout(TIMEOUT)
                .header("Authorization", token).header("Accept", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (body != null) {
            b.header("Content-Type", contentType);
        }
        HttpRequest request = b.build();
        String key = ConnectorSigns.sha256Hex(token) + "|" + (override == null ? "" : override) + "|" + (sandbox ? "SANDBOX|" + host : limit);
        long waited = 0;
        try {
            for (int attempt = 0; ; attempt++) {
                waited += pause(key, limit, waited, path);
                HttpResponse<String> resp = CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
                int status = resp.statusCode();
                if (status == 429) {
                    long delay = retryAfter(resp, limit, attempt);
                    NEXT.put(key, System.currentTimeMillis() + delay);
                    if (attempt < MAX_RETRIES && waited + delay <= limit.maxWaitMillis) {
                        log.warn("Wildberries returned 429 for {} {}, retry {} in {} ms", method, request.uri().getPath(), attempt + 1, delay);
                        continue;
                    }
                    throw error(resp);
                }
                if (sandbox) {
                    NEXT.put(key, System.currentTimeMillis() + SANDBOX_INTERVAL);
                } else if ("0".equals(resp.headers().firstValue("X-Ratelimit-Remaining").orElse(null))) {
                    NEXT.put(key, System.currentTimeMillis() + limit.intervalMillis);
                }
                if (status < 200 || status >= 300) {
                    throw error(resp);
                }
                JsonNode json = resp.body() == null || resp.body().isBlank() ? HttpJson.MAPPER.createObjectNode() : HttpJson.MAPPER.readTree(resp.body());
                if (json.path("error").asBoolean(false)) {
                    throw new BizException("ecom.error.connectorCallFailed", PLATFORM, reason(json));
                }
                return json;
            }
        } catch (IOException e) {
            throw new BizException("ecom.error.connectorIoError", PLATFORM, HttpJson.abbreviate(e.getMessage()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BizException("ecom.error.connectorIoError", PLATFORM, e.getMessage());
        }
    }

    /** 还没到可以请求的时间时等待；要等的时间超过上限时按 429 抛出，不请求平台 */
    private static long pause(String key, Limit limit, long waited, String path) throws InterruptedException {
        Long next = NEXT.get(key);
        long delay = next == null ? 0 : next - System.currentTimeMillis();
        if (delay <= 0) {
            return 0;
        }
        if (waited + delay > limit.maxWaitMillis) {
            throw new WbApiException(429, Map.of(), Messages.get("ecom.text.wb.rateLimited", path.split("\\?")[0], (delay + 999) / 1000), null);
        }
        HttpJson.sleeper.sleep(delay);
        NEXT.remove(key, next);
        return delay;
    }

    /** 429 后的等待（毫秒）：X-Ratelimit-Retry 的秒数，没有时按 Retry-After，再没有时按该类接口的间隔翻倍 */
    private static long retryAfter(HttpResponse<?> resp, Limit limit, int attempt) {
        for (String name : List.of("X-Ratelimit-Retry", "Retry-After")) {
            String v = resp.headers().firstValue(name).orElse(null);
            if (v != null) {
                try {
                    return Math.max(1, (long) Math.ceil(Double.parseDouble(v.trim()) * 1000));
                } catch (NumberFormatException ignored) {
                    // 换下一个响应头
                }
            }
        }
        return Math.max(1000, limit.intervalMillis) << attempt;
    }

    private static BizException error(HttpResponse<String> resp) {
        JsonNode body;
        try {
            body = resp.body() == null || resp.body().isBlank() ? null : HttpJson.MAPPER.readTree(resp.body());
        } catch (RuntimeException e) {
            body = null;
        }
        Map<String, List<String>> headers = new LinkedHashMap<>();
        resp.headers().map().forEach((k, v) -> headers.put(k.toLowerCase(), v));
        return new WbApiException(resp.statusCode(), headers, body == null ? HttpJson.abbreviate(resp.body()) : reason(body), body);
    }

    /** 错误说明：code、message / detail / errorText、additionalErrors；都没有时取原文的前一段 */
    static String reason(JsonNode body) {
        JsonNode b = body.isArray() ? body.path(0) : body;
        String text = ConnectorJson.joinWith(": ", ConnectorJson.str(b, "code"),
                ConnectorJson.firstNonBlank(ConnectorJson.str(b, "message"), ConnectorJson.str(b, "detail"), ConnectorJson.str(b, "errorText"),
                        ConnectorJson.str(b, "title")));
        JsonNode more = b.path("additionalErrors");
        if (!more.isMissingNode() && !more.isNull() && !(more.isContainer() && more.isEmpty())) {
            text = ConnectorJson.joinWith(" ", text, more.isContainer() ? more.toString() : more.asString());
        }
        return HttpJson.abbreviate(text == null ? body.toString() : text);
    }
}
