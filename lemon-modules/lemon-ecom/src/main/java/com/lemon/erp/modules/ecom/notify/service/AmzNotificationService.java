package com.lemon.erp.modules.ecom.notify.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lemon.erp.common.enums.EnableStatus;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.i18n.Messages;
import com.lemon.erp.common.result.PageResult;
import com.lemon.erp.framework.data.Queries;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.notify.dto.NotifyViews.PollResult;
import com.lemon.erp.modules.ecom.notify.entity.EcomAmzNotification;
import com.lemon.erp.modules.ecom.notify.entity.EcomAmzNotifyChannel;
import com.lemon.erp.modules.ecom.notify.mapper.EcomAmzNotificationMapper;
import com.lemon.erp.modules.ecom.notify.mapper.EcomAmzNotifyChannelMapper;
import com.lemon.erp.modules.ecom.notify.model.AmzNotificationStatus;
import com.lemon.erp.modules.ecom.notify.model.AmzNotificationType;
import com.lemon.erp.modules.ecom.notify.service.AmzNotificationHandler.Outcome;
import com.lemon.erp.modules.ecom.notify.sqs.SqsClient;
import com.lemon.erp.modules.ecom.oper.scope.EcomStoreScope;
import com.lemon.erp.modules.ecom.service.EcomStoreService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 亚马逊通知的收取与处理：
 * <ol>
 *   <li>收取：从队列取消息（等待时间很短，不长期占用任务线程），按通知 ID 去重写入 ecom_amz_notification；</li>
 *   <li>处理：取到期的通知，按店铺 + 类型合并后交给 {@link AmzNotificationHandler}；同一对象的状态类通知只处理最新的一条；
 *       失败的隔 2、4、8、16 分钟重试，{@value #MAX_ATTEMPTS} 次后不再自动处理，可在页面上重新处理；</li>
 *   <li>删除：处理完成（或不再自动处理）的才从队列删除；还没处理完的过了可见性超时会再次收到，按通知 ID 识别，不会重复处理。</li>
 * </ol>
 * 多个店铺填写同一个队列时只收取一次，按通知中的卖家 ID、站点分到店铺
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AmzNotificationService {

    static final int MAX_ATTEMPTS = 5;
    /** 一次收取的最多轮数（每轮最多 10 条） */
    static final int DEFAULT_ROUNDS = 20;
    private static final int WAIT_SECONDS = 1;
    private static final int VISIBILITY_SECONDS = 300;
    private static final int PROCESS_LIMIT = 500;
    /** 正在处理的通知在这段时间内不会被另一个线程取走 */
    private static final int CLAIM_MINUTES = 10;
    private static final int MESSAGE_MAX = 500;
    private static final Set<AmzNotificationStatus> UNFINISHED = EnumSet.of(AmzNotificationStatus.PENDING, AmzNotificationStatus.FAILED);

    private final EcomAmzNotificationMapper notificationMapper;
    private final EcomAmzNotifyChannelMapper channelMapper;
    private final AmzNotifyChannelService channelService;
    private final AmzStoreLocator storeLocator;
    private final EcomStoreService storeService;
    private final ObjectProvider<AmzNotificationHandler> handlers;

    // ---------------------------------------------------------------- 查询

    public PageResult<EcomAmzNotification> page(long current, long size, Long storeId, String type, AmzNotificationStatus status, String keyword,
                                                LocalDate from, LocalDate to) {
        Page<EcomAmzNotification> page = Page.of(current, size);
        notificationMapper.selectPageList(page, storeId, type, status, StringUtils.hasText(keyword) ? keyword.trim() : null,
                from == null ? null : from.atStartOfDay(), to == null ? null : to.plusDays(1).atStartOfDay());
        return PageResult.of(page);
    }

    public EcomAmzNotification get(Long id) {
        return EcomStoreScope.require(() -> notificationMapper.selectById(id), "ecom.error.notify.notificationNotFound");
    }

    // ---------------------------------------------------------------- 收取

    /** 收取全部启用的队列并处理（定时任务），单个队列失败记在队列上，不影响其他 */
    public PollResult pollAll(int rounds) {
        List<EcomAmzNotifyChannel> channels = channelMapper.selectList(Wrappers.<EcomAmzNotifyChannel>lambdaQuery()
                .eq(EcomAmzNotifyChannel::getStatus, EnableStatus.ENABLED).orderByAsc(EcomAmzNotifyChannel::getId));
        PollResult total = new PollResult(0, 0, 0, 0);
        Set<String> polled = new HashSet<>();
        for (EcomAmzNotifyChannel c : channels) {
            if (!polled.add(c.getQueueArn())) {
                continue;
            }
            try {
                total = total.plus(pollChannel(c, rounds));
            } catch (RuntimeException e) {
                log.warn("Receiving Amazon notifications of store {} failed: {}", c.getStoreId(), e.getMessage());
            }
        }
        // 没有新消息时也要处理推迟、重试的通知
        return total.plus(processDue());
    }

    /** 手工收取一个队列并处理 */
    public PollResult poll(Long channelId) {
        EcomAmzNotifyChannel c = channelService.get(channelId);
        if (c.getStatus() != EnableStatus.ENABLED) {
            throw new BizException("ecom.error.notify.channelDisabled");
        }
        // 队列中可能有同一账号其他店铺的通知，不受操作人的店铺范围限制
        return EcomStoreScope.unrestricted(() -> pollChannel(c, DEFAULT_ROUNDS));
    }

    private PollResult pollChannel(EcomAmzNotifyChannel c, int rounds) {
        // 通知 ID → 消息句柄
        Map<String, List<String>> handles = new LinkedHashMap<>();
        int received = 0;
        PollResult result;
        try {
            SqsClient sqs = channelService.sqs(c);
            List<AmzStoreLocator.Located> stores = storeLocator.stores();
            for (int i = 0; i < Math.max(1, rounds); i++) {
                List<SqsClient.Message> messages = sqs.receive(WAIT_SECONDS, VISIBILITY_SECONDS);
                if (messages.isEmpty()) {
                    break;
                }
                received += messages.size();
                for (SqsClient.Message m : messages) {
                    handles.computeIfAbsent(save(c, m, stores), k -> new ArrayList<>()).add(m.receiptHandle());
                }
            }
            result = processDue();
            deleteFinished(sqs, handles);
        } catch (RuntimeException e) {
            markPolled(c.getId(), received, e.getMessage());
            throw e;
        }
        markPolled(c.getId(), received, null);
        return new PollResult(received, result.done(), result.failed(), result.waiting());
    }

    private void markPolled(Long id, int received, String error) {
        channelMapper.update(Wrappers.<EcomAmzNotifyChannel>lambdaUpdate().set(EcomAmzNotifyChannel::getLastPollTime, LocalDateTime.now())
                .set(EcomAmzNotifyChannel::getLastReceived, received).set(EcomAmzNotifyChannel::getLastError, cut(error)).eq(EcomAmzNotifyChannel::getId, id));
    }

    /** 写入一条通知（已有的不再写入），返回通知 ID；不是亚马逊通知的按消息 ID 记为已忽略，避免反复收到 */
    private String save(EcomAmzNotifyChannel c, SqsClient.Message m, List<AmzStoreLocator.Located> stores) {
        AmzMessage msg = AmzMessage.parse(m.body());
        String id = msg == null ? "sqs:" + m.messageId() : msg.notificationId();
        if (notificationMapper.exists(Wrappers.<EcomAmzNotification>lambdaQuery().eq(EcomAmzNotification::getNotificationId, id))) {
            return id;
        }
        EcomAmzNotification n = new EcomAmzNotification();
        n.setChannelId(c.getId());
        n.setNotificationId(id);
        n.setPayload(m.body() == null ? "" : m.body());
        n.setAttempts(0);
        n.setStatus(AmzNotificationStatus.IGNORED);
        if (msg == null) {
            n.setNotificationType("UNKNOWN");
            n.setMessage(text("ecom.text.notify.badMessage"));
        } else {
            n.setNotificationType(msg.typeName());
            n.setSellerId(msg.sellerId());
            n.setMarketplaceId(msg.marketplaceId());
            n.setBizKey(msg.bizKey());
            n.setEventTime(msg.eventTime());
            EcomStore store = AmzStoreLocator.find(stores, msg.sellerId(), msg.marketplaceId(), c.getStoreId());
            n.setStoreId(store == null ? null : store.getId());
            if (msg.type() == null) {
                n.setMessage(text("ecom.text.notify.typeUnsupported"));
            } else if (store == null) {
                n.setMessage(text("ecom.text.notify.noStore"));
            } else {
                n.setStatus(AmzNotificationStatus.PENDING);
                // 数据库按秒取整（可能进位），往前 1 秒保证本次就能处理
                n.setNextTime(LocalDateTime.now().minusSeconds(1));
            }
        }
        if (n.getStatus() == AmzNotificationStatus.IGNORED) {
            n.setProcessTime(LocalDateTime.now());
        }
        try {
            notificationMapper.insert(n);
        } catch (DuplicateKeyException e) {
            // 另一个线程已写入同一条通知
            log.debug("Amazon notification {} already saved", id);
        }
        return id;
    }

    private void deleteFinished(SqsClient sqs, Map<String, List<String>> handles) {
        if (handles.isEmpty()) {
            return;
        }
        List<String> done = notificationMapper.selectList(Wrappers.<EcomAmzNotification>lambdaQuery()
                        .select(EcomAmzNotification::getNotificationId, EcomAmzNotification::getStatus, EcomAmzNotification::getNextTime)
                        .in(EcomAmzNotification::getNotificationId, handles.keySet())).stream()
                .filter(n -> !UNFINISHED.contains(n.getStatus()) || n.getNextTime() == null)
                .flatMap(n -> handles.get(n.getNotificationId()).stream()).toList();
        if (!done.isEmpty()) {
            sqs.delete(done);
        }
    }

    // ---------------------------------------------------------------- 处理

    /** 处理到期的通知 */
    PollResult processDue() {
        LocalDateTime now = LocalDateTime.now();
        List<EcomAmzNotification> due = Queries.limit(notificationMapper, Wrappers.<EcomAmzNotification>lambdaQuery()
                .in(EcomAmzNotification::getStatus, UNFINISHED).le(EcomAmzNotification::getNextTime, now)
                .orderByAsc(EcomAmzNotification::getId), PROCESS_LIMIT);
        return process(due.stream().filter(n -> claim(n, now)).toList());
    }

    /** 占用：推后下次处理时间，更新到的线程负责处理；线程中断时到期后由下一次任务继续 */
    private boolean claim(EcomAmzNotification n, LocalDateTime now) {
        return notificationMapper.update(Wrappers.<EcomAmzNotification>lambdaUpdate().set(EcomAmzNotification::getNextTime, now.plusMinutes(CLAIM_MINUTES))
                .eq(EcomAmzNotification::getId, n.getId()).in(EcomAmzNotification::getStatus, UNFINISHED).le(EcomAmzNotification::getNextTime, now)) > 0;
    }

    private record GroupKey(Long storeId, AmzNotificationType type) {
    }

    private PollResult process(List<EcomAmzNotification> rows) {
        Map<GroupKey, List<EcomAmzNotification>> groups = new LinkedHashMap<>();
        for (EcomAmzNotification n : rows) {
            groups.computeIfAbsent(new GroupKey(n.getStoreId(), AmzNotificationType.of(n.getNotificationType())), k -> new ArrayList<>()).add(n);
        }
        int[] counts = new int[3];
        groups.forEach((key, list) -> {
            for (Map.Entry<EcomAmzNotification, Outcome> e : handleGroup(key, list).entrySet()) {
                AmzNotificationStatus st = finish(e.getKey(), e.getValue());
                counts[st == AmzNotificationStatus.FAILED ? 1 : st == AmzNotificationStatus.PENDING ? 2 : 0]++;
            }
        });
        return new PollResult(0, counts[0], counts[1], counts[2]);
    }

    private Map<EcomAmzNotification, Outcome> handleGroup(GroupKey key, List<EcomAmzNotification> list) {
        Map<EcomAmzNotification, Outcome> out = new java.util.IdentityHashMap<>();
        List<EcomAmzNotification> todo = key.type() != null && key.type().isLatestOnly() ? latest(key, list, out) : list;
        if (todo.isEmpty()) {
            return out;
        }
        try {
            AmzNotificationHandler handler = handlers.orderedStream().filter(h -> h.types().contains(key.type())).findFirst().orElse(null);
            if (handler == null || key.storeId() == null) {
                todo.forEach(n -> out.put(n, Outcome.ignored(text("ecom.text.notify.typeUnsupported"))));
                return out;
            }
            EcomStore store = storeService.get(key.storeId());
            List<Outcome> results = handler.handle(store, todo.stream().map(n -> AmzMessage.parse(n.getPayload())).toList());
            for (int i = 0; i < todo.size(); i++) {
                out.put(todo.get(i), results.get(i));
            }
        } catch (RuntimeException e) {
            if (!(e instanceof BizException)) {
                log.warn("Handling Amazon notifications {} of store {} failed", key.type(), key.storeId(), e);
            }
            String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            todo.forEach(n -> out.put(n, Outcome.failed(msg)));
        }
        return out;
    }

    /** 同一对象只保留最新的一条；比已处理过的还旧的（队列不保证顺序）也不处理 */
    private List<EcomAmzNotification> latest(GroupKey key, List<EcomAmzNotification> list, Map<EcomAmzNotification, Outcome> out) {
        Map<String, EcomAmzNotification> byKey = new HashMap<>();
        Outcome superseded = Outcome.ignored(text("ecom.text.notify.superseded"));
        Comparator<EcomAmzNotification> order = Comparator.comparing(EcomAmzNotification::getEventTime, Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(EcomAmzNotification::getId);
        for (EcomAmzNotification n : list.stream().sorted(order).toList()) {
            EcomAmzNotification older = byKey.put(String.valueOf(n.getBizKey()), n);
            if (older != null) {
                out.put(older, superseded);
            }
        }
        List<EcomAmzNotification> todo = new ArrayList<>();
        for (EcomAmzNotification n : byKey.values()) {
            boolean newer = n.getEventTime() != null && n.getBizKey() != null && notificationMapper.exists(Wrappers.<EcomAmzNotification>lambdaQuery()
                    .eq(EcomAmzNotification::getStoreId, key.storeId()).eq(EcomAmzNotification::getNotificationType, n.getNotificationType())
                    .eq(EcomAmzNotification::getBizKey, n.getBizKey()).eq(EcomAmzNotification::getStatus, AmzNotificationStatus.DONE)
                    .gt(EcomAmzNotification::getEventTime, n.getEventTime()));
            if (newer) {
                out.put(n, superseded);
            } else {
                todo.add(n);
            }
        }
        return todo;
    }

    private AmzNotificationStatus finish(EcomAmzNotification n, Outcome o) {
        int attempts = n.getAttempts() == null ? 0 : n.getAttempts();
        LocalDateTime next = null;
        if (o.status() == AmzNotificationStatus.FAILED) {
            attempts++;
            next = attempts >= MAX_ATTEMPTS ? null : LocalDateTime.now().plusMinutes(1L << attempts);
        } else if (o.status() == AmzNotificationStatus.PENDING) {
            next = o.retryAt();
        }
        notificationMapper.update(Wrappers.<EcomAmzNotification>lambdaUpdate().set(EcomAmzNotification::getStatus, o.status())
                .set(EcomAmzNotification::getMessage, cut(o.message())).set(EcomAmzNotification::getAttempts, attempts)
                .set(EcomAmzNotification::getNextTime, next).set(EcomAmzNotification::getProcessTime, LocalDateTime.now())
                .eq(EcomAmzNotification::getId, n.getId()));
        return o.status();
    }

    /** 重新处理（失败、已忽略的），重试次数从头计 */
    public PollResult retry(List<Long> ids) {
        List<EcomAmzNotification> rows = new ArrayList<>();
        for (Long id : ids) {
            EcomAmzNotification n = get(id);
            if (n.getStatus() == AmzNotificationStatus.DONE) {
                throw new BizException("ecom.error.notify.alreadyDone", n.getNotificationId());
            }
            rows.add(n);
        }
        return EcomStoreScope.unrestricted(() -> {
            List<AmzStoreLocator.Located> stores = storeLocator.stores();
            for (EcomAmzNotification n : rows) {
                AmzMessage msg = AmzMessage.parse(n.getPayload());
                if (n.getStoreId() == null && msg != null && msg.type() != null) {
                    // 收到时还没有对应的店铺，之后补建的
                    EcomAmzNotifyChannel c = channelMapper.selectById(n.getChannelId());
                    EcomStore store = AmzStoreLocator.find(stores, msg.sellerId(), msg.marketplaceId(), c == null ? null : c.getStoreId());
                    n.setStoreId(store == null ? null : store.getId());
                    notificationMapper.updateById(n);
                }
                n.setAttempts(0);
            }
            return process(rows);
        });
    }

    /** 清理 days 天前已结束的通知 */
    public int clean(int days) {
        return notificationMapper.delete(Wrappers.<EcomAmzNotification>lambdaQuery()
                .lt(EcomAmzNotification::getCreateTime, LocalDateTime.now().minusDays(Math.max(15, days)))
                .isNull(EcomAmzNotification::getNextTime));
    }

    private static String text(String key) {
        return Messages.get(Messages.DEFAULT_LOCALE, key);
    }

    private static String cut(String s) {
        return s == null || s.length() <= MESSAGE_MAX ? s : s.substring(0, MESSAGE_MAX);
    }
}
