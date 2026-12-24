package com.lemon.erp.modules.ecom.notify.handler;

import com.lemon.erp.common.i18n.Messages;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.notify.model.AmzNotificationType;
import com.lemon.erp.modules.ecom.notify.service.AmzMessage;
import com.lemon.erp.modules.ecom.notify.service.AmzNotificationHandler;
import com.lemon.erp.modules.ecom.vat.service.VatUploadService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/**
 * Feed 处理完成：立即查询 VAT 发票上传的结果，其他来源的 Feed 忽略
 */
@Component
@RequiredArgsConstructor
public class FeedFinishedHandler implements AmzNotificationHandler {

    private final VatUploadService uploadService;

    @Override
    public Set<AmzNotificationType> types() {
        return Set.of(AmzNotificationType.FEED_PROCESSING_FINISHED);
    }

    @Override
    public List<Outcome> handle(EcomStore store, List<AmzMessage> messages) {
        return messages.stream().map(m -> uploadService.pollByFeedId(m.bizKey())
                ? Outcome.done(Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.notify.feedPolled"))
                : Outcome.ignored(Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.notify.feedUnknown"))).toList();
    }
}
