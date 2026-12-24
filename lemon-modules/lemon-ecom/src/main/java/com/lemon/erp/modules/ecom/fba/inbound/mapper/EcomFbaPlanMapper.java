package com.lemon.erp.modules.ecom.fba.inbound.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlan;
import com.lemon.erp.modules.ecom.fba.inbound.model.FbaPlanStatus;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** FBA 入库计划 */
public interface EcomFbaPlanMapper extends BaseMapper<EcomFbaPlan> {

    IPage<EcomFbaPlan> selectPageList(IPage<EcomFbaPlan> page, @Param("storeId") Long storeId, @Param("status") FbaPlanStatus status,
                                      @Param("keyword") String keyword);

    /** 各状态的条数（条件与列表相同、不含状态）：[{ status, cnt }] */
    List<Map<String, Object>> countByStatus(@Param("storeId") Long storeId, @Param("status") FbaPlanStatus status, @Param("keyword") String keyword);

    EcomFbaPlan selectDetail(@Param("id") Long id);

    /** 锁定计划（登记、结束操作时串行化） */
    EcomFbaPlan selectForUpdate(@Param("id") Long id);

    /** 有到期需要查询结果的操作的计划 ID */
    List<Long> selectPollDue(@Param("now") LocalDateTime now, @Param("limit") int limit);

    /** 需要同步接收数量的计划 ID：已确认运输或已完成、since 之后建立、还有没结束的货件 */
    List<Long> selectReceiptDue(@Param("since") LocalDateTime since);
}
