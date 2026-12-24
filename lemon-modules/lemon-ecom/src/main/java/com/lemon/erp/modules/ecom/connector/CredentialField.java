package com.lemon.erp.modules.ecom.connector;

import java.util.List;

/**
 * 店铺授权信息中的一个字段（店铺表单按它生成输入框）
 *
 * @param key      JSON 键名
 * @param labelKey 显示名称的消息键
 * @param secret   是否敏感（输入框按密码显示，保存后不再回显）
 * @param required 是否必填
 * @param oauth    是否由 OAuth 授权回调自动写入（表单中只读显示「已授权」）
 * @param cached   连接器自己缓存的值（换取的访问令牌、过期时间、令牌归属摘要等）：店铺表单不显示，修改店铺时始终保留原值
 * @param options  可选值，表单显示为下拉框；为空列表时是输入框
 */
public record CredentialField(String key, String labelKey, boolean secret, boolean required, boolean oauth, boolean cached, List<Option> options) {

    /** 一个可选值：保存的取值与显示名称的消息键 */
    public record Option(String value, String labelKey) {
    }

    public CredentialField {
        options = options == null ? List.of() : List.copyOf(options);
    }

    public CredentialField(String key, String labelKey, boolean secret, boolean required, boolean oauth, boolean cached) {
        this(key, labelKey, secret, required, oauth, cached, List.of());
    }

    public CredentialField(String key, String labelKey, boolean secret, boolean required, boolean oauth) {
        this(key, labelKey, secret, required, oauth, false);
    }

    public static CredentialField text(String key, String labelKey, boolean required) {
        return new CredentialField(key, labelKey, false, required, false, false);
    }

    /** 从固定取值中选择的非敏感字段 */
    public static CredentialField select(String key, String labelKey, boolean required, List<Option> options) {
        return new CredentialField(key, labelKey, false, required, false, false, options);
    }

    public static CredentialField secret(String key, String labelKey) {
        return new CredentialField(key, labelKey, true, true, false, false);
    }

    public static CredentialField token(String key, String labelKey) {
        return new CredentialField(key, labelKey, true, false, true, false);
    }

    /** 由 OAuth 回调写入、表单只读显示的非敏感字段（平台店铺 ID、卖家名称等） */
    public static CredentialField oauthInfo(String key, String labelKey) {
        return new CredentialField(key, labelKey, false, false, true, false);
    }

    /** 连接器缓存的字段（不显示、修改店铺时保留）；secret 表示值是令牌 */
    public static CredentialField cached(String key, boolean secret) {
        return new CredentialField(key, null, secret, false, false, true);
    }
}
