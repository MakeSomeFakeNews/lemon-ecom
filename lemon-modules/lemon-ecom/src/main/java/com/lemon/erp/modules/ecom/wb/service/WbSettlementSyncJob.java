package com.lemon.erp.modules.ecom.wb.service;

import com.lemon.erp.framework.job.JobHandler;
import com.lemon.erp.framework.job.JobParams;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.wb.dto.WbViews;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Wildberries 每周销售报告拉取：每天检查有授权的店铺最近 days 天的报告，导入还没有的（失败的次日重试）
 */
@Component
@RequiredArgsConstructor
public class WbSettlementSyncJob implements JobHandler {

    /** 每个店铺一次最多导入的份数（平台每分钟只能取一份） */
    private static final int MAX = 10;

    private final WbSettlementService settlementService;

    @Override
    public String key() {
        return "ecom.wbSettlementSync";
    }

    @Override
    public String name() {
        return "ecom.label.wb.settlementJob";
    }

    @Override
    public String defaultCron() {
        return "0 40 6 * * *";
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
        for (EcomStore s : settlementService.stores()) {
            stores++;
            try {
                WbViews.PullResult r = settlementService.pull(s.getId(), days, MAX);
                processed += r.processed();
                if (r.failed() > 0) {
                    failed.append(s.getName()).append(": ").append(r.firstError()).append("; ");
                }
            } catch (RuntimeException e) {
                failed.append(s.getName()).append(": ").append(e.getMessage()).append("; ");
            }
        }
        return "店铺 " + stores + " 个，导入销售报告 " + processed + " 份" + (failed.isEmpty() ? "" : "，失败：" + failed); // i18n-ignore 任务日志存库
    }
}
