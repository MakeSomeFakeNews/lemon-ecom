package com.lemon.erp.modules.ecom.fba.inbound.dto;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlan;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlanBox;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlanItem;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlanOp;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlanShipment;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * FBA 入库计划详情：表头、明细、当前步骤需要的方案快照、装箱、亚马逊货件与操作记录
 *
 * @param running 是否有操作正在亚马逊处理（页面定时刷新）
 * @param windows 送仓时间窗：货件 ID → 可选时间窗
 */
public record FbaPlanDetail(@JsonUnwrapped EcomFbaPlan plan, FbaInboundData.Address address, List<EcomFbaPlanItem> items, boolean running,
                            List<Op> ops, List<FbaInboundData.PrepDetail> prep, List<FbaInboundData.PackingOption> packingOptions,
                            List<FbaInboundData.PlacementOption> placementOptions, List<FbaInboundData.TransportOption> transportOptions,
                            Map<String, List<FbaInboundData.WindowOption>> windows, List<BoxGroup> boxGroups, List<EcomFbaPlanShipment> shipments) {

    /** 异步操作与亚马逊返回的问题 */
    public record Op(@JsonUnwrapped EcomFbaPlanOp op, List<FbaInboundData.Problem> problemList) {
    }

    /** 需要装箱的一组：分仓前为装箱组，分仓后为亚马逊货件；boxedQty 为已装箱件数 */
    public record BoxGroup(String groupId, String name, List<Sku> skus, List<EcomFbaPlanBox> boxes) {
    }

    public record Sku(String sellerSku, String title, String fnsku, BigDecimal qty, BigDecimal boxedQty) {
    }
}
