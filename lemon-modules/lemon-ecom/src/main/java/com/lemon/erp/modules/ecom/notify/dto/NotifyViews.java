package com.lemon.erp.modules.ecom.notify.dto;

import com.lemon.erp.modules.ecom.notify.model.AmzNotificationType;

/**
 * 亚马逊消息通知的返回数据
 */
public final class NotifyViews {

    private NotifyViews() {
    }

    /**
     * 一种通知的订阅情况
     *
     * @param subscribed  已订阅
     * @param eventBridge 只投递到 EventBridge，需要在 AWS 中建规则转发到队列
     */
    public record SubscriptionView(AmzNotificationType type, boolean subscribed, boolean eventBridge, String subscriptionId, String destinationId) {
    }

    /** 一次收取的结果：收到的消息数、处理完成数、失败数、推迟数 */
    public record PollResult(int received, int done, int failed, int waiting) {

        public PollResult plus(PollResult o) {
            return new PollResult(received + o.received, done + o.done, failed + o.failed, waiting + o.waiting);
        }
    }
}
