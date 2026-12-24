package com.lemon.erp.modules.ecom.notify;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Configuration;

/**
 * 亚马逊消息通知的 Mapper 在子包 notify.mapper 中，不在启动类 {@code com.lemon.erp.modules.*.mapper} 的扫描范围内，单独登记
 */
@Configuration
@MapperScan("com.lemon.erp.modules.ecom.notify.mapper")
public class NotifyMapperConfig {
}
