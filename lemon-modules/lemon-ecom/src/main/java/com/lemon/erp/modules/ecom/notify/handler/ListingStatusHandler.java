package com.lemon.erp.modules.ecom.notify.handler;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lemon.erp.common.i18n.Messages;
import com.lemon.erp.modules.ecom.entity.EcomListing;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.mapper.EcomListingMapper;
import com.lemon.erp.modules.ecom.model.ListingStatus;
import com.lemon.erp.modules.ecom.notify.model.AmzNotificationType;
import com.lemon.erp.modules.ecom.notify.service.AmzMessage;
import com.lemon.erp.modules.ecom.notify.service.AmzNotificationHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 在线商品状态变化：可购买（BUYABLE）为在售，已删除（DELETED）为已删除，其他为下架
 */
@Component
@RequiredArgsConstructor
public class ListingStatusHandler implements AmzNotificationHandler {

    private final EcomListingMapper listingMapper;

    @Override
    public Set<AmzNotificationType> types() {
        return Set.of(AmzNotificationType.LISTINGS_ITEM_STATUS_CHANGE);
    }

    @Override
    public List<Outcome> handle(EcomStore store, List<AmzMessage> messages) {
        List<Outcome> out = new ArrayList<>();
        for (AmzMessage m : messages) {
            ListingStatus status = status(m.payload().path("Status"));
            int n = m.bizKey() == null ? 0 : listingMapper.update(Wrappers.<EcomListing>lambdaUpdate().set(EcomListing::getStatus, status)
                    .eq(EcomListing::getStoreId, store.getId()).eq(EcomListing::getSellerSku, m.bizKey()));
            out.add(n == 0 ? Outcome.ignored(Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.notify.noListing", m.bizKey()))
                    : Outcome.done(Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.notify.listingUpdated", status.name())));
        }
        return out;
    }

    static ListingStatus status(JsonNode list) {
        ListingStatus st = ListingStatus.INACTIVE;
        for (JsonNode s : list) {
            if ("DELETED".equals(s.asString())) {
                return ListingStatus.DELETED;
            }
            if ("BUYABLE".equals(s.asString())) {
                st = ListingStatus.ACTIVE;
            }
        }
        return st;
    }
}
