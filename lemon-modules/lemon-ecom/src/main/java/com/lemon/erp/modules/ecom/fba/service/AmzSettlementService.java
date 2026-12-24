package com.lemon.erp.modules.ecom.fba.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.i18n.Messages;
import com.lemon.erp.common.util.Decimals;
import com.lemon.erp.framework.excel.ImportRequest;
import com.lemon.erp.framework.excel.ImportResult;
import com.lemon.erp.framework.excel.ImportRow;
import com.lemon.erp.modules.ecom.dto.SettlementImportRow;
import com.lemon.erp.modules.ecom.entity.EcomSettlement;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.connector.AmazonSpConnector;
import com.lemon.erp.modules.ecom.fba.connector.AmzSettlementFile;
import com.lemon.erp.modules.ecom.fba.dto.FbaRequests;
import com.lemon.erp.modules.ecom.fba.entity.EcomAmzReport;
import com.lemon.erp.modules.ecom.fba.model.AmzReportType;
import com.lemon.erp.modules.ecom.mapper.EcomSettlementMapper;
import com.lemon.erp.modules.ecom.service.EcomFeeMappingService;
import com.lemon.erp.modules.ecom.service.EcomSettlementService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 亚马逊结算报告（V2 平面文件）→ 平台结算单：报告由亚马逊按结算周期自动生成，定时或手动列出后下载，也可上传文件。
 * 明细按 {@link AmzSettlementTypes} 识别类型后经 {@link EcomSettlementService#importRows} 写入；同一店铺的同一结算编号只导入一次；
 * 金额合计与报告的 total-amount 不一致、有没有识别的类型时写在报告任务的说明中，合计不一致的同时写入结算单备注
 */
@Service
@RequiredArgsConstructor
public class AmzSettlementService implements AmzReportHandler {

    /** 手动拉取时列出的天数（亚马逊的报告最多保留 90 天） */
    static final int MANUAL_DAYS = 89;
    private static final int DESCRIPTION_MAX = 255;
    private static final int MAX_LISTED_TYPES = 10;

    private final EcomSettlementService settlementService;
    private final EcomSettlementMapper settlementMapper;
    private final EcomFeeMappingService feeMappingService;
    private final AmzReportService reportService;

    @Override
    public Set<AmzReportType> types() {
        return Set.of(AmzReportType.SETTLEMENT);
    }

    /** 定时拉取：下载还没处理过的报告；结算单被删除的不重新导入 */
    public AmzReportService.PullResult pull(Long storeId, int days) {
        return reportService.pullListed(storeId, AmzReportType.SETTLEMENT, days, r -> false);
    }

    /** 手动拉取：导入过、但结算单已被删除的重新导入（如补充费用映射后） */
    public AmzReportService.PullResult pullManually(Long storeId) {
        return reportService.pullListed(storeId, AmzReportType.SETTLEMENT, MANUAL_DAYS,
                r -> r.getRefNo() != null && !exists(storeId, r.getRefNo()));
    }

    /** 上传结算报告文件，返回报告任务（说明中有需要注意的问题） */
    public EcomAmzReport upload(Long storeId, String content) {
        return reportService.get(reportService.upload(new FbaRequests.ReportUpload(storeId, AmzReportType.SETTLEMENT, content, null)));
    }

    @Override
    public Outcome process(EcomStore store, AmzReportType type, String text, LocalDate snapshotDate) {
        AmzSettlementFile file = AmzSettlementFile.parse(text);
        String no = file.settlementId();
        int count = file.lines().size();
        String other = file.otherMarketplace(store.getMarketplace());
        if (other != null) {
            return new Outcome(count, 0, text("ecom.text.traffic.settlementOtherSite", other), null);
        }
        if (exists(store.getId(), no)) {
            return new Outcome(count, 0, text("ecom.text.traffic.settlementExists", no), no);
        }
        if (count == 0) {
            return new Outcome(0, 0, text("ecom.text.traffic.settlementEmpty", no), null);
        }
        EcomFeeMappingService.Resolver resolver = feeMappingService.resolver();
        Set<String> unknown = new LinkedHashSet<>();
        List<ImportRow<SettlementImportRow>> rows = new ArrayList<>(count);
        BigDecimal sum = BigDecimal.ZERO;
        for (AmzSettlementFile.Line l : file.lines()) {
            AmzSettlementTypes.Result t = AmzSettlementTypes.classify(resolver, l);
            if (!t.known()) {
                unknown.add(t.rawType());
            }
            SettlementImportRow r = new SettlementImportRow();
            r.setStoreCode(store.getCode());
            r.setSettlementNo(no);
            r.setPeriodStart(file.startDate());
            r.setPeriodEnd(file.endDate());
            r.setCurrency(file.currency());
            r.setPostedDate(l.postedDate());
            r.setItemType(t.type());
            r.setRawType(t.rawType());
            // 本系统提交的多渠道配送：用配送单号，便于对账；费用已计入原订单的物流成本，不再分摊（见 EcomFeeAllocationService）
            r.setPlatformOrderNo(l.merchantOrderId() != null && l.merchantOrderId().startsWith(AmazonSpConnector.MCF_ORDER_PREFIX)
                    ? l.merchantOrderId() : l.orderId());
            r.setSellerSku(l.sku());
            r.setAmount(Decimals.money(l.amount()));
            r.setDescription(description(l));
            sum = sum.add(r.getAmount());
            rows.add(new ImportRow<>(l.line(), r));
        }
        ImportResult result = settlementService.importRows(new ImportRequest<>(rows));
        if (!result.errors().isEmpty()) {
            throw new BizException("ecom.error.traffic.settlementImport", result.errors().stream().limit(3)
                    .map(e -> e.rowNum() + ": " + e.message()).collect(Collectors.joining("; ")));
        }
        List<String> notes = new ArrayList<>();
        BigDecimal total = Decimals.money(file.totalAmount());
        if (sum.compareTo(total) != 0) {
            String note = text("ecom.text.traffic.settlementDiff", sum.toPlainString(), total.toPlainString(), sum.subtract(total).toPlainString());
            settlementMapper.update(Wrappers.<EcomSettlement>lambdaUpdate().set(EcomSettlement::getRemark, note)
                    .eq(EcomSettlement::getStoreId, store.getId()).eq(EcomSettlement::getSettlementNo, no));
            notes.add(note);
        }
        if (!unknown.isEmpty()) {
            notes.add(text("ecom.text.traffic.settlementUnknown", unknown.size(),
                    unknown.stream().limit(MAX_LISTED_TYPES).collect(Collectors.joining("、"))));
        }
        return new Outcome(count, rows.size(), notes.isEmpty() ? null : String.join("；", notes), no);
    }

    private boolean exists(Long storeId, String no) {
        return settlementMapper.exists(Wrappers.<EcomSettlement>lambdaQuery().eq(EcomSettlement::getStoreId, storeId)
                .eq(EcomSettlement::getSettlementNo, no));
    }

    private static String description(AmzSettlementFile.Line l) {
        String s = java.util.stream.Stream.of(l.transactionType(), l.amountType(), l.description()).filter(java.util.Objects::nonNull)
                .distinct().collect(Collectors.joining(" / "));
        return s.length() <= DESCRIPTION_MAX ? s : s.substring(0, DESCRIPTION_MAX);
    }

    /** 说明存库，取默认语言 */
    private static String text(String key, Object... args) {
        return Messages.get(Messages.DEFAULT_LOCALE, key, args);
    }
}
