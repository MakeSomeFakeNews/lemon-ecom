package com.lemon.erp.modules.ecom.notify.service;

import com.lemon.erp.framework.job.JobHandler;
import com.lemon.erp.framework.job.JobParams;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 清理亚马逊通知日志：默认保留 30 天，至少 15 天（SQS 消息最长保留 14 天，去重记录要比它久）
 */
@Component
@RequiredArgsConstructor
public class AmzNotifyCleanJob implements JobHandler {

    private final AmzNotificationService notificationService;

    @Override
    public String key() {
        return "ecom.amzNotifyClean";
    }

    @Override
    public String name() {
        return "ecom.label.notify.cleanJob";
    }

    @Override
    public String defaultCron() {
        return "0 40 3 * * *";
    }

    @Override
    public String defaultParams() {
        return "days=30";
    }

    @Override
    public String run(JobParams params) {
        return "清理通知 " + notificationService.clean(params.getInt("days", 30)) + " 条"; // i18n-ignore 任务日志存库
    }
}
