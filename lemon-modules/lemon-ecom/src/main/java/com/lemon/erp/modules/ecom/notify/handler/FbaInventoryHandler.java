package com.lemon.erp.modules.ecom.notify.handler;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lemon.erp.common.i18n.Messages;
import com.lemon.erp.modules.ecom.dto.PlatformStockImportRow;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.fba.entity.EcomFbaInventory;
import com.lemon.erp.modules.ecom.fba.mapper.EcomFbaInventoryMapper;
import com.lemon.erp.modules.ecom.notify.model.AmzNotificationType;
import com.lemon.erp.modules.ecom.notify.service.AmzMessage;
import com.lemon.erp.modules.ecom.notify.service.AmzNotificationHandler;
import com.lemon.erp.modules.ecom.notify.service.AmzStoreLocator;
import com.lemon.erp.modules.ecom.service.EcomPlatformStockService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * FBA 库存变化：按站点更新对应店铺的平台仓库存快照，已有库存健康记录的同时更新数量（库龄仍以报告为准）。
 * 在途 = 处理中 + 已发货 + 接收中，预留 = 仓库处理 + 仓库调拨 + 买家订单，口径与 FBA 库存报告一致
 */
@Component
@RequiredArgsConstructor
public class FbaInventoryHandler implements AmzNotificationHandler {

    private static final int SKU_MAX = 64;

    private final EcomPlatformStockService stockService;
    private final EcomFbaInventoryMapper inventoryMapper;
    private final AmzStoreLocator storeLocator;
    private final TransactionTemplate transactionTemplate;

    @Override
    public Set<AmzNotificationType> types() {
        return Set.of(AmzNotificationType.FBA_INVENTORY_AVAILABILITY_CHANGES);
    }

    @Override
    public List<Outcome> handle(EcomStore store, List<AmzMessage> messages) {
        List<AmzStoreLocator.Located> stores = storeLocator.stores();
        List<Outcome> out = new ArrayList<>();
        for (AmzMessage m : messages) {
            try {
                Integer n = transactionTemplate.execute(s -> apply(stores, store, m));
                out.add(n == null || n == 0 ? Outcome.ignored(Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.notify.noStore"))
                        : Outcome.done(Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.notify.stockUpdated", n)));
            } catch (RuntimeException e) {
                out.add(Outcome.failed(e.getMessage()));
            }
        }
        return out;
    }

    private int apply(List<AmzStoreLocator.Located> stores, EcomStore owner, AmzMessage m) {
        if (m.bizKey() == null || m.bizKey().length() > SKU_MAX) {
            return 0;
        }
        int n = 0;
        for (JsonNode row : m.payload().path("FulfillmentInventoryByMarketplace")) {
            String marketplace = row.path("MarketplaceId").asString();
            EcomStore store = AmzStoreLocator.find(stores, m.sellerId(), marketplace, owner.getId());
            if (store != null) {
                update(store, m, row.path("FulfillmentInventory"));
                n++;
            }
        }
        return n;
    }

    private void update(EcomStore store, AmzMessage m, JsonNode f) {
        BigDecimal available = qty(f, "Fulfillable");
        BigDecimal unfulfillable = qty(f, "Unfulfillable");
        JsonNode in = f.path("InboundQuantityBreakdown");
        BigDecimal inbound = qty(in, "Working").add(qty(in, "Shipped")).add(qty(in, "Receiving"));
        JsonNode r = f.path("ReservedQuantityBreakdown");
        BigDecimal reserved = qty(r, "WarehouseProcessing").add(qty(r, "WarehouseTransfer")).add(qty(r, "PendingCustomerOrder"));
        PlatformStockImportRow s = new PlatformStockImportRow();
        s.setStoreCode(store.getCode());
        s.setSellerSku(m.bizKey());
        s.setPlatformItemId(m.payload().path("ASIN").asString());
        s.setFulfillableQty(available);
        s.setInboundQty(inbound);
        s.setReservedQty(reserved);
        s.setUnfulfillableQty(unfulfillable);
        s.setSnapshotDate(LocalDate.now());
        stockService.importRow(s);
        inventoryMapper.update(Wrappers.<EcomFbaInventory>lambdaUpdate().set(EcomFbaInventory::getAvailableQty, available)
                .set(EcomFbaInventory::getInboundQty, inbound).set(EcomFbaInventory::getReservedQty, reserved)
                .set(EcomFbaInventory::getUnfulfillableQty, unfulfillable).set(EcomFbaInventory::getResearchingQty, qty(f, "Researching"))
                .eq(EcomFbaInventory::getStoreId, store.getId()).eq(EcomFbaInventory::getSellerSku, m.bizKey()));
    }

    private static BigDecimal qty(JsonNode node, String field) {
        return BigDecimal.valueOf(Math.max(0, node.path(field).asInt(0)));
    }
}
