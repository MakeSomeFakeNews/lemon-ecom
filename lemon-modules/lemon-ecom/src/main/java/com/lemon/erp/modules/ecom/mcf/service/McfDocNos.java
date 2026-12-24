package com.lemon.erp.modules.ecom.mcf.service;

import com.lemon.erp.framework.code.DocNoCatalog;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

import static com.lemon.erp.framework.code.DocNoCatalog.Type.doc;

/**
 * 多渠道配送的单据编号（编码规则页面可配置）：配送单 MCF
 */
@Configuration
public class McfDocNos {

    public static final String MCF = "MCF";

    @Bean
    @Order(6)
    public DocNoCatalog ecomMcfDocNoCatalog() {
        return DocNoCatalog.of("ecom.label.mcf.module", doc(MCF, "ecom.label.mcf.doc"));
    }
}
