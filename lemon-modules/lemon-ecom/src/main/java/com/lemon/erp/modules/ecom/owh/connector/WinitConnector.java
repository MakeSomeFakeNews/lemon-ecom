package com.lemon.erp.modules.ecom.owh.connector;

import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.modules.ecom.carrier.CarrierField;
import com.lemon.erp.modules.ecom.carrier.CarrierSigns;
import com.lemon.erp.modules.ecom.owh.model.OwhCapability;
import com.lemon.erp.modules.ecom.owh.model.OwhInboundStatus;
import com.lemon.erp.modules.ecom.owh.model.OwhOutboundStatus;
import com.lemon.erp.modules.ecom.owh.model.OwhProvider;
import com.lemon.erp.modules.ecom.owh.model.OwhReturnStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * 万邑通 WINIT 开放平台：统一入口 {@code /openapi/service}，POST JSON
 * {@code {"action","app_key","client_id","client_sign","data",format:"json",language,"platform",sign,sign_method:"md5",timestamp,version}}。
 * 用户签名 sign 为 MD5（大写 32 位）of {@code token + "action"+action + "app_key"+appKey + "data"+data + "format"+"json" + "platform"+platform
 * + "sign_method"+"md5" + "timestamp"+timestamp + "version"+version + token}，应用签名 client_sign 算法相同、两端换成 client_secret；
 * data 为请求中 data 的 JSON 原文，字段按名称排序、不提交空值。返回 {@code {"code":"0","msg":"...","data":...}}，code 为 0 时成功。
 * <ul>
 *   <li>仓库 queryWarehouse；派送方式 queryDeliveryWay（按仓库 ID，用 winitProductCode 下单）</li>
 *   <li>库存 queryProductInventoryList4Page（按仓库分页：qtyAvailable 可用、qtyOrdered 在途、qtyReserved 占用）</li>
 *   <li>入库单 winit.wh.inbound.order.create（直发海外验入库 DW，需要头程产品编码），查询 winit.wh.inbound.getOrderDetail
 *   （SHD 已上架、PEWC / EWC 到仓、STOP 终止；上架数量 actualQuantity，箱 / 套产品乘以标准件数），作废 winit.wh.inbound.voidOrder</li>
 *   <li>出库单 wh.outbound.createSubmittedOrder（version 2.0，shipperOrderNo = 包裹号，isRepeat = N 不允许重复），
 *   按卖家订单号查 queryOutboundOrderList，详情 queryOutboundOrder（状态见 {@link #outboundStatus}），作废 voidOutboundOrder
 *   （结果可能是作废中，要再查一次状态，VO 才是作废成功）</li>
 *   <li>费用 sms.incomeSettlement.pageChargeDetails（扣费日期跨度不超过 2 天；金额带符号，返利、折扣为负数）</li>
 *   <li>退件 rma.returnGoodsOrder.createReturnGoodsOrder（须关联万邑通的出库单，直接上架），查询 queryReturnOderList，取消 voidOrder</li>
 *   <li>调拨出库：出库单 inventoryServiceType = 2B（整箱出库，需联系商务开通），收件人为调入仓地址</li>
 * </ul>
 * 授权：appKey（万邑联登录账号）、token（万邑联个人中心）、platform（应用 Code）、clientId、clientSecret（开发者控制台创建应用时生成）；
 * 推送入库单另需头程产品编码 inboundProductCode（在万邑通「查询头程服务」中选择卖家直发的产品），目的国为英国、德国时还要进口商编码 importerCode。
 * 文档：https://developer.winit.com.cn/document/index.html。
 * <p>
 * 说明：按万邑通开放平台公开文档实现，尚未用真实账号联调。需要用真实账号核对的点：入库单没有按卖家订单号查询的接口，推送超时后重推前要先到万邑联确认；
 * 出库单作废后用同一包裹号重新推送是否会被 isRepeat = N 拒绝；
 * 退货订单按创建日期查询的最大跨度；没有出库单的退件只支持 ReturnLabel 服务，不能从系统推送
 */
@Component
public class WinitConnector implements OwhConnector {

    static final String NAME = "WINIT";
    static final String PROD_URL = "https://openapi.winit.com.cn/openapi/service";
    static final String TEST_URL = "https://sandboxopenapi.winit.com.cn/openapi/service";
    private static final String CODE_OK = "0";
    /** 出库单正在作废中 */
    private static final String CODE_VOIDING = "02010250093";
    private static final String V1 = "1.0";
    private static final String V2 = "2.0";
    private static final int FEE_PAGE_SIZE = 200;
    private static final int ADDRESS_MAX = 100;
    /** 查找出库单、退货订单时往前的天数 */
    private static final int LOOKBACK_DAYS = 180;
    private static final int FIND_PAGE_SIZE = 20;
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final OwhInfo INFO = new OwhInfo(OwhProvider.WINIT, "ecom.label.owh.provider.winit", List.of(
            CarrierField.text("appKey", "ecom.label.owh.cred.winitAccount", true),
            CarrierField.secret("token", "ecom.label.owh.cred.token"),
            CarrierField.text("platform", "ecom.label.owh.cred.platform", true),
            CarrierField.text("clientId", "ecom.label.owh.cred.clientId", true),
            CarrierField.secret("clientSecret", "ecom.label.owh.cred.clientSecret"),
            CarrierField.text("inboundProductCode", "ecom.label.owh.cred.inboundProductCode", false),
            CarrierField.text("importerCode", "ecom.label.owh.cred.importerCode", false)),
            PROD_URL, TEST_URL, EnumSet.allOf(OwhCapability.class), "https://developer.winit.com.cn/");

    @Override
    public OwhProvider provider() {
        return OwhProvider.WINIT;
    }

    @Override
    public OwhInfo info() {
        return INFO;
    }

    @Override
    public List<OwhData.Warehouse> warehouses(OwhContext ctx) {
        List<OwhData.Warehouse> out = new ArrayList<>();
        for (JsonNode n : OwhHttp.array(call(ctx, "queryWarehouse", V1, Map.of()), "list")) {
            out.add(new OwhData.Warehouse(OwhHttp.first(n, "warehouseCode"), OwhHttp.first(n, "warehouseName"), country(OwhHttp.first(n, "warehouseAddress"))));
        }
        return out;
    }

    /** 仓库地址以英文国家名开头（如 Germany,,Bremen,...） */
    private static String country(String address) {
        String name = address == null ? "" : address.split(",")[0].trim();
        for (String code : Locale.getISOCountries()) {
            if (name.equalsIgnoreCase(new Locale.Builder().setRegion(code).build().getDisplayCountry(Locale.ENGLISH))) {
                return code;
            }
        }
        return null;
    }

    @Override
    public List<OwhData.Product> products(OwhContext ctx, String warehouseCode) {
        List<OwhData.Product> out = new ArrayList<>();
        for (JsonNode w : OwhHttp.array(call(ctx, "queryWarehouse", V1, Map.of()), "list")) {
            String code = OwhHttp.first(w, "warehouseCode");
            if (StringUtils.hasText(warehouseCode) && !warehouseCode.equals(code)) {
                continue;
            }
            for (JsonNode n : OwhHttp.array(call(ctx, "queryDeliveryWay", V1, Map.of("warehouseID", String.valueOf(OwhHttp.first(w, "warehouseID")))), "list")) {
                out.add(new OwhData.Product(OwhHttp.first(n, "winitProductCode"), OwhHttp.first(n, "deliveryWay"), code, null));
            }
        }
        return out;
    }

    @Override
    public List<OwhData.Stock> inventory(OwhContext ctx, String warehouseCode) {
        List<OwhData.Stock> out = new ArrayList<>();
        for (int page = 1; page <= OwhMaps.INVENTORY_MAX_PAGES; page++) {
            JsonNode list = OwhHttp.array(call(ctx, "queryProductInventoryList4Page", V1, Map.of("inventoryType", "Warehouse", "warehouseCode", warehouseCode,
                    "pageNum", String.valueOf(page), "pageSize", String.valueOf(OwhMaps.PAGE_SIZE))), "list");
            for (JsonNode n : list) {
                out.add(new OwhData.Stock(OwhHttp.first(n, "productCode"), OwhHttp.dec(n, "qtyAvailable"), OwhHttp.dec(n, "qtyOrdered"),
                        OwhHttp.dec(n, "qtyReserved")));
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
        body.put("sellerOrderNo", d.refNo());
        body.put("orderType", "DW");
        body.put("winitProductCode", ctx.require(INFO, "inboundProductCode"));
        body.put("destinationWarehouseCode", d.warehouseCode());
        body.put("importerCode", ctx.optional("importerCode"));
        List<Map<String, Object>> packages = new ArrayList<>();
        for (OwhData.Box b : d.boxes()) {
            Map<String, Object> p = new LinkedHashMap<>();
            p.put("sellerCaseNo", String.valueOf(b.boxNo()));
            p.put("thirdPartyCaseNo", b.boxMark());
            p.put("sellerLength", b.length());
            p.put("sellerWidth", b.width());
            p.put("sellerHeight", b.height());
            p.put("sellerWeight", b.weight());
            List<Map<String, Object>> items = new ArrayList<>();
            for (OwhData.Line l : b.items()) {
                items.add(Map.of("merchandiseCode", l.sku(), "quantity", l.qty().intValue(), "skuType", "SINGLE"));
            }
            p.put("merchandiseList", items);
            packages.add(p);
        }
        body.put("packageList", packages);
        if (d.etaDate() != null) {
            body.put("directForecastInfo", Map.of("expectedSendWarehouseTime", d.etaDate().toString(), "preparedArrivePortDate", d.etaDate().toString()));
        }
        return require(call(ctx, "winit.wh.inbound.order.create", V1, body), "orderNo");
    }

    @Override
    public OwhData.InboundState queryInbound(OwhContext ctx, String owhOrderNo) {
        JsonNode data = call(ctx, "winit.wh.inbound.getOrderDetail", V1, Map.of("orderNo", owhOrderNo, "isIncludePackage", "N"));
        String raw = require(data, "status");
        OwhInboundStatus st = switch (raw) {
            case "SHD" -> OwhInboundStatus.RECEIVED;
            case "PEWC", "EWC" -> OwhInboundStatus.RECEIVING;
            case "STOP", "VO" -> OwhInboundStatus.CANCELLED;
            default -> OwhInboundStatus.PUSHED;
        };
        Map<String, BigDecimal> received = new LinkedHashMap<>();
        for (JsonNode n : OwhHttp.array(data, "merchandiseList")) {
            received.merge(OwhHttp.first(n, "merchandiseCode"), units(n, "actualQuantity"), BigDecimal::add);
        }
        return new OwhData.InboundState(st, raw, received, OwhHttp.beijing(OwhHttp.first(data, "shelveCompletedDate")));
    }

    /** 单品件数：箱 / 套产品的数量是箱数、套数，乘以标准件数 */
    private static BigDecimal units(JsonNode n, String field) {
        BigDecimal qty = OwhHttp.dec(n, field);
        String type = OwhHttp.first(n, "skuType");
        BigDecimal per = OwhHttp.dec(n, "standardPartsNum");
        return ("BOX".equals(type) || "SUITE".equals(type)) && per.signum() > 0 ? qty.multiply(per) : qty;
    }

    @Override
    public void cancelInbound(OwhContext ctx, String owhOrderNo) {
        call(ctx, "winit.wh.inbound.voidOrder", V1, Map.of("orderNo", owhOrderNo));
    }

    // ---------------------------------------------------------------- 出库

    @Override
    public OwhData.OutboundResult createOutbound(OwhContext ctx, OwhData.OutboundDraft d) {
        return outbound(ctx, d, false);
    }

    /** 调拨出库：整箱出库 2B */
    @Override
    public OwhData.OutboundResult createTransferOut(OwhContext ctx, OwhData.OutboundDraft d) {
        return outbound(ctx, d, true);
    }

    private OwhData.OutboundResult outbound(OwhContext ctx, OwhData.OutboundDraft d, boolean b2b) {
        OwhData.Receiver r = d.receiver();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("shipperOrderNo", d.refNo());
        body.put("isRepeat", "N");
        body.put("warehouseCode", d.warehouseCode());
        body.put("winitProductCode", d.productCode());
        body.put("newRecommendSwitch", "N");
        body.put("inventoryServiceType", b2b ? "2B" : "2C");
        body.put("platformOrderId", d.platformOrderNo());
        body.put("receiverName", r.name());
        body.put("receiverPhone", r.phone());
        body.put("receiverEmail", r.email());
        body.put("receiverCountry", r.country());
        body.put("receiverState", r.state());
        body.put("receiverCity", r.city());
        String[] address = OwhMaps.split(r.address(), ADDRESS_MAX);
        body.put("receiverAddressLine1", address[0]);
        body.put("receiverAddressLine2", address[1]);
        body.put("receiverPostcode", r.postcode());
        List<Map<String, Object>> items = new ArrayList<>();
        for (OwhData.Line l : d.items()) {
            items.add(Map.of("merchandiseCode", l.sku(), "quantity", l.qty().intValue()));
        }
        body.put("merchandiseList", items);
        JsonNode receipt = call(ctx, "wh.outbound.createSubmittedOrder", V2, body);
        if (b2b) {
            OwhMaps.verifyReceipt(d, reference(receipt, d.refNo()), OwhHttp.first(receipt, "warehouseCode"));
            orderNumber(receipt, d.refNo());
            String raw = OwhHttp.first(receipt, "status");
            if ("VOI".equals(raw) || "VO".equals(raw)) {
                throw new BizException("ecom.error.owh.findIncomplete", NAME, d.refNo());
            }
        }
        return new OwhData.OutboundResult(require(receipt, "orderNo"), null, null, null);
    }

    /** 按卖家订单号查找（不传状态时不含已作废的） */
    @Override
    public String findOutbound(OwhContext ctx, String refNo, LocalDateTime since) {
        String active = null;
        boolean voiding = false;
        for (JsonNode n : outboundList(ctx, refNo, since)) {
            if (refNo.equals(require(n, "sellerOrderNo"))) {
                OwhOutboundStatus status = outboundStatus(require(n, "status"));
                if (status == OwhOutboundStatus.INTERCEPTING) {
                    voiding = true;
                } else if (status != OwhOutboundStatus.CANCELLED) {
                    active = OwhMaps.uniqueOrder(refNo, active, require(n, "documentNo"));
                }
            }
        }
        // 普通包裹仍可找回唯一的有效单，仅有作废中记录时不得按查空处理。
        if (voiding && active == null) {
            throw new BizException("ecom.error.owh.findIncomplete", NAME, refNo);
        }
        return active;
    }

    @Override
    public OwhData.TransferOrder lookupTransferOut(OwhContext ctx, String refNo, LocalDateTime since, String warehouseCode) {
        TransferOrders orders = new TransferOrders(NAME, refNo, warehouseCode);
        for (JsonNode n : outboundList(ctx, refNo, since)) {
            if (!refNo.equals(reference(n, refNo))) {
                throw new BizException("ecom.error.owh.transferOriginMismatch", refNo);
            }
            orders.add(orderNumber(n, refNo), OwhHttp.first(n, "warehouseCode"), outboundStatus(require(n, "status"), refNo));
        }
        return orders.verify((no, code) -> outboundState(verifiedOrder(ctx, no, refNo, code), refNo));
    }

    private JsonNode outboundList(OwhContext ctx, String refNo, LocalDateTime since) {
        LocalDate today = LocalDate.now();
        if (since != null && since.toLocalDate().isBefore(today.minusDays(LOOKBACK_DAYS - 1))) {
            throw new BizException("ecom.error.owh.findIncomplete", NAME, refNo);
        }
        JsonNode resp = callRaw(ctx, "queryOutboundOrderList", V1, Map.of("sellerOrderNo", refNo, "dateOrderedStartDate",
                today.minusDays(LOOKBACK_DAYS).toString(), "dateOrderedEndDate", today.plusDays(1).toString(), "pageSize", FIND_PAGE_SIZE, "pageNum", 1));
        return OwhHttp.requireCompletePage(resp, NAME, refNo, FIND_PAGE_SIZE, "list");
    }

    private static String orderNumber(JsonNode order, String refNo) {
        return identity(order, refNo, "documentNo", "outboundOrderNum", "orderNo");
    }

    private static String reference(JsonNode order, String refNo) {
        return identity(order, refNo, "sellerOrderNo", "shipperOrderNo");
    }

    /** 不同接口使用不同的单号字段，同时出现时必须相符。 */
    private static String identity(JsonNode order, String refNo, String... fields) {
        String result = null;
        for (String field : fields) {
            String value = OwhHttp.text(order, field);
            if (value != null) {
                if (result != null && !result.equals(value)) {
                    throw new BizException("ecom.error.owh.transferOriginMismatch", refNo);
                }
                result = value;
            }
        }
        return result;
    }

    @Override
    public boolean matchesTransferOut(OwhContext ctx, String orderNo, String refNo, String warehouseCode) {
        return matches(outboundOrder(ctx, orderNo), orderNo, refNo, warehouseCode);
    }

    private JsonNode outboundOrder(OwhContext ctx, String orderNo) {
        JsonNode resp = callRaw(ctx, "queryOutboundOrder", V1, Map.of("outboundOrderNum", orderNo));
        JsonNode data = resp.path("data");
        if (!data.isArray() && !data.has("list")) {
            OwhHttp.checkTotal(resp, NAME, orderNo, 1);
            OwhHttp.checkTotal(data, NAME, orderNo, 1);
            return data;
        }
        JsonNode list = OwhHttp.requireCompletePage(resp, NAME, orderNo, 2, "list");
        if (list.size() != 1) {
            throw new BizException("ecom.error.owh.findIncomplete", NAME, orderNo);
        }
        return list.get(0);
    }

    private static boolean matches(JsonNode order, String orderNo, String refNo, String warehouseCode) {
        String code = OwhHttp.first(order, "warehouseCode");
        return orderNo.equals(orderNumber(order, refNo)) && refNo.equals(reference(order, refNo))
                && code != null && code.equals(warehouseCode);
    }

    @Override
    public OwhData.OutboundState queryTransferOut(OwhContext ctx, String orderNo, String refNo, String warehouseCode, boolean requireKnownStatus) {
        return outboundState(verifiedOrder(ctx, orderNo, refNo, warehouseCode), requireKnownStatus ? refNo : null);
    }

    private JsonNode verifiedOrder(OwhContext ctx, String orderNo, String refNo, String warehouseCode) {
        JsonNode order = outboundOrder(ctx, orderNo);
        if (!matches(order, orderNo, refNo, warehouseCode)) {
            throw new BizException("ecom.error.owh.transferOriginMismatch", refNo);
        }
        return order;
    }

    @Override
    public OwhData.OutboundState queryOutbound(OwhContext ctx, String owhOrderNo) {
        return outboundState(outboundOrder(ctx, owhOrderNo), null);
    }

    private static OwhData.OutboundState outboundState(JsonNode order, String lookupRefNo) {
        String raw = require(order, "status");
        String tracking = OwhHttp.first(order, "trackingNum");
        if (tracking == null) {
            for (JsonNode p : OwhHttp.array(order, "packageList")) {
                JsonNode nos = OwhHttp.array(p, "trackingNos");
                if (tracking == null && !nos.isEmpty() && StringUtils.hasText(nos.get(0).asString())) {
                    tracking = nos.get(0).asString().trim();
                }
            }
        }
        // 没有尾程跟踪号的渠道用万邑通自己的跟踪号
        return new OwhData.OutboundState(outboundStatus(raw, lookupRefNo), raw, tracking == null ? OwhHttp.first(order, "winitTrackingNo") : tracking,
                OwhHttp.first(order, "carrier", "carrierServiceName"), OwhHttp.beijing(OwhHttp.first(order, "outboundDate")));
    }

    /**
     * 出库单状态：DR 草稿、CFI 确认中、CF 已确认、PKC 拣选完成、PAC 打包完成、TSC 暂存完成 → 处理中；
     * OBC 出库完成（自提）、DLI 派送中、HPO 移交邮局、DLC 派送完成、DLF 派送失败、DSC 销毁完成 → 已出库；VOI 作废中 → 截单中；VO → 已取消；
     * EX 异常（部分子单已作废或派送失败）不自动处理，保持处理中由人工核对
     */
    static OwhOutboundStatus outboundStatus(String raw) {
        return outboundStatus(raw, null);
    }

    private static OwhOutboundStatus outboundStatus(String raw, String lookupRefNo) {
        return switch (raw) {
            case "OBC", "DLI", "HPO", "DLC", "DLF", "DSC" -> OwhOutboundStatus.OUTBOUND;
            case "VOI" -> OwhOutboundStatus.INTERCEPTING;
            case "VO" -> OwhOutboundStatus.CANCELLED;
            case "DR", "CFI", "CF", "PKC", "PAC", "TSC" -> OwhOutboundStatus.PUSHED;
            default -> TransferOrders.unverifiedStatus(NAME, lookupRefNo);
        };
    }

    /** 作废后再查一次状态：已作废为 true，作废中为 false */
    @Override
    public boolean cancelOutbound(OwhContext ctx, String owhOrderNo, String reason) {
        return cancelTransferOut(ctx, owhOrderNo, null, null);
    }

    @Override
    public boolean cancelTransferOut(OwhContext ctx, String owhOrderNo, String refNo, String warehouseCode) {
        JsonNode resp = send(ctx, "voidOutboundOrder", V1, Map.of("outboundOrderNum", owhOrderNo));
        String code = OwhHttp.text(resp, "code");
        if (CODE_VOIDING.equals(code)) {
            return false;
        }
        if (!CODE_OK.equals(code)) {
            throw rejected(resp);
        }
        OwhData.OutboundState state = refNo == null ? queryOutbound(ctx, owhOrderNo) : queryTransferOut(ctx, owhOrderNo, refNo, warehouseCode);
        return state.status() == OwhOutboundStatus.CANCELLED;
    }

    // ---------------------------------------------------------------- 费用

    @Override
    public List<OwhData.Fee> fees(OwhContext ctx, LocalDate begin, LocalDate end) {
        List<OwhData.Fee> out = new ArrayList<>();
        // 每次查询的时间区间不超过 2 天
        for (LocalDate from = begin; !from.isAfter(end); from = from.plusDays(2)) {
            LocalDate to = from.plusDays(1).isAfter(end) ? end : from.plusDays(1);
            for (int page = 1; page <= OwhMaps.MAX_PAGES; page++) {
                JsonNode list = OwhHttp.array(call(ctx, "sms.incomeSettlement.pageChargeDetails", V1, Map.of("deducationTimeStart", from.toString(),
                        "deducationTimeEnd", to.toString(), "pageParams", Map.of("pageNo", page, "pageSize", FEE_PAGE_SIZE))), "list");
                for (JsonNode n : list) {
                    String name = OwhHttp.first(n, "chargeName", "chargeCode");
                    LocalDate date = OwhHttp.date(OwhHttp.first(n, "chargeDate", "deducationTime"));
                    out.add(new OwhData.Fee(OwhHttp.first(n, "id"), OwhMaps.feeType(name), date == null ? to : date, OwhHttp.first(n, "businessDocumentNo"),
                            OwhHttp.first(n, "warehouseCode"), null, OwhHttp.first(n, "sourceCurrency"), OwhHttp.dec(n, "sourceAmt"), name));
                }
                if (list.size() < FEE_PAGE_SIZE) {
                    break;
                }
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- 退件

    @Override
    public String createReturn(OwhContext ctx, OwhData.ReturnDraft d) {
        if (d.owhOutboundNo() == null) {
            throw new BizException("ecom.error.owh.returnNoOutbound", NAME);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("customerOrderNo", d.refNo());
        body.put("isWinitOutbound", "Y");
        body.put("outboundOrderNo", d.owhOutboundNo());
        body.put("expressNo", d.trackingNo());
        body.put("supplierName", d.carrier());
        body.put("warehouseCode", d.warehouseCode());
        // 发件人用出库单的收件人
        body.put("userInfoSource", "ORI");
        List<Map<String, Object>> items = new ArrayList<>();
        for (OwhData.Line l : d.lines()) {
            items.add(Map.of("productCode", l.sku(), "productNum", l.qty().intValue(), "handleMethod", "SA", "shelveMethod", "GOOD_SA"));
        }
        body.put("ReturnGoodsList", items);
        return require(call(ctx, "rma.returnGoodsOrder.createReturnGoodsOrder", V1, body), "returnGoodsOrderNo");
    }

    @Override
    public String findReturn(OwhContext ctx, String refNo) {
        JsonNode n = returnOrder(ctx, "customerOrderNo", refNo);
        return n == null || returnStatus(OwhHttp.first(n, "status")) == OwhReturnStatus.CANCELLED ? null : OwhHttp.first(n, "returnGoodsOrderNo");
    }

    @Override
    public OwhData.ReturnState queryReturn(OwhContext ctx, String owhOrderNo) {
        JsonNode data = returnOrder(ctx, "returnGoodsOrderNo", owhOrderNo);
        if (data == null) {
            throw new BizException("ecom.error.owh.badResponse", NAME, owhOrderNo);
        }
        String raw = require(data, "status");
        Map<String, BigDecimal> good = new LinkedHashMap<>();
        Map<String, BigDecimal> bad = new LinkedHashMap<>();
        for (JsonNode n : OwhHttp.array(data, "shelveGoodsList")) {
            String method = OwhHttp.first(n, "shelveMethod");
            if ("DE".equals(method)) {
                // 已销毁的没有进入库存
                continue;
            }
            boolean defective = "DEFECTIVE_SA".equals(method) || "DEFECTIVE".equals(OwhHttp.first(n, "merchandiseGrade"));
            (defective ? bad : good).merge(OwhHttp.first(n, "merchandiseCode"), units(n, "confirmQty"), BigDecimal::add);
        }
        return new OwhData.ReturnState(returnStatus(raw), raw, good, bad, OwhHttp.beijing(OwhHttp.first(data, "completeTime")));
    }

    /** 退货订单状态：OC 已完成；CD 已取消、VO 已作废、STOP 已终止；其余处理中 */
    private static OwhReturnStatus returnStatus(String raw) {
        return switch (String.valueOf(raw)) {
            case "OC" -> OwhReturnStatus.RECEIVED;
            case "CD", "VO", "STOP" -> OwhReturnStatus.CANCELLED;
            default -> OwhReturnStatus.PUSHED;
        };
    }

    private JsonNode returnOrder(OwhContext ctx, String field, String value) {
        LocalDate today = LocalDate.now();
        for (JsonNode n : OwhHttp.array(call(ctx, "rma.returnGoodsOrder.queryReturnOderList", V1, Map.of(field, value, "OderStartDatetime",
                today.minusDays(LOOKBACK_DAYS).toString(), "OderEndDatetime", today.plusDays(1).toString(), "pageParams", Map.of("pageSize", 20, "pageNo", 1))), "list")) {
            if (!"returnGoodsOrderNo".equals(field) || value.equals(OwhHttp.first(n, "returnGoodsOrderNo"))) {
                return n;
            }
        }
        return null;
    }

    @Override
    public void cancelReturn(OwhContext ctx, String owhOrderNo) {
        JsonNode data = call(ctx, "rma.returnGoodsOrder.voidOrder", V1, Map.of("returnGoodsOrderNos", List.of(owhOrderNo)));
        for (JsonNode n : OwhHttp.array(data, "results")) {
            if (!"Y".equals(OwhHttp.first(n, "result"))) {
                throw new BizException("ecom.error.owh.rejected", NAME, OwhHttp.abbreviate(String.valueOf(OwhHttp.first(n, "reason"))));
            }
        }
    }

    // ---------------------------------------------------------------- 签名与调用

    /** 签名原文：secret action{action} app_key{appKey} data{data} format{json} platform{platform} sign_method{md5} timestamp{ts} version{version} secret，MD5 大写 */
    public static String sign(String secret, String action, String appKey, String data, String platform, String timestamp, String version) {
        return CarrierSigns.md5Lower(secret + "action" + action + "app_key" + appKey + "data" + data + "format" + "json" + "platform" + platform
                + "sign_method" + "md5" + "timestamp" + timestamp + "version" + version + secret).toUpperCase(Locale.ROOT);
    }

    /** 字段按名称排序、去掉空值（签名要求 data 中的字段也按字母顺序） */
    static Object canonical(Object v) {
        if (v instanceof Map<?, ?> m) {
            Map<String, Object> out = new TreeMap<>();
            m.forEach((k, x) -> {
                if (x != null) {
                    out.put(String.valueOf(k), canonical(x));
                }
            });
            return out;
        }
        return v instanceof List<?> l ? l.stream().map(WinitConnector::canonical).toList() : v;
    }

    private static String require(JsonNode data, String field) {
        String v = OwhHttp.first(data, field);
        if (v == null) {
            throw new BizException("ecom.error.owh.badResponse", NAME, field);
        }
        return v;
    }

    private JsonNode call(OwhContext ctx, String action, String version, Map<String, ?> payload) {
        JsonNode d = callRaw(ctx, action, version, payload).get("data");
        return d == null || d.isNull() ? OwhHttp.MAPPER.createObjectNode() : d;
    }

    private JsonNode callRaw(OwhContext ctx, String action, String version, Map<String, ?> payload) {
        JsonNode resp = send(ctx, action, version, payload);
        if (!CODE_OK.equals(OwhHttp.text(resp, "code"))) {
            throw rejected(resp);
        }
        return resp;
    }

    private static JsonNode send(OwhContext ctx, String action, String version, Map<String, ?> payload) {
        String appKey = ctx.require(INFO, "appKey");
        String platform = ctx.require(INFO, "platform");
        String data = OwhHttp.write(canonical(payload));
        String ts = LocalDateTime.now(OwhHttp.BEIJING).format(TS);
        String sign = sign(ctx.require(INFO, "token"), action, appKey, data, platform, ts, version);
        String clientSign = sign(ctx.require(INFO, "clientSecret"), action, appKey, data, platform, ts, version);
        // 按签名使用的 data 原文拼接请求体，保证与签名一致
        String body = "{\"action\":" + OwhHttp.write(action) + ",\"app_key\":" + OwhHttp.write(appKey) + ",\"client_id\":" + OwhHttp.write(ctx.require(INFO, "clientId"))
                + ",\"client_sign\":" + OwhHttp.write(clientSign) + ",\"data\":" + data + ",\"format\":\"json\",\"language\":\"zh_CN\",\"platform\":"
                + OwhHttp.write(platform) + ",\"sign\":" + OwhHttp.write(sign) + ",\"sign_method\":\"md5\",\"timestamp\":" + OwhHttp.write(ts)
                + ",\"version\":\"" + version + "\"}";
        return OwhHttp.postJson(ctx.endpoint(INFO), Map.of(), body, NAME);
    }

    private static BizException rejected(JsonNode resp) {
        String msg = OwhHttp.first(resp, "msg", "message");
        String code = OwhHttp.text(resp, "code");
        return new BizException("ecom.error.owh.rejected", NAME, OwhHttp.abbreviate((code == null ? "" : code + " ") + (msg == null ? String.valueOf(resp) : msg)));
    }
}
