package com.lemon.erp.modules.ecom.vat;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Configuration;

/**
 * VAT 发票的 Mapper 在子包 vat.mapper 中，不在启动类 {@code com.lemon.erp.modules.*.mapper} 的扫描范围内，单独登记
 */
@Configuration
@MapperScan("com.lemon.erp.modules.ecom.vat.mapper")
public class VatMapperConfig {
}
