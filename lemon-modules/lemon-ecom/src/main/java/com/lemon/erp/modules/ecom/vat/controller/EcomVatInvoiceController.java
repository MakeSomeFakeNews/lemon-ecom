package com.lemon.erp.modules.ecom.vat.controller;

import com.lemon.erp.common.result.PageResult;
import com.lemon.erp.common.result.R;
import com.lemon.erp.framework.log.OperLog;
import com.lemon.erp.framework.log.OperType;
import com.lemon.erp.modules.ecom.vat.dto.VatRequests;
import com.lemon.erp.modules.ecom.vat.dto.VatViews;
import com.lemon.erp.modules.ecom.vat.entity.EcomVatInvoice;
import com.lemon.erp.modules.ecom.vat.entity.EcomVatProfile;
import com.lemon.erp.modules.ecom.vat.service.VatInvoiceService;
import com.lemon.erp.modules.ecom.vat.service.VatProfileService;
import com.lemon.erp.modules.ecom.vat.service.VatUploadService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
 * VAT 发票 /ecom/vat-invoice：待开票订单、开票、贷项发票、上传到亚马逊、卖家税号
 */
@RestController
@RequestMapping("/ecom/vat-invoice")
@RequiredArgsConstructor
public class EcomVatInvoiceController {

    private final VatInvoiceService invoiceService;
    private final VatUploadService uploadService;
    private final VatProfileService profileService;

    @GetMapping
    @PreAuthorize("@ss.hasPerm('ecom:vatInvoice:list')")
    public R<PageResult<EcomVatInvoice>> page(@RequestParam(defaultValue = "1") long current, @RequestParam(defaultValue = "10") long size,
                                              VatRequests.Query query) {
        return R.ok(invoiceService.page(current, size, query));
    }

    /** 待开票的订单 */
    @GetMapping("/pending")
    @PreAuthorize("@ss.hasPerm('ecom:vatInvoice:list')")
    public R<PageResult<VatViews.PendingOrder>> pending(@RequestParam(defaultValue = "1") long current, @RequestParam(defaultValue = "10") long size,
                                                        Long storeId, String keyword,
                                                        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate beginDate,
                                                        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return R.ok(invoiceService.pending(current, size, storeId, keyword, beginDate, endDate));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@ss.hasPerm('ecom:vatInvoice:list')")
    public R<EcomVatInvoice> get(@PathVariable Long id) {
        return R.ok(invoiceService.detail(id));
    }

    @GetMapping("/{id}/pdf")
    @PreAuthorize("@ss.hasPerm('ecom:vatInvoice:list')")
    public ResponseEntity<byte[]> pdf(@PathVariable Long id) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF).body(invoiceService.pdf(id));
    }

    /** 批量开票，返回 订单号 → 失败原因 */
    @PostMapping("/generate")
    @PreAuthorize("@ss.hasPerm('ecom:vatInvoice:add')")
    @OperLog(title = "VAT 发票", type = OperType.INSERT) // i18n-ignore 操作日志标题存库
    public R<Map<String, String>> generate(@Valid @RequestBody VatRequests.Generate req) {
        return R.ok(invoiceService.generate(req));
    }

    @PostMapping("/credit")
    @PreAuthorize("@ss.hasPerm('ecom:vatInvoice:add')")
    @OperLog(title = "VAT 贷项发票", type = OperType.INSERT) // i18n-ignore 操作日志标题存库
    public R<Long> credit(@Valid @RequestBody VatRequests.Credit req) {
        return R.ok(invoiceService.credit(req));
    }

    /** 补充贷项发票的亚马逊交易号 */
    @PutMapping("/{id}/transaction")
    @PreAuthorize("@ss.hasPerm('ecom:vatInvoice:add')")
    @OperLog(title = "VAT 贷项发票", type = OperType.UPDATE) // i18n-ignore 操作日志标题存库
    public R<Void> supplement(@PathVariable Long id, @Valid @RequestBody VatRequests.Supplement req) {
        invoiceService.supplement(id, req);
        return R.ok();
    }

    /** 排队上传到亚马逊，返回 发票号 → 不能上传的原因 */
    @PostMapping("/upload")
    @PreAuthorize("@ss.hasPerm('ecom:vatInvoice:upload')")
    @OperLog(title = "上传 VAT 发票", type = OperType.OTHER) // i18n-ignore 操作日志标题存库
    public R<Map<String, String>> upload(@RequestBody List<Long> ids) {
        return R.ok(uploadService.enqueue(ids));
    }

    // ---------------------------------------------------------------- 卖家税号

    @GetMapping("/profiles")
    @PreAuthorize("@ss.hasPerm('ecom:vatInvoice:list')")
    public R<List<EcomVatProfile>> profiles() {
        return R.ok(profileService.list());
    }

    @PostMapping("/profiles")
    @PreAuthorize("@ss.hasPerm('ecom:vatInvoice:profile')")
    @OperLog(title = "卖家税号", type = OperType.INSERT) // i18n-ignore 操作日志标题存库
    public R<Long> createProfile(@Valid @RequestBody EcomVatProfile p) {
        return R.ok(profileService.create(p));
    }

    @PutMapping("/profiles/{id}")
    @PreAuthorize("@ss.hasPerm('ecom:vatInvoice:profile')")
    @OperLog(title = "卖家税号", type = OperType.UPDATE) // i18n-ignore 操作日志标题存库
    public R<Void> updateProfile(@PathVariable Long id, @Valid @RequestBody EcomVatProfile p) {
        profileService.update(id, p);
        return R.ok();
    }

    @DeleteMapping("/profiles/{id}")
    @PreAuthorize("@ss.hasPerm('ecom:vatInvoice:profile')")
    @OperLog(title = "卖家税号", type = OperType.DELETE) // i18n-ignore 操作日志标题存库
    public R<Void> deleteProfile(@PathVariable Long id) {
        profileService.delete(id);
        return R.ok();
    }
}
