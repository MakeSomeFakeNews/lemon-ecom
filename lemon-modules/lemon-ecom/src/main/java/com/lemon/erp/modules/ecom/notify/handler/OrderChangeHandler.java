package com.lemon.erp.modules.ecom.notify.handler;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lemon.erp.common.i18n.Messages;
import com.lemon.erp.framework.data.Queries;
import com.lemon.erp.modules.ecom.dto.SyncResult;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.entity.EcomSyncLog;
import com.lemon.erp.modules.ecom.mapper.EcomSyncLogMapper;
import com.lemon.erp.modules.ecom.model.SyncType;
import com.lemon.erp.modules.ecom.notify.model.AmzNotificationType;
import com.lemon.erp.modules.ecom.notify.service.AmzMessage;
import com.lemon.erp.modules.ecom.notify.service.AmzNotificationHandler;
import com.lemon.erp.modules.ecom.service.EcomSyncService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 订单变化：同一店铺的一批通知只触发一次增量同步。searchOrders 限速约每 3 分钟 1 次，距离上一次同步不到 {@value #MIN_INTERVAL_MINUTES} 分钟时推迟，
 * 通知发生之后已经同步过的不再同步
 */
@Component
@RequiredArgsConstructor
public class OrderChangeHandler implements AmzNotificationHandler {

    private static final int MIN_INTERVAL_MINUTES = 3;
    /** 通知发出后订单接口可能稍晚才能查到变化，之后这么久的同步才算覆盖 */
    private static final int SETTLE_MINUTES = 2;

    private final EcomSyncService syncService;
    private final EcomSyncLogMapper syncLogMapper;

    @Override
    public Set<AmzNotificationType> types() {
        return Set.of(AmzNotificationType.ORDER_CHANGE);
    }

    @Override
    public List<Outcome> handle(EcomStore store, List<AmzMessage> messages) {
        if (Integer.valueOf(0).equals(store.getOrderSync())) {
            Outcome off = Outcome.ignored(Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.notify.orderSyncOff"));
            return messages.stream().map(m -> off).toList();
        }
        List<Outcome> out = new ArrayList<>();
        Outcome rest = null;
        for (AmzMessage m : messages) {
            if (covered(store, m)) {
                out.add(Outcome.done(Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.notify.alreadySynced")));
                continue;
            }
            if (rest == null) {
                rest = sync(store);
            }
            out.add(rest);
        }
        return out;
    }

    private static boolean covered(EcomStore store, AmzMessage m) {
        return m.eventTime() != null && store.getLastSyncTime() != null && store.getLastSyncTime().isAfter(m.eventTime().plusMinutes(SETTLE_MINUTES));
    }

    private Outcome sync(EcomStore store) {
        EcomSyncLog last = Queries.first(syncLogMapper, Wrappers.<EcomSyncLog>lambdaQuery().eq(EcomSyncLog::getStoreId, store.getId())
                .eq(EcomSyncLog::getSyncType, SyncType.ORDERS).orderByDesc(EcomSyncLog::getId));
        LocalDateTime next = last == null || last.getStartTime() == null ? null : last.getStartTime().plusMinutes(MIN_INTERVAL_MINUTES);
        if (next != null && next.isAfter(LocalDateTime.now())) {
            return Outcome.later(next, Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.notify.syncLater"));
        }
        SyncResult r = syncService.sync(store.getId(), null);
        // 取到了订单、个别没有写入的由订单同步自己重试
        if (r.message() != null && r.fetched() == 0) {
            return Outcome.failed(r.message());
        }
        return Outcome.done(Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.notify.synced", r.fetched(), r.created(), r.updated()));
    }
}
