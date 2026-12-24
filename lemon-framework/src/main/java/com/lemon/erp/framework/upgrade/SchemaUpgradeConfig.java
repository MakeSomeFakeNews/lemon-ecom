package com.lemon.erp.framework.upgrade;

import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

/**
 * 数据源创建后立即升级数据库，先于任何访问数据库的组件；{@code lemon.upgrade.enabled=false} 时关闭（由运维手工执行脚本）
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "lemon.upgrade.enabled", havingValue = "true", matchIfMissing = true)
public class SchemaUpgradeConfig {

    @Bean
    static BeanPostProcessor schemaUpgradePostProcessor() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                if (bean instanceof DataSource ds) {
                    new SchemaUpgrader(ds).run();
                }
                return bean;
            }
        };
    }
}
