package com.lemon.erp.modules.ecom.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.lemon.erp.modules.ecom.connector.CredentialCipher;
import com.lemon.erp.modules.ecom.connector.CredentialStore;
import com.lemon.erp.modules.ecom.connector.HttpJson;
import com.lemon.erp.modules.ecom.connector.StoreCredentials;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.mapper.EcomStoreMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.UnaryOperator;

/**
 * 店铺的渠道授权、广告授权在数据库中的读写。批量任务一次查出全部店铺再逐个处理，手里的授权可能已经过期：
 * 读取总是取最新值，写入在短事务中锁定店铺行、合并变化的字段后加密保存，不整体覆盖
 */
@Component
@RequiredArgsConstructor
public class EcomCredentialStores {

    private static final String REFRESH_TOKEN = "refreshToken";

    private final EcomStoreMapper storeMapper;
    private final CredentialCipher cipher;
    private final EcomTokenLock lock;
    private final EcomTx tx;

    /** 渠道授权；onSaved 在保存成功后调用，可为空 */
    public CredentialStore channel(Long storeId, Runnable onSaved) {
        return new Store(storeId, "STORE:" + storeId, EcomStore::getCredentials, onSaved);
    }

    /** 广告授权 */
    public CredentialStore ads(Long storeId) {
        return new Store(storeId, "ADS:" + storeId, EcomStore::getAdsCredentials, null);
    }

    private final class Store implements CredentialStore {
        private final Long storeId;
        private final String key;
        private final SFunction<EcomStore, String> column;
        private final Runnable onSaved;

        Store(Long storeId, String key, SFunction<EcomStore, String> column, Runnable onSaved) {
            this.storeId = storeId;
            this.key = key;
            this.column = column;
            this.onSaved = onSaved;
        }

        @Override
        public Map<String, String> load() {
            return tx.callNew(() -> parse(storeMapper.selectOne(Wrappers.<EcomStore>lambdaQuery().select(EcomStore::getId, column)
                    .eq(EcomStore::getId, storeId))));
        }

        @Override
        public Map<String, String> save(Map<String, String> base, Map<String, String> changes) {
            boolean[] saved = {false};
            Map<String, String> result = tx.callNew(() -> {
                Map<String, String> now = parse(storeMapper.selectCredentialsForUpdate(storeId));
                // 授权已清除：不能只写回令牌；刷新令牌已被更换：手里的结果来自旧授权，以数据库为准
                if (now.isEmpty() || !Objects.equals(now.get(REFRESH_TOKEN), base.get(REFRESH_TOKEN))) {
                    return now;
                }
                saved[0] = true;
                return write(merge(now, changes));
            });
            if (saved[0] && onSaved != null) {
                onSaved.run();
            }
            return result;
        }

        @Override
        public void exclusive(Runnable action) {
            lock.run(key, action);
        }

        private Map<String, String> parse(EcomStore s) {
            return s == null ? Map.of() : StoreCredentials.parse(cipher.decrypt(column.apply(s))).values();
        }

        private Map<String, String> write(Map<String, String> values) {
            storeMapper.update(Wrappers.<EcomStore>lambdaUpdate().set(column, values.isEmpty() ? null
                    : cipher.encrypt(HttpJson.MAPPER.writeValueAsString(new TreeMap<>(values)))).eq(EcomStore::getId, storeId));
            return values;
        }

        private void change(UnaryOperator<Map<String, String>> change) {
            tx.run(() -> write(change.apply(parse(storeMapper.selectCredentialsForUpdate(storeId)))));
        }
    }

    /** 用户重新授权、修改授权：锁定后按最新值修改 */
    void changeChannel(Long storeId, UnaryOperator<Map<String, String>> change) {
        ((Store) channel(storeId, null)).change(change);
    }

    void changeAds(Long storeId, UnaryOperator<Map<String, String>> change) {
        ((Store) ads(storeId)).change(change);
    }

    /** 合并变化的字段，值为 null 的键删除 */
    static Map<String, String> merge(Map<String, String> now, Map<String, String> changes) {
        Map<String, String> merged = new HashMap<>(now);
        changes.forEach((k, v) -> {
            if (v == null) {
                merged.remove(k);
            } else {
                merged.put(k, v);
            }
        });
        return merged;
    }
}
