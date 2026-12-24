package com.lemon.erp.modules.ecom.notify.handler;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lemon.erp.common.i18n.Messages;
import com.lemon.erp.modules.ecom.connector.HttpJson;
import com.lemon.erp.modules.ecom.entity.EcomListing;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.mapper.EcomListingMapper;
import com.lemon.erp.modules.ecom.model.EcomPlatform;
import com.lemon.erp.modules.ecom.model.ListingStatus;
import com.lemon.erp.modules.ecom.notify.model.AmzNotificationType;
import com.lemon.erp.modules.ecom.notify.service.AmzMessage;
import com.lemon.erp.modules.ecom.notify.service.AmzNotificationHandler;
import com.lemon.erp.modules.ecom.oper.service.EcomMonitorService;
import com.lemon.erp.modules.ecom.publish.connector.CompetitivePrice;
import com.lemon.erp.modules.ecom.publish.service.EcomCompetitorPriceService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 报价变化：全新商品的报价写入竞品价格快照（自动调价取最近的一条），并更新 ASIN 监控的卖家数、售价——卖家数增加时按跟卖预警。
 * 通知最多带 20 个报价
 */
@Component
@RequiredArgsConstructor
public class OfferChangeHandler implements AmzNotificationHandler {

    private final EcomListingMapper listingMapper;
    private final EcomCompetitorPriceService priceService;
    private final EcomMonitorService monitorService;

    @Override
    public Set<AmzNotificationType> types() {
        return Set.of(AmzNotificationType.ANY_OFFER_CHANGED);
    }

    @Override
    public List<Outcome> handle(EcomStore store, List<AmzMessage> messages) {
        List<Outcome> out = new ArrayList<>();
        for (AmzMessage m : messages) {
            try {
                out.add(handleOne(store, m));
            } catch (RuntimeException e) {
                out.add(Outcome.failed(e.getMessage()));
            }
        }
        return out;
    }

    private Outcome handleOne(EcomStore store, AmzMessage m) {
        JsonNode trigger = m.payload().path("OfferChangeTrigger");
        String asin = HttpJson.text(trigger, "ASIN");
        if (asin == null || !isNew(HttpJson.text(trigger, "ItemCondition"))) {
            return Outcome.ignored(Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.notify.notNewCondition"));
        }
        List<EcomListing> listings = listingMapper.selectList(Wrappers.<EcomListing>lambdaQuery().eq(EcomListing::getStoreId, store.getId())
                .eq(EcomListing::getPlatformItemId, asin).eq(EcomListing::getStatus, ListingStatus.ACTIVE));
        List<CompetitivePrice> prices = listings.stream().map(l -> parse(m.payload(), asin, l.getSellerSku(), m.sellerId())).toList();
        int saved = listings.isEmpty() ? 0 : priceService.saveApi(store, listings, prices);
        JsonNode summary = m.payload().path("Summary");
        JsonNode buybox = condition(summary.path("BuyBoxPrices"));
        BigDecimal price = buybox == null ? null : HttpJson.decimal(buybox, "ListingPrice", "Amount");
        boolean monitored = monitorService.updateOffers(EcomPlatform.AMAZON, store.getMarketplace(), asin, sellerCount(summary), price);
        if (saved == 0 && !monitored) {
            return Outcome.ignored(Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.notify.noListing", asin));
        }
        return Outcome.done(Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.notify.offersSaved", saved));
    }

    /** 报价通知 → 竞品价格：最低价不含本店（按到手价比较），购物车价含运费 */
    static CompetitivePrice parse(JsonNode p, String asin, String sellerSku, String me) {
        JsonNode summary = p.path("Summary");
        BigDecimal lowest = null;
        BigDecimal shipping = null;
        String competitor = null;
        String currency = null;
        boolean winner = false;
        for (JsonNode o : p.path("Offers")) {
            String seller = HttpJson.text(o, "SellerId");
            if (seller != null && seller.equals(me)) {
                winner = winner || o.path("IsBuyBoxWinner").asBoolean(false);
                continue;
            }
            BigDecimal price = HttpJson.decimal(o, "ListingPrice", "Amount");
            BigDecimal ship = HttpJson.decimal(o, "Shipping", "Amount");
            if (price != null && (lowest == null || total(price, ship).compareTo(total(lowest, shipping)) < 0)) {
                lowest = price;
                shipping = ship;
                competitor = seller;
                currency = HttpJson.text(o.path("ListingPrice"), "CurrencyCode");
            }
        }
        JsonNode bb = condition(summary.path("BuyBoxPrices"));
        BigDecimal buybox = null;
        if (bb != null) {
            BigDecimal landed = HttpJson.decimal(bb, "LandedPrice", "Amount");
            BigDecimal listing = HttpJson.decimal(bb, "ListingPrice", "Amount");
            buybox = landed != null ? landed : listing == null ? null : total(listing, HttpJson.decimal(bb, "Shipping", "Amount"));
            currency = currency != null ? currency : HttpJson.text(bb.path("ListingPrice"), "CurrencyCode");
        }
        return new CompetitivePrice(sellerSku, asin, lowest, shipping, buybox, winner, sellerCount(summary), competitor, currency);
    }

    /** 在售卖家数，与 ASIN 监控取数的口径一致（各成色、配送方式合计） */
    private static Integer sellerCount(JsonNode summary) {
        if (!summary.path("NumberOfOffers").isArray()) {
            return null;
        }
        int n = 0;
        for (JsonNode o : summary.path("NumberOfOffers")) {
            n += o.path("OfferCount").asInt(0);
        }
        return n;
    }

    private static JsonNode condition(JsonNode list) {
        for (JsonNode n : list) {
            if (isNew(HttpJson.text(n, "Condition"))) {
                return n;
            }
        }
        return null;
    }

    private static boolean isNew(String condition) {
        return condition == null || "new".equalsIgnoreCase(condition);
    }

    private static BigDecimal total(BigDecimal price, BigDecimal shipping) {
        return shipping == null ? price : price.add(shipping);
    }
}
