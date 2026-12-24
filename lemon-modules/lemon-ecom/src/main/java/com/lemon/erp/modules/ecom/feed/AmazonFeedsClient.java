package com.lemon.erp.modules.ecom.feed;

import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.modules.ecom.connector.AmazonSpConnector;
import com.lemon.erp.modules.ecom.connector.ConnectorContext;
import com.lemon.erp.modules.ecom.connector.ConnectorSigns;
import com.lemon.erp.modules.ecom.connector.HttpJson;
import com.lemon.erp.modules.ecom.fba.connector.AmazonReportsClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 亚马逊 Feeds API 2021-06-30 的通用客户端：createFeedDocument → 上传内容到返回的预签名地址 → createFeed（可带 feedOptions）→
 * getFeed 查询处理状态 → 完成后 getFeedDocument 下载处理报告。处理通常需要几分钟，由调用方定时查询，不在请求中等待。
 * 限速：createFeed 每 2 分钟 1 次（突发 15 次），getFeed 每秒 2 次，具体 Feed 类型可能更严。
 * <p>
 * 按亚马逊公开模型实现，尚未用真实账号联调
 */
@Component
@RequiredArgsConstructor
public class AmazonFeedsClient {

    private static final String PLATFORM = "Amazon";
    private static final String BASE = "/feeds/2021-06-30";
    private static final Duration TRANSFER_TIMEOUT = Duration.ofMinutes(5);
    private static final HttpClient TRANSFER = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL).build();

    private final AmazonSpConnector spConnector;

    /**
     * Feed 的处理状态
     *
     * @param status           IN_QUEUE / IN_PROGRESS / DONE / CANCELLED / FATAL
     * @param resultDocumentId 处理报告的文档 ID，没有时为 null
     */
    public record FeedState(String status, String resultDocumentId) {

        public boolean finished() {
            return "DONE".equals(status) || "CANCELLED".equals(status) || "FATAL".equals(status);
        }

        public boolean done() {
            return "DONE".equals(status);
        }
    }

    /**
     * 上传内容并创建 Feed
     *
     * @param contentType 内容类型，文本要带字符集（如 text/xml; charset=UTF-8）
     * @param options     feedOptions，没有时传空
     * @return feedId
     */
    public String submit(ConnectorContext ctx, String feedType, byte[] content, String contentType, Map<String, String> options) {
        JsonNode doc = HttpJson.postJson(url(ctx, "/documents"), spConnector.apiHeaders(ctx), Map.of("contentType", contentType), PLATFORM);
        String documentId = required(doc, "feedDocumentId");
        // 预签名地址不带令牌，Content-Type 必须与创建文档时一致
        send(HttpRequest.newBuilder(URI.create(required(doc, "url"))).header("Content-Type", contentType)
                .PUT(HttpRequest.BodyPublishers.ofByteArray(content)));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("feedType", feedType);
        body.put("marketplaceIds", List.of(ctx.credentials().require("marketplaceId")));
        body.put("inputFeedDocumentId", documentId);
        if (options != null && !options.isEmpty()) {
            body.put("feedOptions", options);
        }
        return required(HttpJson.postJson(url(ctx, "/feeds"), spConnector.apiHeaders(ctx), body, PLATFORM), "feedId");
    }

    public FeedState state(ConnectorContext ctx, String feedId) {
        JsonNode resp = HttpJson.get(url(ctx, "/feeds/" + path(feedId)), spConnector.apiHeaders(ctx), PLATFORM);
        return new FeedState(HttpJson.text(resp, "processingStatus"), HttpJson.text(resp, "resultFeedDocumentId"));
    }

    /** 下载处理报告原文（GZIP 自动解压） */
    public String result(ConnectorContext ctx, String documentId) {
        JsonNode doc = HttpJson.get(url(ctx, "/documents/" + path(documentId)), spConnector.apiHeaders(ctx), PLATFORM);
        HttpResponse<byte[]> resp = send(HttpRequest.newBuilder(URI.create(required(doc, "url"))).GET());
        try {
            return AmazonReportsClient.decode(resp.body(), "GZIP".equalsIgnoreCase(HttpJson.text(doc, "compressionAlgorithm")),
                    resp.headers().firstValue("Content-Type").orElse(null));
        } catch (IOException e) {
            throw new BizException("ecom.error.connectorIoError", PLATFORM, HttpJson.abbreviate(e.getMessage()));
        }
    }

    private static HttpResponse<byte[]> send(HttpRequest.Builder request) {
        try {
            HttpResponse<byte[]> resp = TRANSFER.send(request.timeout(TRANSFER_TIMEOUT).build(), HttpResponse.BodyHandlers.ofByteArray());
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                throw new BizException("ecom.error.feed.transferFailed", resp.statusCode());
            }
            return resp;
        } catch (IOException e) {
            throw new BizException("ecom.error.connectorIoError", PLATFORM, HttpJson.abbreviate(e.getMessage()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BizException("ecom.error.connectorIoError", PLATFORM, e.getMessage());
        }
    }

    private String url(ConnectorContext ctx, String path) {
        return spConnector.apiEndpoint(ctx) + BASE + path;
    }

    private static String path(String s) {
        return ConnectorSigns.enc(s).replace("+", "%20");
    }

    private static String required(JsonNode resp, String field) {
        String v = HttpJson.text(resp, field);
        if (v == null) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(resp.toString()));
        }
        return v;
    }
}
