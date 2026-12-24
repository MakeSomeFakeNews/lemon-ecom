package com.lemon.erp.modules.ecom.notify.service;

import com.lemon.erp.modules.ecom.connector.ConnectorJson;
import com.lemon.erp.modules.ecom.connector.HttpJson;
import com.lemon.erp.modules.ecom.notify.model.AmzNotificationType;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;

import java.time.LocalDateTime;

/**
 * 解析后的通知。各类型的报文大小写不一致（NotificationType / notificationType），经 EventBridge 转发的外面还有一层 detail，这里统一取值
 *
 * @param type      通知类型，系统不处理的类型为 null
 * @param typeName  报文中的类型名
 * @param bizKey    通知的对象（订单号、ASIN、报告 ID、SKU）
 * @param payload   该类型的内容
 */
public record AmzMessage(String notificationId, AmzNotificationType type, String typeName, String sellerId, String marketplaceId, String bizKey,
                         LocalDateTime eventTime, JsonNode payload) {

    /** 解析通知报文，不是亚马逊通知（不是 JSON、没有通知 ID）返回 null */
    public static AmzMessage parse(String body) {
        JsonNode root;
        try {
            root = HttpJson.MAPPER.readTree(body == null ? "" : body);
        } catch (JacksonException e) {
            return null;
        }
        if (root == null || !root.isObject()) {
            return null;
        }
        if (root.path("detail").isObject() && root.has("detail-type")) {
            root = root.path("detail");
        }
        String id = text(pick(root, "NotificationMetadata"), "NotificationId");
        String typeName = text(root, "NotificationType");
        if (id == null || typeName == null) {
            return null;
        }
        AmzNotificationType type = AmzNotificationType.of(typeName);
        LocalDateTime time = ConnectorJson.isoTime(text(root, "EventTime"));
        JsonNode p = pick(root, "Payload");
        if (type == null) {
            return new AmzMessage(id, null, typeName, text(p, "SellerId"), null, null, time, p);
        }
        String marketplace = null;
        String key;
        switch (type) {
            case ORDER_CHANGE -> {
                p = pick(p, "OrderChangeNotification");
                marketplace = text(pick(p, "Summary"), "MarketplaceId");
                key = text(p, "AmazonOrderId");
            }
            case ANY_OFFER_CHANGED -> {
                p = pick(p, "AnyOfferChangedNotification");
                JsonNode t = pick(p, "OfferChangeTrigger");
                marketplace = text(t, "MarketplaceId");
                String condition = text(t, "ItemCondition");
                // 二手等其他成色与全新的分开，互不代替
                key = text(t, "ASIN") + (condition == null || "new".equalsIgnoreCase(condition) ? "" : "|" + condition);
            }
            case REPORT_PROCESSING_FINISHED -> {
                p = pick(p, "ReportProcessingFinishedNotification");
                key = text(p, "ReportId");
            }
            case FEED_PROCESSING_FINISHED -> {
                p = pick(p, "FeedProcessingFinishedNotification");
                key = text(p, "FeedId");
            }
            case FBA_INVENTORY_AVAILABILITY_CHANGES -> key = text(p, "SKU");
            case LISTINGS_ITEM_STATUS_CHANGE -> {
                marketplace = text(p, "MarketplaceId");
                key = text(p, "Sku");
            }
            case FULFILLMENT_ORDER_STATUS -> key = text(pick(p, "Order"), "OrderId");
            default -> key = null;
        }
        return new AmzMessage(id, type, type.name(), seller(p), marketplace, key, time, p);
    }

    private static String seller(JsonNode p) {
        String id = text(p, "SellerId");
        return id == null ? text(p, "MerchantId") : id;
    }

    /** 取字段，兼容首字母大小写 */
    static JsonNode pick(JsonNode node, String field) {
        JsonNode v = node.path(field);
        return v.isMissingNode() ? node.path(Character.toLowerCase(field.charAt(0)) + field.substring(1)) : v;
    }

    static String text(JsonNode node, String field) {
        JsonNode v = pick(node, field);
        return v.isMissingNode() || v.isNull() ? null : v.asString();
    }
}
