package com.lemon.erp.modules.ecom.connector;

import java.util.Map;

/**
 * 授权信息的读写（渠道、广告接口的上下文使用，由框架实现）：始终以数据库最新值为准
 */
public interface CredentialStore {

    /** 数据库中最新的授权 */
    Map<String, String> load();

    /**
     * 把变化的字段合并到最新的授权并保存（值为 null 的键删除），返回合并后的全部授权。
     * 授权已被清除、或刷新令牌已经和 base 不同（期间重新授权、别人已刷新）时不保存，返回数据库中的值
     *
     * @param base 调用方手里的授权
     */
    Map<String, String> save(Map<String, String> base, Map<String, String> changes);

    /** 独占执行（同一授权在全部线程、全部实例中同时只有一个在执行），不占用数据库事务 */
    void exclusive(Runnable action);
}
