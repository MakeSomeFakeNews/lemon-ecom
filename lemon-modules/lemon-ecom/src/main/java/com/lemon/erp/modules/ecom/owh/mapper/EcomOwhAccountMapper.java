package com.lemon.erp.modules.ecom.owh.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.lemon.erp.common.enums.EnableStatus;
import com.lemon.erp.modules.ecom.owh.entity.EcomOwhAccount;
import com.lemon.erp.modules.ecom.owh.model.OwhProvider;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface EcomOwhAccountMapper extends BaseMapper<EcomOwhAccount> {

    record OrderEvidence(String refNo, String orderNo, String owhCode) {
    }

    /** 有本地受理回执的历史调拨或包裹。精确核实大小写后才可作为原账号的业务证据。 */
    List<OrderEvidence> selectOrderEvidence(@Param("accountId") Long accountId, @Param("refNo") String refNo,
                                           @Param("orderNo") String orderNo);

    /** 持有账号或仓库映射的行锁时，检查尚需核对原账号、仓库的调拨。 */
    boolean hasOpenTransfer(@Param("accountId") Long accountId, @Param("mappingId") Long mappingId);

    IPage<EcomOwhAccount> selectPageList(IPage<EcomOwhAccount> page, @Param("keyword") String keyword, @Param("provider") OwhProvider provider,
                                        @Param("status") EnableStatus status);
}
