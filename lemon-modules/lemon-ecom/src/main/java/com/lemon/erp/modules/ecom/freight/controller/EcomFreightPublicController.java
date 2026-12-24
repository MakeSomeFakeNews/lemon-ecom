package com.lemon.erp.modules.ecom.freight.controller;

import com.lemon.erp.common.result.R;
import com.lemon.erp.modules.ecom.freight.dto.FreightRequests;
import com.lemon.erp.modules.ecom.freight.dto.FreightViews;
import com.lemon.erp.modules.ecom.freight.service.EcomFreightPortalService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 物流商免登录报价 /ecom/public/freight-quote（SecurityConfig 放行，{@link FreightPublicGuard} 限流）。
 * 令牌放在请求头中，前端链接把它放在 # 之后，因此不会出现在网址、访问日志和 Referer 里
 */
@RestController
@RequestMapping(EcomFreightPublicController.PATH)
@RequiredArgsConstructor
public class EcomFreightPublicController {

    static final String PATH = "/ecom/public/freight-quote";
    private static final String TOKEN_HEADER = "X-Quote-Token";

    private final EcomFreightPortalService portalService;

    @GetMapping
    public R<FreightViews.PublicRfq> view(@RequestHeader(value = TOKEN_HEADER, required = false) String token) {
        return R.ok(portalService.view(token));
    }

    /** 提交 / 修改报价（整体替换自己的报价） */
    @PutMapping
    public R<Void> submit(@RequestHeader(value = TOKEN_HEADER, required = false) String token, @Valid @RequestBody FreightRequests.Quotes req) {
        portalService.submit(token, req.quotes());
        return R.ok();
    }
}
