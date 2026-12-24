package com.lemon.erp.modules.ecom.notify.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lemon.erp.common.enums.EnableStatus;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.modules.ecom.connector.ConnectorContext;
import com.lemon.erp.modules.ecom.connector.CredentialCipher;
import com.lemon.erp.modules.ecom.connector.HttpJson;
import com.lemon.erp.modules.ecom.connector.StoreCredentials;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.fba.service.FbaSupport;
import com.lemon.erp.modules.ecom.notify.connector.AmazonNotificationsClient;
import com.lemon.erp.modules.ecom.notify.dto.NotifyRequests;
import com.lemon.erp.modules.ecom.notify.dto.NotifyViews;
import com.lemon.erp.modules.ecom.notify.entity.EcomAmzNotifyChannel;
import com.lemon.erp.modules.ecom.notify.entity.EcomAmzSubscription;
import com.lemon.erp.modules.ecom.notify.mapper.EcomAmzNotifyChannelMapper;
import com.lemon.erp.modules.ecom.notify.mapper.EcomAmzSubscriptionMapper;
import com.lemon.erp.modules.ecom.notify.model.AmzNotificationType;
import com.lemon.erp.modules.ecom.notify.sqs.AwsSigV4;
import com.lemon.erp.modules.ecom.notify.sqs.SqsClient;
import com.lemon.erp.modules.ecom.oper.scope.EcomStoreScope;
import com.lemon.erp.modules.ecom.service.EcomStoreService;
import com.lemon.erp.modules.ecom.service.EcomSyncService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 店铺的通知队列与订阅：队列 ARN、访问密钥（加密保存、只写不读），在亚马逊建目的地、订阅 / 取消订阅。
 * 亚马逊接口在事务之外调用，成功后写入本地
 */
@Service
@RequiredArgsConstructor
public class AmzNotifyChannelService {

    private static final String ACCESS_KEY = "accessKeyId";
    private static final String SECRET_KEY = "secretAccessKey";

    private final EcomAmzNotifyChannelMapper channelMapper;
    private final EcomAmzSubscriptionMapper subscriptionMapper;
    private final AmazonNotificationsClient client;
    private final FbaSupport support;
    private final EcomSyncService syncService;
    private final CredentialCipher cipher;
    private final TransactionTemplate transactionTemplate;

    public List<EcomAmzNotifyChannel> list() {
        return channelMapper.selectViews();
    }

    public EcomAmzNotifyChannel get(Long id) {
        return EcomStoreScope.require(() -> channelMapper.selectById(id), "ecom.error.notify.channelNotFound");
    }

    /** 新增或修改店铺的队列（每个店铺一个） */
    public Long save(NotifyRequests.ChannelSave req) {
        EcomStore store = support.amazonStore(req.storeId());
        EcomStoreService.requireReal(store);
        SqsClient.Arn arn = SqsClient.parseArn(req.queueArn());
        String queueArn = req.queueArn().trim();
        EcomAmzNotifyChannel old = channelMapper.selectOne(Wrappers.<EcomAmzNotifyChannel>lambdaQuery().eq(EcomAmzNotifyChannel::getStoreId, store.getId()));
        boolean arnChanged = old != null && !queueArn.equals(old.getQueueArn());
        if (arnChanged && !subscriptions(store.getId()).isEmpty()) {
            // 已有的订阅仍投递到原来的队列
            throw new BizException("ecom.error.notify.unsubscribeFirst");
        }
        String credentials = credentials(req, old);
        EcomAmzNotifyChannel c = old == null ? new EcomAmzNotifyChannel() : old;
        c.setStoreId(store.getId());
        c.setQueueArn(queueArn);
        c.setRegion(StringUtils.hasText(req.region()) ? req.region().trim() : arn.region());
        c.setCredentials(credentials);
        c.setStatus(req.status() == null ? EnableStatus.ENABLED : req.status());
        String endpoint = StringUtils.hasText(req.endpointUrl()) ? req.endpointUrl().trim() : null;
        String remark = StringUtils.hasText(req.remark()) ? req.remark().trim() : null;
        c.setEndpointUrl(endpoint);
        c.setRemark(remark);
        if (old == null) {
            channelMapper.insert(c);
        } else {
            channelMapper.update(Wrappers.<EcomAmzNotifyChannel>lambdaUpdate().set(EcomAmzNotifyChannel::getQueueArn, queueArn)
                    .set(EcomAmzNotifyChannel::getRegion, c.getRegion()).set(EcomAmzNotifyChannel::getCredentials, credentials)
                    .set(EcomAmzNotifyChannel::getStatus, c.getStatus()).set(EcomAmzNotifyChannel::getEndpointUrl, endpoint)
                    .set(EcomAmzNotifyChannel::getRemark, remark).set(EcomAmzNotifyChannel::getLastError, null)
                    .set(arnChanged, EcomAmzNotifyChannel::getDestinationId, null)
                    .set(arnChanged, EcomAmzNotifyChannel::getBridgeDestinationId, null).eq(EcomAmzNotifyChannel::getId, old.getId()));
        }
        return c.getId();
    }

    /** 访问密钥：两项都填时更新，都留空时保留原来的，新建时必填 */
    private String credentials(NotifyRequests.ChannelSave req, EcomAmzNotifyChannel old) {
        boolean ak = StringUtils.hasText(req.accessKeyId());
        boolean sk = StringUtils.hasText(req.secretAccessKey());
        if (ak && sk) {
            return cipher.encrypt(HttpJson.MAPPER.writeValueAsString(Map.of(ACCESS_KEY, req.accessKeyId().trim(), SECRET_KEY, req.secretAccessKey().trim())));
        }
        if (ak || sk || old == null || old.getCredentials() == null) {
            throw new BizException("ecom.error.notify.keysRequired");
        }
        return old.getCredentials();
    }

    /** 删除队列：有订阅时要先取消，否则亚马逊会一直往队列投递 */
    public void delete(Long id) {
        EcomAmzNotifyChannel c = get(id);
        if (!subscriptions(c.getStoreId()).isEmpty()) {
            throw new BizException("ecom.error.notify.unsubscribeFirst");
        }
        channelMapper.deleteById(id);
    }

    /** 队列的客户端，密钥无法解密（系统密钥已更换）时提示重新填写 */
    public SqsClient sqs(EcomAmzNotifyChannel c) {
        StoreCredentials keys = StoreCredentials.parse(cipher.decrypt(c.getCredentials()));
        if (keys.isEmpty()) {
            throw new BizException("ecom.error.notify.keysRequired");
        }
        return SqsClient.of(c.getQueueArn(), c.getRegion(), c.getEndpointUrl(), new AwsSigV4.Credentials(keys.require(ACCESS_KEY), keys.require(SECRET_KEY)));
    }

    /** 测试队列连接，返回队列中大约的消息数 */
    public int test(Long id) {
        return sqs(get(id)).approximateCount();
    }

    // ---------------------------------------------------------------- 订阅

    private List<EcomAmzSubscription> subscriptions(Long storeId) {
        return subscriptionMapper.selectList(Wrappers.<EcomAmzSubscription>lambdaQuery().eq(EcomAmzSubscription::getStoreId, storeId));
    }

    /** 各类型的订阅情况（本地记录） */
    public List<NotifyViews.SubscriptionView> subscriptionViews(Long id) {
        Map<AmzNotificationType, EcomAmzSubscription> map = subscriptions(get(id).getStoreId()).stream()
                .collect(Collectors.toMap(EcomAmzSubscription::getNotificationType, Function.identity(), (a, b) -> a));
        List<NotifyViews.SubscriptionView> out = new ArrayList<>();
        for (AmzNotificationType t : AmzNotificationType.values()) {
            EcomAmzSubscription s = map.get(t);
            out.add(new NotifyViews.SubscriptionView(t, s != null, t.isEventBridge(), s == null ? null : s.getSubscriptionId(),
                    s == null ? null : s.getDestinationId()));
        }
        return out;
    }

    /** 订阅一种通知：没有目的地时先建立；该类型已投递到其他目的地时不接管，提示处理 */
    public void subscribe(Long id, AmzNotificationType type) {
        EcomAmzNotifyChannel c = get(id);
        EcomStore store = support.amazonStore(c.getStoreId());
        ConnectorContext ctx = syncService.requireContext(store);
        String destination = destination(c, ctx, type.isEventBridge());
        AmazonNotificationsClient.Subscription s = client.subscribe(ctx, type, destination);
        if (!Objects.equals(destination, s.destinationId())) {
            throw new BizException("ecom.error.notify.subscribedElsewhere", type.name(), s.destinationId());
        }
        saveSubscription(store.getId(), type, s);
    }

    private String destination(EcomAmzNotifyChannel c, ConnectorContext ctx, boolean bridge) {
        String saved = bridge ? c.getBridgeDestinationId() : c.getDestinationId();
        if (saved != null) {
            return saved;
        }
        SqsClient.Arn arn = SqsClient.parseArn(c.getQueueArn());
        String name = "lemon-ecom-" + (bridge ? "eventbridge-" : "sqs-") + arn.queueName();
        String created = bridge ? client.ensureEventBridgeDestination(ctx, name, arn.accountId(), arn.region())
                : client.ensureSqsDestination(ctx, name, c.getQueueArn());
        channelMapper.update(Wrappers.<EcomAmzNotifyChannel>lambdaUpdate()
                .set(!bridge, EcomAmzNotifyChannel::getDestinationId, created).set(bridge, EcomAmzNotifyChannel::getBridgeDestinationId, created)
                .eq(EcomAmzNotifyChannel::getId, c.getId()));
        return created;
    }

    private void saveSubscription(Long storeId, AmzNotificationType type, AmazonNotificationsClient.Subscription s) {
        EcomAmzSubscription row = new EcomAmzSubscription();
        row.setStoreId(storeId);
        row.setNotificationType(type);
        row.setPayloadVersion(s.payloadVersion() == null ? type.getPayloadVersion() : s.payloadVersion());
        row.setSubscriptionId(s.subscriptionId());
        row.setDestinationId(s.destinationId());
        transactionTemplate.executeWithoutResult(st -> {
            removeLocal(storeId, type);
            subscriptionMapper.insert(row);
        });
    }

    private void removeLocal(Long storeId, AmzNotificationType type) {
        subscriptionMapper.delete(Wrappers.<EcomAmzSubscription>lambdaQuery().eq(EcomAmzSubscription::getStoreId, storeId)
                .eq(EcomAmzSubscription::getNotificationType, type));
    }

    /** 取消订阅；同一卖家账号的其他店铺仍在用这个订阅时，只删除本店铺的记录 */
    public void unsubscribe(Long id, AmzNotificationType type) {
        EcomAmzNotifyChannel c = get(id);
        EcomAmzSubscription s = subscriptionMapper.selectOne(Wrappers.<EcomAmzSubscription>lambdaQuery()
                .eq(EcomAmzSubscription::getStoreId, c.getStoreId()).eq(EcomAmzSubscription::getNotificationType, type));
        if (s == null) {
            return;
        }
        boolean shared = EcomStoreScope.unrestricted(() -> subscriptionMapper.exists(Wrappers.<EcomAmzSubscription>lambdaQuery()
                .eq(EcomAmzSubscription::getSubscriptionId, s.getSubscriptionId()).ne(EcomAmzSubscription::getStoreId, c.getStoreId())));
        if (!shared) {
            client.unsubscribe(syncService.requireContext(support.amazonStore(c.getStoreId())), type, s.getSubscriptionId());
        }
        removeLocal(c.getStoreId(), type);
    }

    /** 从亚马逊刷新订阅情况：只记录投递到本队列目的地的订阅，已不存在的删除本地记录 */
    public void refresh(Long id) {
        EcomAmzNotifyChannel c = get(id);
        ConnectorContext ctx = syncService.requireContext(support.amazonStore(c.getStoreId()));
        for (AmzNotificationType type : AmzNotificationType.values()) {
            String destination = type.isEventBridge() ? c.getBridgeDestinationId() : c.getDestinationId();
            AmazonNotificationsClient.Subscription s = client.find(ctx, type);
            if (s != null && destination != null && destination.equals(s.destinationId())) {
                saveSubscription(c.getStoreId(), type, s);
            } else {
                removeLocal(c.getStoreId(), type);
            }
        }
    }
}
