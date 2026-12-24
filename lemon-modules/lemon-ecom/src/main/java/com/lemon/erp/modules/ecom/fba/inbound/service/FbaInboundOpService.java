package com.lemon.erp.modules.ecom.fba.inbound.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.framework.data.Queries;
import com.lemon.erp.modules.ecom.connector.ConnectorHttpException;
import com.lemon.erp.modules.ecom.connector.HttpJson;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.Problem;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlan;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlanOp;
import com.lemon.erp.modules.ecom.fba.inbound.mapper.EcomFbaPlanMapper;
import com.lemon.erp.modules.ecom.fba.inbound.mapper.EcomFbaPlanOpMapper;
import com.lemon.erp.modules.ecom.fba.inbound.model.FbaPlanOpStatus;
import com.lemon.erp.modules.ecom.fba.inbound.model.FbaPlanOpType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * 提交到亚马逊的异步操作的登记与结束：
 * <ol>
 *   <li>先在事务中锁定计划、检查状态并登记操作（计划记下正在执行的批次，重复点击、多人同时操作时只有一个能提交），再调接口；</li>
 *   <li>接口返回 operationId 后等待查询结果；接口明确拒绝（4xx）记为失败，网络中断、5xx 时亚马逊可能已经受理，记为结果未知；</li>
 *   <li>结束时在一个事务中更新操作状态、更新计划、释放批次；同一操作只会结束一次（按状态条件更新）</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
class FbaInboundOpService {

    /** 提交中超过该时间视为进程中断 */
    private static final int SUBMIT_TIMEOUT_MINUTES = 10;
    private static final int MAX_TEXT = 2000;
    private static final Set<FbaPlanOpStatus> OPEN = EnumSet.of(FbaPlanOpStatus.SUBMITTING, FbaPlanOpStatus.IN_PROGRESS);

    private final EcomFbaPlanMapper planMapper;
    private final EcomFbaPlanOpMapper opMapper;
    private final FbaInboundPlanService planService;
    private final TransactionTemplate transactionTemplate;

    /**
     * 一次接口调用
     *
     * @param shipmentId 按货件的操作，其他为空
     * @param params     成功后更新计划需要的参数
     * @param remote     调用接口，返回 operationId
     */
    record Call(String shipmentId, Map<String, String> params, Supplier<String> remote) {
    }

    /** 登记并提交一批操作；全部提交失败时抛出第一个错误，部分失败时其余操作继续（失败的在操作记录中显示） */
    void submit(Long planId, FbaPlanOpType type, List<Call> calls) {
        List<EcomFbaPlanOp> ops = transactionTemplate.execute(st -> begin(planId, type, calls));
        RuntimeException first = null;
        int submitted = 0;
        for (int i = 0; i < calls.size(); i++) {
            EcomFbaPlanOp op = ops.get(i);
            try {
                String operationId = calls.get(i).remote().get();
                opMapper.update(Wrappers.<EcomFbaPlanOp>lambdaUpdate().set(EcomFbaPlanOp::getOperationId, operationId)
                        .set(EcomFbaPlanOp::getStatus, FbaPlanOpStatus.IN_PROGRESS).set(EcomFbaPlanOp::getNextPollTime, LocalDateTime.now())
                        .eq(EcomFbaPlanOp::getId, op.getId()).eq(EcomFbaPlanOp::getStatus, FbaPlanOpStatus.SUBMITTING));
                submitted++;
            } catch (RuntimeException e) {
                log.warn("fba inbound plan {} {} failed: {}", planId, type, e.getMessage());
                finish(op, rejected(e) ? FbaPlanOpStatus.FAILED : FbaPlanOpStatus.UNKNOWN, List.of(new Problem(null, e.getMessage(), null, null)), null);
                first = first == null ? e : first;
            }
        }
        if (submitted == 0 && first != null) {
            throw first;
        }
    }

    /** 接口是否明确拒绝：4xx（含限流）没有执行；其他错误（网络中断、5xx、返回内容异常）不能确定 */
    private static boolean rejected(RuntimeException e) {
        return e instanceof ConnectorHttpException h && h.statusCode() >= 400 && h.statusCode() < 500;
    }

    private List<EcomFbaPlanOp> begin(Long planId, FbaPlanOpType type, List<Call> calls) {
        EcomFbaPlan p = planService.lock(planId);
        if (p.getRunningBatch() != null) {
            throw new BizException("ecom.error.fbaIn.opRunning", p.getPlanNo());
        }
        if (!type.allowedFrom(p.getStatus())) {
            throw new BizException("ecom.error.fbaIn.statusNotAllow", p.getPlanNo());
        }
        List<EcomFbaPlanOp> ops = new ArrayList<>();
        Long batch = null;
        for (Call c : calls) {
            EcomFbaPlanOp op = new EcomFbaPlanOp();
            op.setPlanId(planId);
            op.setBatchId(batch);
            op.setOpType(type);
            op.setShipmentId(c.shipmentId());
            op.setStatus(FbaPlanOpStatus.SUBMITTING);
            op.setParams(HttpJson.MAPPER.writeValueAsString(c.params()));
            op.setNextPollTime(LocalDateTime.now().plusMinutes(SUBMIT_TIMEOUT_MINUTES));
            opMapper.insert(op);
            if (batch == null) {
                batch = op.getId();
            }
            ops.add(op);
        }
        opMapper.update(Wrappers.<EcomFbaPlanOp>lambdaUpdate().set(EcomFbaPlanOp::getBatchId, batch).eq(EcomFbaPlanOp::getId, batch));
        planMapper.update(Wrappers.<EcomFbaPlan>lambdaUpdate().set(EcomFbaPlan::getRunningBatch, batch).eq(EcomFbaPlan::getId, planId));
        return ops;
    }

    /** 还没有结束的操作 */
    List<EcomFbaPlanOp> open(Long planId) {
        return opMapper.selectList(Wrappers.<EcomFbaPlanOp>lambdaQuery().eq(EcomFbaPlanOp::getPlanId, planId).in(EcomFbaPlanOp::getStatus, OPEN)
                .orderByAsc(EcomFbaPlanOp::getId));
    }

    /** 最近一次操作，没有时为 null */
    EcomFbaPlanOp last(Long planId) {
        return Queries.first(opMapper, Wrappers.<EcomFbaPlanOp>lambdaQuery().eq(EcomFbaPlanOp::getPlanId, planId).orderByDesc(EcomFbaPlanOp::getId));
    }

    /**
     * 结束操作：更新状态与问题，执行 effect（更新计划），同一批全部结束后释放计划；已被其他线程结束时不做任何事
     */
    void finish(EcomFbaPlanOp op, FbaPlanOpStatus status, List<Problem> problems, Runnable effect) {
        transactionTemplate.executeWithoutResult(st -> {
            planMapper.selectForUpdate(op.getPlanId());
            boolean changed = opMapper.update(Wrappers.<EcomFbaPlanOp>lambdaUpdate().set(EcomFbaPlanOp::getStatus, status)
                    .set(EcomFbaPlanOp::getProblems, json(problems)).set(EcomFbaPlanOp::getNextPollTime, null)
                    .set(EcomFbaPlanOp::getFinishTime, LocalDateTime.now())
                    .eq(EcomFbaPlanOp::getId, op.getId()).in(EcomFbaPlanOp::getStatus, OPEN)) > 0;
            if (!changed) {
                return;
            }
            if (effect != null) {
                effect.run();
            }
            Long batch = op.getBatchId() == null ? op.getId() : op.getBatchId();
            if (!opMapper.exists(Wrappers.<EcomFbaPlanOp>lambdaQuery().eq(EcomFbaPlanOp::getPlanId, op.getPlanId())
                    .eq(EcomFbaPlanOp::getBatchId, batch).in(EcomFbaPlanOp::getStatus, OPEN))) {
                planMapper.update(Wrappers.<EcomFbaPlan>lambdaUpdate().set(EcomFbaPlan::getRunningBatch, null).eq(EcomFbaPlan::getId, op.getPlanId())
                        .eq(EcomFbaPlan::getRunningBatch, batch));
            }
        });
    }

    /** 还没有结果：下次查询的时间按已等待的时间拉长（1 分钟内每次都查，之后最长 10 分钟），problem 为本次查询的错误（可空） */
    void postpone(EcomFbaPlanOp op, String problem) {
        long waited = java.time.Duration.between(op.getCreateTime(), LocalDateTime.now()).toMinutes();
        opMapper.update(Wrappers.<EcomFbaPlanOp>lambdaUpdate().set(EcomFbaPlanOp::getNextPollTime, LocalDateTime.now().plusMinutes(Math.min(10, waited / 5)))
                .set(problem != null, EcomFbaPlanOp::getProblems, json(List.of(new Problem(null, problem == null ? null : cut(problem), null, null))))
                .eq(EcomFbaPlanOp::getId, op.getId()).in(EcomFbaPlanOp::getStatus, OPEN));
    }

    /** 核对清楚后把结果未知的操作改为确定的结果 */
    void settleUnknown(Long planId, FbaPlanOpStatus status) {
        opMapper.update(Wrappers.<EcomFbaPlanOp>lambdaUpdate().set(EcomFbaPlanOp::getStatus, status).eq(EcomFbaPlanOp::getPlanId, planId)
                .eq(EcomFbaPlanOp::getStatus, FbaPlanOpStatus.UNKNOWN));
    }

    private static String json(List<Problem> problems) {
        if (problems == null || problems.isEmpty()) {
            return null;
        }
        return HttpJson.MAPPER.writeValueAsString(problems.stream().map(p -> new Problem(p.code(), cut(p.message()), cut(p.details()), p.severity())).toList());
    }

    private static String cut(String s) {
        return s == null || s.length() <= MAX_TEXT ? s : s.substring(0, MAX_TEXT);
    }
}
