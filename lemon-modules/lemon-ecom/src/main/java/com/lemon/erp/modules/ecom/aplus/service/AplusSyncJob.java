package com.lemon.erp.modules.ecom.aplus.service;

import com.lemon.erp.framework.job.JobHandler;
import com.lemon.erp.framework.job.JobParams;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 同步 A+ 页面的审核结果：每小时更新有审核中页面的店铺（官方建议的最短间隔）
 */
@Component
@RequiredArgsConstructor
public class AplusSyncJob implements JobHandler {

    private final AplusService aplusService;

    @Override
    public String key() {
        return "ecom.aplusSync";
    }

    @Override
    public String name() {
        return "ecom.label.aplus.syncJob";
    }

    @Override
    public String defaultCron() {
        return "0 25 * * * *";
    }

    @Override
    public String run(JobParams params) {
        return aplusService.syncSubmitted();
    }
}
