package com.lemon.erp.modules.ecom.transparency.service;

import com.lemon.erp.framework.job.JobHandler;
import com.lemon.erp.framework.job.JobParams;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 透明码余量预警：每天检查一次，低于预警数的发站内消息
 */
@Component
@RequiredArgsConstructor
public class TransparencyWarnJob implements JobHandler {

    private final TransparencyService transparencyService;

    @Override
    public String key() {
        return "ecom.transparencyWarn";
    }

    @Override
    public String name() {
        return "ecom.label.transparency.warnJob";
    }

    @Override
    public String defaultCron() {
        return "0 30 8 * * *";
    }

    @Override
    public String run(JobParams params) {
        return "余量不足 " + transparencyService.warnLow() + " 个 SKU"; // i18n-ignore 任务日志存库
    }
}
