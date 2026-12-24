package com.lemon.erp.modules.ecom.fba.service;

import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.fba.connector.TsvReport;
import com.lemon.erp.modules.ecom.fba.model.AmzReportType;

import java.time.LocalDate;
import java.util.Set;

/**
 * 亚马逊报告的处理器（Spring Bean）：报告下载 / 上传并解析后，按报告类型交给对应的处理器写入业务数据
 */
public interface AmzReportHandler {

    /** 处理的报告类型 */
    Set<AmzReportType> types();

    /**
     * 处理结果
     *
     * @param rows    报告行数
     * @param applied 写入 / 更新的条数
     * @param message 需要用户注意的说明（默认语言，存在任务上），没有为 null
     * @param refNo   写入的单据编号，没有为 null
     */
    record Outcome(int rows, int applied, String message, String refNo) {
    }

    /** 处理报告原文：默认按制表符解析后交给 {@link #apply}；JSON 等其他格式的报告覆盖本方法 */
    default Outcome process(EcomStore store, AmzReportType type, String text, LocalDate snapshotDate) {
        TsvReport report = TsvReport.parse(text);
        return new Outcome(report.rows().size(), apply(store, type, report, snapshotDate), null, null);
    }

    /**
     * 写入报告数据（实现方自己管理事务）
     *
     * @param snapshotDate 快照日期（库存类报告没有日期列时使用，一般为今天）
     * @return 写入 / 更新的条数
     */
    default int apply(EcomStore store, AmzReportType type, TsvReport report, LocalDate snapshotDate) {
        throw new UnsupportedOperationException(type.name());
    }
}
