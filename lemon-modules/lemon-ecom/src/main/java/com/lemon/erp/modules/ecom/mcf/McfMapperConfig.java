package com.lemon.erp.modules.ecom.mcf;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Configuration;

/**
 * 多渠道配送的 Mapper 在子包 mcf.mapper 中，不在启动类 {@code com.lemon.erp.modules.*.mapper} 的扫描范围内，单独登记
 */
@Configuration
@MapperScan("com.lemon.erp.modules.ecom.mcf.mapper")
public class McfMapperConfig {
}
