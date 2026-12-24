package com.lemon.erp.modules.ecom.customs.controller;

import com.lemon.erp.common.result.PageResult;
import com.lemon.erp.common.result.R;
import com.lemon.erp.framework.log.OperLog;
import com.lemon.erp.framework.log.OperType;
import com.lemon.erp.modules.ecom.customs.dto.CustomsRequests;
import com.lemon.erp.modules.ecom.customs.dto.CustomsViews;
import com.lemon.erp.modules.ecom.customs.entity.EcomCustomsDoc;
import com.lemon.erp.modules.ecom.customs.model.CustomsStatus;
import com.lemon.erp.modules.ecom.customs.service.EcomCustomsDocService;
import com.lemon.erp.modules.ecom.customs.service.EcomCustomsRefundService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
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

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 报关单据与出口退税测算 /ecom/customs-doc
 */
@RestController
@RequestMapping("/ecom/customs-doc")
@RequiredArgsConstructor
public class EcomCustomsDocController {

    private final EcomCustomsDocService docService;
    private final EcomCustomsRefundService refundService;

    @GetMapping
    @PreAuthorize("@ss.hasPerm('ecom:customsDoc:list')")
    public R<PageResult<EcomCustomsDoc>> page(@RequestParam(defaultValue = "1") long current, @RequestParam(defaultValue = "10") long size,
                                              @RequestParam(required = false) CustomsStatus status, @RequestParam(required = false) String destCountry,
                                              @RequestParam(required = false) String keyword) {
        return R.ok(docService.page(current, size, status, destCountry, keyword));
    }

    /** 各状态的单据数（状态标签页），条件与列表相同、不含状态 */
    @GetMapping("/status-counts")
    @PreAuthorize("@ss.hasPerm('ecom:customsDoc:list')")
    public R<Map<String, Long>> statusCounts(@RequestParam(required = false) String destCountry, @RequestParam(required = false) String keyword) {
        return R.ok(docService.statusCounts(destCountry, keyword));
    }

    /** 出口退税测算：按申报日期统计已申报、已放行的单据 */
    @GetMapping("/refund")
    @PreAuthorize("@ss.hasPerm('ecom:customsRefund:list')")
    public R<List<CustomsViews.RefundRow>> refund(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate beginDate,
                                                  @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return R.ok(refundService.summary(beginDate, endDate));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@ss.hasPerm('ecom:customsDoc:list')")
    public R<EcomCustomsDoc> get(@PathVariable Long id) {
        return R.ok(docService.detail(id));
    }

    /** 由头程货件汇总预览：商品行、缺少的物料资料、提示（不保存） */
    @PostMapping("/preview")
    @PreAuthorize("@ss.hasPerm('ecom:customsDoc:add')")
    public R<CustomsViews.Preview> preview(@Valid @RequestBody CustomsRequests.Preview req) {
        return R.ok(docService.preview(req));
    }

    @PostMapping
    @PreAuthorize("@ss.hasPerm('ecom:customsDoc:add')")
    @OperLog(title = "报关单据", type = OperType.INSERT) // i18n-ignore 操作日志标题存库
    public R<Long> create(@Valid @RequestBody CustomsRequests.Create req) {
        return R.ok(docService.create(req));
    }

    @PutMapping("/{id}")
    @PreAuthorize("@ss.hasPerm('ecom:customsDoc:edit')")
    @OperLog(title = "报关单据", type = OperType.UPDATE) // i18n-ignore 操作日志标题存库
    public R<Void> update(@PathVariable Long id, @Valid @RequestBody CustomsRequests.Header req) {
        docService.update(id, req);
        return R.ok();
    }

    /** 草稿按货件、物料资料的当前内容重新取数 */
    @PostMapping("/{id}/rebuild")
    @PreAuthorize("@ss.hasPerm('ecom:customsDoc:edit')")
    @OperLog(title = "报关单据重新取数", type = OperType.UPDATE) // i18n-ignore 操作日志标题存库
    public R<Void> rebuild(@PathVariable Long id) {
        docService.rebuild(id);
        return R.ok();
    }

    @PostMapping("/{id}/declare")
    @PreAuthorize("@ss.hasPerm('ecom:customsDoc:declare')")
    @OperLog(title = "报关单据申报", type = OperType.UPDATE) // i18n-ignore 操作日志标题存库
    public R<Void> declare(@PathVariable Long id, @Valid @RequestBody CustomsRequests.Declare req) {
        docService.declare(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/release")
    @PreAuthorize("@ss.hasPerm('ecom:customsDoc:declare')")
    @OperLog(title = "报关单据放行", type = OperType.UPDATE) // i18n-ignore 操作日志标题存库
    public R<Void> release(@PathVariable Long id, @Valid @RequestBody CustomsRequests.Release req) {
        docService.release(id, req);
        return R.ok();
    }

    /** 已申报退回草稿 */
    @PostMapping("/{id}/withdraw")
    @PreAuthorize("@ss.hasPerm('ecom:customsDoc:declare')")
    @OperLog(title = "报关单据退回草稿", type = OperType.UPDATE) // i18n-ignore 操作日志标题存库
    public R<Void> withdraw(@PathVariable Long id) {
        docService.withdraw(id);
        return R.ok();
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("@ss.hasPerm('ecom:customsDoc:declare')")
    @OperLog(title = "报关单据取消", type = OperType.UPDATE) // i18n-ignore 操作日志标题存库
    public R<Void> cancel(@PathVariable Long id) {
        docService.cancel(id);
        return R.ok();
    }

    @DeleteMapping("/{ids}")
    @PreAuthorize("@ss.hasPerm('ecom:customsDoc:remove')")
    @OperLog(title = "报关单据", type = OperType.DELETE) // i18n-ignore 操作日志标题存库
    public R<Void> delete(@PathVariable List<Long> ids) {
        docService.delete(ids);
        return R.ok();
    }
}
