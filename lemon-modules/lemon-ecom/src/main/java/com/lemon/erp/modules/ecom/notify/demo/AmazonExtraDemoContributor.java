package com.lemon.erp.modules.ecom.notify.demo;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lemon.erp.common.enums.EnableStatus;
import com.lemon.erp.framework.data.Queries;
import com.lemon.erp.framework.file.FileStorageService;
import com.lemon.erp.modules.ecom.aplus.entity.EcomAplusContent;
import com.lemon.erp.modules.ecom.aplus.entity.EcomAplusImage;
import com.lemon.erp.modules.ecom.aplus.mapper.EcomAplusContentMapper;
import com.lemon.erp.modules.ecom.aplus.mapper.EcomAplusImageMapper;
import com.lemon.erp.modules.ecom.aplus.model.AplusStatus;
import com.lemon.erp.modules.ecom.connector.HttpJson;
import com.lemon.erp.modules.ecom.demo.DemoCatalog;
import com.lemon.erp.modules.ecom.demo.DemoContext;
import com.lemon.erp.modules.ecom.demo.DemoContributor;
import com.lemon.erp.modules.ecom.demo.DemoImages;
import com.lemon.erp.modules.ecom.demo.DemoKeys;
import com.lemon.erp.modules.ecom.demo.DemoTx;
import com.lemon.erp.modules.ecom.entity.EcomListing;
import com.lemon.erp.modules.ecom.entity.EcomOrder;
import com.lemon.erp.modules.ecom.entity.EcomOrderItem;
import com.lemon.erp.modules.ecom.entity.EcomPackage;
import com.lemon.erp.modules.ecom.entity.EcomPackageItem;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.mapper.EcomListingMapper;
import com.lemon.erp.modules.ecom.mapper.EcomOrderItemMapper;
import com.lemon.erp.modules.ecom.mapper.EcomOrderMapper;
import com.lemon.erp.modules.ecom.mapper.EcomPackageItemMapper;
import com.lemon.erp.modules.ecom.mapper.EcomPackageMapper;
import com.lemon.erp.modules.ecom.mcf.entity.EcomMcfItem;
import com.lemon.erp.modules.ecom.mcf.entity.EcomMcfOrder;
import com.lemon.erp.modules.ecom.mcf.mapper.EcomMcfItemMapper;
import com.lemon.erp.modules.ecom.mcf.mapper.EcomMcfOrderMapper;
import com.lemon.erp.modules.ecom.mcf.model.McfSpeed;
import com.lemon.erp.modules.ecom.mcf.model.McfStatus;
import com.lemon.erp.modules.ecom.mcf.service.McfDocNos;
import com.lemon.erp.modules.ecom.model.EcomOrderStatus;
import com.lemon.erp.modules.ecom.model.EcomPackageStatus;
import com.lemon.erp.modules.ecom.model.FulfillmentType;
import com.lemon.erp.modules.ecom.notify.entity.EcomAmzNotification;
import com.lemon.erp.modules.ecom.notify.entity.EcomAmzNotifyChannel;
import com.lemon.erp.modules.ecom.notify.entity.EcomAmzSubscription;
import com.lemon.erp.modules.ecom.notify.mapper.EcomAmzNotificationMapper;
import com.lemon.erp.modules.ecom.notify.mapper.EcomAmzNotifyChannelMapper;
import com.lemon.erp.modules.ecom.notify.mapper.EcomAmzSubscriptionMapper;
import com.lemon.erp.modules.ecom.notify.model.AmzNotificationStatus;
import com.lemon.erp.modules.ecom.notify.model.AmzNotificationType;
import com.lemon.erp.modules.ecom.service.EcomStoreService;
import com.lemon.erp.modules.ecom.traffic.entity.EcomTrafficDaily;
import com.lemon.erp.modules.ecom.traffic.mapper.EcomTrafficDailyMapper;
import com.lemon.erp.modules.ecom.transparency.dto.TransparencyRequests;
import com.lemon.erp.modules.ecom.transparency.service.TransparencyService;
import com.lemon.erp.modules.ecom.vat.dto.VatRequests;
import com.lemon.erp.modules.ecom.vat.entity.EcomVatInvoice;
import com.lemon.erp.modules.ecom.vat.entity.EcomVatProfile;
import com.lemon.erp.modules.ecom.vat.mapper.EcomVatInvoiceMapper;
import com.lemon.erp.modules.ecom.vat.model.VatUploadStatus;
import com.lemon.erp.modules.ecom.vat.service.VatInvoiceService;
import com.lemon.erp.modules.ecom.vat.service.VatProfileService;
import com.lemon.erp.modules.wms.service.DocNoService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 演示数据 · 亚马逊扩展功能（order 135）：流量转化（由演示订单反推访客与转化率）、消息通知、多渠道配送、VAT 发票、透明计划、A+ 页面。
 * 平台返回的内容直接写入；队列为停用，配送单、A+ 页面、发票上传不使用定时任务会查询的状态，避免访问平台
 */
@Component
@RequiredArgsConstructor
public class AmazonExtraDemoContributor implements DemoContributor {

    private static final int TRAFFIC_DAYS = 60;

    private final EcomStoreService storeService;
    private final EcomListingMapper listingMapper;
    private final EcomOrderMapper orderMapper;
    private final EcomOrderItemMapper orderItemMapper;
    private final EcomTrafficDailyMapper trafficMapper;
    private final EcomAmzNotifyChannelMapper channelMapper;
    private final EcomAmzSubscriptionMapper subscriptionMapper;
    private final EcomAmzNotificationMapper notificationMapper;
    private final EcomPackageMapper packageMapper;
    private final EcomPackageItemMapper packageItemMapper;
    private final EcomMcfOrderMapper mcfMapper;
    private final EcomMcfItemMapper mcfItemMapper;
    private final DocNoService docNoService;
    private final VatProfileService vatProfileService;
    private final VatInvoiceService vatInvoiceService;
    private final EcomVatInvoiceMapper vatInvoiceMapper;
    private final TransparencyService transparencyService;
    private final EcomAplusContentMapper aplusMapper;
    private final EcomAplusImageMapper aplusImageMapper;
    private final FileStorageService fileStorageService;
    private final DemoTx tx;

    @Override
    public int order() {
        return 135;
    }

    @Override
    public String key() {
        return "amazon-extra";
    }

    @Override
    public void generate(DemoContext ctx) {
        EcomStore us = storeService.findByCode("DEMO-AMZ-US");
        EcomStore de = storeService.findByCode("DEMO-AMZ-DE");
        if (us == null || de == null) {
            return;
        }
        List<EcomListing> skus = tx.read(() -> listingMapper.selectList(Wrappers.<EcomListing>lambdaQuery().eq(EcomListing::getStoreId, us.getId())
                .isNotNull(EcomListing::getMaterialId).orderByAsc(EcomListing::getId)));
        tx.run("traffic-us", () -> traffic(ctx, us));
        tx.run("traffic-de", () -> traffic(ctx, de));
        tx.run("amz-notify", () -> notifications(us, skus));
        tx.run("mcf", () -> mcf(ctx, us, skus));
        vat(ctx, de);
        transparency(ctx, skus);
        tx.run("aplus", () -> aplus(us, skus));
    }

    // ---------------------------------------------------------------- 流量转化

    private void traffic(DemoContext ctx, EcomStore store) {
        LocalDate from = ctx.today().minusDays(TRAFFIC_DAYS);
        Map<Long, LocalDate> days = new HashMap<>();
        for (EcomOrder o : orderMapper.selectList(Wrappers.<EcomOrder>lambdaQuery().select(EcomOrder::getId, EcomOrder::getStoreTime)
                .eq(EcomOrder::getStoreId, store.getId()).ne(EcomOrder::getStatus, EcomOrderStatus.CANCELLED)
                .ge(EcomOrder::getStoreTime, from.atStartOfDay()).lt(EcomOrder::getStoreTime, ctx.today().atStartOfDay()))) {
            days.put(o.getId(), o.getStoreTime().toLocalDate());
        }
        Map<String, EcomListing> listings = new LinkedHashMap<>();
        listingMapper.selectList(Wrappers.<EcomListing>lambdaQuery().eq(EcomListing::getStoreId, store.getId()).isNotNull(EcomListing::getPlatformItemId))
                .forEach(l -> listings.put(l.getSellerSku(), l));
        // 日期 → ASIN → [件数, 笔数, 金额]
        Map<LocalDate, Map<String, double[]>> sold = new HashMap<>();
        List<Long> ids = new ArrayList<>(days.keySet());
        for (int i = 0; i < ids.size(); i += 500) {
            for (EcomOrderItem it : orderItemMapper.selectList(Wrappers.<EcomOrderItem>lambdaQuery().in(EcomOrderItem::getOrderId, ids.subList(i, Math.min(ids.size(), i + 500))))) {
                EcomListing l = listings.get(it.getSellerSku());
                if (l != null) {
                    double[] v = sold.computeIfAbsent(days.get(it.getOrderId()), k -> new HashMap<>()).computeIfAbsent(l.getPlatformItemId(), k -> new double[3]);
                    v[0] += it.getQty().doubleValue();
                    v[1]++;
                    v[2] += it.getAmount().doubleValue();
                }
            }
        }
        // 几个平台 SKU（如自发货与平台配送）可以是同一个 ASIN
        Map<String, EcomListing> asins = new LinkedHashMap<>();
        listings.values().forEach(l -> asins.putIfAbsent(l.getPlatformItemId(), l));
        Map<String, double[]> profile = new HashMap<>();
        asins.values().forEach(l -> profile.put(l.getPlatformItemId(), new double[]{0.07 + ctx.random().nextDouble() * 0.11, ctx.between(82, 99), ctx.between(6, 24)}));
        List<EcomTrafficDaily> rows = new ArrayList<>();
        for (LocalDate d = from; d.isBefore(ctx.today()); d = d.plusDays(1)) {
            Map<String, double[]> day = sold.getOrDefault(d, Map.of());
            double[] total = new double[5];
            for (EcomListing l : asins.values()) {
                double[] p = profile.get(l.getPlatformItemId());
                double[] v = day.getOrDefault(l.getPlatformItemId(), new double[3]);
                int sessions = (int) (p[2] * (0.7 + ctx.random().nextDouble() * 0.6) + v[0] / p[0] * 0.6);
                int views = (int) (sessions * (1.25 + ctx.random().nextDouble() * 0.35));
                rows.add(row(store, d, l.getPlatformItemId(), l.getParentItemId(), sessions, views, p[1], v[0], v[1], v[2]));
                total[0] += sessions * 0.9;
                total[1] += views;
                total[2] += v[0];
                total[3] += v[1];
                total[4] += v[2];
            }
            rows.add(row(store, d, "", null, (int) total[0], (int) total[1], 93.5 + ctx.random().nextDouble() * 4, total[2], total[3], total[4]));
        }
        for (int i = 0; i < rows.size(); i += 500) {
            trafficMapper.insertBatch(rows.subList(i, Math.min(rows.size(), i + 500)));
        }
    }

    private static EcomTrafficDaily row(EcomStore store, LocalDate day, String asin, String parent, int sessions, int views, double buyBox, double units,
                                        double items, double sales) {
        EcomTrafficDaily r = new EcomTrafficDaily();
        r.setStoreId(store.getId());
        r.setTrafficDate(day);
        r.setAsin(asin);
        r.setParentAsin(parent);
        r.setSessions(sessions);
        r.setPageViews(views);
        r.setBuyBoxPercent(BigDecimal.valueOf(buyBox).setScale(2, RoundingMode.HALF_UP));
        r.setUnitsOrdered((int) units);
        r.setOrderItems((int) items);
        r.setOrderedSales(BigDecimal.valueOf(sales).setScale(2, RoundingMode.HALF_UP));
        r.setCurrency(store.getCurrency());
        r.setUnitSessionPercent(BigDecimal.valueOf(sessions == 0 ? 0 : units * 100 / sessions).setScale(2, RoundingMode.HALF_UP));
        return r;
    }

    // ---------------------------------------------------------------- 消息通知

    private void notifications(EcomStore us, List<EcomListing> skus) {
        LocalDateTime now = LocalDateTime.now().withNano(0);
        EcomAmzNotifyChannel c = new EcomAmzNotifyChannel();
        c.setStoreId(us.getId());
        c.setQueueArn("arn:aws:sqs:us-east-1:000000000000:lemon-demo-notifications");
        c.setRegion("us-east-1");
        c.setDestinationId("demo-destination");
        c.setStatus(EnableStatus.DISABLED);
        c.setLastPollTime(now.minusMinutes(1));
        c.setLastReceived(3);
        c.setRemark("演示队列，不会真正收取"); // i18n-ignore 演示数据存库
        channelMapper.insert(c);
        for (AmzNotificationType t : List.of(AmzNotificationType.ORDER_CHANGE, AmzNotificationType.ANY_OFFER_CHANGED, AmzNotificationType.REPORT_PROCESSING_FINISHED,
                AmzNotificationType.FBA_INVENTORY_AVAILABILITY_CHANGES)) {
            EcomAmzSubscription s = new EcomAmzSubscription();
            s.setStoreId(us.getId());
            s.setNotificationType(t);
            s.setPayloadVersion("1.0");
            s.setSubscriptionId("demo-" + t.name().toLowerCase());
            s.setDestinationId("demo-destination");
            subscriptionMapper.insert(s);
        }
        List<EcomOrder> orders = Queries.limit(orderMapper, Wrappers.<EcomOrder>lambdaQuery().eq(EcomOrder::getStoreId, us.getId())
                .orderByDesc(EcomOrder::getOrderTime), 8);
        for (int i = 0; i < 24; i++) {
            AmzNotificationType t = switch (i % 4) {
                case 1 -> AmzNotificationType.ANY_OFFER_CHANGED;
                case 3 -> i % 8 == 3 ? AmzNotificationType.REPORT_PROCESSING_FINISHED : AmzNotificationType.FBA_INVENTORY_AVAILABILITY_CHANGES;
                default -> AmzNotificationType.ORDER_CHANGE;
            };
            EcomListing l = skus.get(i % skus.size());
            String key = switch (t) {
                case ORDER_CHANGE -> orders.isEmpty() ? "-" : orders.get(i / 2 % orders.size()).getPlatformOrderNo();
                case ANY_OFFER_CHANGED -> l.getPlatformItemId();
                case REPORT_PROCESSING_FINISHED -> "5024" + (6810020 + i);
                default -> l.getSellerSku();
            };
            boolean ignored = i == 13;
            EcomAmzNotification n = new EcomAmzNotification();
            n.setStoreId(us.getId());
            n.setChannelId(c.getId());
            n.setNotificationId("demo-notification-" + i);
            n.setNotificationType(t.name());
            n.setSellerId(us.getSellerId());
            n.setMarketplaceId("ATVPDKIKX0DER");
            n.setBizKey(key);
            n.setEventTime(now.minusMinutes(9L * i + 2));
            n.setPayload(HttpJson.MAPPER.writeValueAsString(Map.of("notificationType", t.name(), "eventTime", now.minusMinutes(9L * i + 2).toString(), "payload", Map.of("id", key))));
            n.setStatus(ignored ? AmzNotificationStatus.IGNORED : AmzNotificationStatus.DONE);
            n.setMessage(ignored ? "报告不是由系统发起" : switch (t) { // i18n-ignore 演示数据存库
                case ORDER_CHANGE -> "已更新订单"; // i18n-ignore 演示数据存库
                case ANY_OFFER_CHANGED -> "已更新竞品价格"; // i18n-ignore 演示数据存库
                case REPORT_PROCESSING_FINISHED -> "报告已下载"; // i18n-ignore 演示数据存库
                default -> "已更新平台库存"; // i18n-ignore 演示数据存库
            });
            n.setAttempts(0);
            n.setProcessTime(now.minusMinutes(9L * i + 1));
            notificationMapper.insert(n);
        }
    }

    // ---------------------------------------------------------------- 多渠道配送

    private void mcf(DemoContext ctx, EcomStore us, List<EcomListing> skus) {
        Map<String, Long> stores = ctx.get(DemoKeys.STORE_BY_CODE);
        Map<Long, String> skuOf = new HashMap<>();
        skus.stream().filter(l -> l.getFulfillment() == FulfillmentType.PLATFORM).forEach(l -> skuOf.putIfAbsent(l.getMaterialId(), l.getSellerSku()));
        LocalDateTime now = LocalDateTime.now().withNano(0);
        int n = 0;
        for (EcomPackage p : Queries.limit(packageMapper, Wrappers.<EcomPackage>lambdaQuery().in(EcomPackage::getStoreId, List.of(stores.get("DEMO-SHOPIFY"), stores.get("DEMO-EBAY-US")))
                .eq(EcomPackage::getStatus, EcomPackageStatus.SHIPPED).eq(EcomPackage::getShipCountry, "US").orderByDesc(EcomPackage::getShipTime), 40)) {
            List<EcomPackageItem> items = packageItemMapper.selectList(Wrappers.<EcomPackageItem>lambdaQuery().eq(EcomPackageItem::getPackageId, p.getId()));
            if (n >= 9 || items.isEmpty() || !items.stream().allMatch(i -> skuOf.containsKey(i.getMaterialId()))) {
                continue;
            }
            McfStatus status = n == 3 ? McfStatus.CANCELLED : n == 6 ? McfStatus.FAILED : McfStatus.SHIPPED;
            boolean shipped = status == McfStatus.SHIPPED;
            LocalDateTime submitted = p.getShipTime() == null ? now.minusDays(n + 1) : p.getShipTime().minusHours(20);
            EcomMcfOrder o = new EcomMcfOrder();
            o.setMcfNo(docNoService.next(McfDocNos.MCF));
            o.setSellerOrderId(o.getMcfNo() + "-D");
            o.setPackageId(p.getId());
            o.setStoreId(p.getStoreId());
            o.setAmzStoreId(us.getId());
            o.setWarehouseId(us.getPlatformWarehouseId());
            o.setOriginWarehouseId(p.getWarehouseId());
            o.setSpeed(n % 3 == 1 ? McfSpeed.EXPEDITED : McfSpeed.STANDARD);
            o.setBlankBox(1);
            o.setBlockAmzl(n % 2);
            o.setStatus(status);
            o.setAmzStatus(shipped ? "COMPLETE" : status == McfStatus.CANCELLED ? "CANCELLED" : "INVALID");
            o.setEstFee(new BigDecimal(n % 3 == 1 ? "11.62" : "7.42"));
            o.setFeeCurrency("USD");
            o.setEstFeeBase(o.getEstFee().multiply(new BigDecimal("7.1")).setScale(2, RoundingMode.HALF_UP));
            o.setEstArrival(submitted.plusDays(4));
            o.setSubmitTime(submitted);
            o.setSyncTime(submitted.plusDays(1));
            if (shipped) {
                o.setCarrierName("UPS");
                o.setTrackingNo("1Z0DEMO0" + String.format("%010d", p.getId()));
                o.setTrackingNos(o.getTrackingNo());
                o.setShipTime(submitted.plusHours(20));
            } else if (status == McfStatus.FAILED) {
                o.setErrorMsg("亚马逊无法配送：可售库存不足"); // i18n-ignore 演示数据存库
            }
            mcfMapper.insert(o);
            for (EcomPackageItem i : items) {
                EcomMcfItem m = new EcomMcfItem();
                m.setMcfId(o.getId());
                m.setMaterialId(i.getMaterialId());
                m.setMaterialQty(i.getMaterialQty());
                m.setSellerSku(skuOf.get(i.getMaterialId()));
                m.setQty(i.getMaterialQty().intValue());
                mcfItemMapper.insert(m);
            }
            n++;
        }
    }

    // ---------------------------------------------------------------- VAT 发票

    private void vat(DemoContext ctx, EcomStore de) {
        tx.run("vat-profile", () -> {
            EcomVatProfile p = new EcomVatProfile();
            p.setMarketplace("DE");
            p.setLegalName("Shenzhen Lemon Technology Co., Ltd.");
            p.setVatNo("DE123456788");
            p.setAddress("No. 18 Xixiang Avenue, Baoan, Shenzhen 518102, China");
            p.setInvoicePrefix("LEDE-");
            p.setCreditPrefix("LECN-");
            p.setNote("Vielen Dank für Ihren Einkauf!");
            p.setStatus(EnableStatus.ENABLED);
            vatProfileService.create(p);
        });
        List<Long> orders = tx.read(() -> vatInvoiceService.pending(1, 18, de.getId(), null, ctx.today().minusDays(30), ctx.today()).records().stream()
                .map(com.lemon.erp.modules.ecom.vat.dto.VatViews.PendingOrder::getId).toList());
        if (orders.size() < 6) {
            return;
        }
        // 在新事务中开票并提交，后面的步骤才能读到
        tx.run("vat-invoice", () -> vatInvoiceService.generate(new VatRequests.Generate(orders.subList(0, orders.size() * 2 / 3), false)));
        List<EcomVatInvoice> list = tx.read(() -> vatInvoiceMapper.selectList(Wrappers.<EcomVatInvoice>lambdaQuery().eq(EcomVatInvoice::getStoreId, de.getId())
                .orderByAsc(EcomVatInvoice::getId)));
        if (!list.isEmpty()) {
            tx.run("vat-credit", () -> vatInvoiceService.credit(new VatRequests.Credit(list.get(0).getId(), null, new BigDecimal("5.00"), "部分退款", null))); // i18n-ignore 演示数据存库
        }
        tx.run("vat-upload", () -> {
            for (int i = 0; i < list.size() - 2; i++) {
                boolean failed = i == 2;
                vatInvoiceMapper.update(Wrappers.<EcomVatInvoice>lambdaUpdate().set(EcomVatInvoice::getUploadStatus, failed ? VatUploadStatus.FAILED : VatUploadStatus.DONE)
                        .set(EcomVatInvoice::getFeedId, "5010" + (2019200 + i)).set(EcomVatInvoice::getUploadTime, LocalDateTime.now().minusHours(3))
                        .set(failed, EcomVatInvoice::getUploadMsg, "发票号已存在") // i18n-ignore 演示数据存库
                        .eq(EcomVatInvoice::getId, list.get(i).getId()));
            }
        });
    }

    // ---------------------------------------------------------------- 透明计划

    private void transparency(DemoContext ctx, List<EcomListing> skus) {
        int[][] plan = {{800, 260, 200}, {500, 120, 100}, {300, 270, 100}, {1000, 0, 200}};
        for (int i = 0; i < plan.length && i < skus.size(); i++) {
            EcomListing l = skus.get(i);
            int[] p = plan[i];
            int seq = i;
            tx.run("transparency", () -> {
                Long id = transparencyService.create(new TransparencyRequests.SkuSave(l.getId(), "0850012345" + (670 + seq), p[2], EnableStatus.ENABLED, null));
                List<String> codes = new ArrayList<>();
                for (int k = 0; k < p[0]; k++) {
                    StringBuilder sb = new StringBuilder("AZ:");
                    for (int c = 0; c < 26; c++) {
                        sb.append("ABCDEFGHJKLMNPQRSTUVWXYZ23456789".charAt(ctx.between(0, 31)));
                    }
                    codes.add(sb.toString());
                }
                transparencyService.importCodes(new TransparencyRequests.Import(id, "transparency-" + l.getSellerSku() + ".csv", codes));
                if (p[1] > 0) {
                    transparencyService.allocate(new TransparencyRequests.Allocate(id, p[1], "一月补货贴标")); // i18n-ignore 演示数据存库
                }
            });
        }
    }

    // ---------------------------------------------------------------- A+ 页面

    private void aplus(EcomStore us, List<EcomListing> skus) {
        String[] codes = {"DM-PB10", "DM-HM04", "DM-OD01", "DM-PT01"};
        AplusStatus[] statuses = {AplusStatus.APPROVED, AplusStatus.DRAFT, AplusStatus.REJECTED, AplusStatus.LOCAL};
        LocalDateTime now = LocalDateTime.now().withNano(0);
        for (int i = 0; i < codes.length; i++) {
            DemoCatalog.Product p = DemoCatalog.product(codes[i]);
            List<String> images = new ArrayList<>();
            for (int k = 0; k < 4; k++) {
                images.add(image(us, p, k));
            }
            Long material = skus.stream().filter(l -> p.code().equals(materialCode(l))).map(EcomListing::getId).findFirst().orElse(null);
            List<String> asins = skus.stream().filter(l -> l.getId().equals(material)).map(EcomListing::getPlatformItemId).toList();
            EcomAplusContent c = new EcomAplusContent();
            c.setStoreId(us.getId());
            c.setContentKey(statuses[i] == AplusStatus.LOCAL ? null : "demo-content-" + (i + 1));
            c.setName(p.en());
            c.setLocale("en-US");
            c.setContentType("EBC");
            c.setStatus(statuses[i]);
            c.setDirty(i == 1 || i == 3 ? 1 : 0);
            c.setDocumentJson(HttpJson.MAPPER.writeValueAsString(document(p, images)));
            c.setAsins(asins.isEmpty() ? null : String.join(",", asins));
            c.setAsinCount(asins.size());
            if (statuses[i] != AplusStatus.LOCAL) {
                c.setAmzUpdateTime(now.minusDays(3L + i));
                c.setSyncTime(now.minusMinutes(35));
            }
            if (statuses[i] == AplusStatus.APPROVED || statuses[i] == AplusStatus.REJECTED) {
                c.setSubmitTime(now.minusDays(5L + i));
            }
            if (statuses[i] == AplusStatus.REJECTED) {
                c.setErrorMsg("图片中含有促销文字，请修改后重新提交"); // i18n-ignore 演示数据存库
            }
            aplusMapper.insert(c);
        }
    }

    private static String materialCode(EcomListing l) {
        String sku = l.getSellerSku();
        return DemoCatalog.PRODUCTS.stream().map(DemoCatalog.Product::code).filter(c -> sku.contains(c.substring(DemoKeys.MATERIAL_CODE_PREFIX.length()))).findFirst().orElse(null);
    }

    /** 上传标识 → 本地图片；k 为 0 时用商品主色，其他用不同底色 */
    private String image(EcomStore us, DemoCatalog.Product p, int k) {
        String[] colors = {p.color(), "#1890FF", "#13C2C2", "#722ED1"};
        String name = p.code().toLowerCase() + "-" + k + ".png";
        EcomAplusImage i = new EcomAplusImage();
        i.setStoreId(us.getId());
        i.setUploadId("demo-upload/" + name);
        i.setUrl(fileStorageService.storeImage(DemoImages.file(name, DemoImages.render(colors[k], p.icon(), p.en(), DemoCatalog.BRANDS.get(p.brand()))), "aplus", 2L * 1024 * 1024));
        i.setName(name);
        i.setWidth(600);
        i.setHeight(600);
        aplusImageMapper.insert(i);
        return i.getUploadId();
    }

    private static Map<String, Object> document(DemoCatalog.Product p, List<String> images) {
        return Map.of("contentType", "EBC", "name", p.en(), "locale", "en-US", "contentModuleList", List.of(
                module("STANDARD_SINGLE_SIDE_IMAGE", "standardSingleSideImage", Map.of("imagePositionType", "LEFT",
                        "block", block(images.get(0), p.en(), "Designed for everyday use", "Compact, durable and ready to go. Backed by a 12-month warranty and friendly support."))),
                module("STANDARD_THREE_IMAGE_TEXT", "standardThreeImageText", Map.of("headline", text("Why customers choose it"),
                        "block1", block(images.get(1), "Quality materials", "Quality materials", "Carefully selected and tested."),
                        "block2", block(images.get(2), "Easy to use", "Easy to use", "Works right out of the box."),
                        "block3", block(images.get(3), "Made to last", "Made to last", "Built for daily use."))),
                module("STANDARD_TEXT", "standardText", Map.of("headline", text("In the box"), "body", paragraph("1 x " + p.en() + ", 1 x user manual")))));
    }

    private static Map<String, Object> module(String type, String key, Map<String, Object> content) {
        return Map.of("contentModuleType", type, key, content);
    }

    private static Map<String, Object> block(String image, String alt, String headline, String body) {
        Map<String, Object> px = Map.of("value", 600, "units", "pixels");
        Map<String, Object> zero = Map.of("value", 0, "units", "pixels");
        return Map.of("image", Map.of("uploadDestinationId", image, "altText", alt,
                        "imageCropSpecification", Map.of("size", Map.of("width", px, "height", px), "offset", Map.of("x", zero, "y", zero))),
                "headline", text(headline), "body", paragraph(body));
    }

    private static Map<String, Object> text(String value) {
        return Map.of("value", value, "decoratorSet", List.of());
    }

    private static Map<String, Object> paragraph(String value) {
        return Map.of("textList", List.of(text(value)));
    }
}
