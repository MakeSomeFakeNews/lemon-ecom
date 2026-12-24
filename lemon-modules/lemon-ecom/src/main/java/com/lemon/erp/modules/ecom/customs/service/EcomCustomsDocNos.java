package com.lemon.erp.modules.ecom.customs.service;

import com.lemon.erp.framework.code.DocNoCatalog;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

import static com.lemon.erp.framework.code.DocNoCatalog.Type.doc;

/**
 * 报关资料的单据编号（编码规则页面可配置）：报关单据 BGD
 */
@Configuration
public class EcomCustomsDocNos {

    /** 报关单据 */
    public static final String CUSTOMS_DOC = "BGD";

    @Bean
    @Order(4)
    public DocNoCatalog ecomCustomsDocNoCatalog() {
        return DocNoCatalog.of("ecom.label.customs.module", doc(CUSTOMS_DOC, "ecom.label.customs.doc"));
    }
}
