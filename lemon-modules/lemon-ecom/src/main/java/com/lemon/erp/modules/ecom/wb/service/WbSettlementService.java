package com.lemon.erp.modules.ecom.wb.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.i18n.Messages;
import com.lemon.erp.common.util.Decimals;
import com.lemon.erp.framework.excel.ImportRequest;
import com.lemon.erp.framework.excel.ImportResult;
import com.lemon.erp.framework.excel.ImportRow;
import com.lemon.erp.modules.ecom.connector.ConnectorJson;
import com.lemon.erp.modules.ecom.connector.WbApi;
import com.lemon.erp.modules.ecom.connector.WbApi.Host;
import com.lemon.erp.modules.ecom.connector.WbApi.Limit;
import com.lemon.erp.modules.ecom.connector.WbItems;
import com.lemon.erp.modules.ecom.connector.WbToken;
import com.lemon.erp.modules.ecom.dto.SettlementImportRow;
import com.lemon.erp.modules.ecom.entity.EcomSettlement;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.mapper.EcomSettlementMapper;
import com.lemon.erp.modules.ecom.model.EcomPlatform;
import com.lemon.erp.modules.ecom.model.SettlementItemType;
import com.lemon.erp.modules.ecom.service.EcomFeeMappingService;
import com.lemon.erp.modules.ecom.service.EcomSettlementService;
import com.lemon.erp.modules.ecom.service.EcomStoreService;
import com.lemon.erp.modules.ecom.service.EcomSyncService;
import com.lemon.erp.modules.ecom.wb.dto.WbViews;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Wildberries 每周销售报告（销售实现报告）→ 平台结算单，结算编号为报告 ID。主报告与买断报告（reportType 1 / 2）是两份独立的报告，各生成一张结算单。
 * <ul>
 *   <li>接口（令牌类别「财务」，基础令牌不能用）：POST /api/finance/v1/sales-reports/list 报告汇总、/sales-reports/detailed/{reportId} 明细
 *       （rrdId 翻页），都是每分钟一次。https://dev.wildberries.cn/docs/openapi/documents-and-accounting#tag/financialReports
 *       （取代旧的 /api/v5/supplier/reportDetailByPeriod）</li>
 *   <li>报告币种为 currency；平台的金额都是正数，退货行（docTypeName = Возврат）和各项收费在这里转为负数</li>
 *   <li>销售行：订单收入 = 卖家折扣价 retailPriceWithDisc × 件数（与订单金额同一口径），佣金 = 应付 forPay − 订单收入
 *       （含平台佣金、收单费、取货点费用，扣除平台自己承担的折扣），两者之和始终等于 forPay；退货行相反</li>
 *   <li>应付合计 = Σ forPay（销售 − 退货）− 物流 − 仓储 − 入仓操作 − 罚款 − 扣款 − 佣金调整 + 忠诚计划折扣补偿 − 忠诚计划积分 − 忠诚计划参与费 − 提前付款费。
 *       扣款、佣金调整为负数时表示平台付给卖家。ppvzReward（取货点费用）、rebillLogisticCost（搬运费用补偿）已包含在平台佣金中，不影响应付，不导入</li>
 *   <li>仓储费、入仓费等可能只在汇总中有、明细中没有：按汇总与明细的差额补一行，说明中注明</li>
 *   <li>与汇总的 bankPaymentSum（应付总额）核对，不一致时写入结算单备注，不自动调平</li>
 * </ul>
 * 需要真实账号核对：官方文档没有给出应付总额的公式，上面的符号依据报告列名与卖家帮助中心、第三方对账说明整理；忠诚计划各项、提前付款费是否已包含在 forPay 中；
 * 中国卖家报告的币种。备注中出现差额时以平台报告为准。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WbSettlementService {

    static final String PROMOTION = "ВБ.Продвижение";
    static final String SALE = "Продажа";
    static final String RETURN = "Возврат";
    static final String COMMISSION = "Вознаграждение Вайлдберриз (ВВ)";
    static final String RETURN_DELIVERY = "Услуги по доставке товара (возврат)";
    /** 手工拉取一次最多导入的报告数（每分钟只能取一份，避免页面等待过久） */
    static final int MANUAL_LIMIT = 2;
    static final int MANUAL_DAYS = 90;
    private static final int LIST_LIMIT = 1000;
    private static final int DETAIL_LIMIT = 50_000;
    private static final int REMARK_MAX = 255;
    private static final int TEXT_MAX = 255;
    private static final List<String> FIELDS = List.of("reportId", "currency", "rrdId", "vendorCode", "techSize", "docTypeName", "quantity",
            "retailPriceWithDisc", "sellerOperName", "rrDate", "saleDt", "deliveryAmount", "returnAmount", "forPay", "bonusTypeName", "srid",
            "deliveryService", "paidStorage", "paidAcceptance", "penalty", "deduction", "additionalPayment", "cashbackAmount", "cashbackDiscount",
            "cashbackCommissionChange", "paymentSchedule");

    /** 明细与汇总中的收费项 */
    private enum Charge {
        DELIVERY("deliveryService", "deliveryServiceSum", "Услуги по доставке товара покупателю", SettlementItemType.FULFILLMENT, false),
        STORAGE("paidStorage", "paidStorageSum", "Хранение", SettlementItemType.STORAGE, false),
        ACCEPTANCE("paidAcceptance", "paidAcceptanceSum", "Операции на приемке", SettlementItemType.INBOUND_FEE, false),
        PENALTY("penalty", "penaltySum", "Общая сумма штрафов", SettlementItemType.OTHER, false),
        DEDUCTION("deduction", "deductionSum", "Удержания", SettlementItemType.OTHER, false),
        CORRECTION("additionalPayment", "additionalPaymentSum", "Корректировка Вознаграждения Вайлдберриз (ВВ)", SettlementItemType.ADJUSTMENT, false),
        LOYALTY_DISCOUNT("cashbackDiscount", "cashbackDiscountSum", "Компенсация скидки по программе лояльности", SettlementItemType.PROMOTION, true),
        LOYALTY_POINTS("cashbackAmount", "cashbackAmountSum", "Сумма удержанная за начисленные баллы программы лояльности",
                SettlementItemType.PROMOTION, false),
        LOYALTY_FEE("cashbackCommissionChange", "cashbackCommissionChangeSum", "Стоимость участия в программе лояльности",
                SettlementItemType.PROMOTION, false),
        EARLY_PAYMENT("paymentSchedule", "paymentSchedule", "Разовое изменение срока перечисления денежных средств", SettlementItemType.OTHER, false);

        private final String field;
        private final String header;
        private final String rawType;
        private final SettlementItemType type;
        /** 平台付给卖家的（其余为向卖家收取） */
        private final boolean income;

        Charge(String field, String header, String rawType, SettlementItemType type, boolean income) {
            this.field = field;
            this.header = header;
            this.rawType = rawType;
            this.type = type;
            this.income = income;
        }

        private BigDecimal signed(BigDecimal v) {
            return income ? v : v.negate();
        }
    }

    private final EcomStoreService storeService;
    private final EcomSyncService syncService;
    private final EcomSettlementService settlementService;
    private final EcomSettlementMapper settlementMapper;
    private final EcomFeeMappingService feeMappingService;

    /** 有授权的启用店铺 */
    public List<EcomStore> stores() {
        return storeService.syncable().stream().filter(s -> s.getPlatform() == EcomPlatform.WILDBERRIES).toList();
    }

    /** 手工拉取最近 {@value #MANUAL_DAYS} 天还没有导入的报告，一次最多 {@value #MANUAL_LIMIT} 份 */
    public WbViews.PullResult pullManually(Long storeId) {
        return pull(storeId, MANUAL_DAYS, MANUAL_LIMIT);
    }

    /**
     * 列出最近 days 天的每周报告，导入还没有的（结算单被删除的会重新导入，可用于补充费用映射后重新识别）
     *
     * @param max 本次最多导入的份数
     */
    public WbViews.PullResult pull(Long storeId, int days, int max) {
        EcomStore store = storeService.requireEnabled(storeId);
        if (store.getPlatform() != EcomPlatform.WILDBERRIES) {
            throw new BizException("ecom.error.wb.storeOnly", store.getName());
        }
        WbApi api = WbApi.of(syncService.requireContext(store));
        api.requireScopes(WbToken.Scope.FINANCE);
        LocalDate today = LocalDate.now();
        List<JsonNode> pending = new ArrayList<>();
        for (JsonNode r : api.post(Host.FINANCE, "/api/finance/v1/sales-reports/list", Limit.FINANCE_LIST, WbApi.params("dateFrom",
                today.minusDays(days).toString(), "dateTo", today.toString(), "period", "weekly", "limit", LIST_LIMIT, "offset", 0))) {
            if (!exists(storeId, ConnectorJson.str(r, "reportId"))) {
                pending.add(r);
            }
        }
        int processed = 0;
        int failed = 0;
        String firstError = null;
        List<String> notes = new ArrayList<>();
        for (JsonNode r : pending.subList(0, Math.min(max, pending.size()))) {
            String no = ConnectorJson.str(r, "reportId");
            try {
                String note = importReport(store, r, details(api, no));
                processed++;
                if (note != null) {
                    notes.add(no + ": " + note);
                }
            } catch (RuntimeException e) {
                log.warn("Wildberries sales report {} of store {} failed: {}", no, store.getCode(), e.getMessage());
                failed++;
                firstError = firstError == null ? no + ": " + e.getMessage() : firstError;
            }
        }
        return new WbViews.PullResult(processed, failed, pending.size() - processed - failed, firstError, notes);
    }

    private static List<JsonNode> details(WbApi api, String reportId) {
        List<JsonNode> rows = new ArrayList<>();
        long rrdId = 0;
        while (true) {
            // 没有更多数据时返回 204（空对象）
            JsonNode page = api.post(Host.FINANCE, "/api/finance/v1/sales-reports/detailed/" + reportId, Limit.FINANCE_DETAIL,
                    WbApi.params("limit", DETAIL_LIMIT, "rrdId", rrdId, "fields", FIELDS));
            if (!page.isArray() || page.isEmpty()) {
                return rows;
            }
            page.forEach(rows::add);
            long last = page.path(page.size() - 1).path("rrdId").asLong();
            if (page.size() < DETAIL_LIMIT) {
                return rows;
            }
            if (last == rrdId) {
                throw new BizException("ecom.error.connectorCallFailed", WbApi.PLATFORM, "rrdId does not advance: " + last);
            }
            rrdId = last;
        }
    }

    private boolean exists(Long storeId, String no) {
        return settlementMapper.exists(Wrappers.<EcomSettlement>lambdaQuery().eq(EcomSettlement::getStoreId, storeId)
                .eq(EcomSettlement::getSettlementNo, no));
    }

    /**
     * 写入一份报告
     *
     * @return 需要核对的问题，没有为 null
     */
    private String importReport(EcomStore store, JsonNode header, List<JsonNode> details) {
        Lines lines = new Lines(store, header, feeMappingService.resolver());
        BigDecimal forPay = BigDecimal.ZERO;
        Map<Charge, BigDecimal> charged = new EnumMap<>(Charge.class);
        for (JsonNode r : details) {
            forPay = forPay.add(goods(lines, r));
            for (Charge c : Charge.values()) {
                BigDecimal v = Decimals.nz(ConnectorJson.decimal(r, c.field));
                if (v.signum() != 0) {
                    charged.merge(c, Decimals.money(v), BigDecimal::add);
                    lines.add(r, rawType(c, r), type(c, r), c.signed(v), ConnectorJson.str(r, "bonusTypeName"));
                }
            }
        }
        List<String> notes = new ArrayList<>();
        // 明细中没有的收费按汇总补足
        for (Charge c : Charge.values()) {
            BigDecimal diff = Decimals.money(Decimals.nz(ConnectorJson.decimal(header, c.header))).subtract(charged.getOrDefault(c, BigDecimal.ZERO));
            if (diff.signum() != 0) {
                lines.add(null, c.rawType, c.type, c.signed(diff), text("ecom.text.wb.settlementHeaderOnly"));
            }
        }
        BigDecimal headerForPay = ConnectorJson.decimal(header, "forPaySum");
        if (headerForPay != null && Decimals.money(headerForPay).compareTo(Decimals.money(forPay)) != 0) {
            notes.add(text("ecom.text.wb.settlementForPayDiff", Decimals.money(forPay).toPlainString(), Decimals.money(headerForPay).toPlainString()));
        }
        if (lines.rows.isEmpty()) {
            throw new BizException("ecom.error.wb.settlementEmpty");
        }
        ImportResult result = settlementService.importRows(new ImportRequest<>(lines.rows));
        if (!result.errors().isEmpty()) {
            throw new BizException("ecom.error.traffic.settlementImport", result.errors().stream().limit(3)
                    .map(e -> e.rowNum() + ": " + e.message()).collect(Collectors.joining("; ")));
        }
        BigDecimal total = ConnectorJson.decimal(header, "bankPaymentSum");
        if (total != null && Decimals.money(total).compareTo(lines.sum) != 0) {
            notes.add(text("ecom.text.traffic.settlementDiff", lines.sum.toPlainString(), Decimals.money(total).toPlainString(),
                    lines.sum.subtract(Decimals.money(total)).toPlainString()));
        }
        if (!lines.unknown.isEmpty()) {
            notes.add(text("ecom.text.traffic.settlementUnknown", lines.unknown.size(), lines.unknown.stream().limit(10).collect(Collectors.joining("、"))));
        }
        if (notes.isEmpty()) {
            return null;
        }
        String note = String.join("；", notes);
        settlementMapper.update(Wrappers.<EcomSettlement>lambdaUpdate().set(EcomSettlement::getRemark, cut(note, REMARK_MAX))
                .eq(EcomSettlement::getStoreId, store.getId()).eq(EcomSettlement::getSettlementNo, lines.no));
        return note;
    }

    /**
     * 商品款：销售、退货拆为订单收入 / 退款与佣金；其他原因的付款（损坏赔偿、收单费更正等）按原因整笔计入
     *
     * @return 该行的应付金额，退货为负
     */
    private static BigDecimal goods(Lines lines, JsonNode r) {
        BigDecimal pay = Decimals.nz(ConnectorJson.decimal(r, "forPay"));
        String reason = ConnectorJson.firstNonBlank(ConnectorJson.str(r, "sellerOperName"), ConnectorJson.str(r, "docTypeName"), "-");
        boolean returned = RETURN.equalsIgnoreCase(ConnectorJson.str(r, "docTypeName")) || RETURN.equalsIgnoreCase(reason);
        BigDecimal signedPay = Decimals.money(returned ? pay.negate() : pay);
        if (!SALE.equalsIgnoreCase(reason) && !RETURN.equalsIgnoreCase(reason)) {
            lines.add(r, reason, SettlementItemType.OTHER, signedPay, null);
            return signedPay;
        }
        BigDecimal gross = Decimals.money(Decimals.nz(ConnectorJson.decimal(r, "retailPriceWithDisc"))
                .multiply(Decimals.nz(ConnectorJson.decimal(r, "quantity"))));
        if (gross.signum() == 0) {
            gross = signedPay.abs();
        }
        BigDecimal signedGross = returned ? gross.negate() : gross;
        lines.add(r, returned ? RETURN : SALE, returned ? SettlementItemType.REFUND : SettlementItemType.ORDER, signedGross, null);
        lines.add(r, COMMISSION, SettlementItemType.COMMISSION, signedPay.subtract(signedGross), null);
        return signedPay;
    }

    private static String rawType(Charge c, JsonNode r) {
        if (c == Charge.DELIVERY && returnDelivery(r)) {
            return RETURN_DELIVERY;
        }
        return c == Charge.DEDUCTION && promotion(r) ? PROMOTION : c.rawType;
    }

    private static SettlementItemType type(Charge c, JsonNode r) {
        if (c == Charge.DELIVERY && returnDelivery(r)) {
            return SettlementItemType.RETURN_FEE;
        }
        return c == Charge.DEDUCTION && promotion(r) ? SettlementItemType.AD : c.type;
    }

    private static boolean returnDelivery(JsonNode r) {
        return r.path("returnAmount").asInt(0) > 0 && r.path("deliveryAmount").asInt(0) == 0;
    }

    /** 站内推广费从货款中扣除时，扣款原因写有「Продвижение」 */
    private static boolean promotion(JsonNode r) {
        String reason = ConnectorJson.str(r, "bonusTypeName");
        return reason != null && reason.toLowerCase().contains("продвижение");
    }

    /** 说明存库，取默认语言 */
    private static String text(String key, Object... args) {
        return Messages.get(Messages.DEFAULT_LOCALE, key, args);
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }

    /** 收集结算明细：类型先按「费用映射」识别，映射中没有时用默认类型并列为没有识别 */
    private static final class Lines {
        private final EcomStore store;
        private final EcomFeeMappingService.Resolver resolver;
        private final String no;
        private final LocalDate start;
        private final LocalDate end;
        private final String currency;
        private final List<ImportRow<SettlementImportRow>> rows = new ArrayList<>();
        private final Set<String> unknown = new LinkedHashSet<>();
        private BigDecimal sum = BigDecimal.ZERO;

        private Lines(EcomStore store, JsonNode header, EcomFeeMappingService.Resolver resolver) {
            this.store = store;
            this.resolver = resolver;
            this.no = ConnectorJson.str(header, "reportId");
            this.start = date(header, "dateFrom");
            this.end = date(header, "dateTo");
            this.currency = ConnectorJson.str(header, "currency");
        }

        private static LocalDate date(JsonNode n, String field) {
            String s = ConnectorJson.str(n, field);
            return s == null || s.length() < 10 ? null : LocalDate.parse(s.substring(0, 10));
        }

        /** @param r 明细行，汇总补足的为 null */
        private void add(JsonNode r, String rawType, SettlementItemType fallback, BigDecimal value, String description) {
            BigDecimal amount = Decimals.money(value);
            if (amount.signum() == 0) {
                return;
            }
            String raw = cut(rawType, 128);
            SettlementItemType type = resolver.resolve(EcomPlatform.WILDBERRIES, raw);
            if (type == null) {
                unknown.add(raw);
                type = fallback;
            }
            SettlementImportRow row = new SettlementImportRow();
            row.setStoreCode(store.getCode());
            row.setSettlementNo(no);
            row.setPeriodStart(start);
            row.setPeriodEnd(end);
            row.setCurrency(currency);
            row.setItemType(type);
            row.setRawType(raw);
            row.setAmount(amount);
            row.setDescription(cut(description, TEXT_MAX));
            if (r != null) {
                LocalDate posted = date(r, "rrDate");
                row.setPostedDate(posted == null ? date(r, "saleDt") : posted);
                row.setPlatformOrderNo(cut(ConnectorJson.str(r, "srid"), 64));
                row.setSellerSku(WbItems.sku(ConnectorJson.str(r, "vendorCode"), ConnectorJson.str(r, "techSize")));
            }
            rows.add(new ImportRow<>(rows.size() + 1, row));
            sum = sum.add(amount);
        }
    }
}
