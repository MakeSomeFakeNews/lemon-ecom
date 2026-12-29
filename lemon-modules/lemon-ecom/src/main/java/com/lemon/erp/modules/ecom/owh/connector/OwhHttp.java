package com.lemon.erp.modules.ecom.owh.connector;

import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.modules.ecom.connector.HttpJson;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * 海外仓接口的 HTTP 工具：JSON 请求；超时、非 2xx、非 JSON 响应转为业务异常（带服务商返回的前 300 个字符）；以及读取 JSON 字段的辅助方法
 */
public final class OwhHttp {

    public static final ObjectMapper MAPPER = new ObjectMapper();
    private static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL).build();
    private static final Duration TIMEOUT = Duration.ofSeconds(60);
    /** 国内服务商返回的时间按北京时间 */
    public static final ZoneId BEIJING = ZoneId.of("Asia/Shanghai");
    private static final Pattern EPOCH = Pattern.compile("^\\d{10}(\\d{3})?$");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final List<String> TOTAL_FIELDS = List.of("total", "count", "totalCount", "total_count");

    private OwhHttp() {
    }

    /** POST JSON 字符串（签名的服务商需要发送与签名完全相同的报文，所以由调用方序列化） */
    public static JsonNode postJson(String url, Map<String, String> headers, String body, String provider) {
        HttpRequest.Builder b = HttpRequest.newBuilder(uri(url, provider)).timeout(TIMEOUT)
                .header("Content-Type", "application/json;charset=utf-8")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        headers.forEach(b::header);
        return json(send(b.build(), provider), provider);
    }

    public static String write(Object body) {
        return MAPPER.writeValueAsString(body);
    }

    public static String text(JsonNode node, String field) {
        JsonNode v = node == null ? null : node.get(field);
        if (v == null || v.isNull() || v.isMissingNode()) {
            return null;
        }
        String s = v.asString();
        return StringUtils.hasText(s) ? s.trim() : null;
    }

    /** 依次取第一个有值的字段 */
    public static String first(JsonNode node, String... fields) {
        for (String f : fields) {
            String v = text(node, f);
            if (v != null) {
                return v;
            }
        }
        return null;
    }

    public static BigDecimal dec(JsonNode node, String... fields) {
        String v = first(node, fields);
        if (v == null) {
            return BigDecimal.ZERO;
        }
        try {
            return new BigDecimal(v);
        } catch (NumberFormatException e) {
            return BigDecimal.ZERO;
        }
    }

    /** 数组：本身是数组时直接返回，否则取第一个是数组的字段，没有时返回空数组 */
    public static JsonNode array(JsonNode node, String... fields) {
        if (node != null) {
            if (node.isArray()) {
                return node;
            }
            for (String f : fields) {
                JsonNode v = node.get(f);
                if (v != null && v.isArray()) {
                    return v;
                }
            }
        }
        return MAPPER.createArrayNode();
    }

    /** 总数可能在响应外层，也可能随列表返回。多个字段同时出现时逐一核实。 */
    static Integer total(JsonNode node, String provider, String refNo) {
        Integer count = null;
        for (String field : TOTAL_FIELDS) {
            if (node == null || !node.hasNonNull(field)) {
                continue;
            }
            String value = text(node, field);
            try {
                int n = Integer.parseInt(value);
                if (n < 0 || count != null && count != n) {
                    throw new BizException("ecom.error.owh.findIncomplete", provider, refNo);
                }
                count = n;
            } catch (NumberFormatException ex) {
                throw new BizException("ecom.error.owh.findIncomplete", provider, refNo);
            }
        }
        return count;
    }

    static void checkTotal(JsonNode node, String provider, String refNo, int size) {
        Integer count = total(node, provider, refNo);
        if (count != null && count != size) {
            throw new BizException("ecom.error.owh.findIncomplete", provider, refNo);
        }
    }

    /** 仅显式数组或明确的总数零可判空，不能因先读到空数组而忽略另一非空列表。 */
    static JsonNode requireArray(JsonNode node, String provider, String refNo, String... fields) {
        if (node != null && node.isArray()) {
            return node;
        }
        JsonNode list = null;
        for (String field : fields) {
            JsonNode value = node == null ? null : node.get(field);
            if (value == null || value.isNull()) {
                continue;
            }
            if (!value.isArray() || list != null && !list.equals(value)) {
                throw new BizException("ecom.error.owh.findIncomplete", provider, refNo);
            }
            list = value;
        }
        if (list == null && !Integer.valueOf(0).equals(total(node, provider, refNo))) {
            throw new BizException("ecom.error.owh.badResponse", provider, abbreviate(String.valueOf(node)));
        }
        return list == null ? MAPPER.createArrayNode() : list;
    }

    /** 仅查一页的查单接口。必须传入完整的成功响应，满页或任一层总数不符均无法确认。 */
    static JsonNode requireCompletePage(JsonNode response, String provider, String refNo, int pageSize, String... fields) {
        JsonNode node = response.get("data");
        JsonNode list = requireArray(node, provider, refNo, fields);
        if (list.size() >= pageSize) {
            throw new BizException("ecom.error.owh.findIncomplete", provider, refNo);
        }
        checkTotal(response, provider, refNo, list.size());
        checkTotal(node, provider, refNo, list.size());
        return list;
    }

    /** 是否服务商明确拒绝（不是网络错误、HTTP 错误） */
    public static boolean isRejected(BizException e) {
        return "ecom.error.owh.rejected".equals(e.getMessageKey());
    }

    /** 服务商返回失败时为 null；网络错误等照常抛出。失败不等于不存在，只能用于重复创建会被服务商拒绝、且不据此释放占用的查询 */
    static String nullIfRejected(Supplier<String> query) {
        try {
            return query.get();
        } catch (BizException e) {
            if (isRejected(e)) {
                return null;
            }
            throw e;
        }
    }

    /** 北京时间 → 服务器时区，无法识别时为 null */
    public static LocalDateTime beijing(String s) {
        LocalDateTime t = dateTime(s);
        return t == null || EPOCH.matcher(s.trim()).matches() ? t : t.atZone(BEIJING).withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
    }

    /** 解析 yyyy-MM-dd[ HH:mm:ss] / ISO 时间 / 10、13 位时间戳，无法识别时为 null */
    public static LocalDateTime dateTime(String s) {
        if (!StringUtils.hasText(s)) {
            return null;
        }
        String v = s.trim();
        if (EPOCH.matcher(v).matches()) {
            long n = Long.parseLong(v);
            return LocalDateTime.ofInstant(v.length() == 10 ? Instant.ofEpochSecond(n) : Instant.ofEpochMilli(n), ZoneId.systemDefault());
        }
        try {
            if (v.length() == 10) {
                return LocalDate.parse(v).atStartOfDay();
            }
            if (v.contains("T")) {
                return LocalDateTime.parse(v.length() > 19 ? v.substring(0, 19) : v);
            }
            return LocalDateTime.parse(v.length() > 19 ? v.substring(0, 19) : v, DATE_TIME);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    public static LocalDate date(String s) {
        LocalDateTime t = dateTime(s);
        return t == null ? null : t.toLocalDate();
    }

    /** 前 300 个字符，令牌、密钥等敏感值遮盖为 ***（规则同 HttpJson） */
    public static String abbreviate(String s) {
        return HttpJson.abbreviate(s);
    }

    private static URI uri(String url, String provider) {
        if (url == null || !(url.startsWith("http://") || url.startsWith("https://"))) {
            throw new BizException("ecom.error.owh.urlInvalid", provider);
        }
        try {
            return URI.create(url);
        } catch (IllegalArgumentException e) {
            throw new BizException("ecom.error.owh.urlInvalid", provider);
        }
    }

    private static String send(HttpRequest request, String provider) {
        try {
            HttpResponse<String> resp = CLIENT.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                throw new BizException("ecom.error.owh.httpError", provider, resp.statusCode(), abbreviate(resp.body()));
            }
            return resp.body();
        } catch (IOException e) {
            throw new BizException("ecom.error.owh.ioError", provider, HttpJson.abbreviate(e.getMessage()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BizException("ecom.error.owh.ioError", provider, HttpJson.abbreviate(e.getMessage()));
        }
    }

    private static JsonNode json(String body, String provider) {
        if (body == null || body.isBlank()) {
            return MAPPER.createObjectNode();
        }
        try {
            return MAPPER.readTree(body);
        } catch (JacksonException e) {
            throw new BizException("ecom.error.owh.badResponse", provider, abbreviate(body));
        }
    }
}
