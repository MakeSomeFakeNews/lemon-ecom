package com.lemon.erp.modules.wms.mapper;

import org.apache.ibatis.annotations.Param;

/**
 * 单据号流水
 */
public interface WmsDocSequenceMapper {

    /**
     * 原子地创建首号 1 或递增并持有该行的排他锁直到事务结束。取号时在同一事务内读取 selectValue。
     * 借用此锁做租户内互斥时，使用与编号规则不同的键。
     */
    void lock(@Param("key") String key);

    long selectValue(@Param("key") String key);
}
