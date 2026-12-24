package com.lemon.erp.modules.ecom.fba.inbound.service;

import com.lemon.erp.framework.job.JobHandler;
import com.lemon.erp.framework.job.JobParams;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * FBA 入库计划的异步操作：每分钟查询到期操作的结果并推进计划（按租户逐个执行）；页面打开时另外由页面定时刷新
 */
@Component
@RequiredArgsConstructor
public class FbaInboundPollJob implements JobHandler {

    private final FbaInboundFlowService flowService;

    @Override
    public String key() {
        return "ecom.fbaInboundPoll";
    }

    @Override
    public String name() {
        return "ecom.label.fbaIn.pollJob";
    }

    @Override
    public String defaultCron() {
        return "20 * * * * *";
    }

    @Override
    public String run(JobParams params) {
        return "查询入库计划 " + flowService.pollDue() + " 个"; // i18n-ignore 任务日志存库
    }
}
