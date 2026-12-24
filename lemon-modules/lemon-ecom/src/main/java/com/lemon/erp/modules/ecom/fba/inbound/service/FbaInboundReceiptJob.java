package com.lemon.erp.modules.ecom.fba.inbound.service;

import com.lemon.erp.framework.job.JobHandler;
import com.lemon.erp.framework.job.JobParams;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * FBA 入库计划的货件状态与接收数量：每天同步一次还没有结束的货件（按租户逐个执行）
 */
@Component
@RequiredArgsConstructor
public class FbaInboundReceiptJob implements JobHandler {

    private final FbaInboundFlowService flowService;

    @Override
    public String key() {
        return "ecom.fbaInboundReceipt";
    }

    @Override
    public String name() {
        return "ecom.label.fbaIn.receiptJob";
    }

    @Override
    public String defaultCron() {
        return "0 40 5 * * *";
    }

    @Override
    public String run(JobParams params) {
        int[] n = flowService.syncAllReceipts();
        return "同步入库计划 " + n[0] + " 个，失败 " + n[1] + " 个"; // i18n-ignore 任务日志存库
    }
}
