package com.lemon.erp.modules.ecom.connector;

import com.lemon.erp.common.exception.BizException;
import tools.jackson.databind.JsonNode;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Shopify Admin GraphQL 的调用（订单连接器与刊登连接器共用）：接口地址与版本、访问令牌、限流重试、错误识别。
 * <ul>
 *   <li>版本：每季度发布一个，约 12 个月后停止服务；请求已停止的版本时 Shopify 不报错，而是按仍支持的最早版本处理（字段可能已删除），
 *       因此每年至少升级一次（https://shopify.dev/docs/api/usage/versioning）</li>
 *   <li>令牌：老的自定义应用（后台直接显示的 Admin API access token，长期有效）；2026-01-01 起后台不能再新建这种应用，改用 Dev Dashboard 应用的
 *       client ID / secret 按 client_credentials 换取 24 小时有效的令牌（应用与店铺须属于同一组织），过期前 5 分钟重新换取</li>
 *   <li>限流：按查询成本计算，超过时返回 HTTP 200 + errors（code = THROTTLED），按 extensions.cost 中缺少的点数和恢复速度等待后重试；
 *       仍被限流时抛出状态码为 429 的 {@link ConnectorHttpException}，INTERNAL_SERVER_ERROR 同样按 500 抛出（都可稍后重试）</li>
 * </ul>
 */
public final class ShopifyGraphql {

    public static final String PLATFORM = "Shopify";
    public static final String API_VERSION = "2026-10";
    static final long REFRESH_AHEAD_MILLIS = 5 * 60 * 1000L;
    private static final int MAX_THROTTLE_RETRIES = 5;
    private static final long MAX_THROTTLE_WAIT_MILLIS = 60_000;

    private ShopifyGraphql() {
    }

    /** 店铺根地址：自定义地址优先，否则按 shopDomain 拼 https://{shopDomain} */
    static String shopUrl(ConnectorContext ctx) {
        if (ctx.baseUrlOverride() != null) {
            return ctx.baseUrlOverride();
        }
        String domain = ctx.credentials().require("shopDomain").toLowerCase().replaceFirst("^https?://", "");
        int slash = domain.indexOf('/');
        if (slash >= 0) {
            domain = domain.substring(0, slash);
        }
        return "https://" + (domain.contains(".") ? domain : domain + ".myshopify.com");
    }

    static String url(ConnectorContext ctx) {
        return shopUrl(ctx) + "/admin/api/" + API_VERSION + "/graphql.json";
    }

    // ---------------------------------------------------------------- 令牌

    /** 没有填写长期令牌时用 client ID / secret 换取令牌并缓存；更换店铺或应用后立即重新换取 */
    static void ensureToken(ConnectorContext ctx) {
        StoreCredentials c = ctx.credentials();
        if (c.get("adminAccessToken") != null) {
            return;
        }
        if (c.get("clientId") == null && c.get("clientSecret") == null) {
            // 两种方式都没有填写：提示缺少访问令牌
            c.require("adminAccessToken");
        }
        String owner = ConnectorSigns.sha256Hex(shopUrl(ctx) + "|" + c.require("clientId") + "|" + c.require("clientSecret")).substring(0, 16);
        if (c.get("accessToken") != null && owner.equals(c.get("accessTokenOwner"))
                && ConnectorJson.parseLong(c.get("accessTokenExpiresAt"), 0) - REFRESH_AHEAD_MILLIS > System.currentTimeMillis()) {
            return;
        }
        Map<String, String> form = new LinkedHashMap<>();
        form.put("grant_type", "client_credentials");
        form.put("client_id", c.require("clientId"));
        form.put("client_secret", c.require("clientSecret"));
        JsonNode resp = HttpJson.postForm(shopUrl(ctx) + "/admin/oauth/access_token", Map.of("Accept", "application/json"),
                ConnectorSigns.query(form), PLATFORM);
        String token = HttpJson.text(resp, "access_token");
        if (token == null) {
            throw new BizException("ecom.error.connectorAuthFailed", PLATFORM, HttpJson.abbreviate(resp.toString()));
        }
        Map<String, String> changes = new HashMap<>();
        changes.put("accessToken", token);
        changes.put("accessTokenExpiresAt", String.valueOf(System.currentTimeMillis() + resp.path("expires_in").asLong(86399) * 1000));
        changes.put("accessTokenOwner", owner);
        ctx.updateCredentials(changes);
    }

    // ---------------------------------------------------------------- 调用

    /** 执行查询 / 变更，返回 data；errors 不为空时抛出异常（变更的 userErrors 由调用方检查） */
    public static JsonNode call(ConnectorContext ctx, String query, Map<String, Object> variables) {
        ensureToken(ctx);
        StoreCredentials c = ctx.credentials();
        String token = c.get("adminAccessToken") != null ? c.get("adminAccessToken") : c.require("accessToken");
        Map<String, String> headers = Map.of("X-Shopify-Access-Token", token, "Accept", "application/json");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("query", query);
        body.put("variables", variables);
        String url = url(ctx);
        long waited = 0;
        for (int attempt = 0; ; attempt++) {
            JsonNode resp = HttpJson.postJson(url, headers, body, PLATFORM);
            JsonNode errors = resp.path("errors");
            if (!(errors.isArray() && !errors.isEmpty()) && !errors.isString() && !errors.isObject()) {
                return resp.path("data");
            }
            String message = HttpJson.abbreviate(errors.toString());
            if (hasCode(errors, "THROTTLED")) {
                long wait = throttleWaitMillis(resp.path("extensions").path("cost"));
                if (HttpJson.retryPolicy().enabled() && attempt < MAX_THROTTLE_RETRIES && waited + wait <= MAX_THROTTLE_WAIT_MILLIS) {
                    sleep(wait);
                    waited += wait;
                    continue;
                }
                throw new ConnectorHttpException(PLATFORM, 429, Map.<String, List<String>>of(), message);
            }
            if (hasCode(errors, "INTERNAL_SERVER_ERROR")) {
                throw new ConnectorHttpException(PLATFORM, 500, Map.<String, List<String>>of(), message);
            }
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, message);
        }
    }

    /** 等待到余额够这次查询：（查询成本 − 剩余点数）÷ 每秒恢复点数，至少 1 秒 */
    static long throttleWaitMillis(JsonNode cost) {
        double requested = cost.path("requestedQueryCost").asDouble(0);
        JsonNode status = cost.path("throttleStatus");
        double rate = status.path("restoreRate").asDouble(0);
        double missing = requested - status.path("currentlyAvailable").asDouble(0);
        return rate <= 0 || missing <= 0 ? 1000 : Math.max(1000, (long) Math.ceil(missing / rate) * 1000);
    }

    private static boolean hasCode(JsonNode errors, String code) {
        if (errors.isArray()) {
            for (JsonNode e : errors) {
                if (code.equals(HttpJson.text(e.path("extensions"), "code"))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void sleep(long millis) {
        try {
            HttpJson.sleeper.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BizException("ecom.error.connectorIoError", PLATFORM, e.getMessage());
        }
    }

    /** 变更返回的 userErrors 不为空时抛出异常 */
    public static void checkUserErrors(JsonNode payload) {
        JsonNode errors = payload.path("userErrors");
        if (errors.isArray() && !errors.isEmpty()) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(errors.toString()));
        }
    }

    // ---------------------------------------------------------------- ID

    /** gid://shopify/Order/123 → 123（已是数字原样返回） */
    public static String numericId(String gid) {
        if (gid == null) {
            return null;
        }
        int q = gid.indexOf('?');
        String s = q >= 0 ? gid.substring(0, q) : gid;
        return s.substring(s.lastIndexOf('/') + 1);
    }

    /** 123 → gid://shopify/{type}/123（已是 gid 原样返回） */
    public static String gid(String type, String id) {
        return id.startsWith("gid://") ? id : "gid://shopify/" + type + "/" + id;
    }
}
