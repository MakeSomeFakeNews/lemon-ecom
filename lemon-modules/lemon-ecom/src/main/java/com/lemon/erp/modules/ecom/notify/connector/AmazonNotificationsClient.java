package com.lemon.erp.modules.ecom.notify.connector;

import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.modules.ecom.connector.AmazonSpConnector;
import com.lemon.erp.modules.ecom.connector.ConnectorContext;
import com.lemon.erp.modules.ecom.connector.ConnectorHttpException;
import com.lemon.erp.modules.ecom.connector.ConnectorSigns;
import com.lemon.erp.modules.ecom.connector.HttpJson;
import com.lemon.erp.modules.ecom.notify.model.AmzNotificationType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 亚马逊 Notifications API v1：
 * <ul>
 *   <li>目的地（createDestination / getDestinations）和删除订阅是免授权（grantless）接口，用 client_credentials 令牌，
 *       scope 为 sellingpartnerapi::notifications；目的地属于应用，同一队列只建一个</li>
 *   <li>创建、查询订阅用卖家授权的令牌；订阅属于卖家账号，同一类型已存在时返回 409，取回已有的订阅</li>
 * </ul>
 * 报价变化按 5 分钟合并（aggregationSettings.FiveMinutes）。限速均为每秒 1 次、突发 5 次。
 * <p>
 * 按亚马逊公开模型与文档实现，尚未用真实账号联调。需要真实账号核对：
 * <ul>
 *   <li>REPORT_PROCESSING_FINISHED、FEED_PROCESSING_FINISHED 的 payloadVersion：文档标注为 1.0，报文示例中为 2020-09-04，这里订阅用 1.0</li>
 *   <li>FULFILLMENT_ORDER_STATUS（报文 2026-07-04 版）对经 Fulfillment Outbound 2020-07-01 版创建的配送单是否同样推送，order.orderId 是否为提交的订单号</li>
 *   <li>createDestination 要求队列的访问策略已允许亚马逊的主体 437568002678 发送消息（sqs:SendMessage、sqs:GetQueueAttributes），没有时的报错内容</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class AmazonNotificationsClient {

    private static final String PLATFORM = "Amazon";
    private static final String BASE = "/notifications/v1";
    private static final String SCOPE = "sellingpartnerapi::notifications";
    private static final int CONFLICT = 409;

    private final AmazonSpConnector spConnector;

    /** 亚马逊返回的订阅 */
    public record Subscription(String subscriptionId, String destinationId, String payloadVersion) {
    }

    /** SQS 目的地：已有同一队列的直接使用，否则新建，返回目的地 ID */
    public String ensureSqsDestination(ConnectorContext ctx, String name, String arn) {
        Map<String, String> headers = spConnector.grantlessHeaders(ctx, SCOPE);
        for (JsonNode d : destinations(ctx, headers)) {
            if (arn.equals(HttpJson.text(d.path("resource").path("sqs"), "arn"))) {
                return HttpJson.text(d, "destinationId");
            }
        }
        return createDestination(ctx, headers, name, Map.of("sqs", Map.of("arn", arn)));
    }

    /** EventBridge 目的地：已有同一账号、区域的直接使用，否则新建 */
    public String ensureEventBridgeDestination(ConnectorContext ctx, String name, String accountId, String region) {
        Map<String, String> headers = spConnector.grantlessHeaders(ctx, SCOPE);
        for (JsonNode d : destinations(ctx, headers)) {
            JsonNode eb = d.path("resource").path("eventBridge");
            if (accountId.equals(HttpJson.text(eb, "accountId")) && region.equals(HttpJson.text(eb, "region"))) {
                return HttpJson.text(d, "destinationId");
            }
        }
        return createDestination(ctx, headers, name, Map.of("eventBridge", Map.of("accountId", accountId, "region", region)));
    }

    private JsonNode destinations(ConnectorContext ctx, Map<String, String> headers) {
        return HttpJson.get(spConnector.apiEndpoint(ctx) + BASE + "/destinations", headers, PLATFORM).path("payload");
    }

    private String createDestination(ConnectorContext ctx, Map<String, String> headers, String name, Map<String, Object> resource) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("resourceSpecification", resource);
        JsonNode resp = HttpJson.postJson(spConnector.apiEndpoint(ctx) + BASE + "/destinations", headers, body, PLATFORM);
        return required(resp, "destinationId");
    }

    /** 创建订阅；该类型已有订阅时返回已有的（投递到其他目的地时由调用方提示） */
    public Subscription subscribe(ConnectorContext ctx, AmzNotificationType type, String destinationId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("payloadVersion", type.getPayloadVersion());
        body.put("destinationId", destinationId);
        if (type == AmzNotificationType.ANY_OFFER_CHANGED) {
            body.put("processingDirective", Map.of("eventFilter", Map.of("eventFilterType", type.name(),
                    "aggregationSettings", Map.of("aggregationTimePeriod", "FiveMinutes"))));
        }
        try {
            JsonNode resp = HttpJson.postJson(url(ctx, type), spConnector.apiHeaders(ctx), body, PLATFORM);
            return new Subscription(required(resp, "subscriptionId"), destinationId, type.getPayloadVersion());
        } catch (ConnectorHttpException e) {
            Subscription existing = e.statusCode() == CONFLICT ? find(ctx, type) : null;
            if (existing == null) {
                throw e;
            }
            return existing;
        }
    }

    /** 该类型当前的订阅，没有返回 null */
    public Subscription find(ConnectorContext ctx, AmzNotificationType type) {
        try {
            JsonNode p = HttpJson.get(url(ctx, type) + "?payloadVersion=" + ConnectorSigns.enc(type.getPayloadVersion()), spConnector.apiHeaders(ctx),
                    PLATFORM).path("payload");
            String id = HttpJson.text(p, "subscriptionId");
            return id == null ? null : new Subscription(id, HttpJson.text(p, "destinationId"), HttpJson.text(p, "payloadVersion"));
        } catch (ConnectorHttpException e) {
            if (e.isNotFound()) {
                return null;
            }
            throw e;
        }
    }

    /** 删除订阅，已不存在的视为成功 */
    public void unsubscribe(ConnectorContext ctx, AmzNotificationType type, String subscriptionId) {
        try {
            HttpJson.request("DELETE", url(ctx, type) + "/" + ConnectorSigns.enc(subscriptionId), spConnector.grantlessHeaders(ctx, SCOPE), null, PLATFORM);
        } catch (ConnectorHttpException e) {
            if (!e.isNotFound()) {
                throw e;
            }
        }
    }

    private String url(ConnectorContext ctx, AmzNotificationType type) {
        return spConnector.apiEndpoint(ctx) + BASE + "/subscriptions/" + type.name();
    }

    private static String required(JsonNode resp, String field) {
        String v = HttpJson.text(resp.path("payload"), field);
        if (v == null) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(resp.toString()));
        }
        return v;
    }
}
