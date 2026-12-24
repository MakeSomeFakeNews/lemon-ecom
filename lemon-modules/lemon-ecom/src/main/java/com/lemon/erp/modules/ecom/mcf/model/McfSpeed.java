package com.lemon.erp.modules.ecom.mcf.model;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 多渠道配送的时效（字典 ecom_mcf_speed）。预约配送（ScheduledDelivery）只有日本站使用，不支持
 */
@Getter
@RequiredArgsConstructor
public enum McfSpeed {
    /** 标准 */
    STANDARD("Standard"),
    /** 加急 */
    EXPEDITED("Expedited"),
    /** 优先 */
    PRIORITY("Priority");

    /** 接口中的取值 */
    private final String apiValue;

    public static McfSpeed of(String apiValue) {
        for (McfSpeed s : values()) {
            if (s.apiValue.equals(apiValue)) {
                return s;
            }
        }
        return null;
    }
}
