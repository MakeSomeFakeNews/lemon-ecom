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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 谷仓海外仓（Goodcang OMS 开放接口，{@code /public_open/<模块>/<方法>}）：POST JSON，请求头 {@code app-token}、{@code app-key}
 * （OMS 后台「系统设置 → 开发者中心」，仅主账号可见）。V1 接口返回 {@code {"ask":"Success|Failure","message":"...","data":...}}，
 * V2 接口（费用流水）返回 {@code {"code":0,"message":"...","data":...}}。
 * <ul>
 *   <li>仓库 base_data/get_warehouse；物流产品 base_data/get_shipping_method（只取尾程、自提产品）</li>
 *   <li>库存 inventory/get_product_inventory（每页最多 200，sellable 可售、onway + pending 在途 / 待上架、reserved 待出库）</li>
 *   <li>入库单 inbound_order/create_grn（自发入库单 transit_type = 0，verify = 1 直接提交审核；自发入库单必须有预计到仓日期与跟踪号），
 *   查询 get_grn_detail（receiving_status：0 草稿、1 待审核、2 审核不通过、3–6 中转仓、7 海外仓在途、8 收货中、9 收货完成、10 上架完成、100 废弃；
 *   overseas_detail 的 overseas_shelves_count 为上架数量），废弃 del_grn</li>
 *   <li>出库单 order/create_order（reference_no = 包裹号，正常订单的参考号唯一；verify = 1 新建并审核，不传时停在草稿不会发货），
 *   查询 get_order_by_code、get_order_by_ref_code（order_status：C 待审核、W 待发货、D 已发货、H 暂存、N 异常、P 问题件、X 废弃），
 *   取消 cancel_order（cancel_status：2 拦截成功、3 拦截失败；仓库已下架的不能取消）</li>
 *   <li>费用 finance/cost_flow_list（发生时间区间，只取扣款 flow_type = 1；5000 条之后用 next_page_token 翻页）；
 *   仓租另取 finance/get_wh_inventory_storage 与 get_wh_inventory_storage_detail（按 SKU 的明细），流水中的仓租不再计</li>
 *   <li>退件 return_order/create（须关联谷仓的出库单，买家自寄 logistics = 1），查询 search（asro_status：0 草稿、1 已提交、4 收货完成、7 处理中、
 *   5 处理完成、6 废弃；明细 sellable_qty 良品、unsellable_qty 不良品），废弃 discard</li>
 *   <li>调拨出库：同出库单，收件人为调入仓地址</li>
 * </ul>
 * 文档：https://oms.goodcang.com/default/open/api-call。测试环境为谷仓的 UAT 地址，需向谷仓申请账号。
 * <p>
 * 说明：按谷仓开放接口公开文档实现，尚未用真实账号联调。需要用真实账号核对的点：get_order_by_ref_code 查不到时的返回（文档没有说明，失败时再核对订单列表）；
 * 仓租明细的产品代码是否为「客户代码-SKU」（按仓租单号中的客户代码去掉前缀）；
 * 退款、调账等入款流水不同步，需要人工核对；待审核的退件单废弃后还要谷仓确认
 */
@Component
public class GoodcangConnector implements OwhConnector {

    static final String NAME = "Goodcang";
    static final String PROD_URL = "https://oms.goodcang.net/public_open";
    static final String TEST_URL = "https://uat-oms.eminxing.com/public_open";
    private static final String ASK_OK = "Success";
    /** 按参考号核对订单列表时每页条数（接口上限）与最多页数，超过时无法确认 */
    private static final int FIND_PAGE_SIZE = 100;
    private static final int FIND_MAX_PAGES = 50;
    private static final int PAGE_SIZE = 200;
    /** 地址行的最大长度，超出的部分放到第二行 */
    private static final int ADDRESS_MAX = 50;
    /** 可用于出库的物流产品类型：0 尾程、6 自提 */
    private static final Set<String> OUTBOUND_TYPES = Set.of("0", "6");
    private static final OwhInfo INFO = new OwhInfo(OwhProvider.GOODCANG, "ecom.label.owh.provider.goodcang", List.of(
            CarrierField.text("appKey", "ecom.label.owh.cred.appKey", true),
            CarrierField.secret("appToken", "ecom.label.owh.cred.appToken")),
            PROD_URL, TEST_URL, EnumSet.allOf(OwhCapability.class), "https://open.goodcang.com/");

    @Override
    public OwhProvider provider() {
        return OwhProvider.GOODCANG;
    }

    @Override
    public OwhInfo info() {
        return INFO;
    }

    @Override
    public List<OwhData.Warehouse> warehouses(OwhContext ctx) {
        List<OwhData.Warehouse> out = new ArrayList<>();
        for (JsonNode n : OwhHttp.array(call(ctx, "base_data/get_warehouse", Map.of()))) {
            out.add(new OwhData.Warehouse(OwhHttp.text(n, "warehouse_code"), OwhHttp.first(n, "warehouse_name"), OwhHttp.first(n, "country_code")));
        }
        return out;
    }

    @Override
    public List<OwhData.Product> products(OwhContext ctx, String warehouseCode) {
        Map<String, Object> body = new LinkedHashMap<>();
        if (StringUtils.hasText(warehouseCode)) {
            body.put("warehouseCode", warehouseCode);
        }
        List<OwhData.Product> out = new ArrayList<>();
        for (JsonNode n : OwhHttp.array(call(ctx, "base_data/get_shipping_method", body))) {
            String type = OwhHttp.first(n, "type");
            if (type != null && !OUTBOUND_TYPES.contains(type)) {
                continue;
            }
            out.add(new OwhData.Product(OwhHttp.first(n, "code"), OwhHttp.first(n, "name", "name_en"),
                    OwhHttp.first(n, "warehouse_code") == null ? warehouseCode : OwhHttp.first(n, "warehouse_code"), OwhHttp.first(n, "sp_code")));
        }
        return out;
    }

    @Override
    public List<OwhData.Stock> inventory(OwhContext ctx, String warehouseCode) {
        List<OwhData.Stock> out = new ArrayList<>();
        for (int page = 1; page <= OwhMaps.INVENTORY_MAX_PAGES; page++) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("pageSize", PAGE_SIZE);
            body.put("page", page);
            body.put("warehouse_code", warehouseCode);
            JsonNode list = OwhHttp.array(call(ctx, "inventory/get_product_inventory", body));
            for (JsonNode n : list) {
                out.add(new OwhData.Stock(OwhHttp.text(n, "product_sku"), OwhHttp.dec(n, "sellable"),
                        OwhHttp.dec(n, "onway").add(OwhHttp.dec(n, "pending")), OwhHttp.dec(n, "reserved")));
            }
            if (list.size() < PAGE_SIZE) {
                return out;
            }
        }
        throw new BizException("ecom.error.owh.inventoryTruncated", NAME, out.size());
    }

    // ---------------------------------------------------------------- 入库

    @Override
    public String createInbound(OwhContext ctx, OwhData.InboundDraft d) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("reference_no", d.refNo());
        body.put("transit_type", 0);
        body.put("receiving_shipping_type", shippingType(d.transportMode()));
        body.put("tracking_number", d.trackingNo());
        body.put("warehouse_code", d.warehouseCode());
        body.put("eta_date", d.etaDate() == null ? null : d.etaDate().toString());
        body.put("receiving_desc", d.remark());
        body.put("verify", 1);
        List<Map<String, Object>> boxes = new ArrayList<>();
        for (OwhData.Box b : d.boxes()) {
            Map<String, Object> box = new LinkedHashMap<>();
            box.put("box_no", b.boxNo());
            box.put("reference_box_no", b.boxMark());
            List<Map<String, Object>> items = new ArrayList<>();
            for (OwhData.Line l : b.items()) {
                items.add(Map.of("product_sku", l.sku(), "quantity", l.qty().intValue()));
            }
            box.put("box_details", items);
            boxes.add(box);
        }
        body.put("items", boxes);
        return require(call(ctx, "inbound_order/create_grn", body), "receiving_code");
    }

    /** 按参考号查找：列表接口不能按参考号过滤，取最近创建的逐条比对 */
    @Override
    public String findInbound(OwhContext ctx, String refNo) {
        for (int page = 1; page <= 10; page++) {
            JsonNode list = OwhHttp.array(call(ctx, "inbound_order/get_grn_list", Map.of("page", page, "page_size", 100,
                    "create_date_from", LocalDate.now().minusDays(30) + " 00:00:00", "create_date_to", LocalDate.now().plusDays(1) + " 23:59:59")));
            for (JsonNode n : list) {
                if (refNo.equals(OwhHttp.text(n, "reference_no")) && !"100".equals(OwhHttp.text(n, "receiving_status"))) {
                    return OwhHttp.text(n, "receiving_code");
                }
            }
            if (list.size() < 100) {
                return null;
            }
        }
        throw new BizException("ecom.error.owh.findIncomplete", NAME, refNo);
    }

    @Override
    public OwhData.InboundState queryInbound(OwhContext ctx, String owhOrderNo) {
        JsonNode data = call(ctx, "inbound_order/get_grn_detail", Map.of("receiving_code", owhOrderNo));
        String raw = require(data, "receiving_status");
        OwhInboundStatus st = switch (raw) {
            case "10" -> OwhInboundStatus.RECEIVED;
            case "8", "9" -> OwhInboundStatus.RECEIVING;
            case "100" -> OwhInboundStatus.CANCELLED;
            default -> OwhInboundStatus.PUSHED;
        };
        Map<String, BigDecimal> received = new LinkedHashMap<>();
        for (JsonNode n : OwhHttp.array(data, "overseas_detail")) {
            received.merge(OwhHttp.text(n, "product_sku"), OwhHttp.dec(n, "overseas_shelves_count"), BigDecimal::add);
        }
        return new OwhData.InboundState(st, raw, received, OwhHttp.dateTime(OwhHttp.first(data, "gc_putaway_time", "update_at")));
    }

    /** 废弃入库单 inbound_order/del_grn（未到仓的入库单） */
    @Override
    public void cancelInbound(OwhContext ctx, String owhOrderNo) {
        call(ctx, "inbound_order/del_grn", Map.of("receiving_code", owhOrderNo));
    }

    // ---------------------------------------------------------------- 出库

    @Override
    public OwhData.OutboundResult createOutbound(OwhContext ctx, OwhData.OutboundDraft d) {
        return outbound(ctx, d, false);
    }

    @Override
    public OwhData.OutboundResult createTransferOut(OwhContext ctx, OwhData.OutboundDraft d) {
        return outbound(ctx, d, true);
    }

    private OwhData.OutboundResult outbound(OwhContext ctx, OwhData.OutboundDraft d, boolean transfer) {
        OwhData.Receiver r = d.receiver();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("reference_no", d.refNo());
        body.put("platform", "OTHER");
        body.put("shipping_method", d.productCode());
        body.put("warehouse_code", d.warehouseCode());
        body.put("country_code", r.country());
        body.put("province", r.state());
        body.put("city", r.city());
        String[] address = OwhMaps.split(r.address(), ADDRESS_MAX);
        body.put("address1", address[0]);
        body.put("address2", address[1]);
        body.put("zipcode", r.postcode());
        body.put("name", r.name());
        body.put("phone", r.phone());
        body.put("email", r.email());
        body.put("order_desc", StringUtils.hasText(d.remark()) ? d.remark() : d.platformOrderNo());
        body.put("verify", 1);
        List<Map<String, Object>> items = new ArrayList<>();
        for (OwhData.Line l : d.items()) {
            items.add(Map.of("product_sku", l.sku(), "quantity", l.qty().intValue()));
        }
        body.put("items", items);
        JsonNode receipt = call(ctx, "order/create_order", body);
        if (transfer) {
            OwhMaps.verifyReceipt(d, OwhHttp.first(receipt, "reference_no"), OwhHttp.first(receipt, "warehouse_code"));
        }
        return new OwhData.OutboundResult(require(receipt, "order_code"), null, null, null);
    }

    /**
     * 参考号对应的有效订单（废弃的不返回）。get_order_by_ref_code 的公开文档没有说明「不存在」的错误码，返回失败可能是不存在，也可能是
     * 系统繁忙、授权问题：再按创建时间逐页核对草稿 / 待审核列表和订单列表，全部查完仍没有的才是不存在
     */
    @Override
    public String findOutbound(OwhContext ctx, String refNo, LocalDateTime since) {
        return findOrder(ctx, refNo, since, null);
    }

    @Override
    public OwhData.TransferOrder lookupTransferOut(OwhContext ctx, String refNo, LocalDateTime since, String warehouseCode) {
        TransferOrders orders = new TransferOrders(NAME, refNo, warehouseCode);
        findOrder(ctx, refNo, since, orders);
        return orders.verify((no, code) -> outboundState(verifiedOrder(ctx, no, refNo, code), refNo));
    }

    private String findOrder(OwhContext ctx, String refNo, LocalDateTime since, TransferOrders orders) {
        try {
            JsonNode resp = callRaw(ctx, "order/get_order_by_ref_code", Map.of("reference_no", refNo));
            JsonNode data = data(resp);
            String no = OwhHttp.first(data, "order_code");
            if (orders != null) {
                OwhHttp.checkTotal(resp, NAME, refNo, no == null ? 0 : 1);
                OwhHttp.checkTotal(data, NAME, refNo, no == null ? 0 : 1);
            }
            if (no != null) {
                if (orders == null) {
                    return no;
                }
                String reference = OwhHttp.first(data, "reference_no");
                if (reference != null && !refNo.equals(reference)) {
                    throw new BizException("ecom.error.owh.transferOriginMismatch", refNo);
                }
                String raw = OwhHttp.first(data, "order_status");
                orders.add(no, OwhHttp.first(data, "warehouse_code"), raw == null ? null : outboundStatus(raw, refNo));
            } else if (!data.isEmpty() || !data.isArray() && !data.isObject()) {
                throw new BizException("ecom.error.owh.findIncomplete", NAME, refNo);
            }
        } catch (BizException e) {
            if (!OwhHttp.isRejected(e)) {
                throw e;
            }
        }
        LocalDate from = (since == null ? LocalDateTime.now().minusDays(30) : since).toLocalDate().minusDays(1);
        // 调拨还需查完草稿和正式单，不能根据单条直接命中就断定同参考号唯一。
        for (String status : List.of("H", "C")) {
            String no = findInList(ctx, "order/get_draft_order_list", refNo, from, status, orders);
            if (no != null) {
                return no;
            }
        }
        return findInList(ctx, "order/get_order_list", refNo, from, null, orders);
    }

    private String findInList(OwhContext ctx, String path, String refNo, LocalDate from, String status, TransferOrders orders) {
        Integer total = null;
        Set<String> seen = new HashSet<>();
        LocalDate until = LocalDate.now().plusDays(2);
        for (int page = 1; page <= FIND_MAX_PAGES; page++) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("page", page);
            body.put("pageSize", FIND_PAGE_SIZE);
            body.put("create_date_from", from + " 00:00:00");
            body.put("create_date_to", until + " 00:00:00");
            if (status != null) {
                body.put("order_status", status);
            }
            JsonNode resp = callRaw(ctx, path, body);
            JsonNode list = OwhHttp.requireArray(resp, NAME, refNo, "data");
            Integer count = OwhHttp.total(resp, NAME, refNo);
            if (count != null) {
                if (total != null && !total.equals(count)) {
                    throw new BizException("ecom.error.owh.findIncomplete", NAME, refNo);
                }
                total = count;
            }
            for (JsonNode n : list) {
                if (refNo.equals(require(n, "reference_no"))) {
                    OwhOutboundStatus st = outboundStatus(require(n, "order_status"), orders == null ? null : refNo);
                    if (orders != null) {
                        orders.add(require(n, "order_code"), OwhHttp.first(n, "warehouse_code"), st);
                    } else if (st != OwhOutboundStatus.CANCELLED) {
                        return require(n, "order_code");
                    }
                } else if (orders != null) {
                    orders.recordOtherReference(require(n, "order_code"));
                }
            }
            // 重复页、跨页重叠都会虚增已查条数，不能据此判定远端未建单。
            for (JsonNode n : list) {
                if (!seen.add(require(n, "order_code"))) {
                    throw new BizException("ecom.error.owh.findIncomplete", NAME, refNo);
                }
            }
            if (total != null) {
                if (seen.size() == total) {
                    return null;
                }
                if (seen.size() > total || list.size() < FIND_PAGE_SIZE) {
                    throw new BizException("ecom.error.owh.findIncomplete", NAME, refNo);
                }
            }
            if (list.size() < FIND_PAGE_SIZE) {
                return null;
            }
        }
        throw new BizException("ecom.error.owh.findIncomplete", NAME, refNo);
    }

    @Override
    public boolean matchesTransferOut(OwhContext ctx, String orderNo, String refNo, String warehouseCode) {
        return matches(transferOrder(ctx, orderNo), orderNo, refNo, warehouseCode);
    }

    private JsonNode transferOrder(OwhContext ctx, String orderNo) {
        JsonNode resp = callRaw(ctx, "order/get_order_by_code", Map.of("order_code", orderNo));
        JsonNode order = data(resp);
        OwhHttp.checkTotal(resp, NAME, orderNo, 1);
        OwhHttp.checkTotal(order, NAME, orderNo, 1);
        return order;
    }

    private static boolean matches(JsonNode order, String orderNo, String refNo, String warehouseCode) {
        String code = OwhHttp.first(order, "warehouse_code");
        return orderNo.equals(OwhHttp.first(order, "order_code")) && refNo.equals(OwhHttp.first(order, "reference_no"))
                && code != null && code.equals(warehouseCode);
    }

    @Override
    public OwhData.OutboundState queryTransferOut(OwhContext ctx, String orderNo, String refNo, String warehouseCode, boolean requireKnownStatus) {
        return outboundState(verifiedOrder(ctx, orderNo, refNo, warehouseCode), requireKnownStatus ? refNo : null);
    }

    private JsonNode verifiedOrder(OwhContext ctx, String orderNo, String refNo, String warehouseCode) {
        JsonNode order = transferOrder(ctx, orderNo);
        if (!matches(order, orderNo, refNo, warehouseCode)) {
            throw new BizException("ecom.error.owh.transferOriginMismatch", refNo);
        }
        return order;
    }

    @Override
    public OwhData.OutboundState queryOutbound(OwhContext ctx, String owhOrderNo) {
        return outboundState(call(ctx, "order/get_order_by_code", Map.of("order_code", owhOrderNo)), null);
    }

    private static OwhOutboundStatus outboundStatus(String raw, String lookupRefNo) {
        return switch (raw) {
            case "D" -> OwhOutboundStatus.OUTBOUND;
            case "X" -> OwhOutboundStatus.CANCELLED;
            case "C", "W", "H", "N", "P" -> OwhOutboundStatus.PUSHED;
            default -> TransferOrders.unverifiedStatus(NAME, lookupRefNo);
        };
    }

    private static OwhData.OutboundState outboundState(JsonNode data, String lookupRefNo) {
        String raw = require(data, "order_status");
        OwhOutboundStatus st = outboundStatus(raw, lookupRefNo);
        String tracking = OwhHttp.first(data, "tracking_no");
        if (tracking == null) {
            // 一票多箱时跟踪号在箱子上
            for (JsonNode box : OwhHttp.array(data, "orderBoxInfo")) {
                tracking = tracking == null ? OwhHttp.first(box, "tracking_number") : tracking;
            }
        }
        String reason = st == OwhOutboundStatus.PUSHED ? OwhHttp.first(data, "abnormal_problem_reason") : null;
        return new OwhData.OutboundState(st, OwhMaps.raw(raw, reason), tracking, null, OwhHttp.dateTime(OwhHttp.first(data, "date_shipping")));
    }

    @Override
    public boolean cancelOutbound(OwhContext ctx, String owhOrderNo, String reason) {
        JsonNode resp = callRaw(ctx, "order/cancel_order", Map.of("order_code", owhOrderNo, "reason", reason == null ? "cancel" : reason));
        String status = OwhHttp.first(resp, "cancel_status");
        if (status == null) {
            status = OwhHttp.first(resp.get("data"), "cancel_status");
        }
        if ("3".equals(status)) {
            throw new BizException("ecom.error.owh.rejected", NAME, "cancel_status 3 " + String.valueOf(OwhHttp.first(resp, "message")));
        }
        return "2".equals(status);
    }

    // ---------------------------------------------------------------- 费用

    @Override
    public List<OwhData.Fee> fees(OwhContext ctx, LocalDate begin, LocalDate end) {
        List<OwhData.Fee> out = new ArrayList<>();
        Map<String, Integer> repeated = new HashMap<>();
        String token = null;
        for (int page = 1; page <= OwhMaps.MAX_PAGES; page++) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("flow_type", "1");
            body.put("happen_start_time", begin + " 00:00:00");
            body.put("happen_end_time", end + " 23:59:59");
            body.put("page", page);
            body.put("page_size", PAGE_SIZE);
            if (token != null) {
                body.put("next_page_token", token);
            }
            JsonNode data = callV2(ctx, "finance/cost_flow_list", body);
            JsonNode list = OwhHttp.array(data, "list");
            for (JsonNode n : list) {
                String name = OwhHttp.first(n, "types_of_fee_name_cn", "types_of_fee_text", "types_of_fee_name_en");
                if (OwhMaps.feeType(name) == OwhFeeType.STORAGE) {
                    continue;
                }
                LocalDate date = OwhHttp.date(OwhHttp.first(n, "add_time"));
                BigDecimal amount = OwhHttp.dec(n, "amount").abs();
                String order = OwhHttp.first(n, "order_number");
                String currency = OwhHttp.first(n, "currency_code");
                // 流水没有唯一编号：按内容生成，内容完全相同的依次编号
                String key = String.join("|", String.valueOf(OwhHttp.first(n, "reference_number")), String.valueOf(order), String.valueOf(name),
                        amount.stripTrailingZeros().toPlainString(), String.valueOf(currency), String.valueOf(OwhHttp.first(n, "add_time")));
                String id = CarrierSigns.md5Lower(key + "|" + repeated.merge(key, 1, Integer::sum));
                out.add(new OwhData.Fee(id, OwhMaps.feeType(name), date == null ? end : date, order, null, null, currency, amount, name));
            }
            if (list.size() < PAGE_SIZE) {
                break;
            }
            token = OwhHttp.first(data, "next_page_token");
        }
        storageFees(ctx, begin, end, out);
        return out;
    }

    /** 仓租：每张仓租单按 SKU 汇总 */
    private void storageFees(OwhContext ctx, LocalDate begin, LocalDate end, List<OwhData.Fee> out) {
        for (int page = 1; page <= OwhMaps.MAX_PAGES; page++) {
            JsonNode list = OwhHttp.array(call(ctx, "finance/get_wh_inventory_storage", Map.of("dateFrom", begin + " 00:00:00", "dateTo", end + " 23:59:59",
                    "page", page, "pageSize", OwhMaps.PAGE_SIZE)));
            for (JsonNode w : list) {
                String no = OwhHttp.first(w, "wis_code");
                LocalDate date = OwhHttp.date(OwhHttp.first(w, "is_date"));
                String warehouse = OwhHttp.first(w, "ow_id_charge");
                String currency = OwhHttp.first(w, "settlement_currency_code", "currency_code");
                Map<String, BigDecimal> bySku = new LinkedHashMap<>();
                for (JsonNode d : OwhHttp.array(call(ctx, "finance/get_wh_inventory_storage_detail", Map.of("wis_code", no)))) {
                    bySku.merge(sku(no, OwhHttp.first(d, "product_barcode")), OwhHttp.dec(d, "settlement_amount", "bill_amount"), BigDecimal::add);
                }
                if (bySku.isEmpty()) {
                    bySku.put("", OwhHttp.dec(w, "is_settlement_amount", "is_amount"));
                }
                bySku.forEach((sku, amount) -> out.add(new OwhData.Fee(CarrierSigns.md5Lower(no + "|" + sku), OwhFeeType.STORAGE, date == null ? end : date, no,
                        warehouse, sku.isEmpty() ? null : sku, currency, amount, no)));
            }
            if (list.size() < OwhMaps.PAGE_SIZE) {
                break;
            }
        }
    }

    /** 产品代码「客户代码-SKU」去掉客户代码，客户代码取自仓租单号（WT{客户代码}-…） */
    private static String sku(String storageNo, String barcode) {
        if (barcode == null) {
            return "";
        }
        int i = storageNo.indexOf('-');
        String prefix = storageNo.startsWith("WT") && i > 2 ? storageNo.substring(2, i) + "-" : null;
        return prefix != null && barcode.startsWith(prefix) ? barcode.substring(prefix.length()) : barcode;
    }

    // ---------------------------------------------------------------- 退件

    @Override
    public String createReturn(OwhContext ctx, OwhData.ReturnDraft d) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("order_code", d.owhOutboundNo());
        body.put("ref_no", d.refNo());
        // 1 谷仓发货的退件，2 不是谷仓发货的
        body.put("return_identification", d.owhOutboundNo() == null ? 2 : 1);
        body.put("is_verify", "1");
        body.put("warehouse_code", d.warehouseCode());
        body.put("service_type", 1);
        // 自选物流：买家自己寄回
        body.put("logistics", "1");
        body.put("tracking_no", d.trackingNo());
        body.put("ro_desc", d.remark());
        List<Map<String, Object>> items = new ArrayList<>();
        for (OwhData.Line l : d.lines()) {
            items.add(Map.of("product_sku", l.sku(), "num", l.qty().intValue()));
        }
        body.put("product_list", items);
        OwhData.Receiver s = d.sender();
        if (s != null) {
            Map<String, Object> from = new LinkedHashMap<>();
            from.put("name", s.name());
            from.put("country_code", s.country());
            from.put("province", s.state());
            from.put("city", s.city());
            String[] address = OwhMaps.split(s.address(), ADDRESS_MAX);
            from.put("address1", address[0]);
            from.put("address2", address[1]);
            from.put("zipcode", s.postcode());
            from.put("phone", s.phone());
            body.put("delivery_address", from);
        }
        return require(call(ctx, "return_order/create", body), "return_order_code");
    }

    @Override
    public String findReturn(OwhContext ctx, String refNo) {
        return OwhHttp.nullIfRejected(() -> {
            JsonNode data = one(call(ctx, "return_order/search", Map.of("reference_no", refNo)));
            return "6".equals(OwhHttp.first(data, "asro_status")) ? null : OwhHttp.first(data, "asro_code");
        });
    }

    @Override
    public OwhData.ReturnState queryReturn(OwhContext ctx, String owhOrderNo) {
        JsonNode data = one(call(ctx, "return_order/search", Map.of("asroCodes", owhOrderNo)));
        String raw = require(data, "asro_status");
        OwhReturnStatus st = switch (raw) {
            case "5" -> OwhReturnStatus.RECEIVED;
            case "6" -> OwhReturnStatus.CANCELLED;
            default -> OwhReturnStatus.PUSHED;
        };
        Map<String, BigDecimal> good = new LinkedHashMap<>();
        Map<String, BigDecimal> bad = new LinkedHashMap<>();
        for (JsonNode n : OwhHttp.array(data, "product_detail")) {
            String sku = OwhHttp.text(n, "product_sku");
            good.merge(sku, OwhHttp.dec(n, "sellable_qty"), BigDecimal::add);
            bad.merge(sku, OwhHttp.dec(n, "unsellable_qty"), BigDecimal::add);
        }
        return new OwhData.ReturnState(st, raw, good, bad, OwhHttp.dateTime(OwhHttp.first(data, "asro_putaway_time")));
    }

    /** 废弃退件单 return_order/discard（草稿、已提交的） */
    @Override
    public void cancelReturn(OwhContext ctx, String owhOrderNo) {
        JsonNode resp = callRaw(ctx, "return_order/discard", Map.of("ro_code", owhOrderNo));
        if ("2".equals(OwhHttp.text(resp, "data"))) {
            throw new BizException("ecom.error.owh.rejected", NAME, "discard " + owhOrderNo + " " + String.valueOf(OwhHttp.first(resp, "message")));
        }
    }

    // ---------------------------------------------------------------- 工具

    /** 运输方式：0 空运、1 海运散货、2 快递、3 铁运整柜、4 海运整柜、5 铁运散货（卡航没有对应的取值，按铁运散货） */
    private static int shippingType(String transportMode) {
        if (transportMode == null) {
            return 1;
        }
        return switch (transportMode) {
            case "AIR" -> 0;
            case "EXPRESS", "LINE" -> 2;
            case "RAIL", "TRUCK" -> 5;
            default -> 1;
        };
    }

    private static String require(JsonNode data, String field) {
        String v = OwhHttp.first(data, field);
        if (v == null) {
            throw new BizException("ecom.error.owh.badResponse", NAME, field);
        }
        return v;
    }

    private static JsonNode one(JsonNode data) {
        return data.isArray() ? data.isEmpty() ? OwhHttp.MAPPER.createObjectNode() : data.get(0) : data;
    }

    private JsonNode call(OwhContext ctx, String path, Object payload) {
        return data(callRaw(ctx, path, payload));
    }

    private static JsonNode data(JsonNode resp) {
        JsonNode data = resp.get("data");
        return data == null || data.isNull() ? OwhHttp.MAPPER.createObjectNode() : data;
    }

    private JsonNode callRaw(OwhContext ctx, String path, Object payload) {
        JsonNode resp = post(ctx, path, payload);
        if (!ASK_OK.equalsIgnoreCase(OwhHttp.text(resp, "ask"))) {
            throw rejected(resp);
        }
        return resp;
    }

    /** V2 接口：code 为 0 时成功 */
    private JsonNode callV2(OwhContext ctx, String path, Object payload) {
        JsonNode resp = post(ctx, path, payload);
        if (!"0".equals(OwhHttp.text(resp, "code"))) {
            throw rejected(resp);
        }
        return data(resp);
    }

    private static JsonNode post(OwhContext ctx, String path, Object payload) {
        Map<String, String> headers = Map.of("app-key", ctx.require(INFO, "appKey"), "app-token", ctx.require(INFO, "appToken"));
        return OwhHttp.postJson(ctx.endpoint(INFO) + "/" + path, headers, OwhHttp.write(payload), NAME);
    }

    private static BizException rejected(JsonNode resp) {
        String msg = OwhHttp.first(resp, "message");
        String detail = OwhHttp.first(resp.get("Error"), "errMessage");
        String text = msg == null && detail == null ? String.valueOf(resp) : (msg == null ? "" : msg) + (detail == null || detail.equals(msg) ? "" : " " + detail);
        return new BizException("ecom.error.owh.rejected", NAME, OwhHttp.abbreviate(text));
    }
}
