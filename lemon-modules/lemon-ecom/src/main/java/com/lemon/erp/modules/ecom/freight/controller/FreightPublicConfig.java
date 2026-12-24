package com.lemon.erp.modules.ecom.freight.controller;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 免登录报价接口的限流与请求体限制
 */
@Configuration
public class FreightPublicConfig implements WebMvcConfigurer {

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new FreightPublicGuard()).addPathPatterns(EcomFreightPublicController.PATH);
    }
}
