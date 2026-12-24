package com.lemon.erp.modules.ecom.aplus.connector;

import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.modules.ecom.aplus.dto.AplusViews;
import com.lemon.erp.modules.ecom.connector.AmazonSpConnector;
import com.lemon.erp.modules.ecom.connector.ConnectorContext;
import com.lemon.erp.modules.ecom.connector.ConnectorJson;
import com.lemon.erp.modules.ecom.connector.ConnectorSigns;
import com.lemon.erp.modules.ecom.connector.HttpJson;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 亚马逊 A+ Content API 2020-11-01 与 Uploads API 2020-11-01：
 * <ul>
 *   <li>searchContentDocuments 列出全部页面（只有名称、状态、更新时间）；getContentDocument 取内容；listContentDocumentAsinRelations 取关联的 ASIN</li>
 *   <li>createContentDocument / updateContentDocument 保存为草稿；postContentDocumentAsinRelations 替换全部关联；
 *       validateContentDocumentAsinRelations 校验（返回 200 不代表通过，看 errors）；postContentDocumentApprovalSubmission 提交审核；
 *       postContentDocumentSuspendSubmission 从全部 ASIN 上撤下</li>
 *   <li>图片：createUploadDestinationForResource（资源 aplus/2020-11-01/contentDocuments）返回上传标识和地址，
 *       地址的查询参数作为表单字段、图片放在最后的 File 字段，POST 到不带参数的地址</li>
 * </ul>
 * 限速均为每秒 10 次；官方建议查询审核状态时每个页面每小时最多取一次内容，因此状态从列表取。
 * <p>
 * 按公开模型与文档实现，尚未用真实账号联调，需要真实账号核对：
 * <ul>
 *   <li>应用需要「商品刊登」角色，店铺需要品牌备案</li>
 *   <li>contentMD5 的编码（模型示例为十六进制，按此实现）</li>
 *   <li>审核未通过的原因：接口没有返回字段，只能到卖家后台查看</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class AmazonAplusClient {

    private static final String PLATFORM = "Amazon A+";
    private static final String BASE = "/aplus/2020-11-01/contentDocuments";
    private static final int MAX_PAGES = 100;
    private static final Duration UPLOAD_TIMEOUT = Duration.ofMinutes(2);
    private static final HttpClient UPLOADER = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();

    private final AmazonSpConnector spConnector;

    /** 页面的基本信息；status 为 APPROVED / DRAFT / REJECTED / SUBMITTED */
    public record Meta(String key, String name, String status, LocalDateTime updateTime) {
    }

    public List<Meta> search(ConnectorContext ctx) {
        List<Meta> out = new ArrayList<>();
        String token = null;
        int pages = 0;
        do {
            // 带分页令牌时站点参数仍是必填
            JsonNode resp = HttpJson.get(url(ctx, "", token == null ? "" : "&pageToken=" + ConnectorSigns.enc(token)), spConnector.apiHeaders(ctx), PLATFORM);
            for (JsonNode r : resp.path("contentMetadataRecords")) {
                JsonNode m = r.path("contentMetadata");
                out.add(new Meta(HttpJson.text(r, "contentReferenceKey"), HttpJson.text(m, "name"), HttpJson.text(m, "status"),
                        ConnectorJson.isoTime(HttpJson.text(m, "updateTime"))));
            }
            token = HttpJson.text(resp, "nextPageToken");
        } while (token != null && ++pages < MAX_PAGES);
        if (token != null) {
            // 没有取完时不能据此判断哪些页面已删除
            throw new BizException("ecom.error.aplus.tooMany");
        }
        return out;
    }

    /** 页面内容 contentDocument */
    public JsonNode document(ConnectorContext ctx, String key) {
        return HttpJson.get(url(ctx, "/" + path(key), "&includedDataSet=CONTENTS"), spConnector.apiHeaders(ctx), PLATFORM)
                .path("contentRecord").path("contentDocument");
    }

    /** 关联的 ASIN */
    public List<String> asins(ConnectorContext ctx, String key) {
        List<String> out = new ArrayList<>();
        String token = null;
        int pages = 0;
        do {
            JsonNode resp = HttpJson.get(url(ctx, "/" + path(key) + "/asins", token == null ? "" : "&pageToken=" + ConnectorSigns.enc(token)),
                    spConnector.apiHeaders(ctx), PLATFORM);
            resp.path("asinMetadataSet").forEach(a -> out.add(HttpJson.text(a, "asin")));
            token = HttpJson.text(resp, "nextPageToken");
        } while (token != null && ++pages < MAX_PAGES);
        return out;
    }

    /** 保存为草稿，key 为空时新建；返回内容标识 */
    public String save(ConnectorContext ctx, String key, JsonNode document) {
        JsonNode resp = HttpJson.postJson(url(ctx, key == null ? "" : "/" + path(key), ""), spConnector.apiHeaders(ctx), Map.of("contentDocument", document), PLATFORM);
        String saved = HttpJson.text(resp, "contentReferenceKey");
        if (saved == null) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(resp.toString()));
        }
        return saved;
    }

    /** 替换全部关联的 ASIN（去掉的 ASIN 上页面会撤下） */
    public void relate(ConnectorContext ctx, String key, Collection<String> asins) {
        HttpJson.postJson(url(ctx, "/" + path(key) + "/asins", ""), spConnector.apiHeaders(ctx), Map.of("asinSet", asins), PLATFORM);
    }

    /** 校验内容能否用于这些 ASIN */
    public List<AplusViews.Issue> validate(ConnectorContext ctx, JsonNode document, Collection<String> asins) {
        String url = spConnector.apiEndpoint(ctx) + "/aplus/2020-11-01/contentAsinValidations?marketplaceId=" + marketplace(ctx)
                + (asins.isEmpty() ? "" : "&asinSet=" + ConnectorSigns.enc(String.join(",", asins)));
        JsonNode resp = HttpJson.postJson(url, spConnector.apiHeaders(ctx), Map.of("contentDocument", document), PLATFORM);
        List<AplusViews.Issue> out = new ArrayList<>();
        resp.path("errors").forEach(e -> out.add(issue(true, e)));
        resp.path("warnings").forEach(e -> out.add(issue(false, e)));
        return out;
    }

    private static AplusViews.Issue issue(boolean error, JsonNode e) {
        String details = HttpJson.text(e, "details");
        String message = HttpJson.text(e, "message");
        return new AplusViews.Issue(error, HttpJson.text(e, "code"), details == null || details.isBlank() ? message : message + " (" + details + ")");
    }

    public void submit(ConnectorContext ctx, String key) {
        HttpJson.request("POST", url(ctx, "/" + path(key) + "/approvalSubmissions", ""), spConnector.apiHeaders(ctx), null, PLATFORM);
    }

    public void suspend(ConnectorContext ctx, String key) {
        HttpJson.request("POST", url(ctx, "/" + path(key) + "/suspendSubmissions", ""), spConnector.apiHeaders(ctx), null, PLATFORM);
    }

    // ---------------------------------------------------------------- 图片

    /** 上传图片，返回上传标识 uploadDestinationId */
    public String upload(ConnectorContext ctx, byte[] content, String contentType, String fileName) {
        String url = spConnector.apiEndpoint(ctx) + "/uploads/2020-11-01/uploadDestinations/aplus/2020-11-01/contentDocuments?marketplaceIds=" + marketplace(ctx)
                + "&contentMD5=" + md5(content) + "&contentType=" + ConnectorSigns.enc(contentType);
        JsonNode p = HttpJson.request("POST", url, spConnector.apiHeaders(ctx), null, PLATFORM).path("payload");
        String id = HttpJson.text(p, "uploadDestinationId");
        String target = HttpJson.text(p, "url");
        if (id == null || target == null) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(p.toString()));
        }
        int q = target.indexOf('?');
        String boundary = "----lemon" + UUID.randomUUID().toString().replace("-", "");
        byte[] body = multipart(q < 0 ? Map.of() : query(target.substring(q + 1)), content, contentType, fileName, boundary);
        HttpRequest request = HttpRequest.newBuilder(URI.create(q < 0 ? target : target.substring(0, q))).timeout(UPLOAD_TIMEOUT)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary).POST(HttpRequest.BodyPublishers.ofByteArray(body)).build();
        try {
            HttpResponse<String> resp = UPLOADER.send(request, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                throw new BizException("ecom.error.aplus.uploadFailed", resp.statusCode());
            }
            return id;
        } catch (IOException e) {
            throw new BizException("ecom.error.connectorIoError", PLATFORM, HttpJson.abbreviate(e.getMessage()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BizException("ecom.error.connectorIoError", PLATFORM, e.getMessage());
        }
    }

    private static Map<String, String> query(String raw) {
        Map<String, String> out = new LinkedHashMap<>();
        for (String pair : raw.split("&")) {
            int i = pair.indexOf('=');
            if (i > 0) {
                out.put(URLDecoder.decode(pair.substring(0, i), StandardCharsets.UTF_8), URLDecoder.decode(pair.substring(i + 1), StandardCharsets.UTF_8));
            }
        }
        return out;
    }

    /** 表单字段在前、文件在最后（S3 忽略文件之后的字段） */
    private static byte[] multipart(Map<String, String> fields, byte[] content, String contentType, String fileName, String boundary) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        fields.forEach((k, v) -> out.writeBytes(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + k + "\"\r\n\r\n" + v + "\r\n")
                .getBytes(StandardCharsets.UTF_8)));
        String safeName = fileName.replaceAll("[^A-Za-z0-9._-]", "_");
        out.writeBytes(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"File\"; filename=\"" + safeName + "\"\r\nContent-Type: " + contentType
                + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        out.writeBytes(content);
        out.writeBytes(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        return out.toByteArray();
    }

    private static String md5(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("MD5").digest(content));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---------------------------------------------------------------- 地址

    private String url(ConnectorContext ctx, String path, String extra) {
        return spConnector.apiEndpoint(ctx) + BASE + path + "?marketplaceId=" + marketplace(ctx) + extra;
    }

    private static String marketplace(ConnectorContext ctx) {
        return ConnectorSigns.enc(ctx.credentials().require("marketplaceId"));
    }

    private static String path(String s) {
        return ConnectorSigns.enc(s).replace("+", "%20");
    }
}
