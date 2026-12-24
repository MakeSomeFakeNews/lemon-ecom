package com.lemon.erp.modules.ecom.notify.service;

import com.lemon.erp.common.enums.EnableStatus;
import com.lemon.erp.modules.ecom.connector.StoreCredentials;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.model.EcomPlatform;
import com.lemon.erp.modules.ecom.service.EcomStoreService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 按通知中的卖家 ID、站点找到店铺：一个卖家账号的多个站点在系统中是多个店铺，共用一个队列
 */
@Component
@RequiredArgsConstructor
public class AmzStoreLocator {

    private final EcomStoreService storeService;

    /** 店铺及其卖家 ID、站点 ID（来自授权信息，没有填写时为 null） */
    public record Located(EcomStore store, String sellerId, String marketplaceId) {
    }

    /** 启用、有授权的亚马逊店铺（不含演示店铺） */
    public List<Located> stores() {
        return storeService.all().stream()
                .filter(s -> s.getPlatform() == EcomPlatform.AMAZON && s.getStatus() == EnableStatus.ENABLED && !s.demoStore())
                .map(s -> {
                    StoreCredentials c = storeService.credentials(s);
                    String seller = s.getSellerId() != null && !s.getSellerId().isBlank() ? s.getSellerId().trim() : c.get("sellingPartnerId");
                    return new Located(s, seller, c.get("marketplaceId"));
                }).filter(l -> l.marketplaceId() != null).toList();
    }

    /**
     * 通知对应的店铺，没有返回 null
     *
     * @param defaultStoreId 队列所属的店铺：通知没有站点、店铺没有填写卖家 ID 时用它
     */
    public static EcomStore find(List<Located> stores, String sellerId, String marketplaceId, Long defaultStoreId) {
        Located own = stores.stream().filter(l -> l.store().getId().equals(defaultStoreId)).findFirst().orElse(null);
        // 队列的店铺没有卖家 ID 时视为与通知同一账号
        String ownSeller = own == null ? null : own.sellerId();
        boolean sameAccount = own != null && (sellerId == null || ownSeller == null || ownSeller.equals(sellerId));
        if (sameAccount && (marketplaceId == null || marketplaceId.equals(own.marketplaceId()))) {
            return own.store();
        }
        return stores.stream().filter(l -> sellerId != null && sellerId.equals(l.sellerId()))
                .filter(l -> marketplaceId == null || marketplaceId.equals(l.marketplaceId())).map(Located::store).findFirst().orElse(null);
    }
}
