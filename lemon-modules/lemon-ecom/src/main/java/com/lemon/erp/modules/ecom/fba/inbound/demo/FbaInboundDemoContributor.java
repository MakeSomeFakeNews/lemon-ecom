package com.lemon.erp.modules.ecom.fba.inbound.demo;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lemon.erp.common.enums.EnableStatus;
import com.lemon.erp.framework.data.Queries;
import com.lemon.erp.modules.ecom.connector.HttpJson;
import com.lemon.erp.modules.ecom.demo.DemoContext;
import com.lemon.erp.modules.ecom.demo.DemoContributor;
import com.lemon.erp.modules.ecom.demo.DemoKeys;
import com.lemon.erp.modules.ecom.demo.DemoTx;
import com.lemon.erp.modules.ecom.entity.EcomListing;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.PlacementOption;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.Shipment;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.SkuQty;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.TransportOption;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundRequests.PlanItem;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundRequests.PlanRequest;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlan;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlanBox;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlanBoxItem;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlanOption;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlanShipment;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlanShipmentItem;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaShipFrom;
import com.lemon.erp.modules.ecom.fba.inbound.mapper.EcomFbaPlanBoxItemMapper;
import com.lemon.erp.modules.ecom.fba.inbound.mapper.EcomFbaPlanBoxMapper;
import com.lemon.erp.modules.ecom.fba.inbound.mapper.EcomFbaPlanMapper;
import com.lemon.erp.modules.ecom.fba.inbound.mapper.EcomFbaPlanOptionMapper;
import com.lemon.erp.modules.ecom.fba.inbound.mapper.EcomFbaPlanShipmentItemMapper;
import com.lemon.erp.modules.ecom.fba.inbound.mapper.EcomFbaPlanShipmentMapper;
import com.lemon.erp.modules.ecom.fba.inbound.model.FbaOwner;
import com.lemon.erp.modules.ecom.fba.inbound.model.FbaPlanOptionKind;
import com.lemon.erp.modules.ecom.fba.inbound.model.FbaPlanStatus;
import com.lemon.erp.modules.ecom.fba.inbound.model.FbaShippingSolution;
import com.lemon.erp.modules.ecom.fba.inbound.service.FbaInboundPlanService;
import com.lemon.erp.modules.ecom.fba.inbound.service.FbaShipFromService;
import com.lemon.erp.modules.ecom.mapper.EcomListingMapper;
import com.lemon.erp.modules.ecom.model.FulfillmentType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 演示数据 · FBA 入库计划（order 126）：发货地址；草稿、已确认装箱待选分仓、待选运输、已完成（亚马逊已关闭货件）各一个计划。
 * 装箱、分仓、运输方案由亚马逊返回，这里直接写入快照；不生成会被定时任务查询的操作与未结束货件，避免访问平台
 */
@Component
@RequiredArgsConstructor
public class FbaInboundDemoContributor implements DemoContributor {

    private static final String[][] FCS = {{"ONT8", "24300 Nandina Ave, Moreno Valley, CA 92551, US"}, {"FTW1", "33333 LBJ Fwy, Dallas, TX 75241, US"},
            {"ABE8", "401 Independence Rd, Florence, NJ 08518, US"}};

    private final FbaShipFromService shipFromService;
    private final FbaInboundPlanService planService;
    private final EcomListingMapper listingMapper;
    private final EcomFbaPlanMapper planMapper;
    private final EcomFbaPlanBoxMapper boxMapper;
    private final EcomFbaPlanBoxItemMapper boxItemMapper;
    private final EcomFbaPlanOptionMapper optionMapper;
    private final EcomFbaPlanShipmentMapper shipmentMapper;
    private final EcomFbaPlanShipmentItemMapper shipmentItemMapper;
    private final DemoTx tx;

    @Override
    public int order() {
        return 126;
    }

    @Override
    public String key() {
        return "fba-inbound";
    }

    @Override
    public void generate(DemoContext ctx) {
        Long localWh = ctx.get(DemoKeys.LOCAL_WAREHOUSE_ID);
        Map<String, Long> stores = ctx.get(DemoKeys.STORE_BY_CODE);
        Long store = stores.get("DEMO-AMZ-US");
        List<EcomListing> skus = tx.read(() -> Queries.limit(listingMapper, Wrappers.<EcomListing>lambdaQuery().eq(EcomListing::getStoreId, store)
                .eq(EcomListing::getFulfillment, FulfillmentType.PLATFORM).isNotNull(EcomListing::getMaterialId).orderByAsc(EcomListing::getId), 12));
        if (skus.size() < 8) {
            return;
        }
        List<Long> address = new ArrayList<>();
        tx.run("fba-ship-from", () -> address.add(shipFromService.create(shipFrom(localWh))));
        if (address.isEmpty()) {
            return;
        }
        LocalDateTime now = LocalDateTime.now().withNano(0);
        tx.run("fba-plan-draft", () -> create(store, address.get(0), "圣诞后补货", skus.subList(4, 8))); // i18n-ignore 演示数据存库
        tx.run("fba-plan-packed", () -> packed(create(store, address.get(0), "一月常规补货", skus.subList(0, 4)), skus.subList(0, 4), now)); // i18n-ignore 演示数据存库
        tx.run("fba-plan-placed", () -> placed(create(store, address.get(0), "春季新品首批", skus.subList(2, 6)), skus.subList(2, 6), now, false)); // i18n-ignore 演示数据存库
        tx.run("fba-plan-done", () -> placed(create(store, address.get(0), "黑五备货", skus.subList(0, 3)), skus.subList(0, 3), now, true)); // i18n-ignore 演示数据存库
    }

    private static EcomFbaShipFrom shipFrom(Long warehouseId) {
        EcomFbaShipFrom a = new EcomFbaShipFrom();
        a.setAlias("深圳宝安仓"); // i18n-ignore 演示数据存库
        a.setContactName("Chen Ming");
        a.setCompanyName("Shenzhen Lemon Technology Co., Ltd.");
        a.setPhone("+86 755 26880001");
        a.setEmail("warehouse@example.com");
        a.setCountryCode("CN");
        a.setState("Guangdong");
        a.setCity("Shenzhen");
        a.setDistrict("Baoan");
        a.setAddressLine1("No. 18 Xixiang Avenue");
        a.setPostcode("518102");
        a.setWarehouseId(warehouseId);
        a.setIsDefault(1);
        a.setStatus(EnableStatus.ENABLED);
        return a;
    }

    private Long create(Long store, Long address, String name, List<EcomListing> skus) {
        return planService.create(new PlanRequest(name, store, address, null, null, null, skus.stream()
                .map(l -> new PlanItem(l.getId(), qty(l), FbaOwner.NONE, FbaOwner.SELLER, null, null)).toList()));
    }

    private static int qty(EcomListing l) {
        return 60 * (int) (1 + l.getId() % 3);
    }

    /** 已建计划：写入亚马逊计划 ID */
    private EcomFbaPlan advance(Long id, FbaPlanStatus status) {
        EcomFbaPlan p = planMapper.selectById(id);
        p.setStatus(status);
        p.setInboundPlanId("wf" + String.format("%08d", id) + "-demo-inbound-plan");
        p.setMarketplaceId("ATVPDKIKX0DER");
        p.setShipFrom(HttpJson.MAPPER.writeValueAsString(Map.of("name", "Chen Ming", "companyName", "Shenzhen Lemon Technology Co., Ltd.",
                "phone", "+86 755 26880001", "countryCode", "CN", "state", "Guangdong", "city", "Shenzhen", "addressLine1", "No. 18 Xixiang Avenue", "postcode", "518102")));
        return p;
    }

    /** 已装箱：三种分仓方案待选 */
    private void packed(Long id, List<EcomListing> skus, LocalDateTime now) {
        EcomFbaPlan p = advance(id, FbaPlanStatus.PACKED);
        p.setPacked(1);
        p.setPackingOptionId("po-demo-1");
        planMapper.updateById(p);
        boxes(id, "pg-demo-1", skus, qtyOf(skus, 1), null);
        List<PlacementOption> options = List.of(placement("pl-demo-1", now, 1, skus, "182.40"), placement("pl-demo-2", now, 2, skus, "96.60"),
                placement("pl-demo-3", now, 3, skus, "0.00"));
        option(id, FbaPlanOptionKind.PLACEMENT, options);
    }

    private static PlacementOption placement(String optionId, LocalDateTime now, int count, List<EcomListing> skus, String fee) {
        List<Shipment> out = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            out.add(new Shipment(optionId + "-sh" + (i + 1), null, null, "UNCONFIRMED", FCS[i][0], "AMAZON_WAREHOUSE", FCS[i][1], null, items(skus, count)));
        }
        return new PlacementOption(optionId, "OFFERED", now.plusDays(2), List.of(), List.of(), new BigDecimal(fee), "USD", out);
    }

    private static List<BigDecimal> qtyOf(List<EcomListing> skus, int parts) {
        return skus.stream().map(l -> BigDecimal.valueOf(qty(l) / parts)).toList();
    }

    private static List<SkuQty> items(List<EcomListing> skus, int parts) {
        return skus.stream().map(l -> new SkuQty(l.getSellerSku(), l.getFnsku(), BigDecimal.valueOf(qty(l) / parts))).toList();
    }

    /** 已分仓：两个货件；done 为 true 时已确认运输、亚马逊收货完成，否则运输方案待选 */
    private void placed(Long id, List<EcomListing> skus, LocalDateTime now, boolean done) {
        EcomFbaPlan p = advance(id, done ? FbaPlanStatus.DONE : FbaPlanStatus.PLACED);
        p.setPacked(1);
        p.setPlacementOptionId("pl-demo-2");
        p.setPlacementFee(new BigDecimal(done ? "88.20" : "102.30"));
        p.setPlacementCurrency("USD");
        p.setReadyDate(done ? now.toLocalDate().minusDays(50) : now.toLocalDate().plusDays(2));
        if (done) {
            p.setTransportFee(new BigDecimal("236.80"));
            p.setTransportCurrency("USD");
        }
        planMapper.updateById(p);
        List<TransportOption> transports = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            String sid = "sh-demo-" + id + "-" + (i + 1);
            EcomFbaPlanShipment s = new EcomFbaPlanShipment();
            s.setPlanId(id);
            s.setShipmentId(sid);
            s.setConfirmationId("FBA19DEMO" + (id % 100) + (i + 1));
            s.setShipmentName("FBA STA " + FCS[i][0]);
            s.setDestWarehouse(FCS[i][0]);
            s.setDestAddress(FCS[i][1]);
            s.setAmazonStatus(done ? "CLOSED" : "WORKING");
            s.setTotalQty(qtyOf(skus, 2).stream().reduce(BigDecimal.ZERO, BigDecimal::add));
            if (done) {
                s.setTransportOptionId(sid + "-t1");
                s.setShippingMode("GROUND_SMALL_PARCEL");
                s.setShippingSolution(FbaShippingSolution.AMAZON_PARTNERED_CARRIER.name());
                s.setCarrierName("UPS");
                s.setCarrierCode("UPSN");
                s.setQuoteAmount(new BigDecimal("118.40"));
                s.setQuoteCurrency("USD");
                s.setTrackingNo("1Z999AA1012345678" + i);
                s.setReceiptSyncTime(now.minusDays(20));
            } else {
                transports.add(transport(sid, 1, "GROUND_SMALL_PARCEL", true, "UPS", "UPSN", i == 0 ? "126.35" : "141.80", now));
                transports.add(transport(sid, 2, "GROUND_SMALL_PARCEL", false, "FedEx", "FDEG", null, now));
                transports.add(transport(sid, 3, "FREIGHT_LTL", false, "Other", "OTHER", null, now));
            }
            shipmentMapper.insert(s);
            for (EcomListing l : skus) {
                EcomFbaPlanShipmentItem it = new EcomFbaPlanShipmentItem();
                it.setPlanId(id);
                it.setShipmentId(sid);
                it.setSellerSku(l.getSellerSku());
                it.setFnsku(l.getFnsku());
                it.setQty(BigDecimal.valueOf(qty(l) / 2));
                it.setReceivedQty(done ? BigDecimal.valueOf(qty(l) / 2 - (i == 1 && l == skus.get(0) ? 2 : 0)) : BigDecimal.ZERO);
                shipmentItemMapper.insert(it);
            }
            boxes(id, sid, skus, qtyOf(skus, 2), done ? s.getConfirmationId() : null);
        }
        if (!transports.isEmpty()) {
            option(id, FbaPlanOptionKind.TRANSPORT, transports);
        }
    }

    private static TransportOption transport(String shipmentId, int n, String mode, boolean partnered, String carrier, String code, String fee, LocalDateTime now) {
        return new TransportOption(shipmentId + "-t" + n, shipmentId, mode,
                (partnered ? FbaShippingSolution.AMAZON_PARTNERED_CARRIER : FbaShippingSolution.USE_YOUR_OWN_CARRIER).name(), carrier, code,
                fee == null ? null : new BigDecimal(fee), fee == null ? null : "USD", fee == null ? null : now.plusDays(1), null, !partnered);
    }

    /** 每个 SKU 按 30 件一箱装箱 */
    private void boxes(Long planId, String group, List<EcomListing> skus, List<BigDecimal> qty, String confirmationId) {
        int no = 0;
        for (int i = 0; i < skus.size(); i++) {
            for (int rest = qty.get(i).intValue(); rest > 0; rest -= 30) {
                no++;
                EcomFbaPlanBox b = new EcomFbaPlanBox();
                b.setPlanId(planId);
                b.setGroupId(group);
                b.setBoxNo(no);
                b.setLength(new BigDecimal("50"));
                b.setWidth(new BigDecimal("40"));
                b.setHeight(new BigDecimal("35"));
                b.setWeight(new BigDecimal("12.6"));
                b.setAmazonBoxId(confirmationId == null ? null : confirmationId + String.format("U%06d", no));
                boxMapper.insert(b);
                EcomFbaPlanBoxItem it = new EcomFbaPlanBoxItem();
                it.setPlanId(planId);
                it.setGroupId(group);
                it.setBoxNo(no);
                it.setSellerSku(skus.get(i).getSellerSku());
                it.setQty(BigDecimal.valueOf(Math.min(30, rest)));
                boxItemMapper.insert(it);
            }
        }
    }

    private void option(Long planId, FbaPlanOptionKind kind, Object content) {
        EcomFbaPlanOption o = new EcomFbaPlanOption();
        o.setPlanId(planId);
        o.setKind(kind);
        o.setRefKey("");
        o.setContent(HttpJson.MAPPER.writeValueAsString(content));
        optionMapper.insert(o);
    }
}
