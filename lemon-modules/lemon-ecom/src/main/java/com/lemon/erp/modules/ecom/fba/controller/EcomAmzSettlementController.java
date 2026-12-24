package com.lemon.erp.modules.ecom.fba.controller;

import com.lemon.erp.common.result.R;
import com.lemon.erp.framework.log.OperLog;
import com.lemon.erp.framework.log.OperType;
import com.lemon.erp.modules.ecom.fba.dto.FbaRequests;
import com.lemon.erp.modules.ecom.fba.entity.EcomAmzReport;
import com.lemon.erp.modules.ecom.fba.service.AmzReportService;
import com.lemon.erp.modules.ecom.fba.service.AmzSettlementService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 亚马逊结算报告 /ecom/settlement/amazon：从接口拉取、上传报告文件，写入平台结算单
 */
@RestController
@RequestMapping("/ecom/settlement/amazon")
@RequiredArgsConstructor
public class EcomAmzSettlementController {

    private final AmzSettlementService settlementService;

    /** 列出最近 90 天的结算报告并导入还没有的（含结算单已删除的） */
    @PostMapping("/sync/{storeId}")
    @PreAuthorize("@ss.hasPerm('ecom:settlement:import')")
    @OperLog(title = "拉取亚马逊结算报告", type = OperType.IMPORT) // i18n-ignore 操作日志标题存库
    public R<AmzReportService.PullResult> sync(@PathVariable Long storeId) {
        return R.ok(settlementService.pullManually(storeId));
    }

    /** 上传结算报告文件（V2 平面文件），返回报告任务，message 为需要注意的问题 */
    @PostMapping("/upload")
    @PreAuthorize("@ss.hasPerm('ecom:settlement:import')")
    @OperLog(title = "上传亚马逊结算报告", type = OperType.IMPORT) // i18n-ignore 操作日志标题存库
    public R<EcomAmzReport> upload(@Valid @RequestBody FbaRequests.SettlementUpload req) {
        return R.ok(settlementService.upload(req.storeId(), req.content()));
    }
}
