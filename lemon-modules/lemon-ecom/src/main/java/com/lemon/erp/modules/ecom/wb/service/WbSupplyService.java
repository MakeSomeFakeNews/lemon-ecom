package com.lemon.erp.modules.ecom.wb.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.modules.ecom.connector.ConnectorJson;
import com.lemon.erp.modules.ecom.connector.WbApi;
import com.lemon.erp.modules.ecom.connector.WbApi.Host;
import com.lemon.erp.modules.ecom.connector.WbApi.Limit;
import com.lemon.erp.modules.ecom.connector.WbApiException;
import com.lemon.erp.modules.ecom.entity.EcomOrder;
import com.lemon.erp.modules.ecom.entity.EcomOrderItem;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.mapper.EcomOrderItemMapper;
import com.lemon.erp.modules.ecom.mapper.EcomOrderMapper;
import com.lemon.erp.modules.ecom.model.EcomPlatform;
import com.lemon.erp.modules.ecom.service.EcomStoreService;
import com.lemon.erp.modules.ecom.service.EcomSyncService;
import com.lemon.erp.modules.ecom.wb.dto.WbViews;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Image;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfCopy;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.PdfWriter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Wildberries FBS 供货单：列出未交付和最近交付的供货单、打印订单贴纸、交付、打印供货单二维码。数据直接取自平台，不落库。
 * 订单发货时由 {@code WildberriesConnector.confirmShipment} 加入供货单，一批订单装完后在这里交付；贴纸要在订单加入供货单之后才能取得。
 * 文档：https://dev.wildberries.cn/docs/openapi/orders-fbs#tag/fbsSupplies
 */
@Service
@RequiredArgsConstructor
public class WbSupplyService {

    /** 已交付的供货单显示最近几天的（补打二维码） */
    private static final int CLOSED_DAYS = 14;
    private static final int PAGE = 1000;
    private static final int MAX_PAGES = 100;
    private static final int BATCH = 100;
    /** 贴纸尺寸（毫米） */
    private static final int STICKER_WIDTH = 58;
    private static final int STICKER_HEIGHT = 40;
    private static final float MM = 72f / 25.4f;
    /** 不影响交付的标识码校验结果 */
    private static final Set<String> META_PASSED = Set.of("filled", "deadlineExceeded", "optional", "imeiMaySell", "imeiSoldB2B", "uinMaySell",
            "sgtinIntroduced");
    private static final String READY = "ready";

    private final EcomStoreService storeService;
    private final EcomSyncService syncService;
    private final EcomOrderMapper orderMapper;
    private final EcomOrderItemMapper orderItemMapper;

    private WbApi api(Long storeId) {
        EcomStore store = storeService.requireEnabled(storeId);
        if (store.getPlatform() != EcomPlatform.WILDBERRIES) {
            throw new BizException("ecom.error.wb.storeOnly", store.getName());
        }
        return WbApi.of(syncService.requireContext(store));
    }

    /** 未交付的在前，再按建立时间倒序 */
    public List<WbViews.Supply> list(Long storeId) {
        WbApi api = api(storeId);
        LocalDateTime recent = LocalDateTime.now().minusDays(CLOSED_DAYS);
        List<WbViews.Supply> out = new ArrayList<>();
        long next = 0;
        for (int page = 0; page < MAX_PAGES; page++) {
            JsonNode resp = api.get(Host.MARKETPLACE, "/api/v3/supplies?limit=" + PAGE + "&next=" + next, Limit.MARKETPLACE);
            for (JsonNode s : resp.path("supplies")) {
                WbViews.Supply v = supply(s);
                if (!v.done() || v.closedTime() != null && v.closedTime().isAfter(recent)) {
                    out.add(v);
                }
            }
            long following = resp.path("next").asLong(0);
            if (resp.path("supplies").size() < PAGE || following == 0 || following == next) {
                break;
            }
            next = following;
        }
        out.sort(Comparator.comparing(WbViews.Supply::done)
                .thenComparing(WbViews.Supply::createdTime, Comparator.nullsLast(Comparator.reverseOrder())));
        return out;
    }

    private static WbViews.Supply supply(JsonNode s) {
        return new WbViews.Supply(ConnectorJson.str(s, "id"), ConnectorJson.str(s, "name"), s.path("done").asBoolean(false),
                s.path("cargoType").asInt(0) == 0 ? null : s.path("cargoType").asInt(), s.path("crossBorderType").asInt(0) == 1,
                ConnectorJson.isoTime(ConnectorJson.str(s, "createdAt")), ConnectorJson.isoTime(ConnectorJson.str(s, "closedAt")),
                ConnectorJson.isoTime(ConnectorJson.str(s, "scanDt")), ConnectorJson.str(s, "rejectReason"));
    }

    /** 供货单中的订单，以及妨碍交付的标识码问题 */
    public List<WbViews.SupplyOrder> orders(Long storeId, String supplyId) {
        WbApi api = api(storeId);
        List<Long> ids = taskIds(api, supplyId);
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Long, String> problems = new HashMap<>();
        for (int i = 0; i < ids.size(); i += BATCH) {
            for (JsonNode o : api.post(Host.MARKETPLACE, "/api/marketplace/v3/orders/meta", Limit.MARKETPLACE,
                    Map.of("orders", ids.subList(i, Math.min(ids.size(), i + BATCH)))).path("orders")) {
                String p = problem(o.path("metaDetails"));
                if (p != null) {
                    problems.put(o.path("id").asLong(), p);
                }
            }
        }
        Map<String, EcomOrderItem> items = new HashMap<>();
        Map<Long, EcomOrder> orders = new HashMap<>();
        for (int i = 0; i < ids.size(); i += PAGE) {
            List<EcomOrderItem> found = orderItemMapper.selectList(Wrappers.<EcomOrderItem>lambdaQuery().in(EcomOrderItem::getPlatformLineId,
                    ids.subList(i, Math.min(ids.size(), i + PAGE)).stream().map(String::valueOf).toList()));
            if (!found.isEmpty()) {
                orders.putAll(orderMapper.selectList(Wrappers.<EcomOrder>lambdaQuery()
                                .select(EcomOrder::getId, EcomOrder::getPlatformOrderNo, EcomOrder::getStoreId).eq(EcomOrder::getStoreId, storeId)
                                .in(EcomOrder::getId, found.stream().map(EcomOrderItem::getOrderId).toList()))
                        .stream().collect(Collectors.toMap(EcomOrder::getId, Function.identity())));
            }
            found.stream().filter(it -> orders.containsKey(it.getOrderId())).forEach(it -> items.put(it.getPlatformLineId(), it));
        }
        return ids.stream().map(id -> {
            EcomOrderItem it = items.get(String.valueOf(id));
            EcomOrder o = it == null ? null : orders.get(it.getOrderId());
            return new WbViews.SupplyOrder(id, o == null ? null : o.getId(), o == null ? null : o.getPlatformOrderNo(),
                    it == null ? null : it.getSellerSku(), it == null ? null : it.getTitle(), problems.get(id));
        }).toList();
    }

    private static List<Long> taskIds(WbApi api, String supplyId) {
        List<Long> ids = new ArrayList<>();
        api.get(Host.MARKETPLACE, "/api/marketplace/v3/supplies/" + supplyId + "/order-ids", Limit.MARKETPLACE).path("orderIds")
                .forEach(i -> ids.add(i.asLong()));
        return ids;
    }

    /** 没有通过的标识码：「uin: uinBadStatus」，都通过时为 null */
    private static String problem(JsonNode details) {
        List<String> out = new ArrayList<>();
        for (JsonNode m : details) {
            String decision = ConnectorJson.str(m, "decision");
            if (decision != null && !META_PASSED.contains(decision)) {
                out.add(ConnectorJson.str(m, "key") + ": " + decision);
            }
        }
        return out.isEmpty() ? null : String.join(", ", out);
    }

    /**
     * 交付供货单：已交付的不重复提交；标识码缺少或没有通过校验、没有箱子、没有设置交货方式时说明要做什么
     */
    public void deliver(Long storeId, String supplyId) {
        WbApi api = api(storeId);
        if (api.get(Host.MARKETPLACE, "/api/v3/supplies/" + supplyId, Limit.MARKETPLACE).path("done").asBoolean(false)) {
            return;
        }
        try {
            api.patch(Host.MARKETPLACE, "/api/v3/supplies/" + supplyId + "/deliver", Limit.MARKETPLACE, null);
        } catch (WbApiException e) {
            if (e.statusCode() != 409) {
                throw e;
            }
            switch (e.code()) {
                case "MetaValidationFail" -> throw new BizException("ecom.error.wb.metaMissing", metaProblems(e.body().path("data").path("orders")));
                case "SupplyNeedBoxes", "FulfillmentSupplyBoxesRequired" -> throw new BizException("ecom.error.wb.boxesRequired", supplyId);
                case "SupplyShippingRequired", "WaybillRequired" -> throw new BizException("ecom.error.wb.shippingRequired", supplyId);
                default -> throw e;
            }
        }
    }

    private static String metaProblems(JsonNode orders) {
        List<String> out = new ArrayList<>();
        for (JsonNode o : orders) {
            out.add(o.path("id").asString() + " (" + problem(o.path("metaDetails")) + ")");
        }
        return out.isEmpty() ? "-" : String.join("; ", out.subList(0, Math.min(out.size(), 20)));
    }

    /** 供货单全部订单的贴纸，合并为一个 PDF（跨境订单为平台生成的 PDF，其他为 58 × 40 毫米图片） */
    public byte[] stickers(Long storeId, String supplyId) {
        WbApi api = api(storeId);
        boolean crossBorder = supply(api.get(Host.MARKETPLACE, "/api/v3/supplies/" + supplyId, Limit.MARKETPLACE)).crossBorder();
        List<Long> ids = taskIds(api, supplyId);
        if (ids.isEmpty()) {
            throw new BizException("ecom.error.wb.supplyEmpty", supplyId);
        }
        List<byte[]> files = new ArrayList<>();
        List<String> waiting = new ArrayList<>();
        for (int i = 0; i < ids.size(); i += BATCH) {
            Map<String, Object> body = Map.of("orders", ids.subList(i, Math.min(ids.size(), i + BATCH)));
            JsonNode stickers = api.post(Host.MARKETPLACE, crossBorder ? "/api/v3/orders/stickers/cross-border"
                    : "/api/v3/orders/stickers?type=png&width=" + STICKER_WIDTH + "&height=" + STICKER_HEIGHT, Limit.MARKETPLACE, body).path("stickers");
            for (JsonNode s : stickers) {
                String file = ConnectorJson.str(s, "file");
                if (file == null || crossBorder && !READY.equals(ConnectorJson.str(s, "status"))) {
                    waiting.add(s.path("orderId").asString());
                } else {
                    files.add(Base64.getMimeDecoder().decode(file));
                }
            }
        }
        // 少打贴纸会漏贴，没有全部生成时不打印
        if (!waiting.isEmpty()) {
            throw new BizException("ecom.error.wb.stickerWaiting", String.join(", ", waiting.subList(0, Math.min(waiting.size(), 20))));
        }
        if (files.size() < ids.size()) {
            throw new BizException("ecom.error.wb.stickerMissing", files.size(), ids.size());
        }
        return crossBorder ? merge(files) : images(files);
    }

    /** 供货单二维码（交付后才有） */
    public byte[] barcode(Long storeId, String supplyId) {
        String file = ConnectorJson.str(api(storeId).get(Host.MARKETPLACE, "/api/v3/supplies/" + supplyId + "/barcode?type=png", Limit.MARKETPLACE), "file");
        if (file == null) {
            throw new BizException("ecom.error.wb.supplyEmpty", supplyId);
        }
        return images(List.of(Base64.getMimeDecoder().decode(file)));
    }

    /** 每张图片一页 */
    private static byte[] images(List<byte[]> files) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Rectangle size = new Rectangle(STICKER_WIDTH * MM, STICKER_HEIGHT * MM);
        Document doc = new Document(size, 0, 0, 0, 0);
        try {
            PdfWriter.getInstance(doc, out);
            doc.open();
            for (byte[] f : files) {
                Image img = Image.getInstance(f);
                img.scaleToFit(size.getWidth(), size.getHeight());
                img.setAbsolutePosition((size.getWidth() - img.getScaledWidth()) / 2, (size.getHeight() - img.getScaledHeight()) / 2);
                doc.newPage();
                doc.add(img);
            }
            doc.close();
        } catch (IOException | DocumentException e) {
            throw new BizException("ecom.error.ops.labelMergeFailed", e.getMessage());
        }
        return out.toByteArray();
    }

    private static byte[] merge(List<byte[]> files) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document();
        try {
            PdfCopy copy = new PdfCopy(doc, out);
            doc.open();
            for (byte[] f : files) {
                PdfReader reader = new PdfReader(f);
                for (int i = 1; i <= reader.getNumberOfPages(); i++) {
                    copy.addPage(copy.getImportedPage(reader, i));
                }
                copy.freeReader(reader);
                reader.close();
            }
            doc.close();
        } catch (IOException | DocumentException e) {
            throw new BizException("ecom.error.ops.labelMergeFailed", e.getMessage());
        }
        return out.toByteArray();
    }
}
