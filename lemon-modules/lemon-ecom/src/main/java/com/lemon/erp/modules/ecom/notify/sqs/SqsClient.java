package com.lemon.erp.modules.ecom.notify.sqs;

import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.modules.ecom.connector.HttpJson;
import tools.jackson.databind.JsonNode;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Amazon SQS 客户端（AWS JSON 1.0 协议 + {@link AwsSigV4}），只有收取、批量删除、查询消息数三个操作。
 * 访问密钥需要队列的 sqs:ReceiveMessage、sqs:DeleteMessage、sqs:GetQueueAttributes 权限
 *
 * @param endpoint 服务地址，如 https://sqs.us-east-1.amazonaws.com
 * @param queueUrl 队列地址
 */
public record SqsClient(String endpoint, String queueUrl, String region, AwsSigV4.Credentials credentials) {

    private static final String PLATFORM = "Amazon SQS";
    private static final String CONTENT_TYPE = "application/x-amz-json-1.0";
    /** DeleteMessageBatch 每次最多 10 条 */
    private static final int BATCH = 10;
    private static final Pattern ARN = Pattern.compile("^arn:aws:sqs:([a-z0-9-]+):(\\d{12}):([A-Za-z0-9_-]{1,80})$");

    /** 收到的消息，删除时用 receiptHandle */
    public record Message(String messageId, String receiptHandle, String body) {
    }

    /** 队列 ARN 的组成 */
    public record Arn(String region, String accountId, String queueName) {
    }

    /** 解析标准队列的 ARN（亚马逊通知不支持 FIFO 队列） */
    public static Arn parseArn(String arn) {
        Matcher m = ARN.matcher(arn == null ? "" : arn.trim());
        if (!m.matches()) {
            throw new BizException("ecom.error.notify.arnInvalid");
        }
        return new Arn(m.group(1), m.group(2), m.group(3));
    }

    /**
     * @param region           为空时取 ARN 中的区域
     * @param endpointOverride 自定义服务地址（VPC 终端节点等），为空按区域取默认地址
     */
    public static SqsClient of(String arn, String region, String endpointOverride, AwsSigV4.Credentials credentials) {
        Arn a = parseArn(arn);
        String r = region == null || region.isBlank() ? a.region() : region.trim();
        String base = endpointOverride == null || endpointOverride.isBlank() ? "https://sqs." + r + ".amazonaws.com" : endpointOverride.trim();
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return new SqsClient(base, base + "/" + a.accountId() + "/" + a.queueName(), r, credentials);
    }

    /**
     * 收取消息（最多 10 条）
     *
     * @param waitSeconds       长轮询等待秒数
     * @param visibilitySeconds 收到后对其他消费者不可见的秒数，期间没有删除的会再次收到
     */
    public List<Message> receive(int waitSeconds, int visibilitySeconds) {
        JsonNode resp = call("ReceiveMessage", Map.of("QueueUrl", queueUrl, "MaxNumberOfMessages", BATCH, "WaitTimeSeconds", waitSeconds,
                "VisibilityTimeout", visibilitySeconds));
        List<Message> out = new ArrayList<>();
        for (JsonNode m : resp.path("Messages")) {
            out.add(new Message(HttpJson.text(m, "MessageId"), HttpJson.text(m, "ReceiptHandle"), HttpJson.text(m, "Body")));
        }
        return out;
    }

    /** 批量删除，返回删除成功的条数（个别失败的之后会再次收到，按通知 ID 去重后再删） */
    public int delete(List<String> receiptHandles) {
        int ok = 0;
        for (int i = 0; i < receiptHandles.size(); i += BATCH) {
            List<Map<String, Object>> entries = new ArrayList<>();
            for (String h : receiptHandles.subList(i, Math.min(receiptHandles.size(), i + BATCH))) {
                entries.add(Map.of("Id", String.valueOf(entries.size()), "ReceiptHandle", h));
            }
            ok += call("DeleteMessageBatch", Map.of("QueueUrl", queueUrl, "Entries", entries)).path("Successful").size();
        }
        return ok;
    }

    /** 队列中大约的消息数（同时用于测试连接） */
    public int approximateCount() {
        JsonNode resp = call("GetQueueAttributes", Map.of("QueueUrl", queueUrl, "AttributeNames", List.of("ApproximateNumberOfMessages")));
        return resp.path("Attributes").path("ApproximateNumberOfMessages").asInt(0);
    }

    private JsonNode call(String action, Map<String, Object> body) {
        String json = HttpJson.MAPPER.writeValueAsString(body);
        URI uri = URI.create(endpoint + "/");
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Content-Type", CONTENT_TYPE);
        headers.put("X-Amz-Target", "AmazonSQS." + action);
        headers.putAll(AwsSigV4.sign("POST", uri, headers, json, region, "sqs", credentials, Instant.now()));
        return HttpJson.requestRaw("POST", uri.toString(), headers, json, CONTENT_TYPE, PLATFORM);
    }

    /** 不输出密钥 */
    @Override
    public String toString() {
        return "SqsClient[" + queueUrl + "]";
    }
}
