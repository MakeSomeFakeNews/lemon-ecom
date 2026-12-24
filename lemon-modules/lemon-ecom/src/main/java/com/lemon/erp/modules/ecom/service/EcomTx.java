package com.lemon.erp.modules.ecom.service;

import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.function.Supplier;

/**
 * 订单作业的事务：读已提交隔离级别。审单、打单、发货、同步都先锁定订单行再读取包裹、库存占用，MySQL 默认的可重复读会沿用
 * 等待锁之前的快照，读不到其他请求刚提交的包裹，造成重复分配。外层已有事务时加入外层事务
 */
@Component
public class EcomTx {

    private final TransactionTemplate template;

    public EcomTx(PlatformTransactionManager transactionManager) {
        this.template = new TransactionTemplate(transactionManager);
        this.template.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    public <T> T call(Supplier<T> action) {
        return template.execute(status -> action.get());
    }

    public void run(Runnable action) {
        template.executeWithoutResult(status -> action.run());
    }
}
