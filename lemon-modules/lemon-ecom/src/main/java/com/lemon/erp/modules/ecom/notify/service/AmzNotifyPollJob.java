package com.lemon.erp.modules.ecom.notify.service;

import com.lemon.erp.framework.job.JobHandler;
import com.lemon.erp.framework.job.JobParams;
import com.lemon.erp.modules.ecom.notify.dto.NotifyViews;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 收取亚马逊通知：每分钟从各店铺的 SQS 队列收取并处理，队列取空即结束（参数 rounds 为每个队列最多收取的轮数，每轮 10 条）
 */
@Component
@RequiredArgsConstructor
public class AmzNotifyPollJob implements JobHandler {

    private final AmzNotificationService notificationService;

    @Override
    public String key() {
        return "ecom.amzNotifyPoll";
    }

    @Override
    public String name() {
        return "ecom.label.notify.pollJob";
    }

    @Override
    public String defaultCron() {
        return "20 * * * * *";
    }

    @Override
    public String defaultParams() {
        return "rounds=" + AmzNotificationService.DEFAULT_ROUNDS;
    }

    @Override
    public String run(JobParams params) {
        NotifyViews.PollResult r = notificationService.pollAll(params.getInt("rounds", AmzNotificationService.DEFAULT_ROUNDS));
        return "收取 " + r.received() + " 条，处理 " + r.done() + " 条，失败 " + r.failed() + " 条，推迟 " + r.waiting() + " 条"; // i18n-ignore 任务日志存库
    }
}
