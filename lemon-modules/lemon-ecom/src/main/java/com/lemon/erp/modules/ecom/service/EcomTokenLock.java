package com.lemon.erp.modules.ecom.service;

import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.modules.ecom.mapper.EcomTokenLockMapper;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;
import java.util.function.IntSupplier;

/**
 * 令牌刷新的互斥（多线程、多实例）：刷新令牌只能用一次的平台，同时刷新会互相作废。
 * 用带到期时间的数据库锁（条件更新，与定时任务的多实例互斥相同），占用、释放各是一个独立的短事务，
 * 请求平台期间不占用事务和行锁；等不到锁时抛出 {@link #BUSY}，下次重试
 */
@Component
public class EcomTokenLock {

    static final String BUSY = "ecom.error.tokenRefreshBusy";
    /** 锁的有效时间：大于一次令牌请求最长的耗时（超时 60 秒 + 限流重试等待 30 秒，再次请求） */
    private static final int LEASE_SECONDS = 180;
    private static final long WAIT_MILLIS = 60_000;
    private static final long POLL_MILLIS = 200;

    private final EcomTokenLockMapper mapper;
    private final TransactionTemplate tx;

    public EcomTokenLock(EcomTokenLockMapper mapper, PlatformTransactionManager transactionManager) {
        this.mapper = mapper;
        this.tx = new TransactionTemplate(transactionManager);
        this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public void run(String key, Runnable action) {
        String owner = UUID.randomUUID().toString();
        long deadline = System.currentTimeMillis() + WAIT_MILLIS;
        while (!tryAcquire(key, owner)) {
            if (System.currentTimeMillis() > deadline) {
                throw new BizException(BUSY);
            }
            try {
                Thread.sleep(POLL_MILLIS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new BizException(BUSY);
            }
        }
        try {
            action.run();
        } finally {
            tx.executeWithoutResult(s -> mapper.release(key, owner));
        }
    }

    /** 一次性业务请求不排队。占用失败直接返回，避免用户确认的操作在等待期间失效。 */
    public Lease claimOnce(String key, String busyMessage) {
        String owner = UUID.randomUUID().toString();
        if (!tryAcquire(key, owner)) {
            throw new BizException(busyMessage);
        }
        return new Lease(key, owner);
    }

    public final class Lease implements AutoCloseable {
        private final String key;
        private String owner;

        private Lease(String key, String owner) {
            this.key = key;
            this.owner = owner;
        }

        /** 每次只允许当前有效的占用者续期。更换标识使同一秒内的连续续期仍有明确的更新行数。 */
        public boolean renew(int seconds) {
            String next = UUID.randomUUID().toString();
            if (!Integer.valueOf(1).equals(tx.execute(s -> mapper.renew(key, owner, next, seconds)))) {
                return false;
            }
            owner = next;
            return true;
        }

        @Override
        public void close() {
            // 与长期复用的账号锁不同，订单键处理完即删除。超时后不能误删接管者的锁。
            tx.executeWithoutResult(s -> mapper.deleteOwned(key, owner));
        }
    }

    private boolean tryAcquire(String key, String owner) {
        return attempt(() -> mapper.acquire(key, owner, LEASE_SECONDS)) || attempt(() -> mapper.insert(key, owner, LEASE_SECONDS));
    }

    private boolean attempt(IntSupplier action) {
        try {
            return Integer.valueOf(1).equals(tx.execute(s -> action.getAsInt()));
        } catch (DuplicateKeyException | ConcurrencyFailureException e) {
            return false;
        }
    }
}
