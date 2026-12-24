package com.lemon.erp.modules.ecom.customs.service;

import com.lemon.erp.common.i18n.Messages;
import com.lemon.erp.common.util.Decimals;
import com.lemon.erp.modules.ecom.customs.dto.CustomsViews;
import com.lemon.erp.modules.ecom.customs.entity.EcomCustomsDocBox;
import com.lemon.erp.modules.ecom.customs.entity.EcomCustomsDocDetail;
import com.lemon.erp.modules.ecom.customs.entity.EcomCustomsDocItem;
import com.lemon.erp.modules.ecom.customs.entity.EcomMaterialCustoms;
import com.lemon.erp.modules.ecom.customs.entity.EcomMaterialCustomsDest;
import com.lemon.erp.modules.ecom.dto.InboundSkuLine;
import com.lemon.erp.modules.ecom.entity.EcomInbound;
import com.lemon.erp.modules.ecom.entity.EcomInboundBox;
import com.lemon.erp.modules.ecom.entity.EcomInboundBoxItem;
import com.lemon.erp.modules.ecom.entity.EcomInboundItem;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 由头程货件汇总报关单据的内容（纯计算）：
 * <ul>
 * <li>商品行按 HS 编码 + 中文品名合并（报关单位、原产国不同时数量不能相加，分开列）</li>
 * <li>净重 = 数量 × 单件净重；毛重取装箱各箱毛重，混装箱按箱内各物料的重量占比分摊，箱数计入毛重最大的一行，合计等于实际箱数</li>
 * <li>没有完整装箱（未装箱、没装完、有箱没填毛重）的货件，毛重取货件表头毛重，再没有时按单件毛重推算，并给出提示</li>
 * </ul>
 */
final class CustomsDocBuilder {

    private static final int WEIGHT_SCALE = 4;
    private static final int SHARE_SCALE = 10;
    private static final String FIELD_LABEL_PREFIX = "ecom.label.customs.";

    private final Map<Long, EcomMaterialCustoms> infos;
    private final String destCountry;
    private final String currency;
    /** 币种 → 对申报币种的汇率 */
    private final Function<String, BigDecimal> rate;

    /** 合并键 → 商品行，按出现顺序编项号 */
    private final Map<String, Line> lines = new LinkedHashMap<>();
    private final List<EcomCustomsDocDetail> details = new ArrayList<>();
    private final List<EcomCustomsDocBox> boxes = new ArrayList<>();
    private final Map<Long, CustomsViews.Missing> missing = new LinkedHashMap<>();
    private final Set<String> warnings = new LinkedHashSet<>();

    private int boxCount;
    private boolean boxKnown = true;
    private boolean grossKnown = true;
    private boolean volumeKnown = true;
    private BigDecimal gross = BigDecimal.ZERO;
    private BigDecimal volume = BigDecimal.ZERO;

    CustomsDocBuilder(Map<Long, EcomMaterialCustoms> infos, String destCountry, String currency, Function<String, BigDecimal> rate) {
        this.infos = infos;
        this.destCountry = destCountry;
        this.currency = currency;
        this.rate = rate;
    }

    private static final class Line {
        private final EcomCustomsDocItem item = new EcomCustomsDocItem();
        private final Set<String> elements = new LinkedHashSet<>();
        private final Set<String> textures = new LinkedHashSet<>();
        private final Set<String> purposes = new LinkedHashSet<>();
        private BigDecimal qty = BigDecimal.ZERO;
        private BigDecimal amount = BigDecimal.ZERO;
        private BigDecimal net = BigDecimal.ZERO;
        private BigDecimal gross = BigDecimal.ZERO;
        private boolean grossKnown = true;
        private int boxes;
        private boolean boxKnown = true;
    }

    CustomsViews.Preview build(List<EcomInbound> inbounds) {
        for (EcomInbound i : inbounds) {
            add(i);
        }
        List<EcomCustomsDocItem> items = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        BigDecimal net = BigDecimal.ZERO;
        for (Line l : lines.values()) {
            EcomCustomsDocItem it = l.item;
            it.setQty(Decimals.qty(l.qty));
            it.setAmount(Decimals.money(l.amount));
            it.setUnitPrice(l.qty.signum() == 0 ? BigDecimal.ZERO : l.amount.divide(l.qty, Decimals.PRICE_SCALE, RoundingMode.HALF_UP));
            it.setNetWeight(l.net.setScale(3, RoundingMode.HALF_UP));
            it.setGrossWeight(l.grossKnown ? l.gross.setScale(3, RoundingMode.HALF_UP) : null);
            it.setBoxCount(l.boxKnown ? l.boxes : null);
            it.setDeclareElements(join(l.elements, 20000));
            it.setTexture(join(l.textures, 255));
            it.setPurpose(join(l.purposes, 255));
            if (destCountry != null && it.getDestHsCode() == null) {
                warnings.add(Messages.get("ecom.text.customs.destHsMissing", it.getNameCn(), destCountry));
            }
            total = total.add(it.getAmount());
            net = net.add(it.getNetWeight());
            items.add(it);
        }
        BigDecimal grossTotal = grossKnown ? gross.setScale(3, RoundingMode.HALF_UP) : null;
        if (grossTotal != null && missing.isEmpty() && net.compareTo(grossTotal) > 0) {
            warnings.add(Messages.get("ecom.text.customs.netExceedsGross", plain(net), plain(grossTotal)));
        }
        return new CustomsViews.Preview(destCountry, currency, items, details, boxes, boxKnown ? boxCount : null, net, grossTotal,
                volumeKnown ? volume : null, total, List.copyOf(missing.values()), List.copyOf(warnings));
    }

    private void add(EcomInbound inbound) {
        Map<Long, BigDecimal> qty = new LinkedHashMap<>();
        Map<Long, EcomInboundItem> sample = new HashMap<>();
        for (EcomInboundItem it : inbound.getItems()) {
            qty.merge(it.getMaterialId(), Decimals.nz(it.getQty()), BigDecimal::add);
            sample.putIfAbsent(it.getMaterialId(), it);
        }
        boolean complete = true;
        for (EcomInboundItem it : sample.values()) {
            complete &= check(it);
        }
        boolean packed = !inbound.getBoxes().isEmpty()
                && inbound.getSkuLines().stream().allMatch(s -> Decimals.nz(s.boxedQty()).compareTo(Decimals.nz(s.qty())) >= 0);
        boolean weighed = packed && inbound.getBoxes().stream().allMatch(b -> Decimals.positive(b.getWeight()));

        Map<Long, EcomCustomsDocDetail> rows = new LinkedHashMap<>();
        qty.forEach((materialId, q) -> {
            EcomMaterialCustoms c = infos.get(materialId);
            if (c != null && isComplete(materialId)) {
                rows.put(materialId, detail(inbound, sample.get(materialId), c, q));
            }
        });
        if (inbound.getVolume() == null) {
            volumeKnown = false;
        } else {
            volume = volume.add(inbound.getVolume());
        }
        // 资料不齐时只列出缺失，重量、箱数不再计算
        if (!complete) {
            return;
        }
        if (!packed) {
            warnings.add(Messages.get("ecom.text.customs.notPacked", inbound.getDocNo()));
        } else if (!weighed) {
            warnings.add(Messages.get("ecom.text.customs.boxNotWeighed", inbound.getDocNo()));
        }
        if (packed) {
            packedBoxes(inbound, rows, weighed);
        } else {
            unpackedBoxes(inbound, rows);
        }
        if (!weighed) {
            headerWeight(inbound, rows, qty);
        }
        for (EcomCustomsDocDetail d : rows.values()) {
            Line l = lineOf(d);
            if (d.getGrossWeight() == null) {
                l.grossKnown = false;
            } else {
                l.gross = l.gross.add(d.getGrossWeight());
            }
        }
    }

    /** 一个货件中的一个物料：合并到商品行并记录明细 */
    private EcomCustomsDocDetail detail(EcomInbound inbound, EcomInboundItem sample, EcomMaterialCustoms c, BigDecimal qty) {
        Line l = lines.computeIfAbsent(String.join("|", c.getHsCode(), c.getNameCn(), c.getCustomsUnit(), c.getOriginCountry()), k -> {
            Line n = new Line();
            n.item.setLineNo(lines.size() + 1);
            n.item.setHsCode(c.getHsCode());
            n.item.setNameCn(c.getNameCn());
            n.item.setNameEn(c.getNameEn());
            n.item.setBrandType(c.getBrandType());
            n.item.setExportPreference(c.getExportPreference());
            n.item.setOriginCountry(c.getOriginCountry());
            n.item.setUnit(c.getCustomsUnit());
            return n;
        });
        if (l.item.getDestHsCode() == null) {
            EcomMaterialCustomsDest dest = c.getDests() == null ? null
                    : c.getDests().stream().filter(d -> d.getCountry().equals(destCountry)).findFirst().orElse(null);
            if (dest != null) {
                l.item.setDestHsCode(dest.getHsCode());
                l.item.setDestDutyRate(dest.getDutyRate());
            }
        }
        addText(l.elements, c.getDeclareElements());
        addText(l.textures, c.getTexture());
        addText(l.purposes, c.getPurpose());
        BigDecimal customsQty = Decimals.qty(qty.multiply(c.getUnitRatio()));
        BigDecimal amount = Decimals.money(customsQty.multiply(c.getDeclarePrice()).multiply(rate.apply(c.getCurrency())));
        BigDecimal net = qty.multiply(c.getNetWeight()).setScale(WEIGHT_SCALE, RoundingMode.HALF_UP);
        l.qty = l.qty.add(customsQty);
        l.amount = l.amount.add(amount);
        l.net = l.net.add(net);

        EcomCustomsDocDetail d = new EcomCustomsDocDetail();
        d.setLineNo(l.item.getLineNo());
        d.setInboundId(inbound.getId());
        d.setInboundNo(inbound.getDocNo());
        d.setMaterialId(sample.getMaterialId());
        d.setMaterialCode(sample.getMaterialCode());
        d.setMaterialName(sample.getMaterialName());
        d.setQty(Decimals.qty(qty));
        d.setCustomsQty(customsQty);
        d.setDeclarePrice(c.getDeclarePrice());
        d.setCurrency(c.getCurrency());
        d.setAmount(amount);
        d.setNetWeight(net);
        d.setRefundRate(c.getRefundRate());
        details.add(d);
        return d;
    }

    private Line lineOf(EcomCustomsDocDetail d) {
        return lines.values().stream().filter(l -> l.item.getLineNo().equals(d.getLineNo())).findFirst().orElseThrow();
    }

    /** 已装箱：逐箱换算为物料，记录装箱明细、箱数，箱毛重都填写时分摊毛重 */
    private void packedBoxes(EcomInbound inbound, Map<Long, EcomCustomsDocDetail> rows, boolean weighed) {
        Map<String, Map<Long, BigDecimal>> perSku = perSku(inbound);
        for (EcomInboundBox box : inbound.getBoxes()) {
            Map<Long, BigDecimal> content = new LinkedHashMap<>();
            for (EcomInboundBoxItem bi : box.getItems()) {
                perSku.getOrDefault(bi.getSellerSku(), Map.of())
                        .forEach((mid, unit) -> content.merge(mid, unit.multiply(Decimals.nz(bi.getQty())), BigDecimal::add));
            }
            if (content.isEmpty()) {
                continue;
            }
            Map<Long, BigDecimal> basis = basis(content);
            Map<Integer, BigDecimal> lineBasis = new TreeMap<>();
            Map<Integer, EcomCustomsDocBox> boxRows = new TreeMap<>();
            content.forEach((mid, q) -> {
                EcomMaterialCustoms c = infos.get(mid);
                Integer lineNo = rows.get(mid).getLineNo();
                lineBasis.merge(lineNo, basis.get(mid), BigDecimal::add);
                EcomCustomsDocBox row = boxRows.computeIfAbsent(lineNo, k -> boxRow(inbound, box, c, k));
                row.setQty(row.getQty().add(Decimals.qty(q.multiply(c.getUnitRatio()))));
                row.setNetWeight(row.getNetWeight().add(q.multiply(c.getNetWeight()).setScale(WEIGHT_SCALE, RoundingMode.HALF_UP)));
            });
            boxes.addAll(boxRows.values());
            Integer main = lineBasis.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey();
            lines.values().stream().filter(l -> l.item.getLineNo().equals(main)).forEach(l -> l.boxes++);
            boxCount++;
            if (weighed) {
                gross = gross.add(box.getWeight());
                allocate(box.getWeight(), basis, rows);
            }
        }
    }

    private static EcomCustomsDocBox boxRow(EcomInbound inbound, EcomInboundBox box, EcomMaterialCustoms c, Integer lineNo) {
        EcomCustomsDocBox row = new EcomCustomsDocBox();
        row.setInboundNo(inbound.getDocNo());
        row.setBoxNo(box.getBoxNo());
        row.setLineNo(lineNo);
        row.setNameCn(c.getNameCn());
        row.setNameEn(c.getNameEn());
        row.setQty(BigDecimal.ZERO);
        row.setUnit(c.getCustomsUnit());
        row.setLength(box.getLength());
        row.setWidth(box.getWidth());
        row.setHeight(box.getHeight());
        row.setNetWeight(BigDecimal.ZERO);
        row.setGrossWeight(box.getWeight());
        return row;
    }

    /** 没有装完箱：箱数取货件表头，只有一个商品行时记到该行，否则只计入合计 */
    private void unpackedBoxes(EcomInbound inbound, Map<Long, EcomCustomsDocDetail> rows) {
        Set<Integer> lineNos = rows.values().stream().map(EcomCustomsDocDetail::getLineNo).collect(Collectors.toSet());
        if (inbound.getBoxCount() == null) {
            boxKnown = false;
        } else {
            boxCount += inbound.getBoxCount();
        }
        for (Line l : lines.values()) {
            if (!lineNos.contains(l.item.getLineNo())) {
                continue;
            }
            if (lineNos.size() == 1 && inbound.getBoxCount() != null) {
                l.boxes += inbound.getBoxCount();
            } else {
                l.boxKnown = false;
            }
        }
    }

    /** 各箱毛重不全：毛重取货件表头，没有时按单件毛重推算，再没有则未知 */
    private void headerWeight(EcomInbound inbound, Map<Long, EcomCustomsDocDetail> rows, Map<Long, BigDecimal> qty) {
        BigDecimal weight = inbound.getWeight();
        if (!Decimals.positive(weight) && qty.keySet().stream().allMatch(m -> infos.get(m).getGrossWeight() != null)) {
            weight = qty.entrySet().stream().map(e -> e.getValue().multiply(infos.get(e.getKey()).getGrossWeight())).reduce(BigDecimal.ZERO, BigDecimal::add);
        }
        if (!Decimals.positive(weight)) {
            grossKnown = false;
            warnings.add(Messages.get("ecom.text.customs.grossUnknown", inbound.getDocNo()));
            return;
        }
        gross = gross.add(weight);
        allocate(weight, basis(qty), rows);
    }

    /** 各平台 SKU 每件包含的物料数量（多件装、组合商品），键与装箱明细的平台 SKU 相同 */
    private static Map<String, Map<Long, BigDecimal>> perSku(EcomInbound inbound) {
        Map<String, BigDecimal> skuQty = inbound.getSkuLines().stream().collect(Collectors.toMap(InboundSkuLine::sellerSku, InboundSkuLine::qty));
        Map<String, Map<Long, BigDecimal>> out = new HashMap<>();
        for (EcomInboundItem it : inbound.getItems()) {
            String key = it.getSellerSku() != null && !it.getSellerSku().isBlank() ? it.getSellerSku() : it.getMaterialCode();
            BigDecimal total = skuQty.get(key);
            if (Decimals.positive(total)) {
                out.computeIfAbsent(key, k -> new LinkedHashMap<>())
                        .merge(it.getMaterialId(), Decimals.nz(it.getQty()).divide(total, SHARE_SCALE, RoundingMode.HALF_UP), BigDecimal::add);
            }
        }
        return out;
    }

    /** 分摊毛重的依据：数量 × 单件毛重（有物料没填毛重时统一用净重） */
    private Map<Long, BigDecimal> basis(Map<Long, BigDecimal> qty) {
        boolean byGross = qty.keySet().stream().allMatch(m -> infos.get(m).getGrossWeight() != null);
        Map<Long, BigDecimal> out = new LinkedHashMap<>();
        qty.forEach((m, q) -> out.put(m, q.multiply(byGross ? infos.get(m).getGrossWeight() : infos.get(m).getNetWeight())));
        return out;
    }

    /** 按依据分摊重量，尾差计入最后一个物料 */
    private static void allocate(BigDecimal weight, Map<Long, BigDecimal> basis, Map<Long, EcomCustomsDocDetail> rows) {
        BigDecimal total = Decimals.sum(basis.values());
        BigDecimal left = weight;
        int n = basis.size();
        for (Map.Entry<Long, BigDecimal> e : basis.entrySet()) {
            BigDecimal part = --n == 0 ? left : weight.multiply(e.getValue()).divide(total, WEIGHT_SCALE, RoundingMode.HALF_UP);
            left = left.subtract(part);
            EcomCustomsDocDetail d = rows.get(e.getKey());
            d.setGrossWeight(Decimals.nz(d.getGrossWeight()).add(part));
        }
    }

    // ---------------------------------------------------------------- 缺失检查

    private boolean isComplete(Long materialId) {
        return !missing.containsKey(materialId);
    }

    /** 检查物料的必填报关信息，缺少时记录字段名称 */
    private boolean check(EcomInboundItem it) {
        if (missing.containsKey(it.getMaterialId())) {
            return false;
        }
        List<String> fields = missingFields(infos.get(it.getMaterialId()));
        if (fields.isEmpty()) {
            return true;
        }
        missing.put(it.getMaterialId(), new CustomsViews.Missing(it.getMaterialId(), it.getMaterialCode(), it.getMaterialName(),
                fields.stream().map(f -> Messages.get(FIELD_LABEL_PREFIX + f)).toList()));
        return false;
    }

    /** 缺少的必填字段（消息键 ecom.label.customs.* 的后缀） */
    static List<String> missingFields(EcomMaterialCustoms c) {
        List<String> out = new ArrayList<>();
        if (c == null) {
            return List.of("info");
        }
        need(out, "nameCn", c.getNameCn());
        need(out, "nameEn", c.getNameEn());
        need(out, "hsCode", c.getHsCode());
        need(out, "declareElements", c.getDeclareElements());
        need(out, "brandType", c.getBrandType());
        need(out, "exportPreference", c.getExportPreference());
        need(out, "originCountry", c.getOriginCountry());
        need(out, "declarePrice", c.getDeclarePrice());
        need(out, "currency", c.getCurrency());
        need(out, "customsUnit", c.getCustomsUnit());
        need(out, "netWeight", c.getNetWeight());
        return out;
    }

    private static void need(List<String> out, String field, Object value) {
        if (value == null || value instanceof String s && s.isBlank()) {
            out.add(field);
        }
    }

    private static void addText(Set<String> set, String text) {
        if (text != null && !text.isBlank()) {
            set.add(text.trim());
        }
    }

    private static String join(Set<String> texts, int max) {
        if (texts.isEmpty()) {
            return null;
        }
        String s = String.join("; ", texts);
        return s.length() > max ? s.substring(0, max) : s;
    }

    private static String plain(BigDecimal v) {
        return v.stripTrailingZeros().toPlainString();
    }
}
