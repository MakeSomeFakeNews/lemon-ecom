package com.lemon.erp.modules.ecom.connector;

import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;

/**
 * Wildberries 接口返回非 2xx：除 {@link ConnectorHttpException} 的内容外带上完整的错误 JSON（发货、库存的 409 在其中列出具体的订单和商品）
 */
public final class WbApiException extends ConnectorHttpException {

    private final transient JsonNode body;

    WbApiException(int status, Map<String, List<String>> headers, String summary, JsonNode body) {
        super(WbApi.PLATFORM, status, headers, summary);
        this.body = body;
    }

    /** 错误内容，不是 JSON 时为 MissingNode */
    public JsonNode body() {
        return body == null ? HttpJson.MAPPER.missingNode() : body;
    }

    /** 平台错误码（code），没有为空串 */
    public String code() {
        JsonNode b = body().isArray() ? body().path(0) : body();
        String code = ConnectorJson.str(b, "code");
        return code == null ? "" : code;
    }

    public boolean isRateLimited() {
        return statusCode() == 429;
    }

    public boolean isForbidden() {
        return statusCode() == 403;
    }
}
