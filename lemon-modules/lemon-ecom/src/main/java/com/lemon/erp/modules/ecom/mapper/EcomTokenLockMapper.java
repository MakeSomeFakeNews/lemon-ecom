package com.lemon.erp.modules.ecom.mapper;

import org.apache.ibatis.annotations.Param;

/** 令牌刷新的互斥锁（ecom_token_lock）：锁带到期时间，持有者异常退出后自动失效 */
public interface EcomTokenLockMapper {

    /** 锁空闲或已到期时占用，返回 1 为成功 */
    int acquire(@Param("key") String key, @Param("owner") String owner, @Param("seconds") int seconds);

    /** 第一次使用时新增，已存在时抛出 DuplicateKeyException */
    int insert(@Param("key") String key, @Param("owner") String owner, @Param("seconds") int seconds);

    int release(@Param("key") String key, @Param("owner") String owner);

    int deleteOwned(@Param("key") String key, @Param("owner") String owner);

    int renew(@Param("key") String key, @Param("owner") String owner, @Param("next") String next, @Param("seconds") int seconds);
}
