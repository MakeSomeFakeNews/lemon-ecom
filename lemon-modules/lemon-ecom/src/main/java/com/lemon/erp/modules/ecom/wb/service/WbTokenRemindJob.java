package com.lemon.erp.modules.ecom.wb.service;

import com.lemon.erp.framework.job.JobHandler;
import com.lemon.erp.framework.job.JobParams;
import com.lemon.erp.framework.message.MessageCategory;
import com.lemon.erp.framework.message.MessageSender;
import com.lemon.erp.modules.ecom.connector.WbToken;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.service.EcomStoreService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.stream.IntStream;

/**
 * Wildberries 令牌到期提醒：令牌 180 天有效、不能续期，到期前 14、7、3、1 天和到期后给店铺负责人发站内消息
 * （没有负责人时发给有店铺编辑权限的用户），每个时间点只发一次
 */
@Component
@RequiredArgsConstructor
public class WbTokenRemindJob implements JobHandler {

    private static final int[] DAYS = {0, 1, 3, 7, 14};
    private static final String STORE_PERM = "ecom:store:edit";

    private final WbSettlementService settlementService;
    private final EcomStoreService storeService;
    private final MessageSender messageSender;

    @Override
    public String key() {
        return "ecom.wbTokenRemind";
    }

    @Override
    public String name() {
        return "ecom.label.wb.tokenRemindJob";
    }

    @Override
    public String defaultCron() {
        return "0 0 9 * * *";
    }

    @Override
    public String run(JobParams params) {
        int sent = 0;
        for (EcomStore store : settlementService.stores()) {
            WbToken token = WbToken.parse(storeService.credentials(store).get("apiToken"));
            if (token != null && token.expireTime() != null && remind(store, token.expireTime())) {
                sent++;
            }
        }
        return "提醒 " + sent + " 个店铺"; // i18n-ignore 任务日志存库
    }

    private boolean remind(EcomStore store, LocalDateTime expire) {
        LocalDate day = expire.toLocalDate();
        long left = expire.isAfter(LocalDateTime.now()) ? Math.max(1, ChronoUnit.DAYS.between(LocalDate.now(), day)) : 0;
        int milestone = IntStream.of(DAYS).filter(d -> left <= d).findFirst().orElse(-1);
        if (milestone < 0) {
            return false;
        }
        String title = "野莓令牌" + (left == 0 ? "已过期：" : "即将到期：") + store.getName(); // i18n-ignore 站内消息存库
        String body = "到期时间 " + day + "，请在野莓后台「设置 → API 集成」重新创建令牌并更新店铺授权，否则订单、库存、结算无法同步"; // i18n-ignore 站内消息存库
        MessageSender.Message message = MessageSender.Message.of(MessageCategory.ALERT, title, body, "/ecom/store")
                .dedup("ecom-wb-token:" + store.getId() + ":" + day + ":" + milestone);
        if (store.getOwnerId() != null) {
            messageSender.send(List.of(store.getOwnerId()), message);
        } else {
            messageSender.sendToPermission(STORE_PERM, message);
        }
        return true;
    }
}
