package com.lemon.erp.modules.ecom.fba.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.i18n.Messages;
import com.lemon.erp.common.result.PageResult;
import com.lemon.erp.framework.data.Queries;
import com.lemon.erp.modules.ecom.connector.ConnectorContext;
import com.lemon.erp.modules.ecom.connector.ConnectorHttpException;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.fba.connector.AmazonReportsClient;
import com.lemon.erp.modules.ecom.fba.dto.FbaRequests;
import com.lemon.erp.modules.ecom.fba.entity.EcomAmzReport;
import com.lemon.erp.modules.ecom.fba.mapper.EcomAmzReportMapper;
import com.lemon.erp.modules.ecom.fba.model.AmzReportStatus;
import com.lemon.erp.modules.ecom.fba.model.AmzReportType;
import com.lemon.erp.modules.ecom.service.EcomSyncService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * 亚马逊报告任务：
 * <ol>
 *   <li>创建：先登记任务，再调用 createReport（接口调用不在事务中），失败时任务记为失败并提示；</li>
 *   <li>轮询：定时任务 {@link AmzReportPollJob} 取到期的任务调用 getReport，生成中的按次数逐渐拉长间隔（1、2、3…最长 30 分钟），
 *       完成后 getReportDocument 下载（GZIP 解压）、按制表符解析，交给报告类型对应的 {@link AmzReportHandler} 写入；
 *       亚马逊返回 CANCELLED（通常是该范围没有数据）记为已取消，FATAL 记为失败；超过 {@value #MAX_POLLS} 次仍未完成记为失败；</li>
 *   <li>按天的报告（销售与流量）：一个任务只取一天，{@link #createDaily} 按天登记任务，由轮询任务逐个提交（每个店铺每次最多
 *       {@value #SUBMIT_PER_STORE} 个，避开 createReport 的限速）；</li>
 *   <li>自动生成的报告（结算报告）：不能创建，{@link #pullListed} 用 getReports 列出后下载还没处理过的；</li>
 *   <li>上传：没有接口授权时，在卖家平台下载报告文件后上传，按同样的处理器写入。</li>
 * </ol>
 * 处理器写入失败时任务记为失败并保留原因，可重新创建；同一报告重复处理时各处理器按业务键去重（覆盖快照、流水按行摘要、赔偿按编号）
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AmzReportService {

    static final int MAX_POLLS = 120;
    private static final int MAX_POLL_INTERVAL_MINUTES = 30;
    /** 按日期的报告不填日期时默认的天数 */
    static final int DEFAULT_DAYS = 30;
    /** 按天的报告一次最多登记的天数 */
    static final int MAX_DAILY_TASKS = 60;
    /** 每次轮询每个店铺最多提交的排队任务数（轮询每 2 分钟一次，createReport 约每分钟 1 次） */
    static final int SUBMIT_PER_STORE = 2;
    private static final int MESSAGE_MAX = 500;
    private static final Set<AmzReportStatus> RUNNING = EnumSet.of(AmzReportStatus.SUBMITTED, AmzReportStatus.PROCESSING);

    private final EcomAmzReportMapper reportMapper;
    private final AmazonReportsClient client;
    private final EcomSyncService syncService;
    private final FbaSupport support;
    /** 各 FBA 服务实现的处理器，用时再取，避免循环依赖 */
    private final ObjectProvider<AmzReportHandler> handlers;

    public PageResult<EcomAmzReport> page(long current, long size, Long storeId, AmzReportType type, AmzReportStatus status) {
        Page<EcomAmzReport> page = Page.of(current, size);
        reportMapper.selectPageList(page, storeId, type, status);
        return PageResult.of(page);
    }

    public EcomAmzReport get(Long id) {
        EcomAmzReport r = id == null ? null : reportMapper.selectById(id);
        if (r == null) {
            throw new BizException("ecom.error.fba.reportNotFound");
        }
        return r;
    }

    /** 创建报告任务并调用 createReport，返回任务 ID */
    public Long create(FbaRequests.ReportCreate req) {
        if (req.reportType().listedOnly()) {
            throw new BizException("ecom.error.traffic.reportListedOnly");
        }
        EcomStore store = support.amazonStore(req.storeId());
        ConnectorContext ctx = syncService.requireContext(store);
        LocalDate end = req.dataEnd() == null ? LocalDate.now() : req.dataEnd();
        LocalDate start = req.dataStart() == null ? end.minusDays(DEFAULT_DAYS) : req.dataStart();
        if (start.isAfter(end)) {
            throw new BizException("ecom.error.fba.dateRangeInvalid");
        }
        if (req.reportType().daily()) {
            List<Long> ids = createDaily(store.getId(), req.reportType(), start, end);
            if (ids.isEmpty()) {
                throw new BizException("ecom.error.traffic.alreadyRunning");
            }
            return ids.get(0);
        }
        EcomAmzReport r = blank(store.getId(), req.reportType(), AmzReportStatus.SUBMITTED);
        if (req.reportType().isDated()) {
            r.setDataStart(start);
            r.setDataEnd(end);
        }
        reportMapper.insert(r);
        try {
            submit(r, ctx);
        } catch (RuntimeException e) {
            fail(r, e);
            throw e;
        }
        return r.getId();
    }

    private static EcomAmzReport blank(Long storeId, AmzReportType type, AmzReportStatus status) {
        EcomAmzReport r = new EcomAmzReport();
        r.setStoreId(storeId);
        r.setReportType(type);
        r.setStatus(status);
        r.setUploaded(0);
        r.setRowCount(0);
        r.setAppliedCount(0);
        r.setPollCount(0);
        return r;
    }

    private void submit(EcomAmzReport r, ConnectorContext ctx) {
        r.setReportId(client.createReport(ctx, r.getReportType(), r.getDataStart(), r.getDataEnd()));
        r.setNextPollTime(LocalDateTime.now().plusMinutes(1));
        reportMapper.updateById(r);
    }

    /**
     * 按天登记报告任务（每天一个），由轮询任务逐个提交；同一天还在进行的不重复登记
     *
     * @return 登记的任务 ID（按日期从新到旧）
     */
    public List<Long> createDaily(Long storeId, AmzReportType type, LocalDate start, LocalDate end) {
        EcomStore store = support.amazonStore(storeId);
        syncService.requireContext(store);
        // 当天的数据还没有结束，最晚取到昨天
        LocalDate yesterday = LocalDate.now().minusDays(1);
        LocalDate last = end.isAfter(yesterday) ? yesterday : end;
        if (start.isAfter(last)) {
            throw new BizException("ecom.error.fba.dateRangeInvalid");
        }
        if (ChronoUnit.DAYS.between(start, last) >= MAX_DAILY_TASKS) {
            throw new BizException("ecom.error.traffic.tooManyDays", MAX_DAILY_TASKS);
        }
        Set<LocalDate> running = reportMapper.selectList(Wrappers.<EcomAmzReport>lambdaQuery().eq(EcomAmzReport::getStoreId, storeId)
                .eq(EcomAmzReport::getReportType, type).in(EcomAmzReport::getStatus, RUNNING).ge(EcomAmzReport::getDataStart, start))
                .stream().map(EcomAmzReport::getDataStart).collect(Collectors.toSet());
        List<Long> ids = new ArrayList<>();
        for (LocalDate d = last; !d.isBefore(start); d = d.minusDays(1)) {
            if (running.contains(d)) {
                continue;
            }
            EcomAmzReport r = blank(storeId, type, AmzReportStatus.SUBMITTED);
            r.setDataStart(d);
            r.setDataEnd(d);
            r.setNextPollTime(LocalDateTime.now());
            reportMapper.insert(r);
            ids.add(r.getId());
        }
        return ids;
    }

    /** 列出并处理的结果：列出的份数、新处理成功的份数、失败的份数与第一个失败原因 */
    public record PullResult(int listed, int processed, int failed, String firstError) {
    }

    /**
     * 自动生成的报告：列出最近 days 天的，下载处理还没处理过的；之前失败的重试，限流时停止、下次继续
     *
     * @param reprocess 已完成的任务是否需要重新处理（如生成的单据已被删除）
     */
    public PullResult pullListed(Long storeId, AmzReportType type, int days, Predicate<EcomAmzReport> reprocess) {
        EcomStore store = support.amazonStore(storeId);
        ConnectorContext ctx = syncService.requireContext(store);
        // 报告最多保留 90 天，createdSince 不能更早
        List<AmazonReportsClient.ListedReport> listed = client.listReports(ctx, type,
                LocalDateTime.now().minusDays(Math.min(Math.max(days, 1), 89)));
        Map<String, EcomAmzReport> known = new HashMap<>();
        if (!listed.isEmpty()) {
            reportMapper.selectList(Wrappers.<EcomAmzReport>lambdaQuery().eq(EcomAmzReport::getStoreId, storeId).eq(EcomAmzReport::getReportType, type)
                    .in(EcomAmzReport::getReportId, listed.stream().map(AmazonReportsClient.ListedReport::reportId).toList()))
                    .forEach(r -> known.put(r.getReportId(), r));
        }
        int processed = 0;
        int failed = 0;
        String firstError = null;
        for (AmazonReportsClient.ListedReport l : listed) {
            EcomAmzReport r = known.get(l.reportId());
            if (r != null && r.getStatus() != AmzReportStatus.FAILED && !(r.getStatus() == AmzReportStatus.DONE && reprocess.test(r))) {
                continue;
            }
            if (r == null) {
                r = blank(storeId, type, AmzReportStatus.PROCESSING);
                r.setReportId(l.reportId());
                r.setDocumentId(l.documentId());
                r.setDataStart(l.dataStart());
                r.setDataEnd(l.dataEnd());
                // 处理中途退出时由轮询任务接着处理
                r.setNextPollTime(LocalDateTime.now().plusMinutes(30));
                reportMapper.insert(r);
            }
            boolean limited = false;
            try {
                process(r, store, client.downloadDocument(ctx, l.documentId()), LocalDate.now());
            } catch (RuntimeException e) {
                fail(r, e);
                limited = ConnectorHttpException.is(e, 429);
            }
            if (r.getStatus() == AmzReportStatus.FAILED) {
                failed++;
                firstError = firstError == null ? r.getMessage() : firstError;
            } else {
                processed++;
            }
            if (limited) {
                break;
            }
        }
        return new PullResult(listed.size(), processed, failed, firstError);
    }

    /** 为店铺创建一组报告（同步库存健康、赔偿等），某个失败时记录原因并继续，返回成功创建的任务 ID */
    public List<Long> createAll(Long storeId, List<AmzReportType> types, int days) {
        List<Long> ids = new ArrayList<>();
        BizException first = null;
        for (AmzReportType type : types) {
            try {
                ids.add(create(new FbaRequests.ReportCreate(storeId, type, LocalDate.now().minusDays(days), LocalDate.now())));
            } catch (BizException e) {
                log.warn("create amazon report {} for store {} failed: {}", type, storeId, e.getMessage());
                if (first == null) {
                    first = e;
                }
            }
        }
        if (ids.isEmpty() && first != null) {
            throw first;
        }
        return ids;
    }

    /** 查询一次状态，完成时下载并处理；返回最新的任务 */
    public EcomAmzReport poll(Long id) {
        EcomAmzReport r = get(id);
        if (!RUNNING.contains(r.getStatus()) || r.getReportId() == null && !queued(r)) {
            return r;
        }
        try {
            EcomStore store = support.amazonStore(r.getStoreId());
            ConnectorContext ctx = syncService.requireContext(store);
            if (r.getReportId() == null) {
                try {
                    submit(r, ctx);
                } catch (ConnectorHttpException e) {
                    if (e.statusCode() != 429) {
                        throw e;
                    }
                    // 限流：留在队列中稍后再提交
                    r.setNextPollTime(LocalDateTime.now().plusMinutes(5));
                    reportMapper.updateById(r);
                }
                return get(id);
            }
            AmazonReportsClient.ReportState state = client.getReport(ctx, r.getReportId());
            r.setPollCount(r.getPollCount() == null ? 1 : r.getPollCount() + 1);
            if (state.done()) {
                r.setDocumentId(state.documentId());
                String text = client.downloadDocument(ctx, state.documentId());
                process(r, store, text, LocalDate.now());
            } else if (state.cancelled()) {
                r.setStatus(AmzReportStatus.CANCELLED);
                r.setMessage(Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.fba.reportCancelled"));
                r.setFinishTime(LocalDateTime.now());
                r.setNextPollTime(null);
                reportMapper.updateById(r);
            } else if (state.fatal()) {
                r.setStatus(AmzReportStatus.FAILED);
                r.setMessage(Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.fba.reportFatal"));
                r.setFinishTime(LocalDateTime.now());
                r.setNextPollTime(null);
                reportMapper.updateById(r);
            } else if (r.getPollCount() >= MAX_POLLS) {
                r.setStatus(AmzReportStatus.FAILED);
                r.setMessage(Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.fba.reportTimeout"));
                r.setFinishTime(LocalDateTime.now());
                r.setNextPollTime(null);
                reportMapper.updateById(r);
            } else {
                r.setStatus(AmzReportStatus.PROCESSING);
                r.setNextPollTime(LocalDateTime.now().plusMinutes(Math.min(MAX_POLL_INTERVAL_MINUTES, r.getPollCount())));
                reportMapper.updateById(r);
            }
        } catch (RuntimeException e) {
            fail(r, e);
        }
        return get(id);
    }

    /** 轮询到期的任务（定时任务），返回处理的任务数 */
    public int pollDue() {
        List<EcomAmzReport> due = Queries.limit(reportMapper, Wrappers.<EcomAmzReport>lambdaQuery()
                .in(EcomAmzReport::getStatus, RUNNING).isNotNull(EcomAmzReport::getReportId)
                .le(EcomAmzReport::getNextPollTime, LocalDateTime.now()).orderByAsc(EcomAmzReport::getNextPollTime), 50);
        List<EcomAmzReport> tasks = new ArrayList<>(due);
        Map<Long, Integer> submitted = new HashMap<>();
        for (EcomAmzReport r : Queries.limit(reportMapper, Wrappers.<EcomAmzReport>lambdaQuery()
                .eq(EcomAmzReport::getStatus, AmzReportStatus.SUBMITTED).isNull(EcomAmzReport::getReportId)
                .le(EcomAmzReport::getNextPollTime, LocalDateTime.now()).orderByAsc(EcomAmzReport::getId), 500)) {
            if (submitted.merge(r.getStoreId(), 1, Integer::sum) <= SUBMIT_PER_STORE) {
                tasks.add(r);
            }
        }
        for (EcomAmzReport r : tasks) {
            poll(r.getId());
        }
        return tasks.size();
    }

    /** 已登记、等待提交（按天的报告） */
    private static boolean queued(EcomAmzReport r) {
        return r.getStatus() == AmzReportStatus.SUBMITTED && r.getNextPollTime() != null;
    }

    /** 上传报告文件并立即处理，返回任务 ID；处理失败时任务记为失败并提示原因 */
    public Long upload(FbaRequests.ReportUpload req) {
        EcomStore store = support.amazonStore(req.storeId());
        EcomAmzReport r = blank(store.getId(), req.reportType(), AmzReportStatus.PROCESSING);
        r.setUploaded(1);
        reportMapper.insert(r);
        process(r, store, req.content(), req.snapshotDate() == null ? LocalDate.now() : req.snapshotDate());
        EcomAmzReport saved = get(r.getId());
        if (saved.getStatus() == AmzReportStatus.FAILED) {
            throw new BizException("ecom.error.fba.reportProcessFailed", saved.getMessage());
        }
        return r.getId();
    }

    /** 解析并交给处理器；成功记为已完成（行数、写入条数），失败记为失败 */
    void process(EcomAmzReport r, EcomStore store, String text, LocalDate snapshotDate) {
        try {
            AmzReportHandler handler = handlers.orderedStream().filter(h -> h.types().contains(r.getReportType())).findFirst()
                    .orElseThrow(() -> new BizException("ecom.error.fba.reportNoHandler", r.getReportType().name()));
            AmzReportHandler.Outcome out = handler.process(store, r.getReportType(), text, snapshotDate);
            r.setStatus(AmzReportStatus.DONE);
            r.setRowCount(out.rows());
            r.setAppliedCount(out.applied());
            r.setMessage(null);
            r.setRefNo(out.refNo());
            r.setFinishTime(LocalDateTime.now());
            r.setNextPollTime(null);
            // 重试成功时要清掉上次的失败原因，updateById 不更新空值
            reportMapper.update(r, Wrappers.<EcomAmzReport>lambdaUpdate().set(EcomAmzReport::getMessage, abbreviate(out.message()))
                    .eq(EcomAmzReport::getId, r.getId()));
        } catch (RuntimeException e) {
            fail(r, e);
        }
    }

    private void fail(EcomAmzReport r, RuntimeException e) {
        log.warn("amazon report {} ({}) failed: {}", r.getId(), r.getReportType(), e.getMessage());
        String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        r.setStatus(AmzReportStatus.FAILED);
        r.setMessage(abbreviate(msg));
        r.setFinishTime(LocalDateTime.now());
        r.setNextPollTime(null);
        reportMapper.updateById(r);
    }

    private static String abbreviate(String msg) {
        return msg == null || msg.length() <= MESSAGE_MAX ? msg : msg.substring(0, MESSAGE_MAX);
    }

    /** 删除任务（只删任务记录，已写入的业务数据保留） */
    public void delete(List<Long> ids) {
        reportMapper.deleteByIds(ids);
    }
}
