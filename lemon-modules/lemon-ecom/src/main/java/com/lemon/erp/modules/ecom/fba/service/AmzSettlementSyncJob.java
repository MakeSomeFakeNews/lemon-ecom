package com.lemon.erp.modules.ecom.fba.service;

import com.lemon.erp.framework.job.JobHandler;
import com.lemon.erp.framework.job.JobParams;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 亚马逊结算报告每日拉取：给有授权、启用的亚马逊店铺列出最近 days 天生成的结算报告，下载还没导入的（失败的重试）
 */
@Component
@RequiredArgsConstructor
public class AmzSettlementSyncJob implements JobHandler {

    private final AmzSettlementService settlementService;
    private final FbaSupport support;

    @Override
    public String key() {
        return "ecom.amzSettlementSync";
    }

    @Override
    public String name() {
        return "ecom.label.traffic.settlementJob";
    }

    @Override
    public String defaultCron() {
        return "0 10 6 * * *";
    }

    @Override
    public String defaultParams() {
        return "days=30";
    }

    @Override
    public String run(JobParams params) {
        int days = params.getInt("days", 30);
        int stores = 0;
        int processed = 0;
        StringBuilder failed = new StringBuilder();
        for (EcomStore s : support.syncableStores()) {
            stores++;
            try {
                AmzReportService.PullResult r = settlementService.pull(s.getId(), days);
                processed += r.processed();
                if (r.failed() > 0) {
                    failed.append(s.getName()).append(": ").append(r.firstError()).append("; ");
                }
            } catch (RuntimeException e) {
                failed.append(s.getName()).append(": ").append(e.getMessage()).append("; ");
            }
        }
        return "店铺 " + stores + " 个，处理结算报告 " + processed + " 份" + (failed.isEmpty() ? "" : "，失败：" + failed); // i18n-ignore 任务日志存库
    }
}
