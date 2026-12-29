package com.lemon.erp.modules.ecom.owh.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.modules.ecom.entity.EcomPackage;
import com.lemon.erp.modules.ecom.owh.entity.EcomOwhOutbound;
import com.lemon.erp.modules.ecom.owh.entity.EcomOwhWarehouse;
import com.lemon.erp.modules.ecom.owh.mapper.EcomOwhOutboundMapper;
import com.lemon.erp.modules.ecom.owh.mapper.EcomOwhWarehouseMapper;
import com.lemon.erp.modules.ecom.owh.model.OwhOutboundStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 包裹打单的海外仓拦截（EcomPackageService 调用）：发货仓是海外仓的包裹不在本地向物流商申请运单号（推送海外仓出库单）；
 * 已推送海外仓（推送中 / 处理中 / 截单中 / 已出库）或推送结果未确认的包裹要先在「海外仓出库」中取消出库单才能取消包裹
 */
@Component
@RequiredArgsConstructor
public class OwhPackageGuard {

    private final EcomOwhWarehouseMapper mappingMapper;
    private final EcomOwhOutboundMapper outboundMapper;

    /** 是否海外仓（已映射）的包裹 */
    public boolean isOverseas(EcomPackage p) {
        return p != null && p.getWarehouseId() != null && mappingMapper.exists(Wrappers.<EcomOwhWarehouse>lambdaQuery()
                .eq(EcomOwhWarehouse::getWarehouseId, p.getWarehouseId()));
    }

    /** 本地申请运单号前：海外仓的包裹提示推送海外仓 */
    public void checkLocalLabel(EcomPackage p) {
        if (isOverseas(p)) {
            throw new BizException("ecom.error.owh.packageIsOverseas", p.getPackageNo());
        }
    }

    /**
     * 包裹是否被海外仓占用：推送中 / 处理中 / 截单中 / 已出库，或推送失败但结果未确认（请求已发出，服务商可能已经收到），
     * 或有待核对的服务商单（占用被接手后才返回受理的，不论出库单状态）。
     * 占用时不能释放、取消、改仓、拆合。一次查询判断，避免两次查询之间状态在推送失败与推送中之间变化
     */
    public boolean occupied(Long packageId) {
        return outboundMapper.exists(Wrappers.<EcomOwhOutbound>lambdaQuery().eq(EcomOwhOutbound::getPackageId, packageId)
                .and(w -> w.in(EcomOwhOutbound::getStatus, OwhOutboundStatus.PUSHING, OwhOutboundStatus.PUSHED, OwhOutboundStatus.INTERCEPTING,
                        OwhOutboundStatus.OUTBOUND).or(x -> x.eq(EcomOwhOutbound::getStatus, OwhOutboundStatus.FAILED).eq(EcomOwhOutbound::getUnconfirmed, 1))
                        .or().isNotNull(EcomOwhOutbound::getLateOrderNo)));
    }

    /** 取消、改仓、拆分、合并包裹前：被海外仓占用时提示先取消出库单（结果未确认的取消时向服务商核实） */
    public void checkCancel(EcomPackage p) {
        if (p != null && occupied(p.getId())) {
            if (outboundMapper.exists(Wrappers.<EcomOwhOutbound>lambdaQuery().eq(EcomOwhOutbound::getPackageId, p.getId())
                    .isNotNull(EcomOwhOutbound::getLateOrderNo))) {
                throw new BizException("ecom.error.owh.packageLate", p.getPackageNo());
            }
            throw new BizException(failed(p.getId()) ? "ecom.error.owh.packagePushUnconfirmed" : "ecom.error.owh.packagePushed", p.getPackageNo());
        }
    }

    private boolean failed(Long packageId) {
        return outboundMapper.exists(Wrappers.<EcomOwhOutbound>lambdaQuery().eq(EcomOwhOutbound::getPackageId, packageId)
                .eq(EcomOwhOutbound::getStatus, OwhOutboundStatus.FAILED));
    }

    /** 改由其他渠道（多渠道配送）发货前：推送失败的出库单都要先取消，避免之后又被重推 */
    public void checkReroute(EcomPackage p) {
        checkCancel(p);
        if (p != null && failed(p.getId())) {
            throw new BizException("ecom.error.owh.packagePushUnconfirmed", p.getPackageNo());
        }
    }
}
