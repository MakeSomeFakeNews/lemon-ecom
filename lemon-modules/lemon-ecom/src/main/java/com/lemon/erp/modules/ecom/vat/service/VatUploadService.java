package com.lemon.erp.modules.ecom.vat.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.i18n.Messages;
import com.lemon.erp.framework.data.Queries;
import com.lemon.erp.modules.ecom.connector.ConnectorContext;
import com.lemon.erp.modules.ecom.connector.HttpJson;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.feed.AmazonFeedsClient;
import com.lemon.erp.modules.ecom.service.EcomStoreService;
import com.lemon.erp.modules.ecom.service.EcomSyncService;
import com.lemon.erp.modules.ecom.vat.entity.EcomVatInvoice;
import com.lemon.erp.modules.ecom.vat.mapper.EcomVatInvoiceMapper;
import com.lemon.erp.modules.ecom.vat.model.VatInvoiceType;
import com.lemon.erp.modules.ecom.vat.model.VatUploadStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * VAT 发票上传到亚马逊：Feed 类型 UPLOAD_VAT_INVOICE，内容为 PDF，发票信息放在 feedOptions（键带 metadata: 前缀）：
 * OrderId、InvoiceNumber、DocumentType（Invoice / CreditNote），贷项发票另需 TransactionId（VAT 发票数据报告中的 transaction-id）。
 * 金额（TotalAmount、TotalVATAmount）手工上传时可以不传，传了与亚马逊的计算差一分就会被拒绝，因此不传。
 * <p>
 * 点「上传」后排队，由定时任务逐张提交（亚马逊限制每 3 秒 1 张）并轮询处理报告。只有欧洲站可用，应用需要「税务发票」受限角色。
 * 需要真实账号核对：处理报告的格式（按 XML 处理报告的 ResultCode / ResultDescription 解析，其他格式按是否出现 error 判断）
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VatUploadService {

    static final String FEED_TYPE = "UPLOAD_VAT_INVOICE";
    private static final String CONTENT_TYPE = "application/pdf";
    /** 每次任务最多提交的张数（每张间隔 3 秒，任务约 1 分钟） */
    private static final int SUBMIT_LIMIT = 15;
    private static final long SUBMIT_INTERVAL_MS = 3000;
    private static final int POLL_LIMIT = 100;
    private static final int MAX_POLLS = 100;
    private static final int CLAIM_MINUTES = 10;
    private static final int MSG_MAX = 500;
    private static final Pattern RESULT = Pattern.compile("<ResultCode>\\s*(\\w+)\\s*</ResultCode>.*?<ResultDescription>(.*?)</ResultDescription>", Pattern.DOTALL);
    private static final Pattern ERROR_COUNT = Pattern.compile("<MessagesWithError>\\s*(\\d+)\\s*</MessagesWithError>");

    private final EcomVatInvoiceMapper invoiceMapper;
    private final VatInvoiceService invoiceService;
    private final VatInvoicePdf invoicePdf;
    private final AmazonFeedsClient feeds;
    private final EcomStoreService storeService;
    private final EcomSyncService syncService;

    /**
     * 排队上传
     *
     * @return 发票号 → 不能上传的原因
     */
    public Map<String, String> enqueue(List<Long> ids) {
        Map<String, String> failures = new LinkedHashMap<>();
        for (Long id : ids) {
            EcomVatInvoice i = invoiceService.detail(id);
            try {
                check(i);
                invoiceMapper.update(Wrappers.<EcomVatInvoice>lambdaUpdate().set(EcomVatInvoice::getUploadStatus, VatUploadStatus.PENDING)
                        .set(EcomVatInvoice::getNextTime, LocalDateTime.now().minusSeconds(1)).set(EcomVatInvoice::getUploadMsg, null)
                        .set(EcomVatInvoice::getFeedId, null).set(EcomVatInvoice::getPollCount, 0)
                        .eq(EcomVatInvoice::getId, id).in(EcomVatInvoice::getUploadStatus, VatUploadStatus.NONE, VatUploadStatus.FAILED));
            } catch (BizException e) {
                failures.put(i.getInvoiceNo(), e.getMessage());
            }
        }
        return failures;
    }

    private void check(EcomVatInvoice i) {
        if (i.getUploadStatus() != VatUploadStatus.NONE && i.getUploadStatus() != VatUploadStatus.FAILED) {
            throw new BizException("ecom.error.vat.alreadyUploaded", i.getInvoiceNo());
        }
        EcomStore store = storeService.get(i.getStoreId());
        EcomStoreService.requireReal(store);
        if (!invoiceService.uploadable(store)) {
            throw new BizException("ecom.error.vat.notAmazonEu", store.getName());
        }
        if (i.getInvoiceType() == VatInvoiceType.CREDIT_NOTE && !StringUtils.hasText(i.getTransactionId())) {
            throw new BizException("ecom.error.vat.transactionRequired");
        }
    }

    /** 定时任务：提交排队的发票、查询处理中的结果 */
    public String run() {
        LocalDateTime now = LocalDateTime.now();
        int submitted = 0;
        for (EcomVatInvoice i : due(VatUploadStatus.PENDING, now, SUBMIT_LIMIT)) {
            if (!claim(i, now)) {
                continue;
            }
            if (submitted++ > 0) {
                pause();
            }
            submit(i.getId());
        }
        int polled = 0;
        for (EcomVatInvoice i : due(VatUploadStatus.SUBMITTED, now, POLL_LIMIT)) {
            if (claim(i, now)) {
                poll(i.getId());
                polled++;
            }
        }
        return "提交发票 " + submitted + " 张，查询结果 " + polled + " 张"; // i18n-ignore 任务日志存库
    }

    private List<EcomVatInvoice> due(VatUploadStatus status, LocalDateTime now, int limit) {
        return Queries.limit(invoiceMapper, Wrappers.<EcomVatInvoice>lambdaQuery().select(EcomVatInvoice::getId, EcomVatInvoice::getUploadStatus)
                .eq(EcomVatInvoice::getUploadStatus, status).le(EcomVatInvoice::getNextTime, now).orderByAsc(EcomVatInvoice::getId), limit);
    }

    private boolean claim(EcomVatInvoice i, LocalDateTime now) {
        return invoiceMapper.update(Wrappers.<EcomVatInvoice>lambdaUpdate().set(EcomVatInvoice::getNextTime, now.plusMinutes(CLAIM_MINUTES))
                .eq(EcomVatInvoice::getId, i.getId()).eq(EcomVatInvoice::getUploadStatus, i.getUploadStatus()).le(EcomVatInvoice::getNextTime, now)) > 0;
    }

    private static void pause() {
        try {
            Thread.sleep(SUBMIT_INTERVAL_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void submit(Long id) {
        try {
            EcomVatInvoice i = invoiceService.detail(id);
            ConnectorContext ctx = syncService.requireContext(storeService.requireEnabled(i.getStoreId()));
            Map<String, String> options = new LinkedHashMap<>();
            options.put("metadata:OrderId", i.getPlatformOrderNo());
            options.put("metadata:InvoiceNumber", i.getInvoiceNo());
            options.put("metadata:DocumentType", i.getInvoiceType() == VatInvoiceType.CREDIT_NOTE ? "CreditNote" : "Invoice");
            if (i.getInvoiceType() == VatInvoiceType.CREDIT_NOTE) {
                options.put("metadata:TransactionId", i.getTransactionId());
            }
            String feedId = feeds.submit(ctx, FEED_TYPE, invoicePdf.read(i), CONTENT_TYPE, options);
            invoiceMapper.update(Wrappers.<EcomVatInvoice>lambdaUpdate().set(EcomVatInvoice::getUploadStatus, VatUploadStatus.SUBMITTED)
                    .set(EcomVatInvoice::getFeedId, feedId).set(EcomVatInvoice::getUploadTime, LocalDateTime.now())
                    .set(EcomVatInvoice::getNextTime, LocalDateTime.now().plusMinutes(2)).eq(EcomVatInvoice::getId, id));
        } catch (RuntimeException e) {
            log.warn("Uploading VAT invoice {} failed: {}", id, e.getMessage());
            finish(id, VatUploadStatus.FAILED, e.getMessage());
        }
    }

    /** 收到处理完成的通知时按 feedId 立即查询，不是发票的 Feed 返回 false */
    public boolean pollByFeedId(String feedId) {
        EcomVatInvoice i = feedId == null ? null : invoiceMapper.selectOne(Wrappers.<EcomVatInvoice>lambdaQuery().select(EcomVatInvoice::getId, EcomVatInvoice::getUploadStatus)
                .eq(EcomVatInvoice::getFeedId, feedId));
        if (i == null) {
            return false;
        }
        if (i.getUploadStatus() == VatUploadStatus.SUBMITTED) {
            poll(i.getId());
        }
        return true;
    }

    private void poll(Long id) {
        EcomVatInvoice i = invoiceService.detail(id);
        int count = (i.getPollCount() == null ? 0 : i.getPollCount()) + 1;
        try {
            ConnectorContext ctx = syncService.requireContext(storeService.get(i.getStoreId()));
            AmazonFeedsClient.FeedState state = feeds.state(ctx, i.getFeedId());
            if (!state.finished()) {
                retryLater(id, count, null);
                return;
            }
            String report = state.resultDocumentId() == null ? null : feeds.result(ctx, state.resultDocumentId());
            String error = error(report);
            if (error == null && !state.done()) {
                error = Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.vat.feedNotDone", state.status());
            }
            finish(id, error == null ? VatUploadStatus.DONE : VatUploadStatus.FAILED, error);
        } catch (RuntimeException e) {
            // 查询失败不代表上传失败，稍后再查
            retryLater(id, count, e.getMessage());
        }
    }

    private void retryLater(Long id, int count, String message) {
        if (count >= MAX_POLLS) {
            finish(id, VatUploadStatus.FAILED, message == null ? Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.vat.feedTimeout") : message);
            return;
        }
        invoiceMapper.update(Wrappers.<EcomVatInvoice>lambdaUpdate().set(EcomVatInvoice::getPollCount, count).set(EcomVatInvoice::getUploadMsg, cut(message))
                .set(EcomVatInvoice::getNextTime, LocalDateTime.now().plusMinutes(Math.min(30, 1 + count))).eq(EcomVatInvoice::getId, id));
    }

    private void finish(Long id, VatUploadStatus status, String message) {
        invoiceMapper.update(Wrappers.<EcomVatInvoice>lambdaUpdate().set(EcomVatInvoice::getUploadStatus, status).set(EcomVatInvoice::getUploadMsg, cut(message))
                .set(EcomVatInvoice::getNextTime, null).eq(EcomVatInvoice::getId, id));
    }

    /** 处理报告中的错误，没有错误返回 null */
    static String error(String report) {
        if (!StringUtils.hasText(report)) {
            return null;
        }
        if (report.contains("<")) {
            List<String> errors = new ArrayList<>();
            Matcher m = RESULT.matcher(report);
            while (m.find()) {
                if ("Error".equalsIgnoreCase(m.group(1))) {
                    errors.add(m.group(2).trim());
                }
            }
            Matcher n = ERROR_COUNT.matcher(report);
            if (errors.isEmpty() && n.find() && !"0".equals(n.group(1))) {
                errors.add(HttpJson.abbreviate(report));
            }
            return errors.isEmpty() ? null : String.join("; ", errors);
        }
        return Pattern.compile("\\berror\\b", Pattern.CASE_INSENSITIVE).matcher(report).find() ? HttpJson.abbreviate(report) : null;
    }

    private static String cut(String s) {
        return s == null || s.length() <= MSG_MAX ? s : s.substring(0, MSG_MAX);
    }
}
