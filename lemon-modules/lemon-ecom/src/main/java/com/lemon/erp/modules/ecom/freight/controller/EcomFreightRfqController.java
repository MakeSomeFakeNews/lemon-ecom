package com.lemon.erp.modules.ecom.freight.controller;

import com.lemon.erp.common.result.PageResult;
import com.lemon.erp.common.result.R;
import com.lemon.erp.framework.log.OperLog;
import com.lemon.erp.framework.log.OperType;
import com.lemon.erp.modules.ecom.freight.dto.FreightRequests;
import com.lemon.erp.modules.ecom.freight.dto.FreightViews;
import com.lemon.erp.modules.ecom.freight.entity.EcomFreightQuote;
import com.lemon.erp.modules.ecom.freight.entity.EcomFreightRfq;
import com.lemon.erp.modules.ecom.freight.model.FreightRfqStatus;
import com.lemon.erp.modules.ecom.freight.service.EcomFreightRfqService;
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
import java.util.Map;

/**
 * 头程询价比价 /ecom/freight-rfq。返回报价链接的接口不记录返回结果，令牌不进操作日志
 */
@RestController
@RequestMapping("/ecom/freight-rfq")
@RequiredArgsConstructor
public class EcomFreightRfqController {

    private final EcomFreightRfqService rfqService;

    @GetMapping
    @PreAuthorize("@ss.hasPerm('ecom:freightRfq:list')")
    public R<PageResult<EcomFreightRfq>> page(@RequestParam(defaultValue = "1") long current, @RequestParam(defaultValue = "10") long size,
                                              @RequestParam(required = false) FreightRfqStatus status, @RequestParam(required = false) String destCountry,
                                              @RequestParam(required = false) String keyword) {
        return R.ok(rfqService.page(current, size, status, destCountry, keyword));
    }

    /** 各状态的询价单数（状态标签页），条件与列表相同、不含状态 */
    @GetMapping("/status-counts")
    @PreAuthorize("@ss.hasPerm('ecom:freightRfq:list')")
    public R<Map<String, Long>> statusCounts(@RequestParam(required = false) String destCountry, @RequestParam(required = false) String keyword) {
        return R.ok(rfqService.statusCounts(destCountry, keyword));
    }

    /** 历史报价 */
    @GetMapping("/history")
    @PreAuthorize("@ss.hasPerm('ecom:freightRfq:list')")
    public R<PageResult<EcomFreightQuote>> history(@RequestParam(defaultValue = "1") long current, @RequestParam(defaultValue = "10") long size,
                                                   @RequestParam(required = false) String destCountry, @RequestParam(required = false) Long supplierId,
                                                   @RequestParam(required = false) String transportMode, @RequestParam(required = false) Long excludeRfqId) {
        return R.ok(rfqService.history(current, size, destCountry, supplierId, transportMode, excludeRfqId));
    }

    /** 由头程货件或发货计划带出询价内容 */
    @GetMapping("/prefill")
    @PreAuthorize("@ss.hasPerm('ecom:freightRfq:add')")
    public R<FreightViews.Prefill> prefill(@RequestParam(required = false) Long inboundId, @RequestParam(required = false) Long planId) {
        return R.ok(rfqService.prefill(inboundId, planId));
    }

    /** 可以报价的币种（启用且有汇率） */
    @GetMapping("/currencies")
    @PreAuthorize("@ss.hasPerm('ecom:freightRfq:list')")
    public R<List<String>> currencies() {
        return R.ok(rfqService.currencies());
    }

    @GetMapping("/{id}")
    @PreAuthorize("@ss.hasPerm('ecom:freightRfq:list')")
    public R<EcomFreightRfq> get(@PathVariable Long id) {
        return R.ok(rfqService.detail(id));
    }

    @PostMapping
    @PreAuthorize("@ss.hasPerm('ecom:freightRfq:add')")
    @OperLog(title = "头程询价", type = OperType.INSERT) // i18n-ignore 操作日志标题存库
    public R<Long> create(@Valid @RequestBody FreightRequests.Rfq req) {
        return R.ok(rfqService.create(req));
    }

    @PutMapping("/{id}")
    @PreAuthorize("@ss.hasPerm('ecom:freightRfq:edit')")
    @OperLog(title = "头程询价", type = OperType.UPDATE) // i18n-ignore 操作日志标题存库
    public R<Void> update(@PathVariable Long id, @Valid @RequestBody FreightRequests.Rfq req) {
        rfqService.update(id, req);
        return R.ok();
    }

    @DeleteMapping("/{ids}")
    @PreAuthorize("@ss.hasPerm('ecom:freightRfq:remove')")
    @OperLog(title = "头程询价", type = OperType.DELETE) // i18n-ignore 操作日志标题存库
    public R<Void> delete(@PathVariable List<Long> ids) {
        rfqService.delete(ids);
        return R.ok();
    }

    /** 发出询价，返回各物流商的报价链接令牌（只返回这一次） */
    @PostMapping("/{id}/invite")
    @PreAuthorize("@ss.hasPerm('ecom:freightRfq:invite')")
    @OperLog(title = "头程询价发出", type = OperType.UPDATE, saveResult = false) // i18n-ignore 操作日志标题存库
    public R<List<FreightViews.Link>> invite(@PathVariable Long id) {
        return R.ok(rfqService.invite(id));
    }

    /** 询价中追加物流商 */
    @PostMapping("/{id}/suppliers")
    @PreAuthorize("@ss.hasPerm('ecom:freightRfq:invite')")
    @OperLog(title = "头程询价追加物流商", type = OperType.UPDATE, saveResult = false) // i18n-ignore 操作日志标题存库
    public R<List<FreightViews.Link>> addSuppliers(@PathVariable Long id, @Valid @RequestBody FreightRequests.AddSuppliers req) {
        return R.ok(rfqService.addSuppliers(id, req.supplierIds()));
    }

    /** 重新生成报价链接，原链接失效 */
    @PostMapping("/{id}/suppliers/{rfqSupplierId}/link")
    @PreAuthorize("@ss.hasPerm('ecom:freightRfq:invite')")
    @OperLog(title = "头程询价报价链接", type = OperType.UPDATE, saveResult = false) // i18n-ignore 操作日志标题存库
    public R<FreightViews.Link> renewLink(@PathVariable Long id, @PathVariable Long rfqSupplierId) {
        return R.ok(rfqService.renewLink(id, rfqSupplierId));
    }

    /** 撤销报价链接 */
    @DeleteMapping("/{id}/suppliers/{rfqSupplierId}/link")
    @PreAuthorize("@ss.hasPerm('ecom:freightRfq:invite')")
    @OperLog(title = "头程询价撤销链接", type = OperType.UPDATE) // i18n-ignore 操作日志标题存库
    public R<Void> revokeLink(@PathVariable Long id, @PathVariable Long rfqSupplierId) {
        rfqService.revokeLink(id, rfqSupplierId);
        return R.ok();
    }

    /** 内部代录报价（整体替换该物流商的报价） */
    @PutMapping("/{id}/suppliers/{rfqSupplierId}/quotes")
    @PreAuthorize("@ss.hasPerm('ecom:freightRfq:quote')")
    @OperLog(title = "头程询价代录报价", type = OperType.UPDATE) // i18n-ignore 操作日志标题存库
    public R<Void> saveQuotes(@PathVariable Long id, @PathVariable Long rfqSupplierId, @Valid @RequestBody FreightRequests.Quotes req) {
        rfqService.saveQuotes(id, rfqSupplierId, req.quotes());
        return R.ok();
    }

    @PutMapping("/{id}/deadline")
    @PreAuthorize("@ss.hasPerm('ecom:freightRfq:invite')")
    @OperLog(title = "头程询价截止时间", type = OperType.UPDATE) // i18n-ignore 操作日志标题存库
    public R<Void> changeDeadline(@PathVariable Long id, @Valid @RequestBody FreightRequests.Deadline req) {
        rfqService.changeDeadline(id, req.deadline());
        return R.ok();
    }

    @PostMapping("/{id}/award")
    @PreAuthorize("@ss.hasPerm('ecom:freightRfq:award')")
    @OperLog(title = "头程询价选定", type = OperType.UPDATE) // i18n-ignore 操作日志标题存库
    public R<Void> award(@PathVariable Long id, @Valid @RequestBody FreightRequests.Award req) {
        rfqService.award(id, req.quoteId());
        return R.ok();
    }

    /** 撤销选定（还没有写回货件） */
    @PostMapping("/{id}/unaward")
    @PreAuthorize("@ss.hasPerm('ecom:freightRfq:award')")
    @OperLog(title = "头程询价撤销选定", type = OperType.UPDATE) // i18n-ignore 操作日志标题存库
    public R<Void> unaward(@PathVariable Long id) {
        rfqService.unaward(id);
        return R.ok();
    }

    /** 把选定报价的运费、渠道、承运商写回头程货件 */
    @PostMapping("/{id}/apply")
    @PreAuthorize("@ss.hasPerm('ecom:freightRfq:apply')")
    @OperLog(title = "头程询价写回货件", type = OperType.UPDATE) // i18n-ignore 操作日志标题存库
    public R<Void> apply(@PathVariable Long id, @RequestBody FreightRequests.Apply req) {
        rfqService.applyToInbound(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("@ss.hasPerm('ecom:freightRfq:edit')")
    @OperLog(title = "头程询价取消", type = OperType.UPDATE) // i18n-ignore 操作日志标题存库
    public R<Void> cancel(@PathVariable Long id) {
        rfqService.cancel(id);
        return R.ok();
    }
}
