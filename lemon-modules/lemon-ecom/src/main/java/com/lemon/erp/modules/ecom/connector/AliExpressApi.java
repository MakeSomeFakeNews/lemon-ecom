package com.lemon.erp.modules.ecom.connector;

import com.lemon.erp.common.exception.BizException;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * 速卖通开放平台（openservice.aliexpress.com）的调用协议，订单连接器与刊登连接器共用。
 * <ul>
 *   <li>业务接口：POST {@code https://api-sg.aliexpress.com/sync}，method 作为普通参数参与签名；
 *       系统接口（令牌）：{@code https://api-sg.aliexpress.com/rest{path}}，签名原文前面要加接口路径</li>
 *   <li>签名：全部参数（不含 sign）按键的 ASCII 顺序拼成 k1v1k2v2…，HMAC-SHA256(appSecret) 大写十六进制；timestamp 为毫秒</li>
 *   <li>错误都在 HTTP 200 的响应体中：error_response，或顶层 code 不为 0。限流转为 429 的 {@link ConnectorHttpException}（先自动重试），
 *       令牌失效转为 ecom.error.connectorAuthFailed</li>
 *   <li>列表字段可能直接是数组，也可能多包一层元素类型（如 target_list.order_dto），用 {@link #items} 统一读取</li>
 * </ul>
 * 旧的淘宝开放平台网关（gw.api.taobao.com、eco.taobao.com）对速卖通已下线，店铺仍填写旧地址时改用新网关。
 */
public final class AliExpressApi {

    public static final String PLATFORM = "AliExpress";
    static final String BASE = "https://api-sg.aliexpress.com";
    /** 官方建议在令牌过期前 30 分钟刷新 */
    static final long REFRESH_AHEAD_SECONDS = 1800;
    private static final int RATE_LIMIT_RETRIES = 3;
    private static final Set<String> RATE_LIMIT_CODES = Set.of("ApiCallLimit", "AppCallLimit", "SellerCallLimit", "7");
    private static final Set<String> TOKEN_CODES = Set.of("IllegalAccessToken", "InvalidAccessToken", "AccessTokenExpired", "26", "27");

    private AliExpressApi() {
    }

    /** 调用业务接口，返回 {@code <method>_response} 的内容；令牌快过期时先刷新 */
    public static JsonNode call(ConnectorContext ctx, String method, Map<String, String> business) {
        ensureToken(ctx);
        for (int attempt = 0; ; attempt++) {
            StoreCredentials c = ctx.credentials();
            TreeMap<String, String> params = new TreeMap<>(ConnectorJson.compact(business));
            params.put("method", method);
            params.put("access_token", c.require("accessToken"));
            JsonNode resp = HttpJson.postForm(root(ctx) + "/sync", Map.of(), sign(c, "", params), PLATFORM);
            Failure f = failure(resp);
            if (f == null) {
                String key = method.replace('.', '_') + "_response";
                return resp.has(key) ? resp.path(key) : resp;
            }
            if (RATE_LIMIT_CODES.contains(f.code()) || f.summary().contains("accesscontrol.limited")) {
                if (attempt < RATE_LIMIT_RETRIES) {
                    pause(1000L << attempt);
                    continue;
                }
                throw new ConnectorHttpException(PLATFORM, 429, Map.of(), f.summary());
            }
            if (TOKEN_CODES.contains(f.code())) {
                throw new BizException("ecom.error.connectorAuthFailed", PLATFORM, f.summary());
            }
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, f.summary());
        }
    }

    /** 调用令牌接口（/auth/token/create、/auth/token/refresh），返回令牌字段 */
    static JsonNode auth(ConnectorContext ctx, String path, Map<String, String> business) {
        JsonNode resp = HttpJson.postForm(root(ctx) + "/rest" + path, Map.of(), sign(ctx.credentials(), path, new TreeMap<>(business)), PLATFORM);
        Failure f = failure(resp);
        if (f != null || HttpJson.text(resp, "access_token") == null) {
            throw new BizException("ecom.error.connectorAuthFailed", PLATFORM, f != null ? f.summary() : HttpJson.abbreviate(resp.toString()));
        }
        return resp;
    }

    /**
     * 令牌快过期时用刷新令牌换新的（刷新后旧的刷新令牌不再使用，必须保存新值）；没有刷新令牌（直接填写的长期令牌）时原样使用
     */
    static void ensureToken(ConnectorContext ctx) {
        if (ctx.credentials().get("refreshToken") == null) {
            return;
        }
        TokenRefresher.refresh(ctx, root(ctx), () -> tokenValid(ctx.credentials()),
                () -> tokenFields(auth(ctx, "/auth/token/refresh", Map.of("refresh_token", ctx.credentials().require("refreshToken")))));
    }

    private static boolean tokenValid(StoreCredentials c) {
        long expiresAt = ConnectorJson.parseLong(c.get("expiresAt"), 0);
        return c.get("accessToken") != null && (expiresAt == 0 || expiresAt - REFRESH_AHEAD_SECONDS > Instant.now().getEpochSecond());
    }

    static Map<String, String> tokenFields(JsonNode resp) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("accessToken", HttpJson.text(resp, "access_token"));
        String refresh = HttpJson.text(resp, "refresh_token");
        if (refresh != null && !refresh.isBlank()) {
            m.put("refreshToken", refresh);
        }
        long expiresIn = ConnectorJson.parseLong(HttpJson.text(resp, "expires_in"), 0);
        // 没有返回有效期时清掉旧值，避免每次调用都刷新
        m.put("expiresAt", expiresIn > 0 ? String.valueOf(Instant.now().getEpochSecond() + expiresIn) : null);
        return m;
    }

    /** 列表：直接是数组，或对象里包了一层数组；都不是时为空 */
    public static List<JsonNode> items(JsonNode node) {
        List<JsonNode> out = new ArrayList<>();
        if (node == null) {
            return out;
        }
        if (node.isArray()) {
            node.forEach(out::add);
            return out;
        }
        for (Map.Entry<String, JsonNode> e : node.properties()) {
            if (e.getValue().isArray()) {
                e.getValue().forEach(out::add);
                return out;
            }
        }
        return out;
    }

    /** result 中 success 为 false 时抛出异常（没有 success 字段视为成功） */
    public static JsonNode requireSuccess(JsonNode result) {
        JsonNode success = result.get("success");
        if (success != null && !success.isNull() && !"true".equalsIgnoreCase(success.asString())) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(result.toString()));
        }
        return result;
    }

    static boolean rateLimited(Throwable e) {
        return ConnectorHttpException.is(e, 429);
    }

    /** 接口根地址：去掉自定义地址末尾的 /sync、/rest；已下线的淘宝网关换成新网关 */
    static String root(ConnectorContext ctx) {
        String url = ctx.baseUrlOverride();
        if (url == null || url.contains(".taobao.com")) {
            return BASE;
        }
        return url.replaceAll("/(sync|rest)$", "");
    }

    /** 补上系统参数并签名，返回表单请求体 */
    private static String sign(StoreCredentials c, String path, TreeMap<String, String> params) {
        params.put("app_key", c.require("appKey"));
        params.put("timestamp", String.valueOf(System.currentTimeMillis()));
        params.put("sign_method", "sha256");
        params.put("sign", signature(c.require("appSecret"), path, params));
        return ConnectorSigns.query(params);
    }

    static String signature(String appSecret, String path, TreeMap<String, String> params) {
        return ConnectorSigns.hmacSha256Hex(appSecret, path + ConnectorSigns.concatSorted(params)).toUpperCase();
    }

    private record Failure(String code, String summary) {
    }

    private static Failure failure(JsonNode resp) {
        JsonNode e = resp.path("error_response");
        if (e.isMissingNode()) {
            String code = HttpJson.text(resp, "code");
            if (code == null || code.isBlank() || "0".equals(code)) {
                return null;
            }
            e = resp;
        }
        String code = HttpJson.text(e, "code");
        String text = ConnectorJson.join(code, HttpJson.text(e, "sub_code"), HttpJson.text(e, "msg"), HttpJson.text(e, "sub_msg"), HttpJson.text(e, "message"));
        return new Failure(code == null ? "" : code, HttpJson.abbreviate(text == null ? e.toString() : text));
    }

    private static void pause(long millis) {
        try {
            HttpJson.sleeper.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new BizException("ecom.error.connectorIoError", PLATFORM, ex.getMessage());
        }
    }
}
