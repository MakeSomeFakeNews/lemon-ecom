package com.lemon.erp.modules.ecom.freight.service;

import com.lemon.erp.framework.code.DocNoCatalog;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

import static com.lemon.erp.framework.code.DocNoCatalog.Type.doc;

/**
 * 头程询价的单据编号（编码规则页面可配置）：询价单 XJ
 */
@Configuration
public class EcomFreightDocNos {

    /** 头程询价单 */
    public static final String RFQ = "XJ";

    @Bean
    @Order(4)
    public DocNoCatalog ecomFreightDocNoCatalog() {
        return DocNoCatalog.of("ecom.label.freight.module", doc(RFQ, "ecom.label.freight.rfq"));
    }
}
