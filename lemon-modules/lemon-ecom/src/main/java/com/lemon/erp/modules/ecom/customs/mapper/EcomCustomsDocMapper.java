package com.lemon.erp.modules.ecom.customs.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.lemon.erp.modules.ecom.customs.dto.CustomsViews;
import com.lemon.erp.modules.ecom.customs.entity.EcomCustomsDoc;
import com.lemon.erp.modules.ecom.customs.entity.EcomCustomsDocInbound;
import com.lemon.erp.modules.ecom.customs.model.CustomsStatus;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

public interface EcomCustomsDocMapper extends BaseMapper<EcomCustomsDoc> {

    /** @param stores 可见的店铺，null 不限制 */
    IPage<EcomCustomsDoc> selectPageList(IPage<EcomCustomsDoc> page, @Param("status") CustomsStatus status, @Param("destCountry") String destCountry,
                                         @Param("keyword") String keyword, @Param("stores") Set<Long> stores);

    /** 各状态的条数（status 传 null，条件与列表相同）：[{ status, cnt }] */
    List<Map<String, Object>> countByStatus(@Param("status") CustomsStatus status, @Param("destCountry") String destCountry,
                                            @Param("keyword") String keyword, @Param("stores") Set<Long> stores);

    /** 锁定货件，避免同一货件并发生成两张报关单据 */
    List<Long> lockInbounds(@Param("ids") Collection<Long> ids);

    /** 货件所在的未取消的报关单据 */
    List<EcomCustomsDocInbound> selectActiveByInbounds(@Param("ids") Collection<Long> ids);

    /** 申报日期范围内已申报、已放行的单据 */
    List<EcomCustomsDoc> selectRefundDocs(@Param("begin") LocalDate begin, @Param("end") LocalDate end, @Param("stores") Set<Long> stores,
                                          @Param("limit") int limit);

    /** 退税测算的物料行与已收票的采购数量、不含税金额；purchaseSince 之前的采购入库不参与 */
    List<CustomsViews.RefundLine> selectRefundLines(@Param("docIds") Collection<Long> docIds, @Param("purchaseSince") LocalDate purchaseSince);
}
