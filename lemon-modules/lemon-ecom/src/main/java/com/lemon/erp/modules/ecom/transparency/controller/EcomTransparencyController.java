package com.lemon.erp.modules.ecom.transparency.controller;

import com.lemon.erp.common.result.PageResult;
import com.lemon.erp.common.result.R;
import com.lemon.erp.framework.log.OperLog;
import com.lemon.erp.framework.log.OperType;
import com.lemon.erp.modules.ecom.transparency.dto.TransparencyRequests;
import com.lemon.erp.modules.ecom.transparency.entity.EcomTransparencyBatch;
import com.lemon.erp.modules.ecom.transparency.entity.EcomTransparencySku;
import com.lemon.erp.modules.ecom.transparency.service.TransparencyService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 亚马逊透明计划 /ecom/transparency：SKU 登记、导入透明码、分配打印、作废
 */
@RestController
@RequestMapping("/ecom/transparency")
@RequiredArgsConstructor
public class EcomTransparencyController {

    private final TransparencyService transparencyService;

    @GetMapping
    @PreAuthorize("@ss.hasPerm('ecom:transparency:list')")
    public R<PageResult<EcomTransparencySku>> page(@RequestParam(defaultValue = "1") long current, @RequestParam(defaultValue = "10") long size,
                                                   Long storeId, String keyword, @RequestParam(defaultValue = "false") boolean lowOnly) {
        return R.ok(transparencyService.page(current, size, storeId, keyword, lowOnly));
    }

    @PostMapping
    @PreAuthorize("@ss.hasPerm('ecom:transparency:edit')")
    @OperLog(title = "透明计划 SKU", type = OperType.INSERT) // i18n-ignore 操作日志标题存库
    public R<Long> create(@Valid @RequestBody TransparencyRequests.SkuSave req) {
        return R.ok(transparencyService.create(req));
    }

    @PutMapping("/{id}")
    @PreAuthorize("@ss.hasPerm('ecom:transparency:edit')")
    @OperLog(title = "透明计划 SKU", type = OperType.UPDATE) // i18n-ignore 操作日志标题存库
    public R<Void> update(@PathVariable Long id, @Valid @RequestBody TransparencyRequests.SkuSave req) {
        transparencyService.update(id, req);
        return R.ok();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@ss.hasPerm('ecom:transparency:edit')")
    @OperLog(title = "透明计划 SKU", type = OperType.DELETE) // i18n-ignore 操作日志标题存库
    public R<Void> delete(@PathVariable Long id) {
        transparencyService.delete(id);
        return R.ok();
    }

    /** 导入透明码（请求内容较大，操作日志不保存参数） */
    @PostMapping("/import")
    @PreAuthorize("@ss.hasPerm('ecom:transparency:import')")
    @OperLog(title = "导入透明码", type = OperType.IMPORT, saveParams = false) // i18n-ignore 操作日志标题存库
    public R<TransparencyRequests.ImportResult> importCodes(@Valid @RequestBody TransparencyRequests.Import req) {
        return R.ok(transparencyService.importCodes(req));
    }

    /** 分配并返回要打印的透明码 */
    @PostMapping("/allocate")
    @PreAuthorize("@ss.hasPerm('ecom:transparency:print')")
    @OperLog(title = "分配透明码", type = OperType.UPDATE, saveResult = false) // i18n-ignore 操作日志标题存库
    public R<TransparencyRequests.Labels> allocate(@Valid @RequestBody TransparencyRequests.Allocate req) {
        return R.ok(transparencyService.allocate(req));
    }

    /** SKU 最近的导入、打印批次 */
    @GetMapping("/{id}/batches")
    @PreAuthorize("@ss.hasPerm('ecom:transparency:list')")
    public R<List<EcomTransparencyBatch>> batches(@PathVariable Long id) {
        return R.ok(transparencyService.batches(id));
    }

    /** 补打：重印原批次的码 */
    @PostMapping("/batches/{batchId}/reprint")
    @PreAuthorize("@ss.hasPerm('ecom:transparency:print')")
    @OperLog(title = "补打透明码", type = OperType.UPDATE, saveResult = false) // i18n-ignore 操作日志标题存库
    public R<TransparencyRequests.Labels> reprint(@PathVariable Long batchId) {
        return R.ok(transparencyService.reprint(batchId));
    }

    /** 作废，返回作废的数量 */
    @PostMapping("/void")
    @PreAuthorize("@ss.hasPerm('ecom:transparency:import')")
    @OperLog(title = "作废透明码", type = OperType.UPDATE) // i18n-ignore 操作日志标题存库
    public R<Integer> voidCodes(@Valid @RequestBody TransparencyRequests.VoidCodes req) {
        return R.ok(transparencyService.voidCodes(req));
    }
}
