package com.lemon.erp.modules.ecom.mcf.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.modules.ecom.entity.EcomPackage;
import com.lemon.erp.modules.ecom.mcf.entity.EcomMcfOrder;
import com.lemon.erp.modules.ecom.mcf.mapper.EcomMcfOrderMapper;
import com.lemon.erp.modules.ecom.mcf.model.McfStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 已提交多渠道配送的包裹由亚马逊发货：在本地打单、填写运单号、取消、合并、拆分、改发货仓之前拦截，提示先取消配送单，避免重复发货
 */
@Component
@RequiredArgsConstructor
public class McfPackageGuard {

    private final EcomMcfOrderMapper mcfMapper;

    /** 包裹是否有处理中的多渠道配送单 */
    public boolean active(Long packageId) {
        return mcfMapper.exists(Wrappers.<EcomMcfOrder>lambdaQuery().eq(EcomMcfOrder::getPackageId, packageId).in(EcomMcfOrder::getStatus, McfStatus.ACTIVE));
    }

    public void check(EcomPackage p) {
        if (p != null && active(p.getId())) {
            throw new BizException("ecom.error.mcf.packageActive", p.getPackageNo());
        }
    }
}
