package com.lemon.erp.modules.ecom.connector;

import com.lemon.erp.common.exception.BizException;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Temu 开放平台（partner.temu.com）的调用协议，订单连接器与刊登连接器共用：POST JSON 到网关，公共参数 type（接口名）、app_key、access_token、
 * timestamp（秒，允许前后 5 分钟）、data_type=JSON、version 与业务参数放在同一层；签名 = MD5(app_secret + 按键排序的 k+v + app_secret) 大写，
 * 嵌套对象 / 数组的值为其 JSON 串。响应 {success, errorCode, errorMsg, result}，HTTP 状态始终为 200：
 * 限流（4000004）自动重试后转为 429 的 {@link ConnectorHttpException}，令牌无效转为 ecom.error.connectorAuthFailed，其他错误抛 {@link TemuException}。
 * <p>
 * 网关按授权信息 region 选择（US 美国、EU 欧洲、GLOBAL 其他站点），调用错误的区域会报 120011072；店铺填写了自定义地址时用它。
 */
public final class TemuApi {

    public static final String PLATFORM = "Temu";
    public static final String VERSION = "V1";
    static final Map<String, String> GATEWAYS = Map.of(
            "US", "https://openapi-b-us.temu.com/openapi/router",
            "EU", "https://openapi-b-eu.temu.com/openapi/router",
            "GLOBAL", "https://openapi-b-global.temu.com/openapi/router");
    private static final long RATE_LIMITED = 4000004;
    private static final int RATE_LIMIT_RETRIES = 3;
    /** 令牌不存在、与应用不匹配、过期或已被刷新、未授权 */
    private static final Set<Long> TOKEN_CODES = Set.of(3000030L, 3000031L, 3000033L, 3000034L, 5000000L);

    private TemuApi() {
    }

    /** 平台返回的业务错误，带错误码供连接器判断 */
    public static final class TemuException extends BizException {
        private final long errorCode;

        TemuException(long errorCode, String summary) {
            super("ecom.error.connectorCallFailed", PLATFORM, summary);
            this.errorCode = errorCode;
        }

        public long errorCode() {
            return errorCode;
        }
    }

    /** 调用一个接口，返回 result */
    public static JsonNode call(ConnectorContext ctx, String type, Map<String, ?> business) {
        String gateway = gateway(ctx);
        StoreCredentials c = ctx.credentials();
        for (int attempt = 0; ; attempt++) {
            Map<String, Object> body = new TreeMap<>(business);
            body.put("type", type);
            body.put("app_key", c.require("appKey"));
            body.put("access_token", c.require("accessToken"));
            body.put("timestamp", Instant.now().getEpochSecond());
            body.put("data_type", "JSON");
            body.put("version", VERSION);
            body.put("sign", sign(c.require("appSecret"), body));
            JsonNode resp = HttpJson.postJson(gateway, Map.of(), body, PLATFORM);
            if (resp.path("success").asBoolean(false)) {
                return resp.path("result");
            }
            long code = ConnectorJson.parseLong(HttpJson.text(resp, "errorCode"), 0);
            String detail = ConnectorJson.join(HttpJson.text(resp, "errorCode"), HttpJson.text(resp, "errorMsg"));
            String summary = HttpJson.abbreviate(type + ": " + (detail == null ? resp.toString() : detail));
            if (code == RATE_LIMITED) {
                if (attempt < RATE_LIMIT_RETRIES) {
                    pause(1000L << attempt);
                    continue;
                }
                throw new ConnectorHttpException(PLATFORM, 429, Map.of(), summary);
            }
            if (TOKEN_CODES.contains(code)) {
                throw new BizException("ecom.error.connectorAuthFailed", PLATFORM, summary);
            }
            throw new TemuException(code, summary);
        }
    }

    /** 签名：按键排序（不含 sign），值为字符串原文或 JSON 串 */
    static String sign(String secret, Map<String, Object> params) {
        TreeMap<String, String> sorted = new TreeMap<>();
        params.forEach((k, v) -> {
            if (!"sign".equals(k) && v != null) {
                sorted.put(k, v instanceof String s ? s : v instanceof Number || v instanceof Boolean ? v.toString() : HttpJson.MAPPER.writeValueAsString(v));
            }
        });
        return ConnectorSigns.md5Upper(secret + ConnectorSigns.concatSorted(sorted) + secret);
    }

    static String gateway(ConnectorContext ctx) {
        if (ctx.baseUrlOverride() != null) {
            return ctx.baseUrlOverride();
        }
        String region = ConnectorJson.firstNonBlank(ctx.credentials().get("region"), "US").toUpperCase(Locale.ROOT);
        String gateway = GATEWAYS.get(region);
        if (gateway == null) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, "region must be US, EU or GLOBAL: " + region);
        }
        return gateway;
    }

    /** 订单金额 {amount, currency}：amount 为币种的最小单位（美元为美分，日元没有小数），换算为主单位；没有值时为 null */
    static BigDecimal minorAmount(JsonNode money) {
        BigDecimal v = ConnectorJson.decimal(money, "amount");
        String currency = HttpJson.text(money, "currency");
        if (v == null || currency == null) {
            return null;
        }
        int digits;
        try {
            digits = Math.max(0, Currency.getInstance(currency.trim().toUpperCase(Locale.ROOT)).getDefaultFractionDigits());
        } catch (IllegalArgumentException e) {
            digits = 2;
        }
        return v.movePointLeft(digits);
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
