package com.lemon.erp.modules.ecom.traffic.service;

import com.lemon.erp.framework.job.JobHandler;
import com.lemon.erp.framework.job.JobParams;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.fba.model.AmzReportType;
import com.lemon.erp.modules.ecom.fba.service.AmzReportService;
import com.lemon.erp.modules.ecom.fba.service.FbaSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * 流量与转化每日同步：给有授权、启用的亚马逊店铺补最近 days 天的销售与流量报告（到 delay 天前，每天一个任务），
 * 数据约有 2 天延迟且会回刷，因此每次重取几天；报告由轮询任务提交、下载
 */
@Component
@RequiredArgsConstructor
public class EcomTrafficSyncJob implements JobHandler {

    private final AmzReportService reportService;
    private final FbaSupport support;

    @Override
    public String key() {
        return "ecom.amzTrafficSync";
    }

    @Override
    public String name() {
        return "ecom.label.traffic.syncJob";
    }

    @Override
    public String defaultCron() {
        return "0 30 7 * * *";
    }

    @Override
    public String defaultParams() {
        return "days=5,delay=2";
    }

    @Override
    public String run(JobParams params) {
        LocalDate end = LocalDate.now().minusDays(Math.max(1, params.getInt("delay", EcomTrafficService.DELAY_DAYS)));
        LocalDate begin = end.minusDays(Math.max(1, params.getInt("days", 5)) - 1L);
        int stores = 0;
        int created = 0;
        StringBuilder failed = new StringBuilder();
        for (EcomStore s : support.syncableStores()) {
            stores++;
            try {
                created += reportService.createDaily(s.getId(), AmzReportType.SALES_TRAFFIC, begin, end).size();
            } catch (RuntimeException e) {
                failed.append(s.getName()).append(": ").append(e.getMessage()).append("; ");
            }
        }
        return "店铺 " + stores + " 个，创建流量报告任务 " + created + " 个" + (failed.isEmpty() ? "" : "，失败：" + failed); // i18n-ignore 任务日志存库
    }
}
