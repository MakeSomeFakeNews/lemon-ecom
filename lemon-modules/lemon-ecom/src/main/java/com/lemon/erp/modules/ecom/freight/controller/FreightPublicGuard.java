package com.lemon.erp.modules.ecom.freight.controller;

import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.util.ServletUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.HashMap;
import java.util.Map;

/**
 * 免登录报价接口的限制（在读取请求体之前执行）：按客户端 IP 每分钟限次，提交单独计数；请求体不超过 {@value #MAX_BODY} 字节。
 * 计数保存在本实例内存中，多实例部署时各实例分别计数
 */
class FreightPublicGuard implements HandlerInterceptor {

    static final int MAX_BODY = 64 * 1024;
    /** 每个 IP 每分钟的请求数、提交数上限 */
    static final int MAX_REQUESTS = 120;
    static final int MAX_SUBMITS = 20;
    /** 一分钟内最多记录的 IP 数，超出的不再计数，避免占用过多内存 */
    private static final int MAX_KEYS = 50_000;
    private static final long WINDOW_MILLIS = 60_000;

    private final Map<String, Integer> counts = new HashMap<>();
    private long window;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String ip = ServletUtils.getClientIp(request);
        boolean submit = !HttpMethod.GET.matches(request.getMethod());
        if (!acquire("all:" + ip, MAX_REQUESTS) || submit && !acquire("put:" + ip, MAX_SUBMITS)) {
            throw new BizException("ecom.error.freight.tooFrequent");
        }
        // 没有 Content-Length（分块传输）时长度为 -1，同样拒绝
        long length = request.getContentLengthLong();
        if (submit && (length < 0 || length > MAX_BODY)) {
            throw new BizException("ecom.error.freight.bodyTooLarge");
        }
        return true;
    }

    private synchronized boolean acquire(String key, int max) {
        long now = System.currentTimeMillis() / WINDOW_MILLIS;
        if (now != window) {
            window = now;
            counts.clear();
        }
        if (counts.size() >= MAX_KEYS && !counts.containsKey(key)) {
            return true;
        }
        return counts.merge(key, 1, Integer::sum) <= max;
    }
}
