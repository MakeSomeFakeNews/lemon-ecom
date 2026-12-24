package com.lemon.erp.modules.ecom.notify.service;

import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.notify.model.AmzNotificationStatus;
import com.lemon.erp.modules.ecom.notify.model.AmzNotificationType;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/**
 * 亚马逊通知的处理器：同一批中同一店铺、同一类型的通知合并后一起处理（订单变化每个店铺只同步一次）。
 * 处理器抛出异常时这一组全部记为失败，之后自动重试，因此要能重复执行
 */
public interface AmzNotificationHandler {

    Set<AmzNotificationType> types();

    /** @return 与 messages 一一对应的处理结果 */
    List<Outcome> handle(EcomStore store, List<AmzMessage> messages);

    /**
     * 处理结果
     *
     * @param retryAt 状态为待处理时，下次处理的时间
     */
    record Outcome(AmzNotificationStatus status, String message, LocalDateTime retryAt) {

        public static Outcome done(String message) {
            return new Outcome(AmzNotificationStatus.DONE, message, null);
        }

        public static Outcome ignored(String message) {
            return new Outcome(AmzNotificationStatus.IGNORED, message, null);
        }

        public static Outcome failed(String message) {
            return new Outcome(AmzNotificationStatus.FAILED, message, null);
        }

        /** 推迟处理（限速），不计入失败次数 */
        public static Outcome later(LocalDateTime at, String message) {
            return new Outcome(AmzNotificationStatus.PENDING, message, at);
        }
    }
}
