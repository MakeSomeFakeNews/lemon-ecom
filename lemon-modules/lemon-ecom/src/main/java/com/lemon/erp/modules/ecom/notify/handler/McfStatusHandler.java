package com.lemon.erp.modules.ecom.notify.handler;

import com.lemon.erp.common.i18n.Messages;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.mcf.service.McfService;
import com.lemon.erp.modules.ecom.notify.model.AmzNotificationType;
import com.lemon.erp.modules.ecom.notify.service.AmzMessage;
import com.lemon.erp.modules.ecom.notify.service.AmzNotificationHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 多渠道配送状态变化：立即同步对应的配送单（状态以接口查询的为准），不是本系统提交的忽略
 */
@Component
@RequiredArgsConstructor
public class McfStatusHandler implements AmzNotificationHandler {

    private final McfService mcfService;

    @Override
    public Set<AmzNotificationType> types() {
        return Set.of(AmzNotificationType.FULFILLMENT_ORDER_STATUS);
    }

    @Override
    public List<Outcome> handle(EcomStore store, List<AmzMessage> messages) {
        List<Outcome> out = new ArrayList<>();
        for (AmzMessage m : messages) {
            try {
                out.add(mcfService.syncBySellerOrderId(m.bizKey()) ? Outcome.done(Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.notify.mcfSynced"))
                        : Outcome.ignored(Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.notify.mcfUnknown")));
            } catch (RuntimeException e) {
                out.add(Outcome.failed(e.getMessage()));
            }
        }
        return out;
    }
}
