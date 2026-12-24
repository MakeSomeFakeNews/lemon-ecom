package com.lemon.erp.modules.ecom.mcf.service;

import com.lemon.erp.framework.job.JobHandler;
import com.lemon.erp.framework.job.JobParams;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.stream.Collectors;

/**
 * 同步多渠道配送单：每 15 分钟查询处理中的配送单，亚马逊发货后取运单号、包裹发货并回传原平台
 */
@Component
@RequiredArgsConstructor
public class McfSyncJob implements JobHandler {

    private final McfService mcfService;

    @Override
    public String key() {
        return "ecom.mcfSync";
    }

    @Override
    public String name() {
        return "ecom.label.mcf.syncJob";
    }

    @Override
    public String defaultCron() {
        return "0 5/15 * * * *";
    }

    @Override
    public String run(JobParams params) {
        Map<String, String> r = mcfService.syncAll();
        String failures = r.entrySet().stream().filter(e -> !e.getValue().isEmpty()).limit(20).map(e -> e.getKey() + ": " + e.getValue())
                .collect(Collectors.joining("; "));
        return "同步配送单 " + r.size() + " 张" + (failures.isEmpty() ? "" : "，失败：" + failures); // i18n-ignore 任务日志存库
    }
}
