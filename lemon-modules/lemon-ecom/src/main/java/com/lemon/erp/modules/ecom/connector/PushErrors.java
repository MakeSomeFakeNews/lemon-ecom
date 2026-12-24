package com.lemon.erp.modules.ecom.connector;

import com.lemon.erp.common.exception.BizException;

import java.util.ArrayList;
import java.util.List;

/**
 * 批量回传（库存）中的部分失败：单个商品被平台拒绝时记下原因、继续回传其余商品，最后一并报错；
 * 限流、网络错误与商品无关，直接抛出，不再继续请求
 */
final class PushErrors {

    private final String platform;
    private final List<String> errors = new ArrayList<>();

    PushErrors(String platform) {
        this.platform = platform;
    }

    void add(String what, String reason) {
        errors.add(what + ": " + reason);
    }

    /** 执行一次调用，平台拒绝（connectorCallFailed）时记录原因，其他错误抛出。返回是否成功 */
    boolean run(String what, Runnable call) {
        try {
            call.run();
            return true;
        } catch (BizException e) {
            if (!rejected(e)) {
                throw e;
            }
            Object[] args = e.getArgs();
            add(what, args != null && args.length > 1 ? String.valueOf(args[1]) : e.getMessageKey());
            return false;
        }
    }

    /** 平台处理了请求但拒绝（与限流、网络、授权错误区分） */
    static boolean rejected(BizException e) {
        return "ecom.error.connectorCallFailed".equals(e.getMessageKey());
    }

    void throwIfAny() {
        if (!errors.isEmpty()) {
            throw new BizException("ecom.error.connectorCallFailed", platform, HttpJson.abbreviate(String.join("; ", errors)));
        }
    }
}
