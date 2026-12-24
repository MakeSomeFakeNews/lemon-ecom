package com.lemon.erp.modules.ecom.aplus.controller;

import com.lemon.erp.common.result.PageResult;
import com.lemon.erp.common.result.R;
import com.lemon.erp.framework.log.OperLog;
import com.lemon.erp.framework.log.OperType;
import com.lemon.erp.modules.ecom.aplus.dto.AplusRequests;
import com.lemon.erp.modules.ecom.aplus.dto.AplusViews;
import com.lemon.erp.modules.ecom.aplus.entity.EcomAplusContent;
import com.lemon.erp.modules.ecom.aplus.model.AplusStatus;
import com.lemon.erp.modules.ecom.aplus.service.AplusService;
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
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * A+ 页面 /ecom/aplus：同步、编辑、上传图片、校验、保存到亚马逊、提交审核、撤下
 */
@RestController
@RequestMapping("/ecom/aplus")
@RequiredArgsConstructor
public class EcomAplusController {

    private final AplusService aplusService;

    @GetMapping
    @PreAuthorize("@ss.hasPerm('ecom:aplus:list')")
    public R<PageResult<EcomAplusContent>> page(@RequestParam(defaultValue = "1") long current, @RequestParam(defaultValue = "10") long size,
                                                Long storeId, AplusStatus status, String keyword) {
        return R.ok(aplusService.page(current, size, storeId, status, keyword));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@ss.hasPerm('ecom:aplus:list')")
    public R<EcomAplusContent> get(@PathVariable Long id) {
        return R.ok(aplusService.detail(id));
    }

    /** 新建（本地草稿）；内容较大，操作日志不保存参数 */
    @PostMapping
    @PreAuthorize("@ss.hasPerm('ecom:aplus:edit')")
    @OperLog(title = "A+ 页面", type = OperType.INSERT, saveParams = false) // i18n-ignore 操作日志标题存库
    public R<Long> create(@Valid @RequestBody AplusRequests.Save req) {
        return R.ok(aplusService.create(req));
    }

    @PutMapping("/{id}")
    @PreAuthorize("@ss.hasPerm('ecom:aplus:edit')")
    @OperLog(title = "A+ 页面", type = OperType.UPDATE, saveParams = false) // i18n-ignore 操作日志标题存库
    public R<Void> update(@PathVariable Long id, @Valid @RequestBody AplusRequests.Save req) {
        aplusService.update(id, req);
        return R.ok();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@ss.hasPerm('ecom:aplus:edit')")
    @OperLog(title = "A+ 页面", type = OperType.DELETE) // i18n-ignore 操作日志标题存库
    public R<Void> delete(@PathVariable Long id) {
        aplusService.delete(id);
        return R.ok();
    }

    /** 上传图片到亚马逊，返回上传标识与预览地址 */
    @PostMapping("/images")
    @PreAuthorize("@ss.hasPerm('ecom:aplus:edit')")
    @OperLog(title = "上传 A+ 图片", type = OperType.INSERT, saveParams = false) // i18n-ignore 操作日志标题存库
    public R<AplusViews.Image> upload(@RequestParam Long storeId, @RequestParam("file") MultipartFile file) {
        return R.ok(aplusService.uploadImage(storeId, file));
    }

    /** 用亚马逊的接口校验，返回错误与提醒 */
    @PostMapping("/{id}/validate")
    @PreAuthorize("@ss.hasPerm('ecom:aplus:edit')")
    public R<List<AplusViews.Issue>> validate(@PathVariable Long id) {
        return R.ok(aplusService.validate(id));
    }

    /** 保存到亚马逊（草稿） */
    @PostMapping("/{id}/push")
    @PreAuthorize("@ss.hasPerm('ecom:aplus:submit')")
    @OperLog(title = "保存 A+ 页面到亚马逊", type = OperType.UPDATE) // i18n-ignore 操作日志标题存库
    public R<Void> push(@PathVariable Long id) {
        aplusService.push(id);
        return R.ok();
    }

    /** 提交审核 */
    @PostMapping("/{id}/submit")
    @PreAuthorize("@ss.hasPerm('ecom:aplus:submit')")
    @OperLog(title = "提交 A+ 页面审核", type = OperType.UPDATE) // i18n-ignore 操作日志标题存库
    public R<Void> submit(@PathVariable Long id) {
        aplusService.submit(id);
        return R.ok();
    }

    /** 从全部 ASIN 上撤下 */
    @PostMapping("/{id}/suspend")
    @PreAuthorize("@ss.hasPerm('ecom:aplus:submit')")
    @OperLog(title = "撤下 A+ 页面", type = OperType.UPDATE) // i18n-ignore 操作日志标题存库
    public R<Void> suspend(@PathVariable Long id) {
        aplusService.suspend(id);
        return R.ok();
    }

    /** 从亚马逊同步一个店铺的页面 */
    @PostMapping("/sync")
    @PreAuthorize("@ss.hasPerm('ecom:aplus:edit')")
    @OperLog(title = "同步 A+ 页面", type = OperType.OTHER) // i18n-ignore 操作日志标题存库
    public R<AplusViews.SyncOutcome> sync(@RequestParam Long storeId) {
        return R.ok(aplusService.sync(storeId));
    }
}
