package com.lemon.erp.modules.system.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lemon.erp.common.enums.EnableStatus;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.i18n.Messages;
import com.lemon.erp.common.result.PageResult;
import com.lemon.erp.framework.job.JobHandler;
import com.lemon.erp.framework.job.JobParams;
import com.lemon.erp.framework.security.SecurityUtils;
import com.lemon.erp.framework.tenant.TenantContext;
import com.lemon.erp.modules.system.dto.JobRequest;
import com.lemon.erp.modules.system.entity.SysJob;
import com.lemon.erp.modules.system.entity.SysJobLog;
import com.lemon.erp.modules.system.entity.SysTenant;
import com.lemon.erp.modules.system.mapper.SysJobLogMapper;
import com.lemon.erp.modules.system.mapper.SysJobMapper;
import com.lemon.erp.modules.system.model.JobRunStatus;
import com.lemon.erp.modules.system.model.JobTrigger;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.scheduling.support.CronTrigger;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 定时任务调度：启动时为每个 {@link JobHandler} 建立任务记录（默认 Cron），按任务表中启用的 Cron 调度；
 * 修改 Cron、启停后立即重新调度。同一任务同一时间只运行一次，每次执行记录日志并更新最近执行情况。
 * lemon.job.enabled=false 时不自动调度（测试环境），仍可手动执行。
 * SaaS 模式下任务按租户逐个执行（每个租户在自己的租户上下文中），某个租户失败不影响其他租户，日志汇总各租户结果
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysJobService {

    private static final int MESSAGE_MAX = 500;

    private final SysJobMapper jobMapper;
    private final SysJobLogMapper logMapper;
    private final ObjectProvider<JobHandler> handlerProvider;
    private final SysTenantLookup tenantLookup;
    private final Map<String, ScheduledFuture<?>> futures = new ConcurrentHashMap<>();
    private final Set<String> running = ConcurrentHashMap.newKeySet();
    /** 本实例当前调度所用的 Cron，没有调度的任务不在其中 */
    private final Map<String, String> scheduledCrons = new ConcurrentHashMap<>();
    private ThreadPoolTaskScheduler scheduler;
    private ThreadPoolTaskScheduler maintenance;

    @Value("${lemon.job.enabled:true}")
    private boolean enabled;
    @Value("${lemon.job.pool-size:6}")
    private int poolSize;
    /** 执行锁的有效时间：执行中每分钟续期，实例异常退出后最多等这么久由其他实例接手 */
    private static final int LOCK_MINUTES = 5;
    /** 从任务表同步其他实例修改的 Cron、启停状态的间隔 */
    private static final Duration SYNC_INTERVAL = Duration.ofSeconds(30);
    /** 本实例的标识 */
    private final String instance = java.util.UUID.randomUUID().toString();

    @EventListener(ApplicationReadyEvent.class)
    public void init() {
        Map<String, SysJob> existing = jobMapper.selectList(null).stream()
                .collect(Collectors.toMap(SysJob::getJobKey, Function.identity()));
        for (JobHandler h : handlers().values()) {
            if (!existing.containsKey(h.key())) {
                SysJob job = new SysJob();
                job.setJobKey(h.key());
                // 任务表中的名称存默认语言（中文），页面按请求语言显示
                job.setName(Messages.get(Messages.DEFAULT_LOCALE, h.name()));
                job.setCron(h.defaultCron());
                job.setParams(h.defaultParams());
                job.setStatus(EnableStatus.of(h.defaultEnabled()));
                try {
                    jobMapper.insert(job);
                } catch (DuplicateKeyException e) {
                    log.debug("定时任务 {} 已由其他实例登记", h.key());
                }
            }
        }
        if (!enabled) {
            log.info("定时任务调度已关闭（lemon.job.enabled=false），只能手动执行");
            return;
        }
        scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(Math.max(1, poolSize));
        scheduler.setThreadNamePrefix("lemon-job-");
        scheduler.initialize();
        // 执行锁续期、配置同步用单独的线程，不受长任务占满执行线程的影响
        maintenance = new ThreadPoolTaskScheduler();
        maintenance.setPoolSize(1);
        maintenance.setThreadNamePrefix("lemon-job-maintain-");
        maintenance.initialize();
        maintenance.scheduleAtFixedRate(this::renewLocks, Duration.ofMinutes(1));
        jobMapper.selectList(null).forEach(this::schedule);
        maintenance.scheduleWithFixedDelay(this::syncSchedules, Instant.now().plus(SYNC_INTERVAL), SYNC_INTERVAL);
    }

    @PreDestroy
    public void shutdown() {
        if (scheduler != null) {
            scheduler.shutdown();
        }
        if (maintenance != null) {
            maintenance.shutdown();
        }
    }

    public List<SysJob> list() {
        Map<String, JobHandler> handlers = handlers();
        // 任务名称由各模块登记（消息键），按请求语言显示
        return jobMapper.selectList(Wrappers.<SysJob>lambdaQuery().orderByAsc(SysJob::getJobKey)).stream()
                .filter(j -> handlers.containsKey(j.getJobKey()))
                .peek(j -> j.setName(Messages.get(handlers.get(j.getJobKey()).name())))
                .toList();
    }

    public void update(Long id, JobRequest req) {
        get(id);
        if (!CronExpression.isValidExpression(req.cron().trim())) {
            throw new BizException("system.error.invalidCronExpressionFormatSecondMinute");
        }
        jobMapper.update(Wrappers.<SysJob>lambdaUpdate()
                .set(SysJob::getCron, req.cron().trim())
                .set(SysJob::getParams, req.params())
                .set(SysJob::getStatus, req.status())
                .set(SysJob::getRemark, req.remark())
                .set(SysJob::getUpdateTime, LocalDateTime.now())
                .eq(SysJob::getId, id));
        schedule(get(id));
    }

    /** 立即执行一次（在当前请求线程中），返回执行结果 */
    public SysJobLog runNow(Long id) {
        return execute(get(id), JobTrigger.MANUAL, SecurityUtils.getUserIdOrNull(), null);
    }

    public PageResult<SysJobLog> logs(long current, long size, String jobKey) {
        Page<SysJobLog> page = logMapper.selectPage(Page.of(current, size), Wrappers.<SysJobLog>lambdaQuery()
                .eq(jobKey != null && !jobKey.isBlank(), SysJobLog::getJobKey, jobKey)
                .orderByDesc(SysJobLog::getId));
        return PageResult.of(page);
    }

    // ---------------------------------------------------------------- 内部

    private Map<String, JobHandler> handlers() {
        return handlerProvider.orderedStream().collect(Collectors.toMap(JobHandler::key, Function.identity(), (a, b) -> a));
    }

    private SysJob get(Long id) {
        SysJob job = id == null ? null : jobMapper.selectById(id);
        if (job == null) {
            throw new BizException("system.error.scheduledJobDoesNotExist");
        }
        return job;
    }

    /** 其他实例修改了 Cron 或启停状态时重新调度 */
    private void syncSchedules() {
        for (SysJob job : jobMapper.selectList(null)) {
            String cron = job.getStatus() == EnableStatus.ENABLED ? job.getCron() : null;
            if (!Objects.equals(cron, scheduledCrons.get(job.getJobKey()))) {
                schedule(job);
            }
        }
    }

    private synchronized void schedule(SysJob job) {
        ScheduledFuture<?> old = futures.remove(job.getJobKey());
        if (old != null) {
            old.cancel(false);
        }
        scheduledCrons.remove(job.getJobKey());
        if (scheduler == null || job.getStatus() != EnableStatus.ENABLED || !handlers().containsKey(job.getJobKey())
                || !CronExpression.isValidExpression(job.getCron())) {
            return;
        }
        String key = job.getJobKey();
        String cron = job.getCron();
        CronTrigger trigger = new CronTrigger(cron);
        // 本轮的计划触发时间：线程繁忙时实际开始会晚于计划时间，多实例按计划时间判断是否同一轮
        AtomicReference<Instant> planned = new AtomicReference<>();
        scheduledCrons.put(key, cron);
        futures.put(key, scheduler.schedule(() -> {
            LocalDateTime fireTime = LocalDateTime.ofInstant(planned.get(), ZoneId.systemDefault());
            SysJob latest = jobMapper.selectOne(Wrappers.<SysJob>lambdaQuery().eq(SysJob::getJobKey, key));
            // 其他实例已停用或修改了 Cron：不执行，等待同步后按新配置调度
            if (latest != null && latest.getStatus() == EnableStatus.ENABLED && cron.equals(latest.getCron())) {
                execute(latest, JobTrigger.SCHEDULE, null, fireTime);
            }
        }, context -> {
            Instant next = trigger.nextExecution(context);
            planned.set(next);
            return next;
        }));
    }

    /**
     * 取得执行锁并记录开始时间：其他实例正在执行时失败；
     * 定时触发时，任务已停用、Cron 已修改，或其他实例已经执行过这一次触发的也失败
     *
     * @param fireTime 定时触发的计划时间，手动执行为 null
     */
    private boolean lock(SysJob job, LocalDateTime start, LocalDateTime fireTime) {
        return jobMapper.update(Wrappers.<SysJob>lambdaUpdate().set(SysJob::getLockOwner, instance)
                .set(SysJob::getLockUntil, start.plusMinutes(LOCK_MINUTES)).set(SysJob::getLastRunTime, start)
                .set(fireTime != null, SysJob::getLastFireTime, fireTime)
                .eq(SysJob::getId, job.getId())
                .and(w -> w.isNull(SysJob::getLockUntil).or().lt(SysJob::getLockUntil, start))
                .eq(fireTime != null, SysJob::getStatus, EnableStatus.ENABLED)
                .eq(fireTime != null, SysJob::getCron, job.getCron())
                .and(fireTime != null, w -> w.isNull(SysJob::getLastFireTime).or().lt(SysJob::getLastFireTime, fireTime))) > 0;
    }

    private void renewLocks() {
        if (!running.isEmpty()) {
            jobMapper.update(Wrappers.<SysJob>lambdaUpdate().set(SysJob::getLockUntil, LocalDateTime.now().plusMinutes(LOCK_MINUTES))
                    .in(SysJob::getJobKey, List.copyOf(running)).eq(SysJob::getLockOwner, instance));
        }
    }

    private void unlock(SysJob job) {
        jobMapper.update(Wrappers.<SysJob>lambdaUpdate().set(SysJob::getLockOwner, null).set(SysJob::getLockUntil, null)
                .eq(SysJob::getId, job.getId()).eq(SysJob::getLockOwner, instance));
    }

    /** 执行一次；定时触发的已由其他实例执行时返回 null */
    private SysJobLog execute(SysJob job, JobTrigger trigger, Long userId, LocalDateTime fireTime) {
        JobHandler handler = handlers().get(job.getJobKey());
        if (handler == null) {
            throw new BizException("system.error.jobNoLongerExists", job.getName());
        }
        if (!running.add(job.getJobKey())) {
            throw new BizException("system.error.jobRunning", Messages.get(handler.name()));
        }
        LocalDateTime startTime = LocalDateTime.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        boolean locked = false;
        try {
            locked = lock(job, startTime, fireTime);
        } finally {
            if (!locked) {
                running.remove(job.getJobKey());
            }
        }
        if (!locked) {
            if (trigger == JobTrigger.MANUAL) {
                throw new BizException("system.error.jobRunning", Messages.get(handler.name()));
            }
            log.debug("定时任务 {} 已由其他实例执行", job.getJobKey());
            return null;
        }
        SysJobLog entry = new SysJobLog();
        entry.setJobKey(job.getJobKey());
        entry.setTriggerType(trigger);
        entry.setStartTime(startTime);
        entry.setCreateBy(userId);
        long start = System.currentTimeMillis();
        try {
            TenantRun result = runForTenants(handler, new JobParams(job.getParams()));
            entry.setStatus(result.failed() ? JobRunStatus.FAILED : JobRunStatus.SUCCESS);
            entry.setMessage(truncate(result.message()));
        } catch (RuntimeException e) {
            log.warn("定时任务 {} 执行失败", job.getJobKey(), e);
            entry.setStatus(JobRunStatus.FAILED);
            entry.setMessage(truncate(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
        } finally {
            running.remove(job.getJobKey());
            unlock(job);
        }
        entry.setCostMs(System.currentTimeMillis() - start);
        logMapper.insert(entry);
        jobMapper.update(Wrappers.<SysJob>lambdaUpdate()
                .set(SysJob::getLastStatus, entry.getStatus())
                .set(SysJob::getLastMessage, entry.getMessage())
                .eq(SysJob::getId, job.getId())
                // 之后又有新的一次执行时，不用本次的结果覆盖
                .eq(SysJob::getLastRunTime, entry.getStartTime()));
        return entry;
    }

    private record TenantRun(boolean failed, String message) {
    }

    private TenantRun runForTenants(JobHandler handler, JobParams params) {
        if (!tenantLookup.isEnabled()) {
            return new TenantRun(false, TenantContext.callAs(TenantContext.PLATFORM_TENANT_ID, () -> handler.run(params)));
        }
        boolean failed = false;
        List<String> messages = new ArrayList<>();
        for (SysTenant tenant : tenantLookup.listActive()) {
            try {
                messages.add(tenant.getName() + "：" + TenantContext.callAs(tenant.getId(), () -> handler.run(params)));
            } catch (RuntimeException e) {
                log.warn("定时任务 {} 在租户 {} 执行失败", handler.key(), tenant.getId(), e);
                failed = true;
                messages.add(tenant.getName() + "：失败 " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage())); // i18n-ignore 存入执行日志
            }
        }
        return new TenantRun(failed, String.join("；", messages));
    }

    private static String truncate(String s) {
        return s != null && s.length() > MESSAGE_MAX ? s.substring(0, MESSAGE_MAX) : s;
    }
}
