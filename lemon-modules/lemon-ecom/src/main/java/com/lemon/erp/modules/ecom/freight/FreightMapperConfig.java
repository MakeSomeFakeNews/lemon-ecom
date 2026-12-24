package com.lemon.erp.modules.ecom.freight;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Configuration;

/**
 * 头程询价的 Mapper 在子包 freight.mapper 中，不在启动类 {@code com.lemon.erp.modules.*.mapper} 的扫描范围内，单独登记
 */
@Configuration
@MapperScan("com.lemon.erp.modules.ecom.freight.mapper")
public class FreightMapperConfig {
}
