package com.lemon.erp.modules.ecom.owh.connector;

import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.modules.ecom.carrier.CarrierField;
import com.lemon.erp.modules.ecom.carrier.CarrierSigns;
import com.lemon.erp.modules.ecom.owh.model.OwhCapability;
import com.lemon.erp.modules.ecom.owh.model.OwhFeeType;
import com.lemon.erp.modules.ecom.owh.model.OwhInboundStatus;
import com.lemon.erp.modules.ecom.owh.model.OwhOutboundStatus;
import com.lemon.erp.modules.ecom.owh.model.OwhProvider;
import com.lemon.erp.modules.ecom.owh.model.OwhReturnStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 递四方海外仓（4PX 开放平台 open.4px.com 的订单履约服务，即 FB4）：与 4PX 物流商接口相同的统一网关 {@code /router/api/service}，
 * 公共参数 method、app_key、v、timestamp（毫秒）、format=json、sign 在查询串中，业务参数为 JSON 请求体。签名：MD5（小写 32 位）of
 * {@code "app_key" + appKey + "format" + "json" + "method" + method + "timestamp" + timestamp + "v" + v + 请求体 + appSecret}。
 * 返回 {@code {"result":"1","msg":"...","errors":[...],"data":...}}，result 为 1 时成功。时间都是毫秒时间戳。
 * <ul>
 *   <li>仓库 com.basis.warehouse.getlist（v1.1.0，service_code=F）；尾程产品 com.basis.logistics_product.getlist（category_code=end）</li>
 *   <li>库存 fu.wms.inventory.get（available_stock 可用、onway_stock 在途、pending_stock 待出库；只取质量良好 stock_quality = G 的）</li>
 *   <li>入库委托 fu.wms.inbound.create（v1.1.0，自发头程：到货仓与上架仓相同，物流产品 QO9），查询 fu.wms.inbound.getlist
 *   （必须带创建时间区间，最长 90 天；状态 C 已上架，G / V / K / P 收货、查验、上架中，X / D 取消；putaway_qty 为上架数量），取消 fu.wms.inbound.cancel</li>
 *   <li>出库委托 fu.wms.outbound.create（ref_no = 包裹号，标准出库 S），查询 fu.wms.outbound.getlist（创建时间默认当天、最长 30 天，所以逐段往前查；
 *   状态 S 出库中、P 已下架、C 已出库、X / D 取消、E 异常——欠费、缺货等，处理后会继续，不是取消），取消 fu.wms.outbound.cancel。
 *   创建返回「状态未知」或超时时要按参考号查询确认（{@link #findOutbound}）</li>
 *   <li>费用 com.basis.billing.getbilling 只能按单号查询：取区间内出库的出库委托与近期的入库委托，逐单查询；仓租没有接口，需要手工录入</li>
 *   <li>退件 re.grs.rma.create（须填写服务产品代码），查询 re.grs.rmainfo.get，取消 re.grs.rma.cancel</li>
 *   <li>调拨出库：出库委托 consignment_type = O（其他出库），收件人为调入仓地址</li>
 * </ul>
 * 授权：appKey、appSecret（开放平台创建应用），可选 accessToken（第三方应用授权）；推送入库委托时用到发货地（senderCountry 默认 CN、senderState、senderCity）
 * 与 vatNo（目的国为英国时必填），推送退件时用到 returnServiceCode。测试环境 open-test.4px.com。
 * <p>
 * 说明：按 4PX 开放平台公开文档实现，尚未用真实账号联调。需要用真实账号核对的点：查询尾程产品时是否必须带目的地国家与邮编；
 * 出库委托的参考号是否拒绝重复（系统在重推前先按参考号查询）；退件单查询返回的状态取值；退件重量没有数据，按 1 kg 预报
 */
@Component
public class FourPxFb4Connector implements OwhConnector {

    static final String NAME = "4PX FB4";
    static final String PROD_URL = "https://open.4px.com/router/api/service";
    static final String TEST_URL = "https://open-test.4px.com/router/api/service";
    private static final String RESULT_OK = "1";
    private static final String V1 = "1.0.0";
    private static final String V11 = "1.1.0";
    /** 自发头程的默认物流产品 */
    private static final String SELF_FIRST_LEG = "QO9";
    /** 良好的库存 */
    private static final String QUALITY_GOOD = "G";
    /** 按单号查询列表时往前查的段数（出库每段 30 天、入库每段 90 天） */
    private static final int OUTBOUND_WINDOWS = 6;
    private static final int INBOUND_WINDOWS = 4;
    /** 按参考号查找时最多往前查的段数与每段条数，超过时无法确认 */
    private static final int FIND_MAX_WINDOWS = 12;
    private static final int FIND_PAGE_SIZE = 50;
    private static final Set<String> RETURN_GOOD = Set.of("G", "GOOD", "正常", "正品"); // i18n-ignore 服务商返回的中文状态
    private static final OwhInfo INFO = new OwhInfo(OwhProvider.FOURPX_FB4, "ecom.label.owh.provider.fourpx", List.of(
            CarrierField.text("appKey", "ecom.label.owh.cred.appKey", true),
            CarrierField.secret("appSecret", "ecom.label.owh.cred.appSecret"),
            CarrierField.text("accessToken", "ecom.label.owh.cred.accessToken", false),
            CarrierField.text("senderCountry", "ecom.label.ops.cred.senderCountry", false),
            CarrierField.text("senderState", "ecom.label.ops.cred.senderState", false),
            CarrierField.text("senderCity", "ecom.label.ops.cred.senderCity", false),
            CarrierField.text("vatNo", "ecom.label.owh.cred.vatNo", false),
            CarrierField.text("returnServiceCode", "ecom.label.owh.cred.returnServiceCode", false)),
            PROD_URL, TEST_URL, EnumSet.allOf(OwhCapability.class), "https://open.4px.com/");

    @Override
    public OwhProvider provider() {
        return OwhProvider.FOURPX_FB4;
    }

    @Override
    public OwhInfo info() {
        return INFO;
    }

    @Override
    public List<OwhData.Warehouse> warehouses(OwhContext ctx) {
        List<OwhData.Warehouse> out = new ArrayList<>();
        for (JsonNode n : OwhHttp.array(call(ctx, "com.basis.warehouse.getlist", V11, Map.of("service_code", "F")), "data", "list")) {
            out.add(new OwhData.Warehouse(OwhHttp.text(n, "warehouse_code"), OwhHttp.first(n, "warehouse_name_cn", "warehouse_name_en"), OwhHttp.first(n, "country")));
        }
        return out;
    }

    /** 尾程产品按起始仓库查询，目的地为仓库所在国家 */
    @Override
    public List<OwhData.Product> products(OwhContext ctx, String warehouseCode) {
        List<OwhData.Product> out = new ArrayList<>();
        for (OwhData.Warehouse w : warehouses(ctx)) {
            if (StringUtils.hasText(warehouseCode) && !warehouseCode.equals(w.code())) {
                continue;
            }
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("service_code", "F");
            body.put("category_code", "end");
            body.put("source_position_code", w.code());
            body.put("dest_country_code", w.country());
            for (JsonNode n : OwhHttp.array(call(ctx, "com.basis.logistics_product.getlist", V1, body), "data", "list")) {
                out.add(new OwhData.Product(OwhHttp.text(n, "logistics_product_code"), OwhHttp.first(n, "logistics_product_name_cn", "logistics_product_name_en"),
                        w.code(), null));
            }
        }
        return out;
    }

    @Override
    public List<OwhData.Stock> inventory(OwhContext ctx, String warehouseCode) {
        List<OwhData.Stock> out = new ArrayList<>();
        for (int page = 1; page <= OwhMaps.INVENTORY_MAX_PAGES; page++) {
            JsonNode list = OwhHttp.array(call(ctx, "fu.wms.inventory.get", V1, Map.of("warehouse_code", warehouseCode, "page_no", page,
                    "page_size", OwhMaps.PAGE_SIZE)), "data", "list");
            for (JsonNode n : list) {
                String quality = OwhHttp.first(n, "stock_quality");
                if (quality == null || QUALITY_GOOD.equals(quality)) {
                    out.add(new OwhData.Stock(OwhHttp.first(n, "sku_code"), OwhHttp.dec(n, "available_stock"), OwhHttp.dec(n, "onway_stock"),
                            OwhHttp.dec(n, "pending_stock")));
                }
            }
            if (list.size() < OwhMaps.PAGE_SIZE) {
                return out;
            }
        }
        throw new BizException("ecom.error.owh.inventoryTruncated", NAME, out.size());
    }

    // ---------------------------------------------------------------- 入库

    @Override
    public String createInbound(OwhContext ctx, OwhData.InboundDraft d) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("ref_no", d.refNo());
        body.put("business_type", "F");
        // 送货到仓；到货仓与上架仓相同为客户自发
        body.put("is_pickup", "N");
        body.put("from_warehouse_code", d.warehouseCode());
        body.put("to_warehouse_code", d.warehouseCode());
        body.put("distribution_point", d.warehouseCode());
        body.put("transport_type", transportType(d.transportMode()));
        body.put("tracking_no", d.trackingNo());
        Map<String, Object> address = new LinkedHashMap<>();
        address.put("country", ctx.optional("senderCountry") == null ? "CN" : ctx.optional("senderCountry"));
        address.put("state", ctx.optional("senderState"));
        address.put("city", ctx.require(INFO, "senderCity"));
        address.put("plan_arrive_time", d.etaDate() == null ? null : d.etaDate().atStartOfDay(OwhHttp.BEIJING).toInstant().toEpochMilli());
        body.put("supplier_address", address);
        body.put("logistics_service_info", Map.of("logistics_product_code", SELF_FIRST_LEG));
        // 客户自行出口报关、自有税号清关
        body.put("ocustoms_service", "D1");
        body.put("icustoms_service", "D3");
        body.put("vat_no", ctx.optional("vatNo"));
        body.put("print_box_no", "Y");
        body.put("print_box_type", "Z");
        body.put("is_wood", "N");
        body.put("remark", d.remark());
        List<Map<String, Object>> skus = new ArrayList<>();
        for (OwhData.Box b : d.boxes()) {
            for (OwhData.Line l : b.items()) {
                Map<String, Object> s = new LinkedHashMap<>();
                s.put("box_no", String.valueOf(b.boxNo()));
                s.put("box_barcode", b.boxMark());
                s.put("sku_code", l.sku());
                s.put("plan_qty", l.qty().intValue());
                s.put("box_length", b.length());
                s.put("box_width", b.width());
                s.put("box_height", b.height());
                s.put("box_weight", b.weight() == null ? null : b.weight().toPlainString());
                skus.add(s);
            }
        }
        body.put("iconsignment_sku", skus);
        return require(call(ctx, "fu.wms.inbound.create", V11, body), "consignment_no");
    }

    @Override
    public String findInbound(OwhContext ctx, String refNo) {
        return findActive(ctx, "fu.wms.inbound.getlist", refNo, 90, 1);
    }

    @Override
    public OwhData.InboundState queryInbound(OwhContext ctx, String owhOrderNo) {
        JsonNode data = found(search(ctx, "fu.wms.inbound.getlist", "consignment_no", owhOrderNo, 90, INBOUND_WINDOWS), owhOrderNo);
        String raw = require(data, "status");
        OwhInboundStatus st = switch (raw) {
            case "C" -> OwhInboundStatus.RECEIVED;
            case "G", "V", "K", "P" -> OwhInboundStatus.RECEIVING;
            case "X", "D" -> OwhInboundStatus.CANCELLED;
            default -> OwhInboundStatus.PUSHED;
        };
        Map<String, BigDecimal> received = new LinkedHashMap<>();
        for (JsonNode n : OwhHttp.array(data, "lstsku")) {
            received.merge(OwhHttp.first(n, "sku_code"), OwhHttp.dec(n, "putaway_qty"), BigDecimal::add);
        }
        return new OwhData.InboundState(st, raw, received, OwhHttp.dateTime(OwhHttp.first(data, "complete_putaway_time")));
    }

    /** 取消入库委托 fu.wms.inbound.cancel（未到仓的） */
    @Override
    public void cancelInbound(OwhContext ctx, String owhOrderNo) {
        call(ctx, "fu.wms.inbound.cancel", V1, Map.of("consignment_no", owhOrderNo));
    }

    // ---------------------------------------------------------------- 出库

    @Override
    public OwhData.OutboundResult createOutbound(OwhContext ctx, OwhData.OutboundDraft d) {
        return outbound(ctx, d, "S");
    }

    /** 调拨出库：其他出库 */
    @Override
    public OwhData.OutboundResult createTransferOut(OwhContext ctx, OwhData.OutboundDraft d) {
        return outbound(ctx, d, "O");
    }

    private OwhData.OutboundResult outbound(OwhContext ctx, OwhData.OutboundDraft d, String type) {
        OwhData.Receiver r = d.receiver();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("ref_no", d.refNo());
        body.put("from_warehouse_code", d.warehouseCode());
        body.put("consignment_type", type);
        body.put("logistics_service_info", Map.of("logistics_product_code", d.productCode()));
        body.put("sales_platform", "QT");
        body.put("sales_no", d.platformOrderNo());
        body.put("remark", d.remark());
        Map<String, Object> to = new LinkedHashMap<>();
        to.put("country", r.country());
        to.put("state", r.state());
        to.put("city", r.city());
        to.put("post_code", r.postcode());
        to.put("street", r.address());
        to.put("last_name", OwhMaps.lastName(r.name()));
        to.put("first_name", OwhMaps.firstName(r.name()));
        to.put("phone", r.phone());
        to.put("email", r.email());
        body.put("oconsignment_desc", to);
        List<Map<String, Object>> skus = new ArrayList<>();
        for (OwhData.Line l : d.items()) {
            skus.add(Map.of("sku_code", l.sku(), "qty", l.qty().intValue(), "stock_quality", QUALITY_GOOD));
        }
        body.put("oconsignment_sku", skus);
        return new OwhData.OutboundResult(require(call(ctx, "fu.wms.outbound.create", V1, body), "consignment_no"), null, null, null);
    }

    @Override
    public String findOutbound(OwhContext ctx, String refNo, LocalDateTime since) {
        long days = since == null ? 1 : Math.max(1, Duration.between(since, LocalDateTime.now()).toDays() + 2);
        return findActive(ctx, "fu.wms.outbound.getlist", refNo, 30, (int) Math.min(days / 30 + 1, 1000));
    }

    /** 按参考号查找没有取消的委托单：往前查 windows 段（每段 windowDays 天）；同一参考号可能有已取消的和重新创建的，已取消的跳过 */
    private String findActive(OwhContext ctx, String method, String refNo, int windowDays, int windows) {
        if (windows > FIND_MAX_WINDOWS) {
            throw new BizException("ecom.error.owh.findIncomplete", NAME, refNo);
        }
        Instant end = Instant.now().plus(Duration.ofMinutes(10));
        for (int i = 0; i < windows; i++) {
            Instant begin = end.minus(Duration.ofDays(windowDays)).plusSeconds(1);
            JsonNode list = OwhHttp.requireArray(call(ctx, method, V1, Map.of("ref_no", refNo, "create_time_start", begin.toEpochMilli(),
                    "create_time_end", end.toEpochMilli(), "page_no", 1, "page_size", FIND_PAGE_SIZE)), NAME, "data", "list");
            for (JsonNode n : list) {
                if (refNo.equals(OwhHttp.first(n, "ref_no")) && !Set.of("X", "D").contains(require(n, "status"))) {
                    return require(n, "consignment_no");
                }
            }
            if (list.size() >= FIND_PAGE_SIZE) {
                // 没有按参考号筛选、结果不完整，不能认定没有
                throw new BizException("ecom.error.owh.findIncomplete", NAME, refNo);
            }
            end = begin;
        }
        return null;
    }

    @Override
    public OwhData.OutboundState queryOutbound(OwhContext ctx, String owhOrderNo) {
        JsonNode data = found(search(ctx, "fu.wms.outbound.getlist", "consignment_no", owhOrderNo, 30, OUTBOUND_WINDOWS), owhOrderNo);
        String raw = require(data, "status");
        OwhOutboundStatus st = switch (raw) {
            case "C" -> OwhOutboundStatus.OUTBOUND;
            case "X", "D" -> OwhOutboundStatus.CANCELLED;
            default -> OwhOutboundStatus.PUSHED;
        };
        // 没有尾程单号的产品用 4PX 跟踪号（可在 4PX 轨迹系统查询）
        return new OwhData.OutboundState(st, OwhMaps.raw(raw, OwhHttp.first(data, "sub_status")), OwhHttp.first(data, "shipping_no", "4px_tracking_no"),
                OwhHttp.first(data, "carrier_brand_name"), OwhHttp.dateTime(OwhHttp.first(data, "complete_time")));
    }

    /** 返回成功即已取消，已出库的返回失败 */
    @Override
    public boolean cancelOutbound(OwhContext ctx, String owhOrderNo, String reason) {
        call(ctx, "fu.wms.outbound.cancel", V1, Map.of("consignment_no", owhOrderNo, "cancel_type", "OT", "cancel_remark", reason == null ? "cancel" : reason));
        return true;
    }

    // ---------------------------------------------------------------- 费用

    @Override
    public List<OwhData.Fee> fees(OwhContext ctx, LocalDate begin, LocalDate end) {
        List<OwhData.Fee> out = new ArrayList<>();
        for (LocalDate from = begin; !from.isAfter(end); from = from.plusDays(30)) {
            LocalDate to = from.plusDays(29).isAfter(end) ? end : from.plusDays(29);
            for (JsonNode n : list(ctx, "fu.wms.outbound.getlist", Map.of("complete_time_start", millis(from), "complete_time_end", millis(to.plusDays(1)) - 1,
                    // 创建时间默认只查当天，按最长 30 天往前放宽
                    "create_time_start", millis(to.minusDays(28)), "create_time_end", millis(to.plusDays(1)) - 1))) {
                billing(ctx, n, "O", end, out);
            }
        }
        // 入库费用在上架后产生，取近 90 天创建、已收货的入库委托
        for (JsonNode n : list(ctx, "fu.wms.inbound.getlist", Map.of("create_time_start", millis(end.minusDays(88)), "create_time_end", millis(end.plusDays(1)) - 1))) {
            if (Set.of("V", "K", "P", "C").contains(String.valueOf(OwhHttp.first(n, "status")))) {
                billing(ctx, n, "I", end, out);
            }
        }
        return out;
    }

    private void billing(OwhContext ctx, JsonNode order, String type, LocalDate fallback, List<OwhData.Fee> out) {
        String no = OwhHttp.first(order, "consignment_no");
        Map<String, Integer> repeated = new HashMap<>();
        for (JsonNode n : OwhHttp.array(call(ctx, "com.basis.billing.getbilling", V1, Map.of("order_no", no, "business_type", type)), "billinglist", "data", "list")) {
            String item = String.valueOf(OwhHttp.first(n, "billing_type"));
            BigDecimal amount = OwhHttp.dec(n, "billing_amount");
            String currency = OwhHttp.first(n, "currency");
            LocalDate date = OwhHttp.date(OwhHttp.first(n, "billing_date"));
            String key = String.join("|", no, item, amount.stripTrailingZeros().toPlainString(), String.valueOf(currency));
            out.add(new OwhData.Fee(CarrierSigns.md5Lower(key + "|" + repeated.merge(key, 1, Integer::sum)), feeType(type, item), date == null ? fallback : date, no,
                    OwhHttp.first(order, "from_warehouse_code", "to_warehouse_code"), null, currency, amount, item));
        }
    }

    /** 费用项代码：128 仓租、110 运费、129 下架 + 订单操作费；入库委托的其他费用都算入库费 */
    private static OwhFeeType feeType(String businessType, String item) {
        if (item.startsWith("128")) {
            return OwhFeeType.STORAGE;
        }
        if ("I".equals(businessType)) {
            return OwhFeeType.INBOUND;
        }
        return item.startsWith("110") ? OwhFeeType.FREIGHT : item.startsWith("129") ? OwhFeeType.OPERATION : OwhMaps.feeType(item);
    }

    // ---------------------------------------------------------------- 退件

    @Override
    public String createReturn(OwhContext ctx, OwhData.ReturnDraft d) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("warehouse_code", d.warehouseCode());
        body.put("services_product_code", ctx.require(INFO, "returnServiceCode"));
        body.put("received_shipping_no", d.trackingNo());
        body.put("ref_no", d.refNo());
        body.put("package_photograph_service", "Y");
        body.put("weight", "1.000");
        body.put("remark", d.remark());
        List<Map<String, Object>> skus = new ArrayList<>();
        for (OwhData.Line l : d.lines()) {
            skus.add(Map.of("sku_code", l.sku(), "plan_qty", l.qty().intValue(), "sku_photograph_service", "N", "replace_product_code_service", "N"));
        }
        body.put("lstsku", skus);
        JsonNode data = call(ctx, "re.grs.rma.create", V1, body);
        // 返回的 data 就是退件单号
        return data.isValueNode() && StringUtils.hasText(data.asString()) ? data.asString().trim() : require(data, "rma_no");
    }

    @Override
    public OwhData.ReturnState queryReturn(OwhContext ctx, String owhOrderNo) {
        JsonNode data;
        try {
            data = call(ctx, "re.grs.rmainfo.get", V1, Map.of("rma_no", owhOrderNo));
        } catch (BizException e) {
            if (OwhHttp.isRejected(e) && String.valueOf(e.getMessage()).contains("暂无收货信息")) { // i18n-ignore 服务商返回的中文提示
                return new OwhData.ReturnState(OwhReturnStatus.PUSHED, "WAIT_RECEIVER", Map.of(), Map.of(), null);
            }
            throw e;
        }
        String raw = OwhHttp.first(data, "status");
        OwhReturnStatus st = switch (String.valueOf(raw)) {
            case "PUT_AWAY_SUCCESS", "FINISHING", "DESTROY_SUCCESS", "EXPIRE_DESTRUCTION" -> OwhReturnStatus.RECEIVED;
            case "CANCEL_SUCCESS" -> OwhReturnStatus.CANCELLED;
            default -> OwhHttp.first(data, "inventory_shelf_time") == null ? OwhReturnStatus.PUSHED : OwhReturnStatus.RECEIVED;
        };
        Map<String, BigDecimal> good = new LinkedHashMap<>();
        Map<String, BigDecimal> bad = new LinkedHashMap<>();
        for (JsonNode n : OwhHttp.array(data, "countSkuList")) {
            String quality = OwhHttp.first(n, "productStatus");
            if (!"UA".equals(quality)) {
                (quality == null || RETURN_GOOD.contains(quality) ? good : bad).merge(OwhHttp.first(n, "skuCode"), OwhHttp.dec(n, "actualQty"), BigDecimal::add);
            }
        }
        return new OwhData.ReturnState(st, raw, good, bad, OwhHttp.dateTime(OwhHttp.first(data, "inventory_shelf_time", "received_time")));
    }

    /** 取消退件单 re.grs.rma.cancel（未收货的） */
    @Override
    public void cancelReturn(OwhContext ctx, String owhOrderNo) {
        call(ctx, "re.grs.rma.cancel", V1, Map.of("rma_no", owhOrderNo));
    }

    // ---------------------------------------------------------------- 工具

    /** 到仓运输类型：A 空运、S 海运、E 快递、G 卡车、R 火车 */
    private static String transportType(String mode) {
        return switch (String.valueOf(mode)) {
            case "AIR" -> "A";
            case "EXPRESS", "LINE" -> "E";
            case "TRUCK" -> "G";
            case "RAIL" -> "R";
            default -> "S";
        };
    }

    private static long millis(LocalDate d) {
        return d.atStartOfDay(OwhHttp.BEIJING).toInstant().toEpochMilli();
    }

    /** 列表接口按单号查一张，创建时间从近到远逐段查，没有时为 null */
    private JsonNode search(OwhContext ctx, String method, String field, String value, int windowDays, int windows) {
        Instant end = Instant.now().plus(Duration.ofMinutes(10));
        for (int i = 0; i < windows; i++) {
            Instant begin = end.minus(Duration.ofDays(windowDays)).plusSeconds(1);
            for (JsonNode n : OwhHttp.array(call(ctx, method, V1, Map.of(field, value, "create_time_start", begin.toEpochMilli(), "create_time_end", end.toEpochMilli(),
                    "page_no", 1, "page_size", 10)), "data", "list")) {
                if (value.equals(OwhHttp.first(n, field))) {
                    return n;
                }
            }
            end = begin;
        }
        return null;
    }

    private List<JsonNode> list(OwhContext ctx, String method, Map<String, ?> filter) {
        List<JsonNode> out = new ArrayList<>();
        for (int page = 1; page <= OwhMaps.MAX_PAGES; page++) {
            Map<String, Object> body = new LinkedHashMap<>(filter);
            body.put("page_no", page);
            body.put("page_size", OwhMaps.PAGE_SIZE);
            JsonNode list = OwhHttp.array(call(ctx, method, V1, body), "data", "list");
            list.forEach(out::add);
            if (list.size() < OwhMaps.PAGE_SIZE) {
                break;
            }
        }
        return out;
    }

    private static JsonNode found(JsonNode n, String no) {
        if (n == null) {
            throw new BizException("ecom.error.owh.badResponse", NAME, no);
        }
        return n;
    }

    private static String require(JsonNode data, String field) {
        String v = OwhHttp.first(data, field);
        if (v == null) {
            throw new BizException("ecom.error.owh.badResponse", NAME, field);
        }
        return v;
    }

    /** 签名原文：app_key{appKey}format{json}method{method}timestamp{ts}v{v}{body}{appSecret}，MD5 小写 */
    public static String sign(String appKey, String method, String timestamp, String version, String body, String appSecret) {
        return CarrierSigns.md5Lower("app_key" + appKey + "format" + "json" + "method" + method + "timestamp" + timestamp + "v" + version + body + appSecret);
    }

    private JsonNode call(OwhContext ctx, String method, String version, Object payload) {
        String appKey = ctx.require(INFO, "appKey");
        String appSecret = ctx.require(INFO, "appSecret");
        String body = OwhHttp.write(payload);
        String ts = String.valueOf(System.currentTimeMillis());
        Map<String, String> params = new LinkedHashMap<>();
        params.put("method", method);
        params.put("app_key", appKey);
        params.put("v", version);
        params.put("timestamp", ts);
        params.put("format", "json");
        params.put("access_token", ctx.optional("accessToken"));
        params.put("sign", sign(appKey, method, ts, version, body, appSecret));
        JsonNode resp = OwhHttp.postJson(ctx.endpoint(INFO) + "?" + CarrierSigns.query(params), Map.of(), body, NAME);
        if (!RESULT_OK.equals(OwhHttp.text(resp, "result"))) {
            StringBuilder sb = new StringBuilder();
            String msg = OwhHttp.text(resp, "msg");
            if (msg != null) {
                sb.append(msg);
            }
            for (JsonNode e : OwhHttp.array(resp.get("errors") == null ? resp.get("error") : resp.get("errors"))) {
                String m = OwhHttp.first(e, "error_msg", "error_code");
                if (m != null) {
                    sb.append(sb.isEmpty() ? "" : "; ").append(m);
                }
            }
            throw new BizException("ecom.error.owh.rejected", NAME, OwhHttp.abbreviate(sb.isEmpty() ? String.valueOf(resp) : sb.toString()));
        }
        JsonNode data = resp.get("data");
        return data == null || data.isNull() ? OwhHttp.MAPPER.createObjectNode() : data;
    }
}
