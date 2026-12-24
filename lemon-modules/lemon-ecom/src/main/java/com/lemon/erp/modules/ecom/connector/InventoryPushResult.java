package com.lemon.erp.modules.ecom.connector;

import java.util.Map;

/**
 * 回传库存的结果
 *
 * @param failures 平台拒绝的 SKU → 原因，其余为成功
 */
public record InventoryPushResult(Map<String, String> failures) {

    public InventoryPushResult {
        failures = failures == null ? Map.of() : Map.copyOf(failures);
    }

    public static InventoryPushResult ok() {
        return new InventoryPushResult(Map.of());
    }
}
