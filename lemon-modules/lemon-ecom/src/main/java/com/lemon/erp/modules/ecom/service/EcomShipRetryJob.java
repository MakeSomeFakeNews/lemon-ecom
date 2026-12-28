package com.lemon.erp.modules.ecom.service;

import com.lemon.erp.framework.job.JobHandler;
import com.lemon.erp.framework.job.JobParams;
import com.lemon.erp.modules.ecom.entity.EcomShipRetry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 发货回传自动重试：每 5 分钟处理到时间的失败回传（退避与次数见 {@link EcomShipRetryService}）
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EcomShipRetryJob implements JobHandler {

    private static final int BATCH = 200;

    private final EcomShipRetryService retryService;
    private final EcomSyncService syncService;
    private final EcomPartialShipService partialShipService;

    @Override
    public String key() {
        return "ecom.shipRetry";
    }

    @Override
    public String name() {
        return "ecom.label.hub.shipRetryJob";
    }

    @Override
    public String defaultCron() {
        return "0 */5 * * * *";
    }

    @Override
    public String run(JobParams params) {
        int n = 0;
        for (EcomShipRetry r : retryService.due(BATCH)) {
            if (!retryService.claim(r)) {
                continue;
            }
            if (retryService.exhausted(r)) {
                retryService.giveUp(r, orderIds(r), r.getMessage());
                continue;
            }
            n++;
            EcomShipRetry claimed = retryService.get(r.getId());
            try {
                if (r.getPackageId() == 0) {
                    syncService.confirmShipment(r.getOrderId(), EcomSyncService.JOB, false);
                } else if (!partialShipService.retryJob(r.getOrderId() == 0 ? null : r.getOrderId(), r.getPackageId())) {
                    // 包裹已不需要回传（已回传、已取消）
                    retryService.remove(r);
                }
            } catch (RuntimeException e) {
                log.warn("Retrying shipment confirmation failed for order {} package {}", r.getOrderId(), r.getPackageId(), e);
                if (retryService.unresolved(claimed)) {
                    retryService.failed(r.getStoreId(), r.getOrderId() == 0 ? null : r.getOrderId(), r.getPackageId() == 0 ? null : r.getPackageId(),
                            orderIds(r), e, String.valueOf(e.getMessage()));
                }
                continue;
            }
            if (retryService.unresolved(claimed)) {
                // 没有提交到平台（授权已清空、平台不再支持等）：继续重试没有意义，提示人工处理
                retryService.giveUp(r, orderIds(r), EcomOrderLogService.text("ecom.text.hub.shipRetryNotSent"));
            }
        }
        return "重试 " + n + " 个发货回传"; // i18n-ignore 任务日志存库
    }

    /** 重试记录涉及的订单（合包一次提交的为包裹中的全部订单） */
    private List<Long> orderIds(EcomShipRetry r) {
        return r.getOrderId() != 0 ? List.of(r.getOrderId()) : partialShipService.orderIdsOf(r.getPackageId());
    }
}
