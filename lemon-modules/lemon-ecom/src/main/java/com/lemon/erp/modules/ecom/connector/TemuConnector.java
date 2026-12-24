package com.lemon.erp.modules.ecom.connector;

import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.modules.ecom.dto.OrderDraft;
import com.lemon.erp.modules.ecom.entity.EcomOrder;
import com.lemon.erp.modules.ecom.entity.EcomOrderItem;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.model.EcomOrderStatus;
import com.lemon.erp.modules.ecom.model.EcomPlatform;
import com.lemon.erp.modules.ecom.model.FulfillmentType;
import com.lemon.erp.modules.ecom.model.ListingStatus;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Temu 开放平台（partner.temu.com，协议见 {@link TemuApi}）：面向<b>半托管</b>和<b>本土（Local）</b>卖家——卖家自己发货，平台负责前台销售。
 * <b>全托管</b>由 Temu 销售和配送，卖家只对接备货单 / 发货单，不产生 C 端订单，订单接口会报 140020001，不适用本连接器。
 * <p>
 * 接口：
 * <ul>
 *   <li>订单：bg.order.list.v2.get 按状态变化时间（updateAtStart / updateAtEnd，秒，必须成对）分页；父订单 PO 为平台订单，子订单 O 为订单行。
 *       金额 bg.order.amount.query（敏感接口，要单独申请权限），收货信息 bg.order.shippinginfo.v2.get，返回的内容带星号脱敏时改取
 *       bg.order.decryptshippinginfo.get</li>
 *   <li>发货：bg.logistics.shipment.v2.confirm（自发货录入运单号），物流商由 bg.logistics.companies.get 按收货国家查询，
 *       发货仓取授权信息 warehouseId，没有填写时取 bg.logistics.warehouse.list.get 的默认仓。
 *       被限制自发货录入的店铺（120012034 等）必须在 Temu 在线购买面单，平台报错会原样提示</li>
 *   <li>库存：bg.local.goods.stock.edit（skuStockTargetList 覆盖）；商品：bg.local.goods.sku.list.query 按在售 / 下架 / 未完成分别拉取</li>
 * </ul>
 * 状态：待处理（1，订单可能还会改地址、改数量）记为待付款，不取地址和金额，变为待发货后补上；41 / 51（部分发货 / 部分送达）看子订单是否还有未发的；
 * 发货前已取消的子订单不写入，部分取消的按剩余件数。
 * <p>
 * 金额：接口返回币种最小单位。Temu 由平台定零售价，卖家按申报价（base price）结算，订单行单价取申报价，折扣取卖家承担的部分，
 * 税取平台计入预估结算（estimatedRevenue）的部分，使订单合计等于平台的预估结算金额（退款扣减之前）。
 * <p>
 * 合作仓发货（fulfillByCooperativeWarehouse）的订单由合作仓履约，记为平台配送。
 * 编码约定：在线商品 platformItemId = skuId、parentItemId = goodsId；订单明细 platformItemId 为 {@code goodsId:skuId}（发货回传使用），
 * sellerSku 取卖家编码（extCode / skuSn），为空时取 skuId；一个子订单对应多个货品时编码用 + 连接。
 * <p>
 * 沙箱：没有公开的沙箱网关，联调用开放平台提供的测试店铺。按官方文档实现，尚未用真实店铺联调，需要真实账号核对：
 * <ul>
 *   <li>跨境半托管店铺的商品、库存接口是否与本土店铺相同（官方文档只公开本土店铺的 bg.local.goods.*）</li>
 *   <li>地址脱敏的形式，decryptshippinginfo 在各地区的权限</li>
 *   <li>estimatedRevenue 在美国站是否包含代收销售税；部分取消后 estimatedRevenue、estimatedRevenueDeduction 的变化</li>
 * </ul>
 */
@Component
public class TemuConnector implements ChannelConnector {

    static final String PLATFORM = TemuApi.PLATFORM;
    static final int PAGE_SIZE = 100;
    static final int MAX_PAGES = 50;
    private static final int MAX_LISTING_PAGES = 200;
    private static final int MAX_STOCK = 999_999;
    private static final String COOPERATIVE = "fulfillByCooperativeWarehouse";
    /** 金额仍在计算中，下次同步再取 */
    private static final long AMOUNT_CALCULATING = 140020008;
    /** 该国家未开放地址查询、店铺被限制录入运单号（只能在线购买面单）：没有地址也要能导入订单 */
    private static final Set<Long> ADDRESS_UNAVAILABLE = Set.of(180020001L, 180020030L);
    private static final ConnectorInfo INFO = new ConnectorInfo(EcomPlatform.TEMU, AuthType.KEYS, List.of(
            CredentialField.text("region", "ecom.label.cred.temuRegion", true),
            CredentialField.text("appKey", "ecom.label.cred.appKey", true),
            CredentialField.secret("appSecret", "ecom.label.cred.appSecret"),
            CredentialField.secret("accessToken", "ecom.label.cred.accessToken"),
            CredentialField.text("warehouseId", "ecom.label.cred.temuWarehouseId", false)),
            TemuApi.GATEWAYS.get("US"), null,
            EnumSet.of(ConnectorCapability.ORDERS, ConnectorCapability.SHIP_CONFIRM, ConnectorCapability.INVENTORY_PUSH,
                    ConnectorCapability.LISTINGS),
            "https://partner.temu.com/documentation");

    @Override
    public ConnectorInfo info() {
        return INFO;
    }

    // ---------------------------------------------------------------- 订单

    @Override
    public List<OrderDraft> fetchOrders(ConnectorContext ctx, LocalDateTime since) {
        long start = ConnectorJson.toUnixSeconds(since);
        Map<String, OrderDraft> drafts = new LinkedHashMap<>();
        int first = Math.max(1, ctx.orderCursor(1));
        for (int page = first; ; page++) {
            if (page >= first + MAX_PAGES) {
                ConnectorJson.warnPageLimit(PLATFORM, "orders", MAX_PAGES);
                // 期间有订单更新时分页会前移，续拉时重叠一页
                ctx.continueOrdersAt(String.valueOf(page - 1));
                break;
            }
            Map<String, Object> biz = new LinkedHashMap<>();
            biz.put("pageNumber", page);
            biz.put("pageSize", PAGE_SIZE);
            biz.put("updateAtStart", start);
            // 每页取当前时间：截止时间固定时，拉取期间更新的订单会移出范围，后面的订单前移而漏掉
            biz.put("updateAtEnd", Instant.now().getEpochSecond());
            biz.put("sortby", "updateTime");
            JsonNode items;
            try {
                items = TemuApi.call(ctx, "bg.order.list.v2.get", biz).path("pageItems");
                for (JsonNode item : items) {
                    OrderDraft d = toDraft(ctx, item);
                    drafts.put(d.getPlatformOrderNo(), d);
                }
            } catch (ConnectorHttpException e) {
                if (e.statusCode() != 429 || drafts.isEmpty()) {
                    throw e;
                }
                // 被限流：先保存已取到的，下次从这一页继续
                ctx.continueOrdersAt(String.valueOf(page));
                break;
            }
            if (items.size() < PAGE_SIZE) {
                break;
            }
        }
        return new ArrayList<>(drafts.values());
    }

    private static OrderDraft toDraft(ConnectorContext ctx, JsonNode item) {
        EcomStore store = ctx.store();
        JsonNode parent = item.path("parentOrderMap");
        List<JsonNode> orders = new ArrayList<>();
        item.path("orderList").forEach(orders::add);
        OrderDraft d = new OrderDraft();
        d.setStoreId(store.getId());
        d.setPlatformOrderNo(HttpJson.text(parent, "parentOrderSn"));
        d.setOrderTime(ConnectorJson.unixAuto(parent.get("parentOrderTime")));
        // 预付订单下单即付款；货到付款没有付款时间
        d.setPaidTime("COD".equalsIgnoreCase(HttpJson.text(parent, "orderPaymentType")) ? null : d.getOrderTime());
        d.setShipBy(ConnectorJson.unixAuto(parent.get("expectShipLatestTime")));
        d.setDeliverBy(ConnectorJson.unixAuto(parent.get("latestDeliveryTime")));
        d.setStatus(status(parent.path("parentOrderStatus").asInt(0), orders.stream().map(o -> o.path("orderStatus").asInt(0)).toList()));
        d.setShipCountry(TemuRegions.country(parent.path("regionId").asLong(0), null));
        d.setNote(labels(parent));
        for (JsonNode label : parent.path("parentOrderLabel")) {
            String name = HttpJson.text(label, "name");
            if (name != null && name.contains("cancel") && name.startsWith("pending_") && label.path("value").asInt(0) == 1) {
                d.setCancelRequested(true);
            }
        }
        boolean cancelled = d.getStatus() == EcomOrderStatus.CANCELLED;
        boolean seller = false;
        boolean partlyCancelled = false;
        for (JsonNode o : orders) {
            BigDecimal qty = HttpJson.decimal(o, "quantity");
            BigDecimal original = HttpJson.decimal(o, "originalOrderQuantity");
            if (qty == null) {
                qty = original;
            }
            boolean gone = o.path("orderStatus").asInt(0) == 3 || (qty != null && qty.signum() <= 0);
            partlyCancelled |= gone || (qty != null && original != null && qty.compareTo(original) != 0);
            if (cancelled) {
                // 整单取消：保留原件数，订单才能写入 / 关闭
                qty = original;
            } else if (gone) {
                continue;
            }
            seller |= !COOPERATIVE.equals(HttpJson.text(o, "fulfillmentType"));
            d.getLines().add(toLine(o, qty == null || qty.signum() <= 0 ? BigDecimal.ONE : qty));
        }
        d.setFulfillment(seller || d.getLines().isEmpty() ? FulfillmentType.SELLER : FulfillmentType.PLATFORM);
        // 待处理的订单地址、金额都还可能变，已取消的不需要
        if (d.getStatus() != EcomOrderStatus.PENDING && !cancelled) {
            fillShipping(ctx, d);
            fillAmount(d, orderAmount(ctx, d.getPlatformOrderNo()), partlyCancelled);
        }
        if (d.getCurrency() == null) {
            d.setCurrency(store.getCurrency());
        }
        return d;
    }

    private static OrderDraft.Line toLine(JsonNode o, BigDecimal qty) {
        OrderDraft.Line l = new OrderDraft.Line();
        l.setPlatformLineId(HttpJson.text(o, "orderSn"));
        String goodsId = HttpJson.text(o, "goodsId");
        String skuId = HttpJson.text(o, "skuId");
        l.setPlatformItemId(itemId(goodsId, skuId));
        List<String> codes = new ArrayList<>();
        for (JsonNode p : o.path("productList")) {
            String code = HttpJson.text(p, "extCode");
            if (code != null && !code.isBlank()) {
                codes.add(code.trim());
            }
        }
        l.setSellerSku(ConnectorJson.firstNonBlank(String.join("+", codes), skuId, goodsId));
        l.setTitle(ConnectorJson.join(HttpJson.text(o, "goodsName"), HttpJson.text(o, "spec")));
        l.setQty(qty);
        return l;
    }

    /** 需要先在卖家中心处理的标记（买家申请取消 / 改地址、风控提醒、要求签收）写入备注 */
    private static String labels(JsonNode parent) {
        List<String> names = new ArrayList<>();
        for (JsonNode label : parent.path("parentOrderLabel")) {
            String name = HttpJson.text(label, "name");
            if (name != null && label.path("value").asInt(0) == 1 && (name.startsWith("pending_") || name.startsWith("signature_"))) {
                names.add(name);
            }
        }
        return names.isEmpty() ? null : "Temu: " + String.join(", ", names);
    }

    private static void fillShipping(ConnectorContext ctx, OrderDraft d) {
        Map<String, Object> biz = Map.of("parentOrderSn", d.getPlatformOrderNo());
        JsonNode r;
        try {
            r = TemuApi.call(ctx, "bg.order.shippinginfo.v2.get", biz);
            if (masked(r)) {
                r = TemuApi.call(ctx, "bg.order.decryptshippinginfo.get", biz);
            }
        } catch (TemuApi.TemuException e) {
            if (ADDRESS_UNAVAILABLE.contains(e.errorCode())) {
                return;
            }
            throw e;
        }
        d.setShipName(HttpJson.text(r, "receiptName"));
        d.setShipPhone(ConnectorJson.firstNonBlank(HttpJson.text(r, "mobile"), HttpJson.text(r, "backupMobile")));
        d.setBuyerEmail(HttpJson.text(r, "mail"));
        d.setBuyerName(d.getShipName());
        if (d.getShipCountry() == null) {
            d.setShipCountry(TemuRegions.country(0, HttpJson.text(r, "regionName1")));
        }
        d.setShipState(HttpJson.text(r, "regionName2"));
        d.setShipCity(HttpJson.text(r, "regionName3"));
        d.setShipPostcode(HttpJson.text(r, "postCode"));
        String address = ConnectorJson.join(HttpJson.text(r, "addressLine1"), HttpJson.text(r, "addressLine2"), HttpJson.text(r, "addressLine3"));
        d.setShipAddress(address != null ? address : HttpJson.text(r, "addressLineAll"));
    }

    private static boolean masked(JsonNode r) {
        for (String f : List.of("receiptName", "mobile", "addressLine1", "addressLineAll")) {
            String v = HttpJson.text(r, f);
            if (v != null && v.contains("*")) {
                return true;
            }
        }
        return false;
    }

    /** 订单金额，平台还在计算时为 null（订单先按没有金额写入，下次同步补上） */
    private static JsonNode orderAmount(ConnectorContext ctx, String parentOrderSn) {
        try {
            return TemuApi.call(ctx, "bg.order.amount.query", Map.of("parentOrderSn", parentOrderSn));
        } catch (TemuApi.TemuException e) {
            if (e.errorCode() == AMOUNT_CALCULATING) {
                return null;
            }
            throw e;
        }
    }

    /**
     * 行单价为申报价（unitBasePrice），行折扣为卖家承担的折扣，运费为父订单的不含税运费；再用预估结算金额核对：
     * 多出的部分在税额 taxTotal 以内为税，其余差额调整折扣，使合计 = estimatedRevenue + estimatedRevenueDeduction（退款扣减之前）。
     * 有部分取消时预估结算已经扣减，直接用 estimatedRevenue 核对
     */
    static void fillAmount(OrderDraft d, JsonNode r, boolean partlyCancelled) {
        if (r == null) {
            return;
        }
        Map<String, JsonNode> bySn = new HashMap<>();
        r.path("orderList").forEach(o -> bySn.put(HttpJson.text(o, "orderSn"), o));
        BigDecimal items = BigDecimal.ZERO;
        BigDecimal discount = BigDecimal.ZERO;
        for (OrderDraft.Line l : d.getLines()) {
            JsonNode o = bySn.get(l.getPlatformLineId());
            BigDecimal price = o == null ? null : TemuApi.minorAmount(o.path("unitBasePrice"));
            if (price == null) {
                // 有一行没有申报价时整单不写金额，避免合计不完整
                d.getLines().forEach(x -> {
                    x.setPrice(null);
                    x.setAmount(null);
                    x.setDiscount(null);
                });
                return;
            }
            l.setPrice(price);
            l.setAmount(price.multiply(l.getQty()));
            l.setDiscount(TemuApi.minorAmount(o.path("discountFromSeller")));
            items = items.add(l.getAmount());
            discount = ConnectorJson.add(discount, l.getDiscount());
            d.setCurrency(HttpJson.text(o.path("unitBasePrice"), "currency").toUpperCase(Locale.ROOT));
        }
        JsonNode parent = r.path("parentOrderMap");
        BigDecimal shipping = TemuApi.minorAmount(parent.path("shippingAmountTotal"));
        BigDecimal tax = TemuApi.minorAmount(parent.path("taxTotal"));
        BigDecimal revenue = TemuApi.minorAmount(parent.path("estimatedRevenue"));
        if (revenue != null && revenue.signum() > 0) {
            BigDecimal deduction = TemuApi.minorAmount(parent.path("estimatedRevenueDeduction"));
            if (!partlyCancelled && deduction != null) {
                revenue = revenue.add(deduction.abs());
            }
            BigDecimal rest = revenue.subtract(ConnectorJson.add(items, shipping).subtract(discount));
            BigDecimal taxed = rest.max(BigDecimal.ZERO).min(tax == null ? BigDecimal.ZERO : tax);
            BigDecimal gap = rest.subtract(taxed);
            if (gap.signum() != 0) {
                d.getLines().forEach(l -> l.setDiscount(null));
                AliExpressConnector.spreadDiscount(d.getLines(), items, discount.subtract(gap));
            }
            tax = taxed;
        }
        d.setShippingAmount(shipping);
        d.setTaxAmount(tax);
    }

    /**
     * 父订单状态：1 待处理、2 待发货、3 已取消、4 已发货、5 已送达、41 部分发货、51 部分送达
     *
     * @param lines 子订单状态：部分发货 / 部分送达时，还有待发货的子订单为待发货，否则为已发货
     */
    static EcomOrderStatus status(int s, List<Integer> lines) {
        return switch (s) {
            case 1 -> EcomOrderStatus.PENDING;
            case 3 -> EcomOrderStatus.CANCELLED;
            case 4, 5 -> EcomOrderStatus.SHIPPED;
            case 41, 51 -> lines.isEmpty() || lines.stream().anyMatch(l -> l == 1 || l == 2 || l == 41) ? EcomOrderStatus.UNSHIPPED : EcomOrderStatus.SHIPPED;
            default -> EcomOrderStatus.UNSHIPPED;
        };
    }

    // ---------------------------------------------------------------- 发货

    /** 按订单行回传，支持一张订单分多个包裹部分发货 */
    @Override
    public boolean partialShipment() {
        return true;
    }

    /** 多张订单合并为一个包裹时必须一次提交，否则第二张订单会报运单号已使用 */
    @Override
    public boolean combinedShipment() {
        return true;
    }

    /** 同一子订单的件数拆到多个包裹时必须一次提交全部运单号 */
    @Override
    public boolean wholeLineShipment() {
        return true;
    }

    @Override
    public ShipmentResult confirmShipment(ConnectorContext ctx, EcomOrder order, List<EcomOrderItem> items) {
        return confirmShipments(ctx, List.of(new ChannelShipment(order, items)));
    }

    /** 一次提交：每个运单号为一个包裹，包裹中列出各订单的行 */
    @Override
    public ShipmentResult confirmShipments(ConnectorContext ctx, List<ChannelShipment> all) {
        List<ChannelShipment> shipments = all.stream().filter(s -> s.order().getFulfillment() != FulfillmentType.PLATFORM).toList();
        if (shipments.isEmpty()) {
            return ShipmentResult.skipped("fulfilled by cooperative warehouse");
        }
        Map<String, Map<String, Object>> packages = new LinkedHashMap<>();
        Map<String, List<Map<String, Object>>> lines = new LinkedHashMap<>();
        Set<String> orderNos = new java.util.LinkedHashSet<>();
        String warehouseId = warehouseId(ctx);
        for (ChannelShipment s : shipments) {
            String trackingNo = tracking(s.order());
            orderNos.add(s.order().getPlatformOrderNo());
            if (!packages.containsKey(trackingNo)) {
                Map<String, Object> req = new LinkedHashMap<>();
                req.put("carrierId", carrierId(ctx, s.order()));
                req.put("trackingNumber", trackingNo);
                req.put("selfShippingWarehouseId", warehouseId);
                req.put("orderSendInfoList", lines.computeIfAbsent(trackingNo, k -> new ArrayList<>()));
                packages.put(trackingNo, req);
            }
            lines.get(trackingNo).addAll(sendLines(s));
        }
        Map<String, Object> biz = new LinkedHashMap<>();
        // 0 整单一个包裹，1 一张订单分多个包裹，2 多张订单合并一个包裹（合并的同时又拆包，文档没有说明，需要真实账号核对）
        biz.put("sendType", orderNos.size() > 1 ? 2 : packages.size() > 1 || shipments.get(0).order().getShipPackageRef() != null ? 1 : 0);
        biz.put("sendRequestList", List.copyOf(packages.values()));
        EcomOrder first = shipments.get(0).order();
        ShipmentResult ok = ShipmentResult.confirmed(tracking(first), first.getCarrier());
        try {
            JsonNode result = TemuApi.call(ctx, "bg.logistics.shipment.v2.confirm", biz);
            List<String> warnings = new ArrayList<>();
            result.path("warningMessage").forEach(w -> warnings.add(w.asString()));
            return warnings.isEmpty() ? ok : ok.withMessage(HttpJson.abbreviate(String.join("; ", warnings)));
        } catch (BizException e) {
            // 上次已经提交成功（超时、重复点击）时平台会报错：运单号都已在平台上就视为成功
            if (shipments.stream().allMatch(s -> trackingOnPlatform(ctx, s.order(), s.items(), tracking(s.order())))) {
                return ok;
            }
            throw e;
        }
    }

    private static String tracking(EcomOrder order) {
        if (order.getTrackingNo() == null || order.getTrackingNo().isBlank()) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, "tracking number missing");
        }
        return order.getTrackingNo().trim();
    }

    private static List<Map<String, Object>> sendLines(ChannelShipment s) {
        List<Map<String, Object>> lines = new ArrayList<>();
        for (EcomOrderItem it : s.items()) {
            if (it.getPlatformLineId() == null) {
                throw new BizException("ecom.error.connectorLineIdMissing", s.order().getPlatformOrderNo());
            }
            Map<String, Object> line = new LinkedHashMap<>();
            line.put("parentOrderSn", s.order().getPlatformOrderNo());
            line.put("orderSn", it.getPlatformLineId());
            String[] ids = splitItemId(it.getPlatformItemId());
            if (ids != null) {
                line.put("goodsId", idValue(ids[0]));
                line.put("skuId", idValue(ids[1]));
            }
            line.put("quantity", it.getQty() == null ? 1 : Math.max(1, it.getQty().intValue()));
            lines.add(line);
        }
        return lines;
    }

    private static boolean trackingOnPlatform(ConnectorContext ctx, EcomOrder order, List<EcomOrderItem> items, String trackingNo) {
        try {
            for (EcomOrderItem it : items) {
                boolean found = false;
                for (JsonNode s : TemuApi.call(ctx, "bg.logistics.shipment.v2.get",
                        Map.of("parentOrderSn", order.getPlatformOrderNo(), "orderSn", it.getPlatformLineId())).path("shipmentInfoDTO")) {
                    found |= trackingNo.equalsIgnoreCase(HttpJson.text(s, "trackingNumber"));
                }
                if (!found) {
                    return false;
                }
            }
            return !items.isEmpty();
        } catch (BizException e) {
            return false;
        }
    }

    /** 承运商：填数字时直接作为 Temu 物流商 ID，否则在收货国家支持的物流商中按名称、品牌（忽略大小写）匹配 */
    private static Long carrierId(ConnectorContext ctx, EcomOrder order) {
        String name = order.getCarrier() == null ? "" : order.getCarrier().trim();
        if (name.isEmpty()) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, "carrier is required");
        }
        if (name.chars().allMatch(Character::isDigit)) {
            return Long.valueOf(name);
        }
        Long regionId = regionId(ctx, order);
        List<JsonNode> list = new ArrayList<>();
        TemuApi.call(ctx, "bg.logistics.companies.get", Map.of("regionId", regionId)).forEach(list::add);
        for (String field : List.of("logisticsServiceProviderName", "logisticsBrandName")) {
            for (JsonNode co : list) {
                String n = HttpJson.text(co, field);
                if (n != null && n.trim().equalsIgnoreCase(name)) {
                    return co.path("logisticsServiceProviderId").asLong();
                }
            }
        }
        throw new BizException("ecom.error.connectorShippingProviderNotFound", PLATFORM, name, HttpJson.abbreviate(String.join(", ",
                list.stream().map(co -> String.valueOf(HttpJson.text(co, "logisticsServiceProviderName"))).toList())));
    }

    /** 收货国家的地区编号；PO 号的第二段也是它（PO-211-…） */
    private static Long regionId(ConnectorContext ctx, EcomOrder order) {
        String[] parts = String.valueOf(order.getPlatformOrderNo()).split("-");
        if (parts.length >= 3 && !parts[1].isEmpty() && parts[1].length() <= 4 && parts[1].chars().allMatch(Character::isDigit)) {
            return Long.valueOf(parts[1]);
        }
        Long id = TemuRegions.regionId(order.getShipCountry());
        if (id == null) {
            id = TemuRegions.regionId(ctx.store().getMarketplace());
        }
        if (id == null) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, "unknown region: " + order.getShipCountry());
        }
        return id;
    }

    /** 自发货仓（必填）：授权信息中填写的，否则店铺的默认仓或唯一的仓库（不含合作仓） */
    private static String warehouseId(ConnectorContext ctx) {
        String configured = ctx.credentials().get("warehouseId");
        if (configured != null) {
            return configured;
        }
        List<JsonNode> own = new ArrayList<>();
        for (JsonNode w : TemuApi.call(ctx, "bg.logistics.warehouse.list.get", Map.of()).path("warehouseList")) {
            if (w.path("warehouseManagementType").asInt(1) != 0) {
                own.add(w);
            }
        }
        for (JsonNode w : own) {
            if (w.path("defaultWarehouse").asBoolean(false) || own.size() == 1) {
                return HttpJson.text(w, "warehouseId");
            }
        }
        throw new BizException("ecom.error.credentialMissing", "warehouseId");
    }

    // ---------------------------------------------------------------- 库存与商品

    /**
     * 按商品分组，每个商品一次（覆盖为目标数量）：商品 ID 取 parentItemId、SKU ID 取 platformItemId，兼容旧编码 goodsId:skuId。
     * 全部商品都提交后，有失败的 SKU 时抛出异常并列出原因
     */
    @Override
    public void pushInventory(ConnectorContext ctx, List<InventoryUpdate> updates) {
        Map<String, Map<String, Integer>> byGoods = new LinkedHashMap<>();
        for (InventoryUpdate u : updates) {
            String[] ids = u.parentAndChild();
            if (ids == null) {
                throw new BizException("ecom.error.connectorPlatformItemIdRequired", PLATFORM, u.sellerSku());
            }
            byGoods.computeIfAbsent(ids[0], k -> new LinkedHashMap<>()).put(ids[1], Math.min(MAX_STOCK, u.intQty()));
        }
        List<String> failures = new ArrayList<>();
        byGoods.forEach((goodsId, stocks) -> {
            List<Map<String, Object>> targets = new ArrayList<>();
            stocks.forEach((skuId, qty) -> targets.add(Map.of("skuId", idValue(skuId), "stockTarget", qty)));
            try {
                JsonNode result = TemuApi.call(ctx, "bg.local.goods.stock.edit",
                        Map.of("goodsId", idValue(goodsId), "stockType", 0, "skuStockTargetList", targets));
                int before = failures.size();
                for (JsonNode s : result.path("skuStockEditStatusInfoList")) {
                    if (!s.path("stockEditStatus").asBoolean(true)) {
                        failures.add(ConnectorJson.join(HttpJson.text(s, "skuId"), HttpJson.text(s, "errorCode"), HttpJson.text(s, "errorMsg")));
                    }
                }
                if (failures.size() == before && !result.path("operateResult").asBoolean(true)) {
                    failures.add(ConnectorJson.join(goodsId, HttpJson.text(result, "msg")));
                }
            } catch (TemuApi.TemuException e) {
                failures.add(goodsId + " " + e.getArgs()[1]);
            }
        });
        if (!failures.isEmpty()) {
            throw new BizException("ecom.error.connectorCallFailed", PLATFORM, HttpJson.abbreviate(String.join("; ", failures)));
        }
    }

    @Override
    public List<ListingDraft> fetchListings(ConnectorContext ctx) {
        // 接口必须指定状态：2 在售、3 下架、4 未完成
        Map<Integer, ListingStatus> statuses = new LinkedHashMap<>();
        statuses.put(2, ListingStatus.ACTIVE);
        statuses.put(3, ListingStatus.INACTIVE);
        statuses.put(4, ListingStatus.INCOMPLETE);
        List<ListingDraft> list = new ArrayList<>();
        statuses.forEach((code, status) -> {
            for (int page = 1; ; page++) {
                if (page > MAX_LISTING_PAGES) {
                    ConnectorJson.warnPageLimit(PLATFORM, "goods", MAX_LISTING_PAGES);
                    break;
                }
                JsonNode skus = TemuApi.call(ctx, "bg.local.goods.sku.list.query",
                        Map.of("pageNo", page, "pageSize", PAGE_SIZE, "skuStatusFilterType", code)).path("skuList");
                for (JsonNode s : skus) {
                    String skuId = HttpJson.text(s, "skuId");
                    list.add(new ListingDraft(ConnectorJson.firstNonBlank(HttpJson.text(s, "skuSn"), skuId), skuId, HttpJson.text(s, "goodsId"),
                            HttpJson.text(s, "goodsName"), HttpJson.text(s, "specName"), ConnectorJson.decimal(s, "price"),
                            HttpJson.text(s, "currency"), HttpJson.decimal(s, "stock"), FulfillmentType.SELLER.name(), status.name(),
                            HttpJson.text(s, "thumbUrl"), null));
                }
                if (skus.size() < PAGE_SIZE) {
                    break;
                }
            }
        });
        return list;
    }

    static String itemId(String goodsId, String skuId) {
        if (skuId == null) {
            return goodsId;
        }
        return goodsId == null ? skuId : goodsId + ":" + skuId;
    }

    private static String[] splitItemId(String platformItemId) {
        if (platformItemId == null) {
            return null;
        }
        int i = platformItemId.indexOf(':');
        if (i <= 0 || i == platformItemId.length() - 1) {
            return null;
        }
        return new String[]{platformItemId.substring(0, i), platformItemId.substring(i + 1)};
    }

    /** 数字 ID 按数字传（接口的 goodsId、skuId 是数字），非数字原样传 */
    private static Object idValue(String s) {
        try {
            return Long.valueOf(s.trim());
        } catch (NumberFormatException e) {
            return s.trim();
        }
    }
}
