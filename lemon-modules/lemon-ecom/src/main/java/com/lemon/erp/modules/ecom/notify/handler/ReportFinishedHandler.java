package com.lemon.erp.modules.ecom.notify.handler;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lemon.erp.common.i18n.Messages;
import com.lemon.erp.framework.data.Queries;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.fba.entity.EcomAmzReport;
import com.lemon.erp.modules.ecom.fba.mapper.EcomAmzReportMapper;
import com.lemon.erp.modules.ecom.fba.model.AmzReportStatus;
import com.lemon.erp.modules.ecom.fba.service.AmzReportService;
import com.lemon.erp.modules.ecom.notify.model.AmzNotificationType;
import com.lemon.erp.modules.ecom.notify.service.AmzMessage;
import com.lemon.erp.modules.ecom.notify.service.AmzNotificationHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/**
 * 报告完成：立即查询对应的报告任务并取回，不用等轮询的间隔。报告 ID 按卖家账号查找（通知不带站点）
 */
@Component
@RequiredArgsConstructor
public class ReportFinishedHandler implements AmzNotificationHandler {

    private final EcomAmzReportMapper reportMapper;
    private final AmzReportService reportService;

    @Override
    public Set<AmzNotificationType> types() {
        return Set.of(AmzNotificationType.REPORT_PROCESSING_FINISHED);
    }

    @Override
    public List<Outcome> handle(EcomStore store, List<AmzMessage> messages) {
        return messages.stream().map(this::handleOne).toList();
    }

    private Outcome handleOne(AmzMessage m) {
        EcomAmzReport r = m.bizKey() == null ? null : Queries.first(reportMapper, Wrappers.<EcomAmzReport>lambdaQuery()
                .eq(EcomAmzReport::getReportId, m.bizKey()).orderByDesc(EcomAmzReport::getId));
        if (r == null) {
            return Outcome.ignored(Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.notify.noReport"));
        }
        EcomAmzReport after = reportService.poll(r.getId());
        if (after.getStatus() == AmzReportStatus.SUBMITTED || after.getStatus() == AmzReportStatus.PROCESSING) {
            return Outcome.later(LocalDateTime.now().plusMinutes(1), null);
        }
        // 报告本身失败的原因记在报告任务上
        return Outcome.done(Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.notify.reportPolled", after.getId()));
    }
}
