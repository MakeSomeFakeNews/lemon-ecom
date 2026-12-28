package com.lemon.erp.modules.ecom.mcf.service;

import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.util.Decimals;
import com.lemon.erp.modules.ecom.entity.EcomOrder;
import com.lemon.erp.modules.ecom.entity.EcomOrderItem;
import com.lemon.erp.modules.ecom.entity.EcomPackage;
import com.lemon.erp.modules.ecom.entity.EcomPackageItem;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.fba.service.FbaSupport;
import com.lemon.erp.modules.ecom.mapper.EcomOrderItemMapper;
import com.lemon.erp.modules.ecom.mapper.EcomOrderMapper;
import com.lemon.erp.modules.ecom.mapper.EcomPackageItemMapper;
import com.lemon.erp.modules.ecom.mapper.EcomPackageMapper;
import com.lemon.erp.modules.ecom.mcf.connector.AmazonOutboundClient;
import com.lemon.erp.modules.ecom.mcf.dto.McfRequests;
import com.lemon.erp.modules.ecom.mcf.dto.McfViews;
import com.lemon.erp.modules.ecom.mcf.mapper.EcomMcfOrderMapper;
import com.lemon.erp.modules.ecom.owh.service.OwhPackageGuard;
import com.lemon.erp.modules.ecom.model.EcomLocalStatus;
import com.lemon.erp.modules.ecom.model.EcomOrderStatus;
import com.lemon.erp.modules.ecom.model.EcomOrderType;
import com.lemon.erp.modules.ecom.model.EcomPackageStatus;
import com.lemon.erp.modules.ecom.model.EcomPlatform;
import com.lemon.erp.modules.ecom.model.FulfillmentType;
import com.lemon.erp.modules.ecom.service.EcomOutboundSupport;
import com.lemon.erp.modules.ecom.service.EcomStoreService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 多渠道配送的准备：确定要配送的包裹 / 订单和物料数量，按在线商品映射换算为亚马逊 SKU 的件数，整理收件地址
 */
@Component
@RequiredArgsConstructor
public class McfSourceResolver {

    /** 地址每行的长度（亚马逊的面单按 60 个字符打印） */
    private static final int LINE_MAX = 60;

    private final FbaSupport support;
    private final EcomPackageMapper packageMapper;
    private final EcomPackageItemMapper packageItemMapper;
    private final EcomOrderMapper orderMapper;
    private final EcomOrderItemMapper orderItemMapper;
    private final EcomOutboundSupport outboundSupport;
    private final EcomMcfOrderMapper mcfMapper;
    private final McfPackageGuard guard;
    private final OwhPackageGuard owhGuard;

    /**
     * @param pkg   待打单的包裹，缺货订单还没有包裹时为 null
     * @param need  物料 → 数量
     * @param names 物料 → 编码 名称
     */
    public record Resolved(EcomPackage pkg, List<EcomOrder> orders, Map<Long, BigDecimal> need, Map<Long, String> names) {

        public String orderNos() {
            return orders.stream().map(EcomOrder::getPlatformOrderNo).collect(Collectors.joining(","));
        }
    }

    /** 可用于配送的亚马逊店铺：启用、不是演示店铺、设置了平台仓 */
    public EcomStore amazonStore(Long id) {
        EcomStore s = support.amazonStore(id);
        EcomStoreService.requireReal(s);
        if (s.getPlatformWarehouseId() == null) {
            throw new BizException("ecom.error.mcf.noPlatformWarehouse", s.getName());
        }
        return s;
    }

    public Resolved resolve(McfRequests.Source src) {
        if (src.packageId() != null) {
            return ofPackage(packageMapper.selectById(src.packageId()));
        }
        EcomOrder o = src.orderId() == null ? null : orderMapper.selectById(src.orderId());
        if (o == null) {
            throw new BizException("ecom.error.orderNotFound");
        }
        List<EcomPackage> active = packageMapper.selectByOrderId(o.getId()).stream().filter(p -> p.getStatus() != EcomPackageStatus.CANCELLED).toList();
        if (active.size() == 1) {
            return ofPackage(active.get(0));
        }
        if (!active.isEmpty()) {
            throw new BizException("ecom.error.mcf.multiPackage", o.getPlatformOrderNo());
        }
        // 没有包裹：只有审核过、本地缺货的订单可以直接改由 FBA 配送，待审核的要先审核
        if (o.getLocalStatus() != EcomLocalStatus.OUT_OF_STOCK) {
            throw new BizException("ecom.error.mcf.orderNotReady", o.getPlatformOrderNo());
        }
        checkOrders(List.of(o));
        Map<Long, BigDecimal> need = new LinkedHashMap<>();
        Map<Long, String> names = new LinkedHashMap<>();
        for (EcomOrderItem it : outboundSupport.attachParts(orderItemMapper.selectByOrderId(o.getId()))) {
            if (!EcomOutboundSupport.mapped(it)) {
                throw new BizException("ecom.error.orderSkuUnmapped", it.getSellerSku());
            }
            if (EcomOutboundSupport.isBundle(it)) {
                it.getParts().forEach(p -> add(need, names, p.getMaterialId(), p.getMaterialQty(), p.getMaterialCode(), p.getMaterialName()));
            } else {
                add(need, names, it.getMaterialId(), it.getMaterialQty(), it.getMaterialCode(), it.getMaterialName());
            }
        }
        return new Resolved(null, List.of(o), need, names);
    }

    private Resolved ofPackage(EcomPackage p) {
        if (p == null) {
            throw new BizException("ecom.error.ops.packageNotFound");
        }
        if (p.getStatus() != EcomPackageStatus.WAIT_LABEL) {
            throw new BizException("ecom.error.ops.packageStatusNotAllow", p.getPackageNo());
        }
        guard.check(p);
        owhGuard.checkReroute(p);
        List<EcomPackageItem> items = packageItemMapper.selectByPackageIds(List.of(p.getId()));
        Set<Long> ids = items.stream().map(EcomPackageItem::getOrderId).collect(Collectors.toCollection(LinkedHashSet::new));
        if (ids.isEmpty()) {
            throw new BizException("ecom.error.ops.packageEmpty", p.getPackageNo());
        }
        List<EcomOrder> orders = orderMapper.selectByIds(ids).stream().sorted(Comparator.comparing(EcomOrder::getId)).toList();
        checkOrders(orders);
        Map<Long, BigDecimal> need = new LinkedHashMap<>();
        Map<Long, String> names = new LinkedHashMap<>();
        items.forEach(i -> add(need, names, i.getMaterialId(), i.getMaterialQty(), i.getMaterialCode(), i.getMaterialName()));
        return new Resolved(p, orders, need, names);
    }

    private static void add(Map<Long, BigDecimal> need, Map<Long, String> names, Long materialId, BigDecimal qty, String code, String name) {
        need.merge(materialId, qty, BigDecimal::add);
        names.putIfAbsent(materialId, (Objects.toString(code, "") + " " + Objects.toString(name, "")).trim());
    }

    /** 只配送其他平台的自发货订单（以及手工单、补发单）；亚马逊自己的订单由店铺直接发货 */
    private void checkOrders(List<EcomOrder> orders) {
        for (EcomOrder o : orders) {
            if (o.getLocalStatus() == EcomLocalStatus.ON_HOLD) {
                throw new BizException("ecom.error.ops.packageOrderOnHold", o.getPlatformOrderNo(), Objects.toString(o.getHoldReason(), "-"));
            }
            if (o.getLocalStatus() == EcomLocalStatus.CLOSED || o.getStatus() == EcomOrderStatus.CANCELLED || o.getStatus() == EcomOrderStatus.REFUNDED) {
                throw new BizException("ecom.error.ops.packageOrderCancelled", o.getPlatformOrderNo());
            }
            boolean own = o.getOrderType() == EcomOrderType.MANUAL || o.getOrderType() == EcomOrderType.RESEND;
            if (o.getFulfillment() != FulfillmentType.SELLER || !own && support.store(o.getStoreId()).getPlatform() == EcomPlatform.AMAZON) {
                throw new BizException("ecom.error.mcf.orderNotSupported", o.getPlatformOrderNo());
            }
        }
    }

    // ---------------------------------------------------------------- SKU 与件数

    /** 各物料选用的亚马逊 SKU 与件数；没有可用 SKU 的行 sellerSku 为 null */
    public List<McfViews.PlanLine> lines(Resolved r, EcomStore amz, Map<Long, String> chosen) {
        Map<Long, List<McfViews.SkuOption>> options = mcfMapper.selectSkuOptions(amz.getId(), r.need().keySet()).stream()
                .collect(Collectors.groupingBy(McfViews.SkuOption::getMaterialId));
        List<McfViews.PlanLine> out = new ArrayList<>();
        r.need().forEach((materialId, qty) -> {
            // 只有能整除多件装数量的才可用
            List<McfViews.SkuOption> usable = options.getOrDefault(materialId, List.of()).stream().filter(o -> units(qty, o) != null).toList();
            String want = chosen == null ? null : chosen.get(materialId);
            McfViews.SkuOption pick = want == null ? usable.stream().max(Comparator.comparing((McfViews.SkuOption o) -> enough(o, qty))
                            .thenComparing(o -> Decimals.nz(o.getFulfillableQty()))).orElse(null)
                    : usable.stream().filter(o -> want.equals(o.getSellerSku())).findFirst()
                    .orElseThrow(() -> new BizException("ecom.error.mcf.skuInvalid", want));
            out.add(new McfViews.PlanLine(materialId, r.names().get(materialId), qty, pick == null ? null : pick.getSellerSku(),
                    pick == null ? null : units(qty, pick), usable));
        });
        return out;
    }

    private static boolean enough(McfViews.SkuOption o, BigDecimal qty) {
        return Decimals.nz(o.getFulfillableQty()).multiply(pack(o.getPackQty())).compareTo(qty) >= 0;
    }

    private static Integer units(BigDecimal qty, McfViews.SkuOption o) {
        BigDecimal[] d = qty.divideAndRemainder(pack(o.getPackQty()));
        return d[1].signum() == 0 && d[0].signum() > 0 ? d[0].intValue() : null;
    }

    /** 多件装数量，没有设置时为 1 */
    private static BigDecimal pack(BigDecimal packQty) {
        return packQty == null || packQty.signum() <= 0 ? BigDecimal.ONE : packQty;
    }

    /** 提交用的明细：每种物料都要有 SKU */
    public static List<AmazonOutboundClient.Item> items(List<McfViews.PlanLine> lines, EcomStore amz) {
        List<String> missing = lines.stream().filter(l -> l.sellerSku() == null).map(McfViews.PlanLine::materialName).toList();
        if (!missing.isEmpty()) {
            throw new BizException("ecom.error.mcf.noSku", amz.getName(), String.join("; ", missing));
        }
        return lines.stream().map(l -> new AmazonOutboundClient.Item(String.valueOf(l.materialId()), l.sellerSku(), l.qty())).toList();
    }

    // ---------------------------------------------------------------- 地址

    /** 收件地址：取第一个订单（合并的包裹收件人相同），缺少必填项时提示 */
    public static AmazonOutboundClient.Address address(EcomOrder o) {
        if (!StringUtils.hasText(o.getShipName()) || !StringUtils.hasText(o.getShipAddress()) || !StringUtils.hasText(o.getShipPostcode())
                || !StringUtils.hasText(o.getShipCountry())) {
            throw new BizException("ecom.error.mcf.addressIncomplete", o.getPlatformOrderNo());
        }
        return new AmazonOutboundClient.Address(o.getShipName().trim(), wrap(o.getShipAddress().trim()), o.getShipCity(), o.getShipState(),
                o.getShipPostcode().trim(), o.getShipCountry().trim().toUpperCase(java.util.Locale.ROOT), o.getShipPhone());
    }

    /** 地址按空白折成最多 3 行，放不下的留在最后一行 */
    static List<String> wrap(String address) {
        List<String> lines = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : address.split("\\s+")) {
            if (!cur.isEmpty() && cur.length() + 1 + word.length() > LINE_MAX && lines.size() < 2) {
                lines.add(cur.toString());
                cur.setLength(0);
            }
            cur.append(cur.isEmpty() ? "" : " ").append(word);
        }
        lines.add(cur.toString());
        return lines;
    }
}
