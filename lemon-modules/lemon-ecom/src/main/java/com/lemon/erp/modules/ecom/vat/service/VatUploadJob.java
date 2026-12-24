package com.lemon.erp.modules.ecom.vat.service;

import com.lemon.erp.framework.job.JobHandler;
import com.lemon.erp.framework.job.JobParams;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 上传 VAT 发票：每 2 分钟提交排队的发票并查询亚马逊的处理结果
 */
@Component
@RequiredArgsConstructor
public class VatUploadJob implements JobHandler {

    private final VatUploadService uploadService;

    @Override
    public String key() {
        return "ecom.vatUpload";
    }

    @Override
    public String name() {
        return "ecom.label.vat.uploadJob";
    }

    @Override
    public String defaultCron() {
        return "40 */2 * * * *";
    }

    @Override
    public String run(JobParams params) {
        return uploadService.run();
    }
}
