package com.lemon.erp.modules.ecom.fba.inbound.service;

import com.lemon.erp.framework.code.DocNoCatalog;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

import static com.lemon.erp.framework.code.DocNoCatalog.Type.doc;

/**
 * FBA 入库计划的单据编号（编码规则页面可配置）：FBJ
 */
@Configuration
public class FbaInboundDocNos {

    /** FBA 入库计划 */
    public static final String PLAN = "FBJ";

    @Bean
    @Order(8)
    public DocNoCatalog ecomFbaInboundDocNoCatalog() {
        return DocNoCatalog.of("ecom.label.fbaIn.module", doc(PLAN, "ecom.label.fbaIn.plan"));
    }
}
