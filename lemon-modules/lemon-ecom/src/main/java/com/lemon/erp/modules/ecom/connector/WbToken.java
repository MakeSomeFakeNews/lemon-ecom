package com.lemon.erp.modules.ecom.connector;

import tools.jackson.databind.JsonNode;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Base64;

/**
 * Wildberries 的 API 令牌（JWT，创建后 180 天有效，不能续期，到期要在卖家后台重新创建）。只读取 payload，不校验签名。
 * 官方说明：https://dev.wildberries.ru/en/openapi/api-information#tag/authorization
 *
 * @param expireTime 到期时间（exp），没有为 null
 * @param scopes     权限位（s）
 * @param country    卖家账号注册国家（c，小写两位代码），没有为 null
 * @param sandbox    测试令牌（t = true，只能用于沙箱）
 * @param type       令牌类型（acc）：1 基础、2 测试、3 个人、4 服务
 */
public record WbToken(LocalDateTime expireTime, long scopes, String country, boolean sandbox, int type) {

    /** 令牌类别在权限位中的位置 */
    public enum Scope {
        CONTENT(1), ANALYTICS(2), PRICES(3), MARKETPLACE(4), STATISTICS(5), PROMOTION(6), FEEDBACKS(7), CHAT(9), SUPPLIES(10), RETURNS(11),
        DOCUMENTS(12), FINANCE(13);

        private final int bit;

        Scope(int bit) {
            this.bit = bit;
        }
    }

    private static final int READ_ONLY_BIT = 30;

    /** 不是 JWT 时返回 null（由平台判断是否有效） */
    public static WbToken parse(String token) {
        String[] parts = token == null ? new String[0] : token.trim().split("\\.");
        if (parts.length != 3) {
            return null;
        }
        try {
            JsonNode p = HttpJson.MAPPER.readTree(new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8));
            return new WbToken(ConnectorJson.unixSeconds(p.get("exp")), p.path("s").asLong(0), ConnectorJson.str(p, "c"),
                    p.path("t").asBoolean(false), p.path("acc").asInt(0));
        } catch (RuntimeException e) {
            return null;
        }
    }

    public boolean has(Scope scope) {
        return (scopes >> scope.bit & 1) == 1;
    }

    public boolean readOnly() {
        return (scopes >> READ_ONLY_BIT & 1) == 1;
    }

    public boolean expired(LocalDateTime now) {
        return expireTime != null && !expireTime.isAfter(now);
    }

    /** 中国注册的卖家账号，接口域名为 .cn */
    public boolean china() {
        return "cn".equalsIgnoreCase(country);
    }
}
