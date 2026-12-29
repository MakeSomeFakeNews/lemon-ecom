package com.lemon.erp.modules.ecom.automation.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lemon.erp.common.enums.EnableStatus;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.i18n.Messages;
import com.lemon.erp.common.result.PageResult;
import com.lemon.erp.modules.ecom.automation.dto.AutoLogQuery;
import com.lemon.erp.modules.ecom.automation.dto.AutoRuleParts;
import com.lemon.erp.modules.ecom.automation.dto.AutoViews;
import com.lemon.erp.modules.ecom.automation.entity.EcomAutoLog;
import com.lemon.erp.modules.ecom.automation.entity.EcomAutoRule;
import com.lemon.erp.modules.ecom.automation.mapper.EcomAutoLogMapper;
import com.lemon.erp.modules.ecom.automation.mapper.EcomAutoRuleMapper;
import com.lemon.erp.modules.ecom.automation.model.AutoActionStatus;
import com.lemon.erp.modules.ecom.automation.model.AutoResult;
import com.lemon.erp.modules.ecom.automation.trigger.AutoEvent;
import com.lemon.erp.modules.ecom.automation.trigger.AutoRows;
import com.lemon.erp.modules.ecom.connector.HttpJson;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 自动化执行日志：查询、详情（事件字段、条件判断、每个动作的结果与耗时）、重试失败的动作、统计、清理
 */
@Service
@RequiredArgsConstructor
public class AutoLogService {

    /** 重试超过这么久没有结束视为已中断 */
    private static final int RETRY_TIMEOUT_MINUTES = 30;

    private final EcomAutoLogMapper logMapper;
    private final EcomAutoRuleMapper ruleMapper;
    private final AutoRuleService ruleService;
    private final AutoEngine engine;

    public PageResult<EcomAutoLog> page(long current, long size, AutoLogQuery q) {
        Page<EcomAutoLog> page = Page.of(current, size);
        logMapper.selectPageList(page, q);
        page.getRecords().forEach(l -> {
            l.setActions(actions(l.getActionsJson()));
            l.setActionsJson(null);
        });
        return PageResult.of(page);
    }

    public EcomAutoLog detail(Long id) {
        EcomAutoLog l = require(id);
        l.setActions(actions(l.getActionsJson()));
        if (l.getEventJson() != null) {
            AutoEvent e = AutoStoredEvent.parse(l.getTriggerCode(), l.getObjectKey(), l.getEventJson());
            l.setFields(e.fields());
            l.setLink(e.link());
        }
        return l;
    }

    /**
     * 重试失败的动作（以规则创建人的身份执行，不在事务中）：按动作标识找到规则中的原动作、用它当前的配置，只重新执行失败的那几个；
     * 原动作已删除、更换类型或无法确认是同一个动作时不执行。执行前原子地改为执行中、重试次数 + 1，执行期间不能再次重试；
     * 完成时按次数核对仍是本次重试，合并结果后重新计算日志的结果。日志始终只计一次每日上限（按首次执行时间）
     */
    public EcomAutoLog retry(Long id) {
        EcomAutoLog l = require(id);
        if (l.getResult() != AutoResult.FAILED && l.getResult() != AutoResult.PARTIAL) {
            throw new BizException("ecom.error.auto.retryNotFailed");
        }
        EcomAutoRule rule = ruleService.require(l.getRuleId());
        List<AutoViews.ActionResult> results = new ArrayList<>(actions(l.getActionsJson()));
        // 规则中动作的位置 → 日志中的结果
        Map<Integer, AutoViews.ActionResult> failed = new LinkedHashMap<>();
        for (AutoViews.ActionResult r : results) {
            if (r.status() != AutoActionStatus.FAILED) {
                continue;
            }
            int index = currentIndex(rule.getActions(), r);
            if (index < 0) {
                throw new BizException("ecom.error.auto.retryActionChanged", r.index() + 1);
            }
            failed.put(index, r);
        }
        if (failed.isEmpty()) {
            throw new BizException("ecom.error.auto.retryNothing");
        }
        AutoEvent e = AutoStoredEvent.parse(l.getTriggerCode(), l.getObjectKey(), l.getEventJson());
        int version = l.getRetryCount() == null ? 0 : l.getRetryCount();
        if (logMapper.claimRetry(id, version, LocalDateTime.now()) == 0) {
            throw new BizException("ecom.error.auto.retryRunning");
        }
        version++;
        Map<Integer, AutoViews.ActionResult> retried = new HashMap<>();
        try {
            engine.runActions(rule, e, List.copyOf(failed.keySet())).forEach(r -> {
                int origin = failed.get(r.index()).index();
                retried.put(origin, new AutoViews.ActionResult(origin, r.type(), r.status(), r.message(), r.costMs(), r.actionId()));
            });
        } catch (RuntimeException ex) {
            // 动作没有开始执行（如规则创建人已停用）：恢复原来的结果
            finishRetry(id, version, results, String.valueOf(ex.getMessage()));
            throw ex;
        }
        results.replaceAll(r -> retried.getOrDefault(r.index(), r));
        finishRetry(id, version, results, AutoEngine.firstError(results));
        return detail(id);
    }

    /** 写入本次重试的实际结果：只核对重试次数，超时后被恢复为失败、还没有再次重试的也以实际结果为准 */
    private void finishRetry(Long id, int version, List<AutoViews.ActionResult> results, String error) {
        logMapper.update(Wrappers.<EcomAutoLog>lambdaUpdate().set(EcomAutoLog::getActionsJson, AutoRuleCodec.json(results))
                .set(EcomAutoLog::getResult, AutoEngine.summarize(results)).set(EcomAutoLog::getErrorMsg, AutoText.cut(error, 500))
                .set(EcomAutoLog::getUpdateTime, LocalDateTime.now()).eq(EcomAutoLog::getId, id).eq(EcomAutoLog::getRetryCount, version));
    }

    /**
     * 重试中途中断（进程退出）的日志恢复为失败，注明动作可能已经执行，由人工核对后决定是否再重试；定时扫描前调用。
     * 恢复时再次核对仍是执行中、同一次重试且已超时：读取之后刚完成的不覆盖。首次执行中断的没有动作结果，仍停在执行中
     *
     * @return 恢复的条数
     */
    public int recoverInterruptedRetries() {
        LocalDateTime before = LocalDateTime.now().minusMinutes(RETRY_TIMEOUT_MINUTES);
        List<EcomAutoLog> list = logMapper.selectInterruptedRetries(before);
        int count = 0;
        for (EcomAutoLog l : list) {
            count += logMapper.recoverRetry(l.getId(), l.getRetryCount(), before, AutoEngine.summarize(actions(l.getActionsJson())),
                    AutoText.cut(Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.auto.retryInterrupted"), 500), LocalDateTime.now());
        }
        return count;
    }

    /** 失败的动作在规则中现在的位置，原动作不在了为 -1；没有标识的旧日志只有在规则之后没有保存过（动作也没有标识）时按位置对应 */
    private static int currentIndex(List<AutoRuleParts.Action> actions, AutoViews.ActionResult r) {
        for (int i = 0; i < actions.size(); i++) {
            AutoRuleParts.Action a = actions.get(i);
            boolean same = r.actionId() == null ? a.id() == null && i == r.index() : r.actionId().equals(a.id());
            if (same && a.type() == r.type()) {
                return i;
            }
        }
        return -1;
    }

    /** 近 N 天的统计：按结果计数、按天的执行与失败次数（没有记录的日期补 0）、规则数 */
    public AutoViews.LogStats stats(int days, Long ruleId) {
        LocalDate from = LocalDate.now().minusDays(Math.max(1, Math.min(days, 90)) - 1L);
        LocalDateTime since = from.atStartOfDay();
        Map<AutoResult, Long> results = new EnumMap<>(AutoResult.class);
        for (AutoResult r : AutoResult.values()) {
            results.put(r, 0L);
        }
        for (Map<String, Object> row : logMapper.countByResult(since, ruleId)) {
            results.put(AutoResult.valueOf(AutoRows.str(row, "result")), ((Number) row.get("cnt")).longValue());
        }
        Map<LocalDate, long[]> byDay = new HashMap<>();
        for (Map<String, Object> row : logMapper.countByDay(since, ruleId)) {
            byDay.put(AutoRows.date(row, "day"), new long[]{((Number) row.get("executed")).longValue(), ((Number) row.get("failed")).longValue()});
        }
        List<AutoViews.DayCount> list = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(LocalDate.now()); d = d.plusDays(1)) {
            long[] v = byDay.getOrDefault(d, new long[2]);
            list.add(new AutoViews.DayCount(d.toString(), v[0], v[1]));
        }
        long rules = ruleMapper.selectCount(null);
        long enabled = ruleMapper.selectCount(Wrappers.<EcomAutoRule>lambdaQuery().eq(EcomAutoRule::getStatus, EnableStatus.ENABLED));
        return new AutoViews.LogStats(results, list, rules, enabled);
    }

    /** 清理 N 天前的日志 */
    public int cleanup(int keepDays) {
        return logMapper.deleteBefore(LocalDate.now().minusDays(keepDays).atStartOfDay());
    }

    private EcomAutoLog require(Long id) {
        EcomAutoLog l = id == null ? null : logMapper.selectById(id);
        if (l == null) {
            throw new BizException("ecom.error.auto.logNotFound");
        }
        return l;
    }

    static List<AutoViews.ActionResult> actions(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        return HttpJson.MAPPER.readValue(json, new TypeReference<List<AutoViews.ActionResult>>() {
        });
    }
}
