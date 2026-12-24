package com.lemon.erp.modules.ecom.mcf.controller;

import com.lemon.erp.common.result.PageResult;
import com.lemon.erp.common.result.R;
import com.lemon.erp.framework.log.OperLog;
import com.lemon.erp.framework.log.OperType;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.mcf.dto.McfRequests;
import com.lemon.erp.modules.ecom.mcf.dto.McfViews;
import com.lemon.erp.modules.ecom.mcf.entity.EcomMcfOrder;
import com.lemon.erp.modules.ecom.mcf.model.McfStatus;
import com.lemon.erp.modules.ecom.mcf.service.McfService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 多渠道配送 /ecom/mcf：预览费用与时效、提交、同步、取消
 */
@RestController
@RequestMapping("/ecom/mcf")
@RequiredArgsConstructor
public class EcomMcfController {

    private final McfService mcfService;

    @GetMapping
    @PreAuthorize("@ss.hasPerm('ecom:mcf:list')")
    public R<PageResult<EcomMcfOrder>> page(@RequestParam(defaultValue = "1") long current, @RequestParam(defaultValue = "10") long size,
                                            Long amzStoreId, Long storeId, McfStatus status, String keyword) {
        return R.ok(mcfService.page(current, size, amzStoreId, storeId, status, keyword));
    }

    @GetMapping("/status-counts")
    @PreAuthorize("@ss.hasPerm('ecom:mcf:list')")
    public R<Map<String, Long>> statusCounts(Long amzStoreId, Long storeId, String keyword) {
        return R.ok(mcfService.statusCounts(amzStoreId, storeId, keyword));
    }

    /** 可用于配送的亚马逊店铺 */
    @GetMapping("/stores")
    @PreAuthorize("@ss.hasPerm('ecom:mcf:list') or @ss.hasPerm('ecom:mcf:add')")
    public R<List<EcomStore>> stores() {
        return R.ok(mcfService.stores());
    }

    /** 若干包裹的配送状态（包裹列表用） */
    @GetMapping("/by-packages")
    @PreAuthorize("@ss.hasPerm('ecom:package:list') or @ss.hasPerm('ecom:mcf:list')")
    public R<List<McfViews.PackageMcf>> byPackages(@RequestParam List<Long> ids) {
        return R.ok(mcfService.byPackages(ids));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@ss.hasPerm('ecom:mcf:list')")
    public R<EcomMcfOrder> get(@PathVariable Long id) {
        return R.ok(mcfService.detail(id));
    }

    /** 配送计划：各物料对应的亚马逊 SKU */
    @PostMapping("/plan")
    @PreAuthorize("@ss.hasPerm('ecom:mcf:add')")
    public R<McfViews.Plan> plan(@Valid @RequestBody McfRequests.Source src) {
        return R.ok(mcfService.plan(src));
    }

    /** 预览各时效的费用与送达时间（不产生费用） */
    @PostMapping("/preview")
    @PreAuthorize("@ss.hasPerm('ecom:mcf:add')")
    public R<List<McfViews.PreviewOption>> preview(@Valid @RequestBody McfRequests.Source src) {
        return R.ok(mcfService.preview(src));
    }

    /** 提交配送（产生真实费用） */
    @PostMapping
    @PreAuthorize("@ss.hasPerm('ecom:mcf:add')")
    @OperLog(title = "多渠道配送", type = OperType.INSERT) // i18n-ignore 操作日志标题存库
    public R<Long> create(@Valid @RequestBody McfRequests.Create req) {
        return R.ok(mcfService.create(req));
    }

    /** 同步状态，返回 配送单号 → 失败原因 */
    @PostMapping("/sync")
    @PreAuthorize("@ss.hasPerm('ecom:mcf:add')")
    @OperLog(title = "同步多渠道配送", type = OperType.OTHER) // i18n-ignore 操作日志标题存库
    public R<Map<String, String>> sync(@RequestBody List<Long> ids) {
        return R.ok(mcfService.sync(ids));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("@ss.hasPerm('ecom:mcf:cancel')")
    @OperLog(title = "取消多渠道配送", type = OperType.UPDATE) // i18n-ignore 操作日志标题存库
    public R<McfStatus> cancel(@PathVariable Long id) {
        return R.ok(mcfService.cancel(id));
    }

    /** 处理只配送了一部分的配送单：ship=true 按整单发货，false 结束配送单 */
    @PostMapping("/{id}/resolve")
    @PreAuthorize("@ss.hasPerm('ecom:mcf:cancel')")
    @OperLog(title = "处理多渠道配送异常", type = OperType.UPDATE) // i18n-ignore 操作日志标题存库
    public R<Void> resolve(@PathVariable Long id, @RequestParam boolean ship) {
        mcfService.resolve(id, ship);
        return R.ok();
    }
}
