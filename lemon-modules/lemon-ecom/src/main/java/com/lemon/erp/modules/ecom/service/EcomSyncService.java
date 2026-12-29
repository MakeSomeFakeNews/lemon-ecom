package com.lemon.erp.modules.ecom.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.i18n.Messages;
import com.lemon.erp.common.result.PageResult;
import com.lemon.erp.framework.tenant.TenantContext;
import com.lemon.erp.modules.ecom.connector.AuthType;
import com.lemon.erp.modules.ecom.connector.ChannelConnector;
import com.lemon.erp.modules.ecom.connector.ConnectorCapability;
import com.lemon.erp.modules.ecom.connector.ConnectorContext;
import com.lemon.erp.modules.ecom.connector.ConnectorHttpException;
import com.lemon.erp.modules.ecom.connector.ConnectorInfo;
import com.lemon.erp.modules.ecom.connector.ConnectorRegistry;
import com.lemon.erp.modules.ecom.connector.CredentialField;
import com.lemon.erp.modules.ecom.connector.HttpJson;
import com.lemon.erp.modules.ecom.connector.OAuthResult;
import com.lemon.erp.modules.ecom.connector.OAuthState;
import com.lemon.erp.modules.ecom.connector.ShipmentResult;
import com.lemon.erp.modules.ecom.connector.ShipmentResultStatus;
import com.lemon.erp.modules.ecom.connector.StoreCredentials;
import com.lemon.erp.modules.ecom.dto.ChannelHubViews.LogStat;
import com.lemon.erp.modules.ecom.dto.ConnectorView;
import com.lemon.erp.modules.ecom.dto.OrderDraft;
import com.lemon.erp.modules.ecom.dto.SyncResult;
import com.lemon.erp.modules.ecom.entity.EcomOrder;
import com.lemon.erp.modules.ecom.entity.EcomOrderSyncFailure;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.entity.EcomSyncLog;
import com.lemon.erp.modules.ecom.mapper.EcomChannelMapper;
import com.lemon.erp.modules.ecom.mapper.EcomOrderMapper;
import com.lemon.erp.modules.ecom.mapper.EcomOrderSyncFailureMapper;
import com.lemon.erp.modules.ecom.mapper.EcomSyncLogMapper;
import com.lemon.erp.modules.ecom.model.EcomLocalStatus;
import com.lemon.erp.modules.ecom.model.EcomOrderLogAction;
import com.lemon.erp.modules.ecom.model.StoreAuthStatus;
import com.lemon.erp.modules.ecom.model.EcomOrderType;
import com.lemon.erp.modules.ecom.model.SyncType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 渠道同步中心：一个 ERP 管理多个平台、多个店铺——按店铺的平台找到连接器，组装上下文（授权、环境、接口地址）后调用；
 * 拉单、回传发货、授权等每次调用都写同步日志。平台接口在事务之外调用，写入订单每张一个事务，单张订单、单个店铺失败不影响其他
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EcomSyncService {

    /** 第一次同步往前取的天数 */
    private static final int FIRST_SYNC_DAYS = 30;
    /** 每次同步往前重叠的小时数，避免漏单 */
    private static final int OVERLAP_HOURS = 2;
    /** 续拉位置的有效时间：平台的分页令牌通常 24 小时过期，超过后从这一轮的起点重新拉 */
    private static final int CURSOR_HOURS = 23;
    static final String JOB = "JOB";
    static final String MANUAL = "MANUAL";

    private final EcomStoreService storeService;
    private final EcomOrderService orderService;
    private final ConnectorRegistry registry;
    private final OAuthState oauthState;
    private final EcomSyncLogMapper logMapper;
    private final EcomOrderSyncFailureMapper failureMapper;
    private final EcomOrderMapper orderMapper;
    private final EcomPackageService packageService;
    private final EcomChannelMapper channelMapper;
    private final TransactionTemplate transactionTemplate;
    private final EcomTx tx;
    private final EcomShipRetryService shipRetryService;
    private final EcomOrderLogService orderLogService;
    private final org.springframework.context.ApplicationEventPublisher eventPublisher;

    // ---------------------------------------------------------------- 连接器信息与授权

    /** 已有渠道接口的平台及其授权字段（名称按当前语言）、能力（店铺表单使用） */
    public List<ConnectorView> connectors() {
        return registry.all().stream().map(c -> ConnectorView.of(c.info())).toList();
    }

    public ChannelConnector connector(EcomStore store) {
        return registry.find(store.getPlatform())
                .orElseThrow(() -> new BizException("ecom.error.connectorUnsupported", store.getPlatform().name()));
    }

    /**
     * OAuth 授权页地址
     *
     * @param redirectUri 回调地址（{后端地址}/api/ecom/oauth/callback/{平台}），由控制器按请求或配置生成
     */
    public String authorizeUrl(Long storeId, String redirectUri) {
        EcomStore store = storeService.requireEnabled(storeId);
        ChannelConnector connector = connector(store);
        String state = oauthState.create(TenantContext.currentOrPlatform(), store.getId(), redirectUri);
        return connector.authorizeUrl(storeService.context(store), redirectUri, state);
    }

    /**
     * OAuth 回调：按 state 进入对应租户，换取令牌并保存
     *
     * @param platform 回调地址中的平台（小写），必须与店铺的平台一致
     */
    public EcomStore oauthCallback(String platform, String state, Map<String, String> params) {
        OAuthState.Payload p = oauthState.parse(state);
        return TenantContext.callAs(p.tenantId(), () -> {
            EcomStore store = storeService.get(p.storeId());
            LocalDateTime start = LocalDateTime.now();
            try {
                if (platform != null && !platform.equalsIgnoreCase(store.getPlatform().name())) {
                    throw new BizException("ecom.error.hub.oauthPlatformMismatch", platform, store.getPlatform().name());
                }
                ChannelConnector connector = connector(store);
                OAuthResult result = connector.exchangeCode(storeService.context(store), params, p.redirectUri());
                storeService.markAuthorized(store.getId(), result.credentials(), result.sellerId());
                // 刷新令牌只能用一次的平台，两个店铺授权同一账号会互相作废
                List<String> same = storeService.sameSeller(store, result.sellerId());
                writeLog(store.getId(), SyncType.AUTH, MANUAL, start, true, 0, 0, 0, same.isEmpty() ? null
                        : Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.hub.sameSeller", String.join(", ", same)));
                return store;
            } catch (BizException e) {
                writeLog(store.getId(), SyncType.AUTH, MANUAL, start, false, 0, 0, 0, e.getMessage());
                throw e;
            } catch (RuntimeException e) {
                log.warn("OAuth callback failed for store {}", store.getCode(), e);
                writeLog(store.getId(), SyncType.AUTH, MANUAL, start, false, 0, 0, 0, e.getMessage());
                throw new BizException("ecom.error.hub.oauthFailed", e.getMessage());
            }
        });
    }

    /** 测试店铺授权：结果写授权日志（失败时店铺显示「需重新授权」，成功后恢复） */
    public void test(Long storeId) {
        EcomStore store = storeService.get(storeId);
        ChannelConnector connector = connector(store);
        ConnectorContext ctx = requireContext(store);
        LocalDateTime start = LocalDateTime.now();
        try {
            connector.test(ctx);
        } catch (RuntimeException e) {
            writeLog(store.getId(), SyncType.AUTH, MANUAL, start, false, 0, 0, 0, e.getMessage());
            throw e;
        }
        writeLog(store.getId(), SyncType.AUTH, MANUAL, start, true, 0, 0, 0, Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.hub.authOk"));
    }

    // ---------------------------------------------------------------- 授权状态与令牌维护

    /** 店铺中有值的授权字段名（不返回值），表单据此显示「已设置」「已授权」 */
    public List<String> credentialKeys(Long storeId) {
        return storeService.credentials(storeService.get(storeId)).values().entrySet().stream()
                .filter(e -> e.getValue() != null && !e.getValue().isBlank()).map(Map.Entry::getKey).sorted().toList();
    }

    /**
     * 授权状态：没有授权信息、OAuth 平台没有完成授权、必填的密钥没填全为未授权；最近一次授权日志（刷新令牌、测试授权、授权回调）失败为需重新授权
     *
     * @param lastAuthSuccess 最近一次授权日志是否成功，没有为 null
     */
    public StoreAuthStatus authStatus(EcomStore store, StoreCredentials creds, Boolean lastAuthSuccess) {
        if (creds.isEmpty()) {
            return StoreAuthStatus.NONE;
        }
        ChannelConnector connector = registry.find(store.getPlatform()).orElse(null);
        if (connector != null) {
            ConnectorInfo info = connector.info();
            boolean complete = info.authType() == AuthType.OAUTH ? oauthDone(store, info, creds)
                    : fields(info).stream().filter(f -> f.required() && !f.oauth()).allMatch(f -> creds.get(f.key()) != null);
            if (!complete) {
                return StoreAuthStatus.NONE;
            }
        }
        return Boolean.FALSE.equals(lastAuthSuccess) ? StoreAuthStatus.REAUTH : StoreAuthStatus.AUTHORIZED;
    }

    /** 各店铺最近一次授权日志是否成功 */
    public Map<Long, Boolean> lastAuthSuccess(Collection<Long> storeIds) {
        Map<Long, Boolean> map = new HashMap<>();
        if (storeIds.isEmpty()) {
            return map;
        }
        for (LogStat s : channelMapper.selectLatestLogs(storeIds)) {
            if (s.getSyncType() == SyncType.AUTH) {
                map.put(s.getStoreId(), Integer.valueOf(1).equals(s.getSuccess()));
            }
        }
        return map;
    }

    /** OAuth 授权已完成：有授权时间，或 OAuth 字段（令牌）已有值 */
    private static boolean oauthDone(EcomStore store, ConnectorInfo info, StoreCredentials creds) {
        return store.getAuthorizedTime() != null || fields(info).stream().filter(CredentialField::oauth).anyMatch(f -> creds.get(f.key()) != null);
    }

    private static List<CredentialField> fields(ConnectorInfo info) {
        return info.fields() == null ? List.of() : info.fields();
    }

    /**
     * 令牌维护（定时任务，每小时）：已完成授权的 OAuth 店铺调用一次 ensureToken，快过期的令牌由连接器刷新并保存。
     * 刷新失败写授权日志、店铺标记「需要重新授权」；刷新成功（或从失败中恢复）时写成功日志，没有刷新时不写日志
     */
    public List<SyncResult> refreshTokens() {
        List<EcomStore> stores = storeService.syncable();
        Map<Long, Boolean> lastAuth = lastAuthSuccess(stores.stream().map(EcomStore::getId).toList());
        List<SyncResult> results = new ArrayList<>();
        for (EcomStore store : stores) {
            ChannelConnector connector = registry.find(store.getPlatform()).orElse(null);
            if (connector == null || connector.info().authType() != AuthType.OAUTH) {
                continue;
            }
            StoreCredentials creds = storeService.credentials(store);
            if (creds.isEmpty() || !oauthDone(store, connector.info(), creds)) {
                continue;
            }
            boolean[] refreshed = {false};
            ConnectorContext ctx = storeService.context(store, () -> refreshed[0] = true);
            LocalDateTime start = LocalDateTime.now();
            boolean wasFailed = Boolean.FALSE.equals(lastAuth.get(store.getId()));
            try {
                ctx.exclusive(() -> connector.ensureToken(ctx));
            } catch (RuntimeException e) {
                if (EcomTokenLock.BUSY.equals(e instanceof BizException b ? b.getMessageKey() : null)) {
                    // 别的任务正在刷新，不是授权失效
                    continue;
                }
                if (!(e instanceof BizException)) {
                    log.warn("Token refresh failed for store {}", store.getCode(), e);
                }
                writeLog(store.getId(), SyncType.AUTH, JOB, start, false, 0, 0, 0, e.getMessage());
                storeService.markSyncMessage(store.getId(), Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.hub.reauthRequired", e.getMessage()));
                results.add(SyncResult.failed(store.getId(), store.getName(), e.getMessage()));
                continue;
            }
            if (refreshed[0] || wasFailed) {
                writeLog(store.getId(), SyncType.AUTH, JOB, start, true, 0, 0, refreshed[0] ? 1 : 0,
                        refreshed[0] ? Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.hub.tokenRefreshed") : null);
            }
            if (wasFailed) {
                storeService.markSyncMessage(store.getId(), null);
            }
            results.add(new SyncResult(store.getId(), store.getName(), 1, 0, refreshed[0] ? 1 : 0, null));
        }
        return results;
    }

    // ---------------------------------------------------------------- 拉取订单

    /** 手工同步一个店铺 */
    public SyncResult sync(Long storeId, LocalDateTime since) {
        EcomStore store = storeService.requireEnabled(storeId);
        return syncStore(store, since, MANUAL);
    }

    /** 同步全部开启自动同步、有授权的店铺（定时任务），单个店铺失败不影响其他 */
    public List<SyncResult> syncAll() {
        List<SyncResult> results = new ArrayList<>();
        for (EcomStore store : storeService.orderSyncable()) {
            try {
                results.add(syncStore(store, null, JOB));
            } catch (RuntimeException e) {
                // 意外错误（如授权信息无法解密）只影响这个店铺
                log.warn("Order sync aborted for store {}", store.getCode(), e);
                results.add(failed(store, LocalDateTime.now(), JOB, String.valueOf(e.getMessage())));
            }
        }
        return results;
    }

    private SyncResult syncStore(EcomStore store, LocalDateTime since, String trigger) {
        LocalDateTime start = LocalDateTime.now();
        ChannelConnector connector = registry.find(store.getPlatform()).orElse(null);
        if (connector == null || !connector.supports(ConnectorCapability.ORDERS)) {
            return failed(store, start, trigger, Messages.get("ecom.error.connectorUnsupported", store.getPlatform().name()));
        }
        ConnectorContext ctx = storeService.context(store);
        if (ctx.credentials().isEmpty()) {
            return failed(store, start, trigger, Messages.get("ecom.error.storeCredentialsMissing", store.getName()));
        }
        LocalDateTime incremental = incrementalFrom(store, connector.info(), start);
        // 续拉上次没有拉完的一轮；手工指定起始时间时从头拉
        boolean resume = since == null && resumable(store, start);
        LocalDateTime from = resume ? store.getOrderCursorSince() : since != null ? since : incremental;
        LocalDateTime roundStart = resume ? store.getOrderCursorStart() : start;
        if (resume) {
            ctx.resumeOrders(store.getOrderCursor());
        }
        List<OrderDraft> drafts;
        try {
            drafts = connector.fetchOrders(ctx, from);
        } catch (BizException e) {
            if (resume && !transientError(e)) {
                // 续拉位置可能已失效：放弃它，下次从这一轮的起点重新拉（同步时间没有推进，不会漏单）
                storeService.saveOrderCursor(store.getId(), null, null, null);
            }
            return failed(store, start, trigger, e.getMessage());
        } catch (RuntimeException e) {
            log.warn("Order sync failed for store {}", store.getCode(), e);
            return failed(store, start, trigger, e.getMessage());
        }
        SaveStat stat = new SaveStat();
        retryFailures(store, drafts, stat);
        for (OrderDraft d : drafts) {
            // 没有订单行的也写入：已有订单更新平台状态（取消等），新订单报错并留待重试
            if (d.getPlatformOrderNo() != null) {
                saveOne(store, d, stat);
            }
        }
        // 指定的起始时间晚于增量起点时中间有空档：不推进同步时间，也不影响正在续拉的一轮
        boolean covers = resume || !from.isAfter(incremental);
        String next = ctx.nextOrderCursor();
        String notice = null;
        if (covers && next != null) {
            storeService.saveOrderCursor(store.getId(), next, from, roundStart);
            notice = Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.hub.ordersToContinue");
        } else if (covers) {
            storeService.markSynced(store.getId(), roundStart);
        } else if (next != null) {
            notice = Messages.get("ecom.text.hub.ordersTruncated");
        }
        String error = stat.failures.isEmpty() ? null : Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.hub.ordersFailed", stat.failures.size(),
                stat.failures.entrySet().stream().limit(3).map(e -> e.getKey() + ": " + e.getValue()).collect(Collectors.joining("; ")));
        storeService.markSyncMessage(store.getId(), error);
        writeLog(store.getId(), SyncType.ORDERS, trigger, start, error == null, drafts.size(), stat.created, stat.updated, error == null ? notice : error);
        // 没有拉完不算失败（下次继续）；指定的范围没有拉完要提示操作人
        return new SyncResult(store.getId(), store.getName(), drafts.size(), stat.created, stat.updated,
                error != null ? error : covers ? null : notice);
    }

    private static boolean resumable(EcomStore store, LocalDateTime now) {
        return store.getOrderCursor() != null && store.getOrderCursorSince() != null && store.getOrderCursorStart() != null
                && store.getOrderCursorStart().plusHours(CURSOR_HOURS).isAfter(now);
    }

    /** 限流、授权、平台故障、网络错误与续拉位置无关，恢复后可以继续 */
    static boolean transientError(RuntimeException e) {
        if (e instanceof ConnectorHttpException h) {
            return h.statusCode() == 429 || h.statusCode() == 401 || h.statusCode() == 403 || h.statusCode() >= 500;
        }
        return e instanceof BizException b
                && (EcomTokenLock.BUSY.equals(b.getMessageKey()) || "ecom.error.connectorIoError".equals(b.getMessageKey()) || "ecom.error.connectorAuthFailed".equals(b.getMessageKey()));
    }

    private static final class SaveStat {
        private int created;
        private int updated;
        private final Map<String, String> failures = new LinkedHashMap<>();
    }

    /** 写入一张订单（一个事务）：失败时保留订单内容供下次重试，不影响其他订单 */
    private void saveOne(EcomStore store, OrderDraft d, SaveStat stat) {
        d.setStoreId(store.getId());
        String no = d.getPlatformOrderNo();
        // 保存时会在草稿上补价、分摊运费等，事务回滚不会还原内存对象。失败重试只能使用平台原始值。
        String payload = HttpJson.MAPPER.writeValueAsString(d);
        try {
            boolean created = Boolean.TRUE.equals(tx.call(() -> {
                boolean isNew = orderService.saveDraft(d, true);
                failureMapper.delete(failureOf(store.getId(), no));
                return isNew;
            }));
            if (created) {
                stat.created++;
            } else {
                stat.updated++;
            }
        } catch (RuntimeException e) {
            if (!(e instanceof BizException)) {
                log.warn("Saving order {} of store {} failed", no, store.getCode(), e);
            }
            stat.failures.put(no, e.getMessage());
            keepFailure(store.getId(), no, payload, e.getMessage());
        }
    }

    private void keepFailure(Long storeId, String orderNo, String payload, String message) {
        EcomOrderSyncFailure f = new EcomOrderSyncFailure();
        f.setStoreId(storeId);
        f.setPlatformOrderNo(orderNo);
        f.setPayload(payload);
        f.setMessage(cut(message, 500));
        transactionTemplate.executeWithoutResult(status -> {
            failureMapper.delete(failureOf(storeId, orderNo));
            failureMapper.insert(f);
        });
    }

    /** 重试之前没有写入的订单（本次重新取到的除外，以新内容为准） */
    private void retryFailures(EcomStore store, List<OrderDraft> drafts, SaveStat stat) {
        Set<String> fetched = drafts.stream().map(OrderDraft::getPlatformOrderNo).collect(Collectors.toSet());
        for (EcomOrderSyncFailure f : failureMapper.selectList(Wrappers.<EcomOrderSyncFailure>lambdaQuery()
                .eq(EcomOrderSyncFailure::getStoreId, store.getId()).orderByAsc(EcomOrderSyncFailure::getId))) {
            if (!fetched.contains(f.getPlatformOrderNo())) {
                saveOne(store, HttpJson.MAPPER.readValue(f.getPayload(), OrderDraft.class), stat);
            }
        }
    }

    private static LambdaQueryWrapper<EcomOrderSyncFailure> failureOf(Long storeId, String orderNo) {
        return Wrappers.<EcomOrderSyncFailure>lambdaQuery().eq(EcomOrderSyncFailure::getStoreId, storeId)
                .eq(EcomOrderSyncFailure::getPlatformOrderNo, orderNo);
    }

    /**
     * 增量同步的起点：上次同步时间往前重叠 {@link #OVERLAP_HOURS} 小时，再加连接器声明的回看小时数
     * （{@link ConnectorInfo#lookbackHours()}，平台只能按创建时间过滤时补抓状态变化）；第一次同步取最近 {@link #FIRST_SYNC_DAYS} 天
     */
    public static LocalDateTime incrementalFrom(EcomStore store, ConnectorInfo info, LocalDateTime now) {
        if (store.getLastSyncTime() == null) {
            return now.minusDays(FIRST_SYNC_DAYS);
        }
        return store.getLastSyncTime().minusHours(OVERLAP_HOURS + Math.max(0, info.lookbackHours()));
    }

    private SyncResult failed(EcomStore store, LocalDateTime start, String trigger, String message) {
        storeService.markSyncMessage(store.getId(), message);
        writeLog(store.getId(), SyncType.ORDERS, trigger, start, false, 0, 0, 0, message);
        return SyncResult.failed(store.getId(), store.getName(), message);
    }

    // ---------------------------------------------------------------- 回传发货

    /** 发货事务提交后回传平台；失败记录日志（可在订单上重新回传或到平台后台手工录入） */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onShipped(EcomOrderService.OrderShippedEvent e) {
        confirmShipment(e.orderId(), JOB, false);
    }

    /**
     * 回传发货
     *
     * @param strict true 时失败抛出异常（手工重新回传），false 只记日志
     */
    public void confirmShipment(Long orderId, String trigger, boolean strict) {
        EcomOrder order = orderService.detail(orderId);
        // 手工订单、补发单没有对应的平台订单，不回传
        if (order.getOrderType() == EcomOrderType.MANUAL || order.getOrderType() == EcomOrderType.RESEND) {
            if (strict) {
                throw new BizException("ecom.error.ord.manualNoShipConfirm", order.getPlatformOrderNo());
            }
            return;
        }
        EcomStore store = storeService.get(order.getStoreId());
        ChannelConnector connector = registry.find(store.getPlatform()).orElse(null);
        if (connector == null || !connector.supports(ConnectorCapability.SHIP_CONFIRM)) {
            if (strict) {
                throw new BizException("ecom.error.connectorNoCapability", store.getPlatform().name(), ConnectorCapability.SHIP_CONFIRM.name());
            }
            return;
        }
        // 演示店铺不回传平台（手工重新回传时提示）
        if (store.demoStore()) {
            if (strict) {
                EcomStoreService.requireReal(store);
            }
            return;
        }
        ConnectorContext ctx = storeService.context(store);
        if (ctx.credentials().isEmpty()) {
            if (strict) {
                throw new BizException("ecom.error.storeCredentialsMissing", store.getName());
            }
            return;
        }
        LocalDateTime start = LocalDateTime.now();
        ShipmentResult result;
        try {
            result = connector.confirmShipment(ctx, order, order.getItems());
        } catch (RuntimeException ex) {
            writeLog(store.getId(), SyncType.SHIP_CONFIRM, trigger, start, false, 1, 0, 0, order.getPlatformOrderNo() + ": " + ex.getMessage());
            orderLogService.log(orderId, EcomOrderLogAction.SHIP_CONFIRM, EcomOrderLogService.text("ecom.log.shipConfirmFailed", ex.getMessage()));
            if (strict) {
                throw ex;
            }
            shipRetryService.failed(store.getId(), orderId, null, List.of(orderId), ex, ex.getMessage());
            log.warn("Shipment confirmation failed for order {} of store {}: {}", order.getPlatformOrderNo(), store.getCode(), ex.getMessage());
            return;
        }
        if (result == null) {
            result = ShipmentResult.confirmed();
        }
        boolean written = false;
        if (result.hasTracking() && (!result.trackingNo().equals(order.getTrackingNo()) || result.parcels().size() > 1)) {
            try {
                written = writeBackTracking(order, result);
            } catch (RuntimeException ex) {
                log.warn("Writing platform tracking number back failed for order {} of store {}: {}", order.getPlatformOrderNo(), store.getCode(),
                        ex.getMessage());
            }
        }
        String message = shipmentMessage(order, result, written);
        writeLog(store.getId(), SyncType.SHIP_CONFIRM, trigger, start, true, 1, 0,
                result.status() == ShipmentResultStatus.SKIPPED || result.status() == ShipmentResultStatus.RETRY_LATER ? 0 : 1, message);
        orderLogService.log(orderId, EcomOrderLogAction.SHIP_CONFIRM, message);
        if (result.status() == ShipmentResultStatus.RETRY_LATER) {
            shipRetryService.failed(store.getId(), orderId, null, List.of(orderId), null, message);
        } else {
            shipRetryService.succeeded(orderId, null, List.of(orderId));
        }
    }

    /**
     * 平台返回的运单号（平台物流托管时由平台分配）写入订单，以及该订单还没有运单号的包裹（一个事务）
     *
     * @return 是否写入了订单
     */
    private boolean writeBackTracking(EcomOrder order, ShipmentResult result) {
        String tracking = cut(result.trackingNo(), 64);
        String carrier = cut(result.carrier(), 64);
        Boolean done = transactionTemplate.execute(status -> {
            orderMapper.update(Wrappers.<EcomOrder>lambdaUpdate().set(EcomOrder::getTrackingNo, tracking)
                    .set(carrier != null, EcomOrder::getCarrier, carrier)
                    .eq(EcomOrder::getId, order.getId()));
            packageService.fillPlatformTracking(order.getId(), null, result);
            return true;
        });
        return Boolean.TRUE.equals(done);
    }

    /** 回传发货日志：平台订单号，平台托管 / 跳过时加说明，平台返回运单号时附上 */
    private static String shipmentMessage(EcomOrder order, ShipmentResult r, boolean written) {
        String no = order.getPlatformOrderNo();
        String msg = switch (r.status()) {
            case PLATFORM_MANAGED -> withNote(Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.hub.shipPlatformManaged", no,
                    r.trackingNo() == null ? "-" : r.trackingText()), r);
            case RETRY_LATER -> withNote(Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.hub.shipRetryLater", no), r);
            case SKIPPED -> Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.hub.shipSkipped", no, r.message() == null ? "-" : r.message());
            default -> withNote(r.trackingNo() == null ? no
                    : Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.hub.shipConfirmedTracking", no, r.trackingText()), r);
        };
        if (written) {
            msg = msg + Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.hub.trackingWrittenBack");
        }
        return msg;
    }

    /** 附上连接器的补充说明 */
    private static String withNote(String msg, ShipmentResult r) {
        return r.message() == null || r.message().isBlank() ? msg : msg + " (" + r.message().trim() + ")";
    }

    private static String cut(String v, int max) {
        if (v == null || v.isBlank()) {
            return null;
        }
        String t = v.trim();
        return t.length() <= max ? t : t.substring(0, max);
    }

    /** 手工重新回传发货（整单）：部分发货的订单还有件数没有发出，不能整单回传 */
    public void retryShipment(Long orderId) {
        EcomOrder o = orderService.detail(orderId);
        if (o.getLocalStatus() == EcomLocalStatus.PARTIAL) {
            throw new BizException("ecom.error.orderPartlyShipped", o.getPlatformOrderNo());
        }
        confirmShipment(orderId, MANUAL, true);
    }

    // ---------------------------------------------------------------- 日志

    public PageResult<EcomSyncLog> logs(long current, long size, Long storeId, SyncType type, Integer success) {
        Page<EcomSyncLog> page = Page.of(current, size);
        logMapper.selectPageList(page, storeId, type, success);
        return PageResult.of(page);
    }

    /** 写同步日志（独立于业务事务，失败也要留痕） */
    public void writeLog(Long storeId, SyncType type, String trigger, LocalDateTime start, boolean success, int fetched, int created,
                         int updated, String message) {
        EcomSyncLog l = new EcomSyncLog();
        l.setStoreId(storeId);
        l.setSyncType(type);
        l.setTriggerBy(trigger);
        l.setSuccess(success ? 1 : 0);
        l.setFetched(fetched);
        l.setCreated(created);
        l.setUpdated(updated);
        l.setMessage(message == null || message.length() <= 500 ? message : message.substring(0, 500));
        l.setStartTime(start);
        l.setEndTime(LocalDateTime.now());
        logMapper.insert(l);
        if (!success) {
            eventPublisher.publishEvent(new SyncFailedEvent(l.getId(), storeId, type));
        }
    }

    /** 渠道同步 / 授权失败（自动化规则「店铺授权失效」「渠道同步失败」处理） */
    public record SyncFailedEvent(Long logId, Long storeId, SyncType type) {
    }

    /** 有授权的上下文，没有授权时提示 */
    public ConnectorContext requireContext(EcomStore store) {
        ConnectorContext ctx = storeService.context(store);
        if (ctx.credentials().isEmpty()) {
            throw new BizException("ecom.error.storeCredentialsMissing", store.getName());
        }
        return ctx;
    }
}
