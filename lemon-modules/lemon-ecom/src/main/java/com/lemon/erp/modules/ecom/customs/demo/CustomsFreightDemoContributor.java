package com.lemon.erp.modules.ecom.customs.demo;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lemon.erp.framework.data.Queries;
import com.lemon.erp.modules.ecom.customs.dto.CustomsInfoForm;
import com.lemon.erp.modules.ecom.customs.dto.CustomsRequests;
import com.lemon.erp.modules.ecom.customs.model.CustomsBrandType;
import com.lemon.erp.modules.ecom.customs.model.ExportPreference;
import com.lemon.erp.modules.ecom.customs.service.EcomCustomsDocService;
import com.lemon.erp.modules.ecom.customs.service.EcomMaterialCustomsService;
import com.lemon.erp.modules.ecom.demo.DemoCatalog;
import com.lemon.erp.modules.ecom.demo.DemoContext;
import com.lemon.erp.modules.ecom.demo.DemoContributor;
import com.lemon.erp.modules.ecom.demo.DemoKeys;
import com.lemon.erp.modules.ecom.demo.DemoTx;
import com.lemon.erp.modules.ecom.entity.EcomInbound;
import com.lemon.erp.modules.ecom.freight.dto.FreightRequests;
import com.lemon.erp.modules.ecom.freight.dto.FreightViews;
import com.lemon.erp.modules.ecom.freight.entity.EcomFreightQuote;
import com.lemon.erp.modules.ecom.freight.entity.EcomFreightRfq;
import com.lemon.erp.modules.ecom.freight.model.FreightChargeMode;
import com.lemon.erp.modules.ecom.freight.service.EcomFreightRfqService;
import com.lemon.erp.modules.ecom.mapper.EcomInboundMapper;
import com.lemon.erp.modules.ecom.model.InboundStatus;
import com.lemon.erp.modules.scm.entity.ScmSupplier;
import com.lemon.erp.modules.scm.service.ScmSupplierService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * 演示数据 · 报关与货代询价（order 125）：物料报关信息；由美国站、德国站的头程货件生成已放行、已申报、草稿的报关单据
 * （出口退税测算由此计算）；三家货代的询价单——询价中、已选定、草稿各一张
 */
@Component
@RequiredArgsConstructor
public class CustomsFreightDemoContributor implements DemoContributor {

    /** 二级分类 → HS 编码、申报要素、材质、用途、退税率、美国 / 德国编码与关税率 */
    private static final Map<String, String[]> HS = Map.of(
            "3C-POWER", new String[]{"8504401990", "品名；用途；功率；品牌；型号", "塑料、金属", "为电子设备供电", "13", "8504409550", "25", "85044090", "0"}, // i18n-ignore 演示数据存库
            "3C-ACC", new String[]{"8517790000", "品名；用途；品牌；型号", "塑料", "手机、电脑配件", "13", "8517790000", "25", "85177900", "0"}, // i18n-ignore 演示数据存库
            "HOME-KITCHEN", new String[]{"3924100000", "品名；用途；材质；品牌；型号", "塑料、不锈钢", "厨房用品", "13", "3924104000", "3.4", "39241000", "6.5"}, // i18n-ignore 演示数据存库
            "HOME-STORAGE", new String[]{"3924900000", "品名；用途；材质；品牌；型号", "塑料", "家居收纳", "13", "3924905650", "3.4", "39249000", "6.5"}, // i18n-ignore 演示数据存库
            "OUTDOOR-CAMP", new String[]{"8513109000", "品名；用途；光源；品牌；型号", "塑料、铝合金", "户外照明", "13", "8513104000", "3.5", "85131000", "5.7"}, // i18n-ignore 演示数据存库
            "OUTDOOR-SPORT", new String[]{"9506919000", "品名；用途；材质；品牌；型号", "TPE", "健身运动", "13", "9506910030", "4.6", "95069190", "2.7"}, // i18n-ignore 演示数据存库
            "PET-CAT", new String[]{"4823909000", "品名；用途；材质；品牌；型号", "瓦楞纸、塑料", "宠物用品", "13", "4823908600", "0", "48239085", "0"}, // i18n-ignore 演示数据存库
            "PET-DOG", new String[]{"4201000090", "品名；用途；材质；品牌；型号", "尼龙、橡胶", "宠物用品", "13", "4201006000", "2.8", "42010000", "2.7"}); // i18n-ignore 演示数据存库
    private static final String[][] CARRIERS = {{"DEMO-S08", "深圳市远洋达国际物流有限公司", "周经理", "0755-82330008"}, // i18n-ignore 演示数据存库
            {"DEMO-S09", "广州市捷航货运代理有限公司", "吴经理", "020-83440009"}}; // i18n-ignore 演示数据存库

    private final EcomMaterialCustomsService customsService;
    private final EcomCustomsDocService docService;
    private final EcomFreightRfqService rfqService;
    private final ScmSupplierService supplierService;
    private final EcomInboundMapper inboundMapper;
    private final DemoTx tx;

    @Override
    public int order() {
        return 125;
    }

    @Override
    public String key() {
        return "customs-freight";
    }

    @Override
    public void generate(DemoContext ctx) {
        Map<String, Long> materials = ctx.get(DemoKeys.MATERIAL_BY_CODE);
        for (DemoCatalog.Product p : DemoCatalog.PRODUCTS) {
            Long id = materials.get(p.code());
            if (id != null) {
                tx.run("customs-info", () -> customsService.create(info(id, p)));
            }
        }
        docs(ctx);
        rfqs(ctx);
    }

    private static CustomsInfoForm info(Long materialId, DemoCatalog.Product p) {
        String[] hs = HS.get(p.category());
        CustomsInfoForm f = new CustomsInfoForm();
        f.setMaterialId(materialId);
        f.setNameCn(p.name());
        f.setNameEn(p.en());
        f.setHsCode(hs[0]);
        f.setDeclareElements(hs[1]);
        f.setTexture(hs[2]);
        f.setPurpose(hs[3]);
        f.setBrandType(CustomsBrandType.DOMESTIC_OWN);
        f.setExportPreference(ExportPreference.NO);
        f.setOriginCountry("CN");
        f.setDeclarePrice(BigDecimal.valueOf(p.cost() / 7 * 1.15).setScale(2, RoundingMode.HALF_UP));
        f.setCurrency("USD");
        f.setCustomsUnit(p.unit());
        f.setUnitRatio(BigDecimal.ONE);
        f.setGrossWeight(BigDecimal.valueOf(p.weight()).setScale(3, RoundingMode.HALF_UP));
        f.setNetWeight(BigDecimal.valueOf(p.weight() * 0.88).setScale(3, RoundingMode.HALF_UP));
        f.setHasBattery(p.code().startsWith("DM-PB") || p.code().equals("DM-EB01") || p.code().equals("DM-OD01") ? 1 : 0);
        f.setHasMagnet(p.code().equals("DM-PH01") ? 1 : 0);
        f.setRefundRate(new BigDecimal(hs[4]));
        f.setDests(List.of(new CustomsInfoForm.Dest("US", hs[5], new BigDecimal(hs[6])), new CustomsInfoForm.Dest("DE", hs[7], new BigDecimal(hs[8]))));
        return f;
    }

    /** 店铺的货件，最近的在前 */
    private List<EcomInbound> inbounds(DemoContext ctx, String storeCode, InboundStatus... statuses) {
        Map<String, Long> stores = ctx.get(DemoKeys.STORE_BY_CODE);
        return tx.read(() -> Queries.limit(inboundMapper, Wrappers.<EcomInbound>lambdaQuery().eq(EcomInbound::getStoreId, stores.get(storeCode))
                .in(EcomInbound::getStatus, List.of(statuses)).orderByDesc(EcomInbound::getId), 10));
    }

    private void docs(DemoContext ctx) {
        List<EcomInbound> us = inbounds(ctx, "DEMO-AMZ-US", InboundStatus.SHIPPED, InboundStatus.RECEIVED);
        List<EcomInbound> de = inbounds(ctx, "DEMO-AMZ-DE", InboundStatus.SHIPPED, InboundStatus.RECEIVED);
        LocalDate today = ctx.today();
        for (int i = 0; i < Math.min(3, us.size()); i++) {
            int n = i;
            doc(us.get(i).getId(), "US", "HT-US-" + today.getYear() + "-0" + (i + 1), n == 0 ? null : today.minusDays(12L * n), n == 2);
        }
        if (!de.isEmpty()) {
            doc(de.get(0).getId(), "DE", "HT-DE-" + today.getYear() + "-01", today.minusDays(30), true);
        }
    }

    private void doc(Long inboundId, String country, String contract, LocalDate declared, boolean released) {
        tx.run("customs-doc", () -> {
            boolean us = "US".equals(country);
            Long id = docService.create(new CustomsRequests.Create(List.of(inboundId), country, "USD", new CustomsRequests.Header(
                    "深圳市通达报关行有限公司", "盐田港", "9810", "FOB", "SEA", null, "纸箱", contract, "深圳市柠檬科技有限公司", "91440300MA5DEMO01X", // i18n-ignore 演示数据存库
                    us ? "Lemon Demo LLC" : "Lemon Demo GmbH", us ? "1010 Harbor Blvd, Ontario, CA 91761, US" : "Hafenstrasse 10, 44145 Dortmund, DE", null)));
            if (declared != null) {
                String no = "5303" + declared.getYear() + String.format("%010d", inboundId * 7919 % 1_000_000_000L);
                docService.declare(id, new CustomsRequests.Declare(declared, no));
                if (released) {
                    docService.release(id, new CustomsRequests.Release(declared.plusDays(2), no));
                }
            }
        });
    }

    // ---------------------------------------------------------------- 询价

    private void rfqs(DemoContext ctx) {
        List<Long> carriers = new ArrayList<>();
        for (String[] c : CARRIERS) {
            tx.run("freight-carrier", () -> {
                ScmSupplier s = new ScmSupplier();
                s.setCode(c[0]);
                s.setName(c[1]);
                s.setContact(c[2]);
                s.setPhone(c[3]);
                s.setPaymentDays(30);
                supplierService.create(s);
                carriers.add(s.getId());
            });
        }
        Long main = tx.read(() -> supplierService.findIdByCodeOrName(DemoCatalog.FORWARDER.code()));
        if (main != null) {
            carriers.add(0, main);
        }
        if (carriers.size() < 3) {
            return;
        }
        LocalDate today = ctx.today();
        rfq(carriers, today, "US", "ONT8", "92551", 86, "1320", "6.88", List.of("GENERAL", "BATTERY"), 25, new double[][]{{13.8, 11.9, 46}, {12.6, 11.2, 48.5}, {14.2, 12.4, 43.8}}, 1);
        rfq(carriers, today, "DE", "DTM2", "44145", 32, "468", "2.42", List.of("GENERAL"), 20, new double[][]{{17.5, 15.8, 52}, {18.2, 14.9, 49}, {16.8, 15.2, 54}}, 2);
        rfq(carriers, today, "JP", "NRT5", "273-0015", 18, "240", "1.15", List.of("GENERAL"), 12, null, 0);
    }

    /** @param stage 0 草稿，1 询价中，2 已选定 */
    private void rfq(List<Long> carriers, LocalDate today, String country, String warehouse, String postcode, int boxes, String weight, String volume,
                     List<String> natures, int days, double[][] prices, int stage) {
        tx.run("freight-rfq", () -> {
            LocalDateTime deadline = today.plusDays(3).atTime(18, 0);
            Long id = rfqService.create(new FreightRequests.Rfq(null, null, "深圳宝安仓", country, warehouse, postcode, boxes, new BigDecimal(weight), // i18n-ignore 演示数据存库
                    new BigDecimal(volume), 6000, natures, "充电宝、数据线、保温杯、收纳用品", days, today.plusDays(5), "含报关、清关与派送，双清包税", null, deadline, carriers)); // i18n-ignore 演示数据存库
            if (stage == 0) {
                return;
            }
            List<FreightViews.Link> links = rfqService.invite(id);
            LocalDate valid = today.plusDays(10);
            for (int i = 0; i < links.size(); i++) {
                double[] p = prices[i];
                rfqService.saveQuotes(id, links.get(i).rfqSupplierId(), List.of(
                        quote("海运快船 + 卡派", "SEA", p[0], 18, 25, valid), quote("海运普船 + 卡派", "SEA", p[1], 28, 38, valid), // i18n-ignore 演示数据存库
                        quote("空运 + 快递派", "AIR", p[2], 6, 9, valid))); // i18n-ignore 演示数据存库
            }
            if (stage == 2) {
                EcomFreightRfq r = rfqService.detail(id);
                r.getQuotes().stream()
                        .filter(q -> "SEA".equals(q.getTransportMode()) && q.getDaysMax() <= 25)
                        .min(Comparator.comparing(EcomFreightQuote::getUnitPrice))
                        .ifPresent(q -> rfqService.award(id, q.getId()));
            }
        });
    }

    private static FreightRequests.Quote quote(String name, String mode, double price, int min, int max, LocalDate valid) {
        return new FreightRequests.Quote(name, mode, FreightChargeMode.PER_VOLUME_KG, BigDecimal.valueOf(price), new BigDecimal("260"), "CNY", null, min, max, valid, null);
    }
}
