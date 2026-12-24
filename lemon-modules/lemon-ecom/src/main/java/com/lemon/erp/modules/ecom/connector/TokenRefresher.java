package com.lemon.erp.modules.ecom.connector;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * 一次性刷新令牌的串行刷新（虾皮、Lazada、TikTok Shop：刷新后旧的 refresh_token 不能再用）。
 * 同一店铺的订单同步、库存回传、客服同步可能同时发现令牌快过期，且各自手里的授权信息可能是刷新之前读出来的：
 * 按「接口地址 + refresh_token」加锁，已经被本进程换过的 refresh_token 直接取上次换到的新令牌，不再请求平台。
 * 只在本进程内有效；多实例同时刷新同一店铺时由定时任务互斥保证。结果只放在内存中，不写日志
 */
final class TokenRefresher {

    /** 换到的新令牌保留的时间：足够覆盖一轮定时任务手里的旧授权信息 */
    private static final Duration KEEP = Duration.ofHours(12);
    /** 手里的授权信息落后多次刷新时，最多沿着「旧 → 新」追几次 */
    private static final int MAX_HOPS = 10;

    private record Refreshed(Map<String, String> fields, Instant time) {
    }

    private static final Map<String, Refreshed> DONE = new ConcurrentHashMap<>();
    private static final Object[] LOCKS = Stream.generate(Object::new).limit(64).toArray();

    private TokenRefresher() {
    }

    /**
     * 刷新令牌并保存到 ctx
     *
     * @param valid   ctx 中的令牌现在是否有效（取到别的线程换好的令牌后再判断一次）
     * @param refresh 用 ctx 当前的 refresh_token 请求平台，返回要保存的授权字段
     */
    static void refresh(ConnectorContext ctx, String base, BooleanSupplier valid, Supplier<Map<String, String>> refresh) {
        // 店铺授权由框架跨线程、跨实例独占并先读取数据库最新值；没有数据库授权的上下文只有下面的进程内串行
        ctx.refreshToken(valid, () -> refreshLocal(ctx, base, valid, refresh));
    }

    private static void refreshLocal(ConnectorContext ctx, String base, BooleanSupplier valid, Supplier<Map<String, String>> refresh) {
        DONE.values().removeIf(r -> r.time().plus(KEEP).isBefore(Instant.now()));
        for (int i = 0; i < MAX_HOPS && !valid.getAsBoolean(); i++) {
            String current = ctx.credentials().require("refreshToken");
            String key = base + "|" + ConnectorSigns.sha256Hex(current);
            synchronized (LOCKS[Math.floorMod(key.hashCode(), LOCKS.length)]) {
                Refreshed done = DONE.get(key);
                if (done != null) {
                    ctx.updateCredentials(done.fields());
                    // 平台没有更换 refresh_token 时，上次换到的令牌也过期了就重新请求
                    if (valid.getAsBoolean() || !current.equals(done.fields().get("refreshToken"))) {
                        continue;
                    }
                }
                Map<String, String> fields = refresh.get();
                // 字段值可能为空（清除旧值），不能用 Map.copyOf
                DONE.put(key, new Refreshed(new HashMap<>(fields), Instant.now()));
                ctx.updateCredentials(fields);
                return;
            }
        }
    }
}
