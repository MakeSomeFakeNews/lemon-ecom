package com.lemon.erp.modules.ecom.fba.connector;

import com.lemon.erp.common.exception.BizException;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 亚马逊结算报告 V2 平面文件（GET_V2_SETTLEMENT_REPORT_DATA_FLAT_FILE_V2，制表符分隔）：表头之后第一行是汇总行
 * （settlement-id、settlement-start-date、settlement-end-date、deposit-date、total-amount、currency），其余为明细行
 * （transaction-type、order-id、marketplace-name、amount-type、amount-description、amount、posted-date、sku 等），明细金额合计 = total-amount。
 * <p>
 * 金额和日期按站点当地格式：
 * <ul>
 *   <li>小数：文件中有「逗号 + 1～2 位小数」结尾的金额（欧洲站，如 -1.234,56）时整个文件按小数逗号，否则逗号为千分位</li>
 *   <li>日期：yyyy-MM-dd、yyyy/MM/dd、dd.MM.yyyy；a/b/yyyy 的日月顺序由文件中大于 12 的数字判断，判断不出时按 月/日/年。只取日期部分，时间为 UTC</li>
 * </ul>
 * 需要真实账号核对：各站点实际的日期格式（亚马逊文档只说明金额用当地格式）
 */
public record AmzSettlementFile(String settlementId, LocalDate startDate, LocalDate endDate, LocalDate depositDate, BigDecimal totalAmount,
                                String currency, List<Line> lines) {

    private static final Pattern COMMA_DECIMAL = Pattern.compile("^[^,]*,\\d{1,2}$");
    private static final Pattern YMD = Pattern.compile("^(\\d{4})[-/.](\\d{1,2})[-/.](\\d{1,2})(?:\\D.*)?$");
    private static final Pattern DOTTED = Pattern.compile("^(\\d{1,2})\\.(\\d{1,2})\\.(\\d{4})(?:\\D.*)?$");
    private static final Pattern SLASHED = Pattern.compile("^(\\d{1,2})[/-](\\d{1,2})[/-](\\d{4})(?:\\D.*)?$");
    private static final String[] DATE_COLUMNS = {"settlement-start-date", "settlement-end-date", "deposit-date", "posted-date", "posted-date-time"};

    /** 一笔明细，line 为文件行号；merchantOrderId 为卖家提交的订单号（多渠道配送单） */
    public record Line(int line, String transactionType, String orderId, String marketplace, String amountType, String description,
                       BigDecimal amount, LocalDate postedDate, String sku, String merchantOrderId) {
    }

    public BigDecimal lineTotal() {
        return lines.stream().map(Line::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public static AmzSettlementFile parse(String text) {
        TsvReport report = TsvReport.parse(text);
        if (!report.headers().containsAll(List.of("settlement-id", "total-amount", "amount-type", "amount-description", "amount"))) {
            throw new BizException("ecom.error.traffic.settlementFormat");
        }
        TsvReport.Row head = report.rows().stream().filter(r -> r.text("total-amount") != null).findFirst()
                .orElseThrow(() -> new BizException("ecom.error.traffic.settlementNoSummary"));
        boolean comma = report.rows().stream().anyMatch(r -> decimalComma(r.text("amount")) || decimalComma(r.text("total-amount")));
        boolean dayFirst = dayFirst(report.rows());
        LocalDate start = date(head.text("settlement-start-date"), dayFirst);
        LocalDate end = date(head.text("settlement-end-date"), dayFirst);
        BigDecimal total = number(head.text("total-amount"), comma);
        if (head.text("settlement-id") == null || start == null || end == null || total == null) {
            throw new BizException("ecom.error.traffic.settlementNoSummary");
        }
        List<Line> lines = new ArrayList<>();
        for (TsvReport.Row r : report.rows()) {
            String raw = r.text("amount");
            if (r == head || raw == null) {
                continue;
            }
            BigDecimal amount = number(raw, comma);
            if (amount == null) {
                throw new BizException("ecom.error.traffic.settlementAmount", r.line(), raw);
            }
            LocalDate posted = date(r.text("posted-date"), dayFirst);
            lines.add(new Line(r.line(), r.text("transaction-type"), r.text("order-id"), r.text("marketplace-name"), r.text("amount-type"),
                    r.text("amount-description"), amount, posted == null ? date(r.text("posted-date-time"), dayFirst) : posted, r.text("sku"), r.text("merchant-order-id")));
        }
        return new AmzSettlementFile(head.text("settlement-id"), start, end, date(head.text("deposit-date"), dayFirst), total,
                head.text("currency"), lines);
    }

    private static boolean decimalComma(String s) {
        return s != null && COMMA_DECIMAL.matcher(s).matches();
    }

    /** 金额：decimalComma 时逗号为小数点、点为千分位，否则相反；去掉空格（含不间断空格） */
    static BigDecimal number(String s, boolean decimalComma) {
        if (s == null) {
            return null;
        }
        String v = s.replaceAll("[\\s\\u00a0\\u202f']", "").replace('\u2212', '-');
        // 小数逗号的文件中也可能有不带逗号的「0.00」，点后 1～2 位的仍按小数点
        v = decimalComma && !v.matches("[^,]*\\.\\d{1,2}") ? v.replace(".", "").replace(',', '.') : v.replace(",", "");
        try {
            return new BigDecimal(v);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static boolean dayFirst(List<TsvReport.Row> rows) {
        for (TsvReport.Row r : rows) {
            for (String column : DATE_COLUMNS) {
                String s = r.text(column);
                Matcher m = s == null ? null : SLASHED.matcher(s);
                if (m != null && m.matches()) {
                    if (Integer.parseInt(m.group(1)) > 12) {
                        return true;
                    }
                    if (Integer.parseInt(m.group(2)) > 12) {
                        return false;
                    }
                }
            }
        }
        return false;
    }

    static LocalDate date(String s, boolean dayFirst) {
        if (s == null) {
            return null;
        }
        try {
            Matcher m = YMD.matcher(s);
            if (m.matches()) {
                return of(m.group(1), m.group(2), m.group(3));
            }
            m = DOTTED.matcher(s);
            if (m.matches()) {
                return of(m.group(3), m.group(2), m.group(1));
            }
            m = SLASHED.matcher(s);
            if (m.matches()) {
                return dayFirst ? of(m.group(3), m.group(2), m.group(1)) : of(m.group(3), m.group(1), m.group(2));
            }
        } catch (DateTimeException e) {
            return null;
        }
        return null;
    }

    private static LocalDate of(String year, String month, String day) {
        return LocalDate.of(Integer.parseInt(year), Integer.parseInt(month), Integer.parseInt(day));
    }

    /** 站点（ecom_marketplace 取值）→ marketplace-name 中的站点域名 */
    private static final Map<String, String> SITES = Map.ofEntries(Map.entry("US", "amazon.com"), Map.entry("CA", "amazon.ca"),
            Map.entry("MX", "amazon.com.mx"), Map.entry("BR", "amazon.com.br"), Map.entry("UK", "amazon.co.uk"), Map.entry("DE", "amazon.de"),
            Map.entry("FR", "amazon.fr"), Map.entry("IT", "amazon.it"), Map.entry("ES", "amazon.es"), Map.entry("NL", "amazon.nl"),
            Map.entry("SE", "amazon.se"), Map.entry("PL", "amazon.pl"), Map.entry("TR", "amazon.com.tr"), Map.entry("AE", "amazon.ae"),
            Map.entry("SA", "amazon.sa"), Map.entry("IN", "amazon.in"), Map.entry("JP", "amazon.co.jp"), Map.entry("AU", "amazon.com.au"),
            Map.entry("SG", "amazon.sg"));

    /** 明细中写明了站点、但没有一笔属于该站点时返回报告的站点名，否则为 null（没有站点信息时不判断） */
    public String otherMarketplace(String marketplace) {
        String site = marketplace == null ? null : SITES.get(marketplace);
        String other = null;
        for (Line l : lines) {
            String name = l.marketplace();
            if (name == null || !SITES.containsValue(name.toLowerCase(java.util.Locale.ROOT))) {
                continue;
            }
            if (site == null || site.equalsIgnoreCase(name)) {
                return null;
            }
            other = name;
        }
        return other;
    }
}
