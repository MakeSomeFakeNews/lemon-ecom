package com.lemon.erp.modules.ecom.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.framework.data.Queries;
import com.lemon.erp.modules.ecom.connector.ConnectorHttpException;
import com.lemon.erp.modules.ecom.entity.EcomOrder;
import com.lemon.erp.modules.ecom.entity.EcomShipRetry;
import com.lemon.erp.modules.ecom.mapper.EcomOrderMapper;
import com.lemon.erp.modules.ecom.mapper.EcomShipRetryMapper;
import com.lemon.erp.modules.ecom.model.EcomOrderLogAction;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * 发货回传的自动重试记录：网络错误、限流、平台故障、连接器返回「稍后重试」时按次数退避重试；
 * 授权失效、平台明确拒绝的不重试。不重试或超过次数时在订单上提示人工处理。回传成功后删除记录，成功过的不会再重试
 */
@Service
@RequiredArgsConstructor
public class EcomShipRetryService {

    /** 第 n 次重试前等待的分钟数，用完后不再重试 */
    static final int[] DELAY_MINUTES = {5, 15, 60, 180, 480};
    private static final int TEXT_MAX = 255;

    private final EcomShipRetryMapper retryMapper;
    private final EcomOrderMapper orderMapper;
    private final EcomOrderLogService logService;

    /**
     * 回传失败
     *
     * @param orderId   整单 / 按包裹回传的订单，合包一次提交时为 null
     * @param packageId 按包裹、合包回传的包裹，整单回传时为 null
     * @param orderIds  涉及的订单（提示用）
     * @param error     异常，为 null 表示连接器要求稍后重试
     */
    void failed(Long storeId, Long orderId, Long packageId, Collection<Long> orderIds, RuntimeException error, String message) {
        EcomShipRetry old = retryMapper.selectOne(key(orderId, packageId));
        int tries = old == null ? 0 : old.getTries();
        if (error != null && !retryable(error) || tries >= DELAY_MINUTES.length) {
            retryMapper.delete(key(orderId, packageId));
            notice(orderIds, message);
            return;
        }
        LocalDateTime next = LocalDateTime.now().plusMinutes(DELAY_MINUTES[tries]);
        if (old != null) {
            retryMapper.update(Wrappers.<EcomShipRetry>lambdaUpdate().set(EcomShipRetry::getNextTime, next)
                    .set(EcomShipRetry::getMessage, cut(message)).eq(EcomShipRetry::getId, old.getId()));
            return;
        }
        EcomShipRetry r = new EcomShipRetry();
        r.setStoreId(storeId);
        r.setOrderId(orderId == null ? 0L : orderId);
        r.setPackageId(packageId == null ? 0L : packageId);
        r.setTries(0);
        r.setNextTime(next);
        r.setMessage(cut(message));
        retryMapper.insert(r);
    }

    /** 回传成功：删除重试记录和订单上的提示 */
    void succeeded(Long orderId, Long packageId, Collection<Long> orderIds) {
        retryMapper.delete(key(orderId, packageId));
        orderMapper.update(Wrappers.<EcomOrder>lambdaUpdate().set(EcomOrder::getException, null).in(EcomOrder::getId, orderIds)
                .likeRight(EcomOrder::getException, EcomOrderLogService.text("ecom.text.hub.shipConfirmManual")));
    }

    /** 到时间的重试 */
    List<EcomShipRetry> due(int limit) {
        return Queries.limit(retryMapper, Wrappers.<EcomShipRetry>lambdaQuery().le(EcomShipRetry::getNextTime, LocalDateTime.now())
                .orderByAsc(EcomShipRetry::getNextTime), limit);
    }

    /** 占用一次重试（次数 + 1）：期间已回传成功、被别的任务占用的返回 false */
    boolean claim(EcomShipRetry r) {
        return retryMapper.update(Wrappers.<EcomShipRetry>lambdaUpdate().set(EcomShipRetry::getTries, r.getTries() + 1)
                .set(EcomShipRetry::getNextTime, LocalDateTime.now().plusMinutes(DELAY_MINUTES[0]))
                .eq(EcomShipRetry::getId, r.getId()).eq(EcomShipRetry::getTries, r.getTries()).eq(EcomShipRetry::getNextTime, r.getNextTime())) > 0;
    }

    EcomShipRetry get(Long id) {
        return retryMapper.selectById(id);
    }

    /** 次数已用完（上次重试中断，没有记下结果） */
    boolean exhausted(EcomShipRetry r) {
        return r.getTries() >= DELAY_MINUTES.length;
    }

    /** 本次重试是否没有记下结果：记录还在，次数和下次时间仍是占用时写入的（失败会改为按次数退避的时间，成功会删除记录） */
    boolean unresolved(EcomShipRetry claimed) {
        EcomShipRetry now = claimed == null ? null : retryMapper.selectById(claimed.getId());
        return now != null && now.getTries().equals(claimed.getTries()) && now.getNextTime().equals(claimed.getNextTime());
    }

    /** 停止自动重试并提示人工处理 */
    void giveUp(EcomShipRetry r, Collection<Long> orderIds, String message) {
        remove(r);
        if (!orderIds.isEmpty()) {
            notice(orderIds, message);
        }
    }

    void remove(EcomShipRetry r) {
        retryMapper.deleteById(r.getId());
    }

    static boolean retryable(RuntimeException e) {
        if (e instanceof ConnectorHttpException h) {
            return h.statusCode() == 429 || h.statusCode() >= 500;
        }
        if (e instanceof BizException b) {
            return "ecom.error.connectorIoError".equals(b.getMessageKey()) || EcomTokenLock.BUSY.equals(b.getMessageKey());
        }
        return true;
    }

    private void notice(Collection<Long> orderIds, String message) {
        String text = cut(EcomOrderLogService.text("ecom.text.hub.shipConfirmManual") + ": " + message);
        logService.log(orderIds, EcomOrderLogAction.SHIP_CONFIRM, text);
        orderMapper.update(Wrappers.<EcomOrder>lambdaUpdate().set(EcomOrder::getException, text).in(EcomOrder::getId, orderIds)
                .and(w -> w.isNull(EcomOrder::getException)
                        .or().likeRight(EcomOrder::getException, EcomOrderLogService.text("ecom.text.hub.shipConfirmManual"))));
    }

    private static LambdaQueryWrapper<EcomShipRetry> key(Long orderId, Long packageId) {
        return Wrappers.<EcomShipRetry>lambdaQuery().eq(EcomShipRetry::getOrderId, orderId == null ? 0L : orderId)
                .eq(EcomShipRetry::getPackageId, packageId == null ? 0L : packageId);
    }

    private static String cut(String s) {
        return s == null || s.length() <= TEXT_MAX ? s : s.substring(0, TEXT_MAX);
    }
}
