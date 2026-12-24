package com.lemon.erp.modules.ecom.wb.controller;

import com.lemon.erp.common.result.R;
import com.lemon.erp.framework.log.OperLog;
import com.lemon.erp.framework.log.OperType;
import com.lemon.erp.modules.ecom.wb.dto.WbViews;
import com.lemon.erp.modules.ecom.wb.service.WbSettlementService;
import com.lemon.erp.modules.ecom.wb.service.WbSupplyService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Wildberries（野莓）/ecom/wb：FBS 供货单与贴纸、销售报告拉取
 */
@RestController
@RequestMapping("/ecom/wb")
@RequiredArgsConstructor
public class EcomWbController {

    private static final String SUPPLY = "/supply/{supplyId:[A-Za-z0-9-]{1,64}}";

    private final WbSupplyService supplyService;
    private final WbSettlementService settlementService;

    /** 未交付和最近交付的供货单 */
    @GetMapping("/supply")
    @PreAuthorize("@ss.hasPerm('ecom:wbSupply:list')")
    public R<List<WbViews.Supply>> supplies(@RequestParam Long storeId) {
        return R.ok(supplyService.list(storeId));
    }

    /** 供货单中的订单与标识码问题 */
    @GetMapping(SUPPLY + "/orders")
    @PreAuthorize("@ss.hasPerm('ecom:wbSupply:list')")
    public R<List<WbViews.SupplyOrder>> orders(@PathVariable String supplyId, @RequestParam Long storeId) {
        return R.ok(supplyService.orders(storeId, supplyId));
    }

    /** 订单贴纸 PDF */
    @GetMapping(SUPPLY + "/stickers")
    @PreAuthorize("@ss.hasPerm('ecom:wbSupply:list')")
    public ResponseEntity<byte[]> stickers(@PathVariable String supplyId, @RequestParam Long storeId) {
        return pdf(supplyService.stickers(storeId, supplyId), supplyId + "-stickers.pdf");
    }

    /** 供货单二维码 PDF */
    @GetMapping(SUPPLY + "/barcode")
    @PreAuthorize("@ss.hasPerm('ecom:wbSupply:list')")
    public ResponseEntity<byte[]> barcode(@PathVariable String supplyId, @RequestParam Long storeId) {
        return pdf(supplyService.barcode(storeId, supplyId), supplyId + ".pdf");
    }

    /** 交付供货单 */
    @PostMapping("/supply/deliver")
    @PreAuthorize("@ss.hasPerm('ecom:wbSupply:deliver')")
    @OperLog(title = "交付野莓供货单", type = OperType.UPDATE) // i18n-ignore 操作日志标题存库
    public R<Void> deliver(@Valid @RequestBody WbViews.DeliverRequest req) {
        supplyService.deliver(req.storeId(), req.supplyId());
        return R.ok();
    }

    /** 拉取还没有导入的每周销售报告，写入平台结算单 */
    @PostMapping("/settlement/sync/{storeId}")
    @PreAuthorize("@ss.hasPerm('ecom:settlement:import')")
    @OperLog(title = "拉取野莓销售报告", type = OperType.IMPORT) // i18n-ignore 操作日志标题存库
    public R<WbViews.PullResult> pullSettlement(@PathVariable Long storeId) {
        return R.ok(settlementService.pullManually(storeId));
    }

    private static ResponseEntity<byte[]> pdf(byte[] data, String name) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename(name).build().toString()).body(data);
    }
}
