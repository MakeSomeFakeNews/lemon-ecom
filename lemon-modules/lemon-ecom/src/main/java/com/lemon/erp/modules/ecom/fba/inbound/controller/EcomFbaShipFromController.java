package com.lemon.erp.modules.ecom.fba.inbound.controller;

import com.lemon.erp.common.result.R;
import com.lemon.erp.framework.log.OperLog;
import com.lemon.erp.framework.log.OperType;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaShipFrom;
import com.lemon.erp.modules.ecom.fba.inbound.service.FbaShipFromService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * FBA 发货地址 /ecom/fba/ship-from
 */
@RestController
@RequestMapping("/ecom/fba/ship-from")
@RequiredArgsConstructor
public class EcomFbaShipFromController {

    private final FbaShipFromService service;

    @GetMapping
    @PreAuthorize("@ss.hasPerm('ecom:fbaInbound:list')")
    public R<List<EcomFbaShipFrom>> list() {
        return R.ok(service.list());
    }

    @PostMapping
    @PreAuthorize("@ss.hasPerm('ecom:fbaInbound:address')")
    @OperLog(title = "FBA 发货地址", type = OperType.INSERT) // i18n-ignore 操作日志标题存库
    public R<Long> create(@Validated @RequestBody EcomFbaShipFrom address) {
        return R.ok(service.create(address));
    }

    @PutMapping("/{id}")
    @PreAuthorize("@ss.hasPerm('ecom:fbaInbound:address')")
    @OperLog(title = "FBA 发货地址", type = OperType.UPDATE) // i18n-ignore 操作日志标题存库
    public R<Void> update(@PathVariable Long id, @Validated @RequestBody EcomFbaShipFrom address) {
        service.update(id, address);
        return R.ok();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@ss.hasPerm('ecom:fbaInbound:address')")
    @OperLog(title = "FBA 发货地址", type = OperType.DELETE) // i18n-ignore 操作日志标题存库
    public R<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return R.ok();
    }
}
