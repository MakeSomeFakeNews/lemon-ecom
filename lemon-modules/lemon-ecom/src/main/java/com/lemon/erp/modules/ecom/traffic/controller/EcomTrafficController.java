package com.lemon.erp.modules.ecom.traffic.controller;

import com.lemon.erp.common.result.PageResult;
import com.lemon.erp.common.result.R;
import com.lemon.erp.framework.log.OperLog;
import com.lemon.erp.framework.log.OperType;
import com.lemon.erp.modules.ecom.traffic.dto.TrafficQuery;
import com.lemon.erp.modules.ecom.traffic.dto.TrafficSyncRequest;
import com.lemon.erp.modules.ecom.traffic.dto.TrafficViews;
import com.lemon.erp.modules.ecom.traffic.service.EcomTrafficService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 流量转化 /ecom/traffic：趋势总览、ASIN 明细、按天同步亚马逊销售与流量报告
 */
@RestController
@RequestMapping("/ecom/traffic")
@RequiredArgsConstructor
public class EcomTrafficController {

    private final EcomTrafficService trafficService;

    @GetMapping("/overview")
    @PreAuthorize("@ss.hasPerm('ecom:traffic:list')")
    public R<TrafficViews.Overview> overview(TrafficQuery query) {
        return R.ok(trafficService.overview(query));
    }

    @GetMapping
    @PreAuthorize("@ss.hasPerm('ecom:traffic:list')")
    public R<PageResult<TrafficViews.AsinRow>> page(@RequestParam(defaultValue = "1") long current, @RequestParam(defaultValue = "10") long size,
                                                    TrafficQuery query) {
        return R.ok(trafficService.page(current, size, query));
    }

    @PostMapping("/sync")
    @PreAuthorize("@ss.hasPerm('ecom:traffic:sync')")
    @OperLog(title = "同步流量数据", type = OperType.OTHER) // i18n-ignore 操作日志标题存库
    public R<Integer> sync(@Valid @RequestBody TrafficSyncRequest req) {
        return R.ok(trafficService.sync(req));
    }
}
