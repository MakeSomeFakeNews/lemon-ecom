package com.lemon.erp.modules.ecom.ads;

import com.lemon.erp.modules.ecom.connector.CredentialStore;
import com.lemon.erp.modules.ecom.connector.StoreCredentials;
import com.lemon.erp.modules.ecom.entity.EcomStore;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * 调用广告接口的上下文：店铺、解密后的广告授权（与渠道授权分开保存在 ecom_store.ads_credentials）、环境、自定义地址、
 * 广告配置文件 ID，以及保存刷新后令牌的回调（连接器调用 {@link #updateCredentials}，由框架加密写回店铺）
 */
public final class AdsContext {

    private final EcomStore store;
    private StoreCredentials credentials;
    private final boolean sandbox;
    private final String baseUrlOverride;
    private final String profileId;
    private final Consumer<StoreCredentials> saver;
    private final CredentialStore credentialStore;
    private boolean exclusive;

    public AdsContext(EcomStore store, StoreCredentials credentials, boolean sandbox, String baseUrlOverride, String profileId,
                      Consumer<StoreCredentials> saver) {
        this(store, credentials, sandbox, baseUrlOverride, profileId, saver, null);
    }

    /** 授权由框架读写：创建时取数据库最新值 */
    public AdsContext(EcomStore store, boolean sandbox, String baseUrlOverride, String profileId, CredentialStore credentialStore) {
        this(store, new StoreCredentials(credentialStore.load()), sandbox, baseUrlOverride, profileId, null, credentialStore);
    }

    private AdsContext(EcomStore store, StoreCredentials credentials, boolean sandbox, String baseUrlOverride, String profileId,
                       Consumer<StoreCredentials> saver, CredentialStore credentialStore) {
        this.store = store;
        this.credentials = credentials;
        this.sandbox = sandbox;
        this.baseUrlOverride = baseUrlOverride == null || baseUrlOverride.isBlank() ? null : stripSlash(baseUrlOverride.trim());
        this.profileId = profileId == null || profileId.isBlank() ? null : profileId.trim();
        this.saver = saver;
        this.credentialStore = credentialStore;
    }

    public EcomStore store() {
        return store;
    }

    public StoreCredentials credentials() {
        return credentials;
    }

    public boolean sandbox() {
        return sandbox;
    }

    /** 广告配置文件 ID（亚马逊 profileId），没有选择时为 null */
    public String profileId() {
        return profileId;
    }

    /** 自定义地址（私有网关、测试用的模拟服务器），没有为 null */
    public String baseUrlOverride() {
        return baseUrlOverride;
    }

    /** 接口根地址：自定义地址 &gt; 沙箱 / 正式环境默认地址 */
    public String baseUrl(AdsConnectorInfo info) {
        if (baseUrlOverride != null) {
            return baseUrlOverride;
        }
        return stripSlash(sandbox && info.sandboxBaseUrl() != null ? info.sandboxBaseUrl() : info.productionBaseUrl());
    }

    /** 合并更新授权信息（刷新后的访问令牌、过期时间等，值为 null 的键删除）并持久化：只写变化的字段，其余以数据库最新值为准 */
    public void updateCredentials(Map<String, String> changes) {
        if (credentialStore != null) {
            credentials = new StoreCredentials(credentialStore.save(credentials.values(), changes));
            return;
        }
        Map<String, String> merged = new HashMap<>(credentials.values());
        changes.forEach((k, v) -> {
            if (v == null) {
                merged.remove(k);
            } else {
                merged.put(k, v);
            }
        });
        credentials = new StoreCredentials(merged);
        if (saver != null) {
            saver.accept(credentials);
        }
    }

    /**
     * 刷新令牌的统一入口（连接器的 ensureToken 调用）：令牌有效时直接返回；否则独占后重新读取数据库中的授权，
     * 别的线程或实例已经刷新过的直接使用，仍然无效才执行 refresh。刷新令牌只能用一次的平台必须用它，否则并发刷新会互相作废
     *
     * @param valid   {@link #credentials()} 中的令牌现在是否有效
     * @param refresh 用 credentials() 中的刷新令牌请求平台，并调用 {@link #updateCredentials} 保存
     */
    public void refreshToken(BooleanSupplier valid, Runnable refresh) {
        if (valid.getAsBoolean()) {
            return;
        }
        exclusive(() -> {
            if (!valid.getAsBoolean()) {
                refresh.run();
            }
        });
    }

    /** 独占执行并先取数据库中最新的授权；已经独占时直接执行 */
    public void exclusive(Runnable action) {
        if (credentialStore == null || exclusive) {
            action.run();
            return;
        }
        credentialStore.exclusive(() -> {
            exclusive = true;
            try {
                credentials = new StoreCredentials(credentialStore.load());
                action.run();
            } finally {
                exclusive = false;
            }
        });
    }

    private static String stripSlash(String url) {
        return url != null && url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
