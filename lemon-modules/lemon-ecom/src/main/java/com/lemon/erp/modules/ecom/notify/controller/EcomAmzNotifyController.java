package com.lemon.erp.modules.ecom.notify.controller;

import com.lemon.erp.common.result.PageResult;
import com.lemon.erp.common.result.R;
import com.lemon.erp.framework.log.OperLog;
import com.lemon.erp.framework.log.OperType;
import com.lemon.erp.modules.ecom.notify.dto.NotifyRequests;
import com.lemon.erp.modules.ecom.notify.dto.NotifyViews;
import com.lemon.erp.modules.ecom.notify.entity.EcomAmzNotification;
import com.lemon.erp.modules.ecom.notify.entity.EcomAmzNotifyChannel;
import com.lemon.erp.modules.ecom.notify.model.AmzNotificationStatus;
import com.lemon.erp.modules.ecom.notify.model.AmzNotificationType;
import com.lemon.erp.modules.ecom.notify.service.AmzNotificationService;
import com.lemon.erp.modules.ecom.notify.service.AmzNotifyChannelService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * 亚马逊消息通知 /ecom/amz-notify：店铺的 SQS 队列、订阅、收到的通知
 */
@RestController
@RequestMapping("/ecom/amz-notify")
@RequiredArgsConstructor
public class EcomAmzNotifyController {

    private final AmzNotifyChannelService channelService;
    private final AmzNotificationService notificationService;

    // ---------------------------------------------------------------- 队列与订阅

    @GetMapping("/channels")
    @PreAuthorize("@ss.hasPerm('ecom:amzNotify:list')")
    public R<List<EcomAmzNotifyChannel>> channels() {
        return R.ok(channelService.list());
    }

    /** 新增 / 修改店铺的队列，访问密钥留空表示不修改 */
    @PostMapping("/channels")
    @PreAuthorize("@ss.hasPerm('ecom:amzNotify:edit')")
    @OperLog(title = "亚马逊通知队列", type = OperType.UPDATE) // i18n-ignore 操作日志标题存库
    public R<Long> save(@Valid @RequestBody NotifyRequests.ChannelSave req) {
        return R.ok(channelService.save(req));
    }

    @DeleteMapping("/channels/{id}")
    @PreAuthorize("@ss.hasPerm('ecom:amzNotify:edit')")
    @OperLog(title = "亚马逊通知队列", type = OperType.DELETE) // i18n-ignore 操作日志标题存库
    public R<Void> delete(@PathVariable Long id) {
        channelService.delete(id);
        return R.ok();
    }

    /** 测试队列连接，返回队列中大约的消息数 */
    @PostMapping("/channels/{id}/test")
    @PreAuthorize("@ss.hasPerm('ecom:amzNotify:edit')")
    public R<Integer> test(@PathVariable Long id) {
        return R.ok(channelService.test(id));
    }

    /** 立即收取并处理 */
    @PostMapping("/channels/{id}/poll")
    @PreAuthorize("@ss.hasPerm('ecom:amzNotify:process')")
    @OperLog(title = "收取亚马逊通知", type = OperType.OTHER) // i18n-ignore 操作日志标题存库
    public R<NotifyViews.PollResult> poll(@PathVariable Long id) {
        return R.ok(notificationService.poll(id));
    }

    @GetMapping("/channels/{id}/subscriptions")
    @PreAuthorize("@ss.hasPerm('ecom:amzNotify:list')")
    public R<List<NotifyViews.SubscriptionView>> subscriptions(@PathVariable Long id) {
        return R.ok(channelService.subscriptionViews(id));
    }

    @PostMapping("/channels/{id}/subscriptions/{type}")
    @PreAuthorize("@ss.hasPerm('ecom:amzNotify:edit')")
    @OperLog(title = "订阅亚马逊通知", type = OperType.INSERT) // i18n-ignore 操作日志标题存库
    public R<Void> subscribe(@PathVariable Long id, @PathVariable AmzNotificationType type) {
        channelService.subscribe(id, type);
        return R.ok();
    }

    @DeleteMapping("/channels/{id}/subscriptions/{type}")
    @PreAuthorize("@ss.hasPerm('ecom:amzNotify:edit')")
    @OperLog(title = "取消订阅亚马逊通知", type = OperType.DELETE) // i18n-ignore 操作日志标题存库
    public R<Void> unsubscribe(@PathVariable Long id, @PathVariable AmzNotificationType type) {
        channelService.unsubscribe(id, type);
        return R.ok();
    }

    /** 从亚马逊刷新订阅情况 */
    @PostMapping("/channels/{id}/subscriptions/refresh")
    @PreAuthorize("@ss.hasPerm('ecom:amzNotify:edit')")
    public R<Void> refresh(@PathVariable Long id) {
        channelService.refresh(id);
        return R.ok();
    }

    // ---------------------------------------------------------------- 通知日志

    @GetMapping("/logs")
    @PreAuthorize("@ss.hasPerm('ecom:amzNotify:list')")
    public R<PageResult<EcomAmzNotification>> logs(@RequestParam(defaultValue = "1") long current, @RequestParam(defaultValue = "10") long size,
                                                   Long storeId, String notificationType, AmzNotificationStatus status, String keyword,
                                                   @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate beginDate,
                                                   @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return R.ok(notificationService.page(current, size, storeId, notificationType, status, keyword, beginDate, endDate));
    }

    /** 通知详情，含报文 */
    @GetMapping("/logs/{id}")
    @PreAuthorize("@ss.hasPerm('ecom:amzNotify:list')")
    public R<EcomAmzNotification> log(@PathVariable Long id) {
        return R.ok(notificationService.get(id));
    }

    /** 重新处理失败、已忽略的通知 */
    @PostMapping("/logs/{ids}/retry")
    @PreAuthorize("@ss.hasPerm('ecom:amzNotify:process')")
    @OperLog(title = "重新处理亚马逊通知", type = OperType.OTHER) // i18n-ignore 操作日志标题存库
    public R<NotifyViews.PollResult> retry(@PathVariable List<Long> ids) {
        return R.ok(notificationService.retry(ids));
    }
}
