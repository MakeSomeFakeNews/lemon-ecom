package com.lemon.erp.modules.wms.mapper;

import org.apache.ibatis.annotations.Param;

/**
 * 单据号流水
 */
public interface WmsDocSequenceMapper {

    /** 流水号加 1，返回影响行数（当天第一张单据时为 0） */
    int increment(@Param("key") String key);

    /** 当天第一张单据，流水号为 1；并发时可能主键冲突，由调用方重试 increment */
    void insertFirst(@Param("key") String key);

    /**
     * 锁定一个键（没有时先插入），锁持有到事务结束：借用流水表的行实现租户内的互斥，并发首次使用时不会主键冲突。
     * 键不能与编码规则标识相同
     */
    void lock(@Param("key") String key);

    long selectValue(@Param("key") String key);
}
