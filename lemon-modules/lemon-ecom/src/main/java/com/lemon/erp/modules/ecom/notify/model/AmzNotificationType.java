package com.lemon.erp.modules.ecom.notify.model;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 亚马逊通知类型（字典 ecom_amz_notification_type），名称与 Notifications API 的 notificationType 相同
 */
@Getter
@RequiredArgsConstructor
public enum AmzNotificationType {
    /** 订单变化：触发店铺的增量同步 */
    ORDER_CHANGE("1.0", false, false),
    /** 报价变化（自己在售的 ASIN 前 20 个报价）：更新竞品价格与跟卖监控 */
    ANY_OFFER_CHANGED("1.0", false, true),
    /** 报告完成：立即取回报告 */
    REPORT_PROCESSING_FINISHED("1.0", false, false),
    /** Feed 处理完成：立即取回 VAT 发票上传等的结果 */
    FEED_PROCESSING_FINISHED("1.0", false, false),
    /** FBA 库存变化：更新平台仓库存快照 */
    FBA_INVENTORY_AVAILABILITY_CHANGES("1.0", false, true),
    /** 在线商品状态变化：亚马逊只投递到 EventBridge，需要在 AWS 中建规则转发到队列 */
    LISTINGS_ITEM_STATUS_CHANGE("1.0", true, true),
    /** 多渠道配送状态变化：立即同步对应的配送单 */
    FULFILLMENT_ORDER_STATUS("2026-07-04", false, true);

    private final String payloadVersion;
    /** 只支持 EventBridge 目的地 */
    private final boolean eventBridge;
    /** 通知内容是最新状态：同一对象有多条时只处理最新的一条 */
    private final boolean latestOnly;

    /** 通知报文中的类型名，不认识的返回 null（部分类型的报文示例与订阅用的名称不一致，按前缀兼容） */
    public static AmzNotificationType of(String name) {
        if (name == null) {
            return null;
        }
        for (AmzNotificationType t : values()) {
            if (t.name().equals(name) || (t.name() + "D").equals(name)) {
                return t;
            }
        }
        return null;
    }
}
