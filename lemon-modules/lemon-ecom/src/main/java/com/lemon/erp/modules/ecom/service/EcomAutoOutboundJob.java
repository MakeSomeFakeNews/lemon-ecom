package com.lemon.erp.modules.ecom.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lemon.erp.framework.data.Queries;
import com.lemon.erp.framework.job.JobHandler;
import com.lemon.erp.framework.job.JobParams;
import com.lemon.erp.modules.ecom.dto.OutboundRequest;
import com.lemon.erp.modules.ecom.entity.EcomOrder;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.mapper.EcomOrderMapper;
import com.lemon.erp.modules.ecom.model.EcomLocalStatus;
import com.lemon.erp.modules.ecom.model.EcomOrderStatus;
import com.lemon.erp.modules.ecom.model.FulfillmentType;
import com.lemon.erp.modules.ecom.owh.service.EcomOwhSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 平台配送（FBA 等）订单自动出库：开启了自动出库的店铺，平台已发货、待处理的订单从平台仓出库记账。
 * 每张订单一个事务，失败的（如平台仓库存不足）记为异常并写明原因，处理后手工出库，不会反复重试
 */
@Component
@RequiredArgsConstructor
public class EcomAutoOutboundJob implements JobHandler {

    /** 每个店铺每次最多处理的订单数，其余下次处理 */
    private static final int BATCH = 500;

    private final EcomStoreService storeService;
    private final EcomOrderMapper orderMapper;
    private final EcomOrderService orderService;

    @Override
    public String key() {
        return "ecom.autoOutbound";
    }

    @Override
    public String name() {
        return "ecom.label.autoOutboundJob";
    }

    @Override
    public String defaultCron() {
        return "0 10/30 * * * *";
    }

    @Override
    public String run(JobParams params) {
        int done = 0;
        int failed = 0;
        for (EcomStore store : storeService.autoOutbound()) {
            List<Long> ids = Queries.limit(orderMapper, Wrappers.<EcomOrder>lambdaQuery().select(EcomOrder::getId).eq(EcomOrder::getStoreId, store.getId())
                    .eq(EcomOrder::getFulfillment, FulfillmentType.PLATFORM).eq(EcomOrder::getStatus, EcomOrderStatus.SHIPPED)
                    .eq(EcomOrder::getLocalStatus, EcomLocalStatus.PENDING).orderByAsc(EcomOrder::getId), BATCH).stream().map(EcomOrder::getId).toList();
            if (!ids.isEmpty()) {
                int f = EcomOwhSupport.asSystem(() -> orderService.outbound(new OutboundRequest(ids, null, null))).size();
                failed += f;
                done += ids.size() - f;
            }
        }
        return "出库 " + done + " 张" + (failed == 0 ? "" : "，失败 " + failed + " 张（已记为异常订单）"); // i18n-ignore 任务日志存库
    }
}
