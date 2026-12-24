package com.lemon.erp.modules.ecom.customs.controller;

import com.lemon.erp.common.result.PageResult;
import com.lemon.erp.common.result.R;
import com.lemon.erp.framework.log.OperLog;
import com.lemon.erp.framework.log.OperType;
import com.lemon.erp.framework.excel.ImportExecutor;
import com.lemon.erp.framework.excel.ImportRequest;
import com.lemon.erp.framework.excel.ImportResult;
import com.lemon.erp.modules.ecom.customs.dto.CustomsInfoForm;
import com.lemon.erp.modules.ecom.customs.entity.EcomMaterialCustoms;
import com.lemon.erp.modules.ecom.customs.service.EcomMaterialCustomsService;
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
 * 物料报关信息 /ecom/customs-info
 */
@RestController
@RequestMapping("/ecom/customs-info")
@RequiredArgsConstructor
public class EcomCustomsInfoController {

    private final EcomMaterialCustomsService customsService;
    private final ImportExecutor importExecutor;

    @GetMapping
    @PreAuthorize("@ss.hasPerm('ecom:customsInfo:list')")
    public R<PageResult<EcomMaterialCustoms>> page(@RequestParam(defaultValue = "1") long current, @RequestParam(defaultValue = "10") long size,
                                                   @RequestParam(required = false) String keyword, @RequestParam(required = false) String hsCode) {
        return R.ok(customsService.page(current, size, keyword, hsCode));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@ss.hasPerm('ecom:customsInfo:list')")
    public R<EcomMaterialCustoms> get(@PathVariable Long id) {
        return R.ok(customsService.detail(id));
    }

    @PostMapping
    @PreAuthorize("@ss.hasPerm('ecom:customsInfo:add')")
    @OperLog(title = "物料报关信息", type = OperType.INSERT) // i18n-ignore 操作日志标题存库
    public R<Long> create(@Valid @RequestBody CustomsInfoForm form) {
        return R.ok(customsService.create(form));
    }

    @PutMapping("/{id}")
    @PreAuthorize("@ss.hasPerm('ecom:customsInfo:edit')")
    @OperLog(title = "物料报关信息", type = OperType.UPDATE) // i18n-ignore 操作日志标题存库
    public R<Void> update(@PathVariable Long id, @Valid @RequestBody CustomsInfoForm form) {
        customsService.update(id, form);
        return R.ok();
    }

    @DeleteMapping("/{ids}")
    @PreAuthorize("@ss.hasPerm('ecom:customsInfo:remove')")
    @OperLog(title = "物料报关信息", type = OperType.DELETE) // i18n-ignore 操作日志标题存库
    public R<Void> delete(@PathVariable List<Long> ids) {
        customsService.delete(ids);
        return R.ok();
    }

    /** Excel 导入：按物料编码新增或更新，任何一行出错整批不导入 */
    @PostMapping("/import")
    @PreAuthorize("@ss.hasPerm('ecom:customsInfo:import')")
    @OperLog(title = "物料报关信息-导入", type = OperType.IMPORT, saveParams = false) // i18n-ignore 操作日志标题存库
    public R<ImportResult> importRows(@Valid @RequestBody ImportRequest<CustomsInfoForm> req) {
        return R.ok(importExecutor.run(req, customsService::importRow));
    }
}
