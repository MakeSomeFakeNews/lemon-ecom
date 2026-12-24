package com.lemon.erp.modules.ecom.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.i18n.Messages;
import com.lemon.erp.modules.ecom.connector.ChannelConnector;
import com.lemon.erp.modules.ecom.connector.ChannelShipment;
import com.lemon.erp.modules.ecom.connector.ConnectorCapability;
import com.lemon.erp.modules.ecom.connector.ConnectorContext;
import com.lemon.erp.modules.ecom.connector.ConnectorRegistry;
import com.lemon.erp.modules.ecom.connector.ShipmentResult;
import com.lemon.erp.modules.ecom.connector.ShipmentResultStatus;
import com.lemon.erp.modules.ecom.entity.EcomOrder;
import com.lemon.erp.modules.ecom.entity.EcomOrderItem;
import com.lemon.erp.modules.ecom.entity.EcomPackage;
import com.lemon.erp.modules.ecom.entity.EcomPackageItem;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.mapper.EcomOrderItemMapper;
import com.lemon.erp.modules.ecom.mapper.EcomOrderMapper;
import com.lemon.erp.modules.ecom.mapper.EcomPackageItemMapper;
import com.lemon.erp.modules.ecom.mapper.EcomPackageMapper;
import com.lemon.erp.modules.ecom.model.EcomOrderLogAction;
import com.lemon.erp.modules.ecom.model.EcomLocalStatus;
import com.lemon.erp.modules.ecom.model.EcomOrderType;
import com.lemon.erp.modules.ecom.model.EcomPackageStatus;
import com.lemon.erp.modules.ecom.model.SyncType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 多包裹订单按包裹回传发货（部分发货）：一张订单拆成多个包裹时，每个包裹发货后（事务提交后）——
 * <ul>
 *   <li>平台支持部分发货（{@link ChannelConnector#partialShipment()}：亚马逊、eBay、Shopify、TikTok Shop、Walmart、Temu）：
 *       按包裹内的订单行和件数、包裹的运单号 / 承运商 / 发货时间回传，结果记在包裹上（ship_confirm、ship_confirm_msg），失败的可在包裹上重新回传</li>
 *   <li>不支持的平台：全部包裹发完（订单已发货）后整单回传一次（运单号为最后发出的包裹）</li>
 * </ul>
 * 订单全部包裹发完后才为已发货。手工订单、补发单不回传
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EcomPartialShipService {

    private static final String JOB = "JOB";
    private static final String MANUAL = "MANUAL";
    private static final int MSG_MAX = 500;

    private final EcomOrderMapper orderMapper;
    private final EcomOrderItemMapper orderItemMapper;
    private final EcomPackageMapper packageMapper;
    private final EcomPackageItemMapper packageItemMapper;
    private final EcomStoreService storeService;
    private final ConnectorRegistry registry;
    private final EcomSyncService syncService;
    private final EcomOrderLogService orderLogService;
    private final EcomPackageService packageService;
    private final EcomTx tx;
    private final EcomShipRetryService shipRetryService;

    /**
     * 多包裹订单的一个包裹已发货
     *
     * @param allShipped 订单的全部包裹是否都已发完
     * @param byPackage  是否按包裹回传，false 为整单回传（订单只有这一个包裹）
     */
    public record PackageShippedEvent(Long orderId, Long packageId, boolean allShipped, boolean byPackage) {
    }

    /** 合并了多张订单的包裹已发货，orders 为其中各订单的回传 */
    public record MergedPackageShippedEvent(Long packageId, List<PackageShippedEvent> orders) {
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onMergedShipped(MergedPackageShippedEvent e) {
        try {
            if (handleGroup(e.packageId(), JOB, false)) {
                return;
            }
        } catch (RuntimeException ex) {
            log.warn("Shipment confirmation failed for merged package {}: {}", e.packageId(), ex.getMessage());
            return;
        }
        for (PackageShippedEvent o : e.orders()) {
            try {
                if (o.byPackage()) {
                    handle(o.orderId(), o.packageId(), o.allShipped(), JOB, false);
                } else {
                    syncService.confirmShipment(o.orderId(), JOB, false);
                }
            } catch (RuntimeException ex) {
                log.warn("Shipment confirmation failed for order {} package {}: {}", o.orderId(), o.packageId(), ex.getMessage());
            }
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onPackageShipped(PackageShippedEvent e) {
        try {
            if (!handleGroup(e.packageId(), JOB, false)) {
                handle(e.orderId(), e.packageId(), e.allShipped(), JOB, false);
            }
        } catch (RuntimeException ex) {
            log.warn("Package shipment confirmation failed for order {} package {}: {}", e.orderId(), e.packageId(), ex.getMessage());
        }
    }

    /** 包裹上「重新回传」：支持部分发货的平台按包裹回传，失败时提示原因 */
    public void retry(Long packageId) {
        EcomPackage p = packageMapper.selectById(packageId);
        if (p == null) {
            throw new BizException("ecom.error.ops.packageNotFound");
        }
        if (p.getStatus() != EcomPackageStatus.SHIPPED) {
            throw new BizException("ecom.error.ops.packageNotLabeled", p.getPackageNo());
        }
        if (handleGroup(packageId, MANUAL, true)) {
            return;
        }
        List<Long> orderIds = packageItemMapper.selectByPackageIds(List.of(packageId)).stream().map(EcomPackageItem::getOrderId).distinct().toList();
        for (Long orderId : orderIds) {
            handle(orderId, packageId, false, MANUAL, true);
        }
    }

    /**
     * 订单上「重新回传」：多包裹订单在支持部分发货的平台按包裹回传（没有回传成功的包裹，都成功过时全部重传），
     * 其他情况整单回传
     */
    public void retryOrder(Long orderId) {
        List<EcomPackage> packages = packageMapper.selectByOrderId(orderId).stream().filter(p -> p.getStatus() != EcomPackageStatus.CANCELLED).toList();
        List<EcomPackage> shipped = packages.stream().filter(p -> p.getStatus() == EcomPackageStatus.SHIPPED).toList();
        EcomOrder order = orderMapper.selectById(orderId);
        if (!shipped.isEmpty() && handleGroup(shipped.get(0).getId(), MANUAL, true)) {
            return;
        }
        if (packages.size() <= 1 || shipped.isEmpty() || order == null || !partial(storeService.get(order.getStoreId()))) {
            syncService.retryShipment(orderId);
            return;
        }
        List<EcomPackage> pending = shipped.stream().filter(p -> !Integer.valueOf(1).equals(p.getShipConfirm())).toList();
        for (EcomPackage p : pending.isEmpty() ? shipped : pending) {
            handle(orderId, p.getId(), false, MANUAL, true);
        }
    }

    /**
     * 自动重试一个包裹（合包一次提交的 orderId 为 null）
     *
     * @return false 表示已回传成功或不再需要回传
     */
    boolean retryJob(Long orderId, Long packageId) {
        EcomPackage p = packageMapper.selectById(packageId);
        if (p == null || p.getStatus() != EcomPackageStatus.SHIPPED) {
            return false;
        }
        if (orderId == null) {
            return !Integer.valueOf(1).equals(p.getShipConfirm()) && handleGroup(packageId, JOB, false);
        }
        // 合并的包裹逐单回传时，包裹上的标记是最后一张订单的结果，不能据此判断；成功的订单没有重试记录
        handle(orderId, packageId, false, JOB, false);
        return true;
    }

    private boolean partial(EcomStore store) {
        return registry.find(store.getPlatform()).map(c -> c.supports(ConnectorCapability.SHIP_CONFIRM) && c.partialShipment()).orElse(false);
    }

    /** 需要在一次调用中提交的发货：包裹、订单，以及其中的发货是否都已完成 */
    private record Group(Map<Long, EcomPackage> packages, Map<Long, EcomOrder> orders, boolean complete) {
    }

    /**
     * 从一个包裹出发，找出要一起提交的包裹和订单：平台要求合包一次提交时，包含包裹中的全部订单；
     * 平台要求拆行一次提交时，有行的件数拆开的订单包含它的全部包裹（并要等订单全部发完）
     */
    private Group groupOf(Long packageId, ChannelConnector connector) {
        Map<Long, EcomPackage> packages = new LinkedHashMap<>();
        Map<Long, EcomOrder> orders = new LinkedHashMap<>();
        boolean complete = true;
        Deque<Long> todo = new ArrayDeque<>(List.of(packageId));
        while (!todo.isEmpty()) {
            Long pid = todo.poll();
            if (packages.containsKey(pid)) {
                continue;
            }
            packages.put(pid, packageMapper.selectById(pid));
            for (Long oid : orderIdsOf(pid)) {
                boolean first = !orders.containsKey(oid);
                EcomOrder o = first ? orderMapper.selectById(oid) : orders.get(oid);
                if (o == null || o.getOrderType() == EcomOrderType.MANUAL || o.getOrderType() == EcomOrderType.RESEND) {
                    continue;
                }
                orders.put(oid, o);
                if (first && connector.wholeLineShipment() && lineSplit(oid)) {
                    complete &= o.getLocalStatus() == EcomLocalStatus.SHIPPED;
                    packageMapper.selectByOrderId(oid).stream().filter(p -> p.getStatus() != EcomPackageStatus.CANCELLED).forEach(p -> todo.add(p.getId()));
                }
            }
        }
        complete &= packages.values().stream().allMatch(p -> p.getStatus() == EcomPackageStatus.SHIPPED);
        return new Group(packages, orders, complete);
    }

    private List<Long> orderIdsOf(Long packageId) {
        return packageItemMapper.selectByPackageIds(List.of(packageId)).stream().map(EcomPackageItem::getOrderId).distinct().toList();
    }

    /** 订单是否有行的件数没有全部装在一个包裹中 */
    private boolean lineSplit(Long orderId) {
        Map<Long, BigDecimal> qty = new LinkedHashMap<>();
        orderItemMapper.selectByOrderId(orderId).forEach(i -> qty.put(i.getId(), i.getQty()));
        return packageMapper.selectByOrderId(orderId).stream().filter(p -> p.getStatus() != EcomPackageStatus.CANCELLED)
                .flatMap(p -> packageLines(orderId, p.getId()).stream()).anyMatch(l -> l.getQty().compareTo(qty.get(l.getId())) < 0);
    }

    /**
     * 平台要求一次提交的发货（合包、拆行）。拆行的订单还没有发完时先等待；人工重新回传不等待，提交已发出的包裹
     *
     * @return false 表示不需要一起提交，按原来的方式回传
     */
    private boolean handleGroup(Long packageId, String trigger, boolean strict) {
        EcomPackage first = packageMapper.selectById(packageId);
        if (first == null) {
            return false;
        }
        EcomStore store = storeService.get(first.getStoreId());
        ChannelConnector connector = registry.find(store.getPlatform()).orElse(null);
        if (store.demoStore() || connector == null || !connector.supports(ConnectorCapability.SHIP_CONFIRM)
                || !connector.combinedShipment() && !(connector.wholeLineShipment() && connector.partialShipment())) {
            return false;
        }
        Group g = groupOf(packageId, connector);
        if (g.packages().size() * g.orders().size() <= 1 && g.complete()) {
            return false;
        }
        if (!g.complete() && !strict) {
            mark(packageId, null, Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.ord.partialWaitLines"));
            return true;
        }
        List<EcomPackage> shipped = g.packages().values().stream().filter(p -> p.getStatus() == EcomPackageStatus.SHIPPED)
                .sorted(Comparator.comparing(EcomPackage::getId)).toList();
        List<ChannelShipment> shipments = new ArrayList<>();
        for (EcomPackage p : shipped) {
            for (EcomOrder o : g.orders().values()) {
                ChannelShipment s = shipmentOf(o, p);
                if (!s.items().isEmpty()) {
                    shipments.add(s);
                }
            }
        }
        if (shipments.isEmpty()) {
            return false;
        }
        String orderNos = g.orders().values().stream().map(EcomOrder::getPlatformOrderNo).collect(Collectors.joining(", "));
        String packageNos = shipped.stream().map(EcomPackage::getPackageNo).collect(Collectors.joining(", "));
        String trackingNos = shipped.stream().map(EcomPackage::getTrackingNo).collect(Collectors.joining(", "));
        LocalDateTime start = LocalDateTime.now();
        try {
            ConnectorContext ctx = syncService.requireContext(store);
            ShipmentResult r = connector.confirmShipments(ctx, shipments);
            String msg = Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.ord.partialConfirmed", orderNos, packageNos, trackingNos,
                    r == null || r.message() == null ? "" : r.message());
            boolean later = r != null && r.status() == ShipmentResultStatus.RETRY_LATER;
            shipped.forEach(p -> mark(p.getId(), later ? 0 : 1, msg));
            syncService.writeLog(store.getId(), SyncType.SHIP_CONFIRM, trigger, start, true, shipments.size(), 0, shipments.size(), msg);
            orderLogService.log(g.orders().keySet(), EcomOrderLogAction.SHIP_CONFIRM, msg);
            if (later) {
                shipRetryService.failed(store.getId(), null, packageId, g.orders().keySet(), null, msg);
            } else {
                // 同一组可能由其中任一包裹触发
                shipped.forEach(p -> shipRetryService.succeeded(null, p.getId(), g.orders().keySet()));
            }
        } catch (RuntimeException ex) {
            String msg = orderNos + " / " + packageNos + ": " + ex.getMessage();
            shipped.forEach(p -> mark(p.getId(), 0, msg));
            syncService.writeLog(store.getId(), SyncType.SHIP_CONFIRM, trigger, start, false, shipments.size(), 0, 0, msg);
            orderLogService.log(g.orders().keySet(), EcomOrderLogAction.SHIP_CONFIRM, EcomOrderLogService.text("ecom.log.shipConfirmFailed", msg));
            if (strict) {
                throw ex;
            }
            shipRetryService.failed(store.getId(), null, packageId, g.orders().keySet(), ex, msg);
        }
        return true;
    }

    /** 一张订单在一个包裹中的部分：订单副本带上包裹的运单号、承运商、发货时间和包裹号 */
    private ChannelShipment shipmentOf(EcomOrder order, EcomPackage pkg) {
        EcomOrder copy = new EcomOrder();
        BeanUtils.copyProperties(order, copy);
        copy.setTrackingNo(pkg.getTrackingNo());
        copy.setCarrier(pkg.getCarrierName());
        copy.setShipTime(pkg.getShipTime() == null ? LocalDateTime.now() : pkg.getShipTime());
        copy.setShipPackageRef(pkg.getPackageNo());
        return new ChannelShipment(copy, packageLines(order.getId(), pkg.getId()));
    }

    private void handle(Long orderId, Long packageId, boolean allShipped, String trigger, boolean strict) {
        EcomOrder order = orderMapper.selectById(orderId);
        EcomPackage pkg = packageMapper.selectById(packageId);
        if (order == null || pkg == null) {
            return;
        }
        if (order.getOrderType() == EcomOrderType.MANUAL || order.getOrderType() == EcomOrderType.RESEND) {
            if (strict) {
                throw new BizException("ecom.error.ord.manualNoShipConfirm", order.getPlatformOrderNo());
            }
            return;
        }
        EcomStore store = storeService.get(order.getStoreId());
        ChannelConnector connector = registry.find(store.getPlatform()).orElse(null);
        boolean partial = connector != null && connector.supports(ConnectorCapability.SHIP_CONFIRM) && connector.partialShipment();
        if (!partial) {
            if (strict) {
                throw new BizException("ecom.error.ord.partialShipUnsupported", store.getPlatform().name());
            }
            mark(packageId, null, Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.ord.partialWaitAll"));
            if (allShipped) {
                syncService.confirmShipment(orderId, trigger, false);
            }
            return;
        }
        // 演示店铺不回传平台（手工重新回传时提示）
        if (store.demoStore()) {
            if (strict) {
                EcomStoreService.requireReal(store);
            }
            return;
        }
        ConnectorContext ctx = storeService.context(store);
        if (ctx.credentials().isEmpty()) {
            if (strict) {
                throw new BizException("ecom.error.storeCredentialsMissing", store.getName());
            }
            mark(packageId, 0, Messages.get(Messages.DEFAULT_LOCALE, "ecom.error.storeCredentialsMissing", store.getName()));
            return;
        }
        ChannelShipment shipment = shipmentOf(order, pkg);
        LocalDateTime start = LocalDateTime.now();
        try {
            ShipmentResult r = connector.confirmShipment(ctx, shipment.order(), shipment.items());
            boolean tracked = r != null && r.hasTracking();
            if (tracked) {
                writeBackTracking(order, pkg, r);
            }
            String msg = Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.ord.partialConfirmed", order.getPlatformOrderNo(), pkg.getPackageNo(),
                    tracked ? r.trackingText() : pkg.getTrackingNo(), r == null || r.message() == null ? "" : r.message());
            boolean later = r != null && r.status() == ShipmentResultStatus.RETRY_LATER;
            mark(packageId, later ? 0 : 1, msg);
            syncService.writeLog(store.getId(), SyncType.SHIP_CONFIRM, trigger, start, true, 1, 0, 1, msg);
            orderLogService.log(orderId, EcomOrderLogAction.SHIP_CONFIRM, msg);
            if (later) {
                shipRetryService.failed(store.getId(), orderId, packageId, List.of(orderId), null, msg);
            } else {
                shipRetryService.succeeded(orderId, packageId, List.of(orderId));
            }
        } catch (RuntimeException ex) {
            String msg = order.getPlatformOrderNo() + " / " + pkg.getPackageNo() + ": " + ex.getMessage();
            mark(packageId, 0, msg);
            syncService.writeLog(store.getId(), SyncType.SHIP_CONFIRM, trigger, start, false, 1, 0, 0, msg);
            orderLogService.log(orderId, EcomOrderLogAction.SHIP_CONFIRM, EcomOrderLogService.text("ecom.log.shipConfirmFailed", msg));
            if (strict) {
                throw ex;
            }
            shipRetryService.failed(store.getId(), orderId, packageId, List.of(orderId), ex, msg);
        }
    }

    /** 平台返回的运单号写入这个包裹；订单上记的是这个包裹原来的运单号时一并更新。写入失败不影响回传结果 */
    private void writeBackTracking(EcomOrder order, EcomPackage pkg, ShipmentResult r) {
        try {
            tx.run(() -> {
                packageService.fillPlatformTracking(order.getId(), pkg.getId(), r);
                EcomPackage now = packageMapper.selectById(pkg.getId());
                orderMapper.update(Wrappers.<EcomOrder>lambdaUpdate().set(EcomOrder::getTrackingNo, now.getTrackingNo())
                        .set(EcomOrder::getCarrier, now.getCarrierName()).eq(EcomOrder::getId, order.getId())
                        .and(w -> w.isNull(EcomOrder::getTrackingNo).or().eq(EcomOrder::getTrackingNo, pkg.getTrackingNo())));
            });
        } catch (RuntimeException e) {
            log.warn("Writing platform tracking number back failed for package {}: {}", pkg.getPackageNo(), e.getMessage());
        }
    }

    /** 包裹内属于该订单的行：订单行（平台行 ID 等）的副本，数量为包裹中的件数（组合商品只计主组件行） */
    List<EcomOrderItem> packageLines(Long orderId, Long packageId) {
        Map<Long, BigDecimal> qty = new LinkedHashMap<>();
        for (EcomPackageItem pi : packageItemMapper.selectByPackageIds(List.of(packageId))) {
            if (orderId.equals(pi.getOrderId()) && (pi.getPartMain() == null || pi.getPartMain() == 1)) {
                qty.merge(pi.getOrderItemId(), pi.getQty(), BigDecimal::add);
            }
        }
        List<EcomOrderItem> out = new ArrayList<>();
        Map<Long, EcomOrderItem> items = new LinkedHashMap<>();
        orderItemMapper.selectByOrderId(orderId).forEach(i -> items.put(i.getId(), i));
        qty.forEach((itemId, q) -> {
            EcomOrderItem src = items.get(itemId);
            if (src != null) {
                EcomOrderItem c = new EcomOrderItem();
                BeanUtils.copyProperties(src, c);
                c.setQty(q);
                out.add(c);
            }
        });
        return out;
    }

    private void mark(Long packageId, Integer ok, String msg) {
        packageMapper.update(Wrappers.<EcomPackage>lambdaUpdate().set(EcomPackage::getShipConfirm, ok)
                .set(EcomPackage::getShipConfirmMsg, msg == null || msg.length() <= MSG_MAX ? msg : msg.substring(0, MSG_MAX)).eq(EcomPackage::getId, packageId));
    }
}
