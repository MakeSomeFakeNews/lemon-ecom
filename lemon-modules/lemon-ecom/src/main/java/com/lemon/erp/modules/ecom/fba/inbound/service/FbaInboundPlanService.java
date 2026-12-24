package com.lemon.erp.modules.ecom.fba.inbound.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.result.PageResult;
import com.lemon.erp.common.util.Decimals;
import com.lemon.erp.modules.wms.service.DocNoService;
import com.lemon.erp.framework.data.DetailLines;
import com.lemon.erp.framework.data.Queries;
import com.lemon.erp.framework.security.LoginUser;
import com.lemon.erp.framework.security.SecurityUtils;
import com.lemon.erp.modules.ecom.connector.HttpJson;
import com.lemon.erp.modules.ecom.dto.InboundBoxRequest;
import com.lemon.erp.modules.ecom.dto.InboundSkuLine;
import com.lemon.erp.modules.ecom.entity.EcomInbound;
import com.lemon.erp.modules.ecom.entity.EcomInboundItem;
import com.lemon.erp.modules.ecom.entity.EcomListing;
import com.lemon.erp.modules.ecom.entity.EcomShipmentPlan;
import com.lemon.erp.modules.ecom.entity.EcomShipmentPlanItem;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.PackingOption;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.Problem;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.SkuQty;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundRequests.GroupBoxes;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundRequests.PlanItem;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundRequests.PlanRequest;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaPlanDetail;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaPlanDetail.BoxGroup;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlan;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlanBox;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlanBoxItem;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlanItem;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlanOp;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlanShipment;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlanShipmentItem;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaShipFrom;
import com.lemon.erp.modules.ecom.fba.inbound.mapper.EcomFbaPlanBoxItemMapper;
import com.lemon.erp.modules.ecom.fba.inbound.mapper.EcomFbaPlanBoxMapper;
import com.lemon.erp.modules.ecom.fba.inbound.mapper.EcomFbaPlanItemMapper;
import com.lemon.erp.modules.ecom.fba.inbound.mapper.EcomFbaPlanMapper;
import com.lemon.erp.modules.ecom.fba.inbound.mapper.EcomFbaPlanOpMapper;
import com.lemon.erp.modules.ecom.fba.inbound.mapper.EcomFbaPlanShipmentItemMapper;
import com.lemon.erp.modules.ecom.fba.inbound.mapper.EcomFbaPlanShipmentMapper;
import com.lemon.erp.modules.ecom.fba.inbound.model.FbaOwner;
import com.lemon.erp.modules.ecom.fba.inbound.model.FbaPlanSource;
import com.lemon.erp.modules.ecom.fba.inbound.model.FbaPlanStatus;
import com.lemon.erp.modules.ecom.fba.service.FbaSupport;
import com.lemon.erp.modules.ecom.model.InboundStatus;
import com.lemon.erp.modules.ecom.model.ShipmentPlanStatus;
import com.lemon.erp.modules.ecom.oper.scope.EcomStoreScope;
import com.lemon.erp.modules.ecom.service.EcomInboundService;
import com.lemon.erp.modules.ecom.service.EcomListingService;
import com.lemon.erp.modules.ecom.service.EcomShipmentPlanService;
import com.lemon.erp.modules.ecom.service.EcomStoreService;
import com.lemon.erp.modules.wms.service.WmsWarehouseService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * FBA 入库计划的本地数据：列表、详情、草稿的新增 / 修改 / 删除、由发货计划或头程货件生成草稿、装箱明细；
 * 与亚马逊的交互见 {@link FbaInboundFlowService}
 */
@Service
@RequiredArgsConstructor
public class FbaInboundPlanService {

    private static final int MAX_OPS = 30;
    private static final int MAX_QTY = 500000;
    /** 可以修改装箱的状态 */
    private static final Set<FbaPlanStatus> BOX_EDITABLE = EnumSet.of(FbaPlanStatus.PACKING, FbaPlanStatus.PACKED, FbaPlanStatus.PLACED);
    /** 已分仓：装箱按亚马逊货件归组 */
    private static final Set<FbaPlanStatus> BY_SHIPMENT = EnumSet.of(FbaPlanStatus.PLACED, FbaPlanStatus.TRANSPORTED, FbaPlanStatus.DONE);
    private static final Set<FbaPlanStatus> CLOSED = EnumSet.of(FbaPlanStatus.DONE, FbaPlanStatus.CANCELLED);

    private final EcomFbaPlanMapper planMapper;
    private final EcomFbaPlanItemMapper itemMapper;
    private final EcomFbaPlanBoxMapper boxMapper;
    private final EcomFbaPlanBoxItemMapper boxItemMapper;
    private final EcomFbaPlanShipmentMapper shipmentMapper;
    private final EcomFbaPlanShipmentItemMapper shipmentItemMapper;
    private final EcomFbaPlanOpMapper opMapper;
    private final FbaPlanSnapshots snapshots;
    private final FbaShipFromService shipFromService;
    private final FbaSupport support;
    private final EcomStoreService storeService;
    private final EcomListingService listingService;
    private final EcomShipmentPlanService shipmentPlanService;
    private final EcomInboundService inboundService;
    private final WmsWarehouseService warehouseService;
    private final DocNoService docNoService;

    // ---------------------------------------------------------------- 查询

    public PageResult<EcomFbaPlan> page(long current, long size, Long storeId, FbaPlanStatus status, String keyword) {
        Page<EcomFbaPlan> page = Page.of(current, size);
        planMapper.selectPageList(page, storeId, status, keyword);
        return PageResult.of(page);
    }

    public Map<String, Long> statusCounts(Long storeId, String keyword) {
        Map<String, Long> out = new LinkedHashMap<>();
        for (Map<String, Object> row : planMapper.countByStatus(storeId, null, keyword)) {
            out.put(String.valueOf(row.get("status")), ((Number) row.get("cnt")).longValue());
        }
        return out;
    }

    /** 按 ID 取计划（按店铺数据权限） */
    EcomFbaPlan require(Long id) {
        return EcomStoreScope.require(() -> planMapper.selectById(id), "ecom.error.fbaIn.planNotFound");
    }

    /** 锁定计划，在事务中使用 */
    EcomFbaPlan lock(Long id) {
        return EcomStoreScope.require(() -> planMapper.selectForUpdate(id), "ecom.error.fbaIn.planNotFound");
    }

    public FbaPlanDetail detail(Long id) {
        EcomFbaPlan p = EcomStoreScope.require(() -> planMapper.selectDetail(id), "ecom.error.fbaIn.planNotFound");
        List<EcomFbaPlanItem> items = itemMapper.selectByPlanId(id);
        List<EcomFbaPlanShipment> shipments = shipments(id);
        List<PackingOption> packing = snapshots.packing(id);
        FbaInboundData.Address address = p.getShipFrom() != null ? HttpJson.MAPPER.readValue(p.getShipFrom(), FbaInboundData.Address.class)
                : FbaShipFromService.snapshot(shipFromService.get(p.getShipFromId()));
        List<FbaPlanDetail.Op> ops = Queries.limit(opMapper, Wrappers.<EcomFbaPlanOp>lambdaQuery().eq(EcomFbaPlanOp::getPlanId, id)
                .orderByDesc(EcomFbaPlanOp::getId), MAX_OPS).stream().map(o -> new FbaPlanDetail.Op(o, problems(o))).toList();
        return new FbaPlanDetail(p, address, items, p.getRunningBatch() != null, ops, snapshots.prep(id), packing, snapshots.placement(id),
                snapshots.transport(id), snapshots.windows(id), groups(p, items, packing, shipments), shipments);
    }

    static List<Problem> problems(EcomFbaPlanOp o) {
        return o.getProblems() == null ? List.of() : List.of(HttpJson.MAPPER.readValue(o.getProblems(), Problem[].class));
    }

    /** 计划的亚马逊货件与明细 */
    List<EcomFbaPlanShipment> shipments(Long planId) {
        List<EcomFbaPlanShipment> list = shipmentMapper.selectByPlanId(planId);
        if (!list.isEmpty()) {
            Map<String, List<EcomFbaPlanShipmentItem>> items = shipmentItemMapper.selectList(Wrappers.<EcomFbaPlanShipmentItem>lambdaQuery()
                    .eq(EcomFbaPlanShipmentItem::getPlanId, planId).orderByAsc(EcomFbaPlanShipmentItem::getId)).stream()
                    .collect(Collectors.groupingBy(EcomFbaPlanShipmentItem::getShipmentId));
            list.forEach(s -> s.setItems(items.getOrDefault(s.getShipmentId(), List.of())));
        }
        return list;
    }

    List<EcomFbaPlanItem> items(Long planId) {
        return itemMapper.selectByPlanId(planId);
    }

    /** 当前需要装箱的分组：分仓前为已接受装箱方案的装箱组，分仓后为各亚马逊货件；没有时为空 */
    List<BoxGroup> groups(EcomFbaPlan p) {
        return groups(p, itemMapper.selectByPlanId(p.getId()), snapshots.packing(p.getId()), shipments(p.getId()));
    }

    private List<BoxGroup> groups(EcomFbaPlan p, List<EcomFbaPlanItem> items, List<PackingOption> packing, List<EcomFbaPlanShipment> shipments) {
        Map<String, EcomFbaPlanItem> bySku = items.stream().collect(Collectors.toMap(EcomFbaPlanItem::getSellerSku, i -> i));
        Map<String, List<EcomFbaPlanBox>> boxes = boxes(p.getId());
        List<BoxGroup> out = new ArrayList<>();
        if (BY_SHIPMENT.contains(p.getStatus())) {
            for (EcomFbaPlanShipment s : shipments) {
                List<SkuQty> list = s.getItems().stream().map(i -> new SkuQty(i.getSellerSku(), i.getFnsku(), i.getQty())).toList();
                out.add(group(s.getShipmentId(), s.getConfirmationId() != null ? s.getConfirmationId() : s.getShipmentName(), list, bySku, boxes));
            }
        } else {
            packing.stream().filter(o -> Objects.equals(o.id(), p.getPackingOptionId())).findFirst()
                    .ifPresent(o -> o.groups().forEach(g -> out.add(group(g.groupId(), null, g.items(), bySku, boxes))));
        }
        return out;
    }

    private static BoxGroup group(String id, String name, List<SkuQty> skus, Map<String, EcomFbaPlanItem> items, Map<String, List<EcomFbaPlanBox>> boxes) {
        List<EcomFbaPlanBox> list = boxes.getOrDefault(id, List.of());
        Map<String, BigDecimal> boxed = new HashMap<>();
        list.forEach(b -> b.getItems().forEach(i -> boxed.merge(i.getSellerSku(), i.getQty(), BigDecimal::add)));
        return new BoxGroup(id, name, skus.stream().map(s -> {
            EcomFbaPlanItem i = items.get(s.sellerSku());
            return new FbaPlanDetail.Sku(s.sellerSku(), i == null ? null : i.getTitle(), s.fnsku() != null || i == null ? s.fnsku() : i.getFnsku(), s.qty(),
                    boxed.getOrDefault(s.sellerSku(), BigDecimal.ZERO));
        }).toList(), list);
    }

    private Map<String, List<EcomFbaPlanBox>> boxes(Long planId) {
        List<EcomFbaPlanBox> boxes = boxMapper.selectList(Wrappers.<EcomFbaPlanBox>lambdaQuery().eq(EcomFbaPlanBox::getPlanId, planId)
                .orderByAsc(EcomFbaPlanBox::getGroupId).orderByAsc(EcomFbaPlanBox::getBoxNo));
        Map<String, List<EcomFbaPlanBoxItem>> items = boxItemMapper.selectList(Wrappers.<EcomFbaPlanBoxItem>lambdaQuery()
                        .eq(EcomFbaPlanBoxItem::getPlanId, planId).orderByAsc(EcomFbaPlanBoxItem::getId)).stream()
                .collect(Collectors.groupingBy(i -> i.getGroupId() + "#" + i.getBoxNo()));
        boxes.forEach(b -> b.setItems(items.getOrDefault(b.getGroupId() + "#" + b.getBoxNo(), List.of())));
        return boxes.stream().collect(Collectors.groupingBy(EcomFbaPlanBox::getGroupId, LinkedHashMap::new, Collectors.toList()));
    }

    // ---------------------------------------------------------------- 草稿

    @Transactional
    public Long create(PlanRequest req) {
        return insert(req, FbaPlanSource.MANUAL, null, Map.of());
    }

    private Long insert(PlanRequest req, FbaPlanSource source, Long sourceId, Map<Long, BigDecimal> limits) {
        EcomFbaPlan p = new EcomFbaPlan();
        p.setPlanNo(docNoService.next(FbaInboundDocNos.PLAN));
        p.setStatus(FbaPlanStatus.DRAFT);
        p.setSourceType(source);
        p.setSourceId(sourceId);
        p.setPacked(0);
        LoginUser user = SecurityUtils.getLoginUser();
        p.setDeptId(user == null ? null : user.deptId());
        List<EcomFbaPlanItem> items = apply(p, req, limits);
        planMapper.insert(p);
        saveItems(p.getId(), items);
        return p.getId();
    }

    @Transactional
    public void update(Long id, PlanRequest req) {
        EcomFbaPlan p = lock(id);
        requireDraft(p);
        List<EcomFbaPlanItem> items = apply(p, req, sourceLimits(p));
        planMapper.updateById(p);
        planMapper.update(Wrappers.<EcomFbaPlan>lambdaUpdate().set(EcomFbaPlan::getPlanName, p.getPlanName()).set(EcomFbaPlan::getRemark, p.getRemark())
                .eq(EcomFbaPlan::getId, id));
        saveItems(id, items);
        snapshots.removeAll(id);
    }

    private static void requireDraft(EcomFbaPlan p) {
        if (p.getStatus() != FbaPlanStatus.DRAFT) {
            throw new BizException("ecom.error.fbaIn.planNotDraft", p.getPlanNo());
        }
        if (p.getRunningBatch() != null) {
            throw new BizException("ecom.error.fbaIn.opRunning", p.getPlanNo());
        }
    }

    private void saveItems(Long planId, List<EcomFbaPlanItem> items) {
        DetailLines.replace(itemMapper, EcomFbaPlanItem::getPlanId, planId, items, EcomFbaPlanItem::setPlanId, itemMapper::insertBatch);
    }

    /** 校验并填写表头，返回明细；来源为发货计划 / 头程货件时只能是来源中的 SKU，发货计划的件数不超过未生成货件的件数 */
    private List<EcomFbaPlanItem> apply(EcomFbaPlan p, PlanRequest req, Map<Long, BigDecimal> limits) {
        EcomStore store = support.amazonStore(storeService.requireEnabled(req.storeId()).getId());
        if (p.getSourceType() != FbaPlanSource.MANUAL && p.getStoreId() != null && !p.getStoreId().equals(store.getId())) {
            throw new BizException("ecom.error.fbaIn.sourceStoreFixed");
        }
        EcomFbaShipFrom address = shipFromService.get(req.shipFromId());
        Long from = req.fromWarehouseId() != null ? req.fromWarehouseId() : store.getWarehouseId();
        Long to = req.toWarehouseId() != null ? req.toWarehouseId() : store.getPlatformWarehouseId();
        if (to == null) {
            throw new BizException("ecom.error.storePlatformWarehouseMissing", store.getName());
        }
        if (from == null) {
            throw new BizException("ecom.error.catalog.fromWarehouseRequired");
        }
        if (from.equals(to)) {
            throw new BizException("ecom.error.inboundSameWarehouse");
        }
        warehouseService.get(from);
        warehouseService.get(to);
        Map<Long, EcomListing> listings = listingService.mapByIds(req.items().stream().map(PlanItem::listingId).collect(Collectors.toSet()));
        Map<Long, Long> planItems = p.getSourceType() == FbaPlanSource.SHIPMENT_PLAN ? shipmentPlanItems(p.getSourceId()) : Map.of();
        Map<String, EcomFbaPlanItem> out = new LinkedHashMap<>();
        for (PlanItem r : req.items()) {
            EcomListing l = listings.get(r.listingId());
            if (l == null) {
                throw new BizException("ecom.error.listingNotFound");
            }
            if (!l.getStoreId().equals(store.getId())) {
                throw new BizException("ecom.error.catalog.listingStoreDiffers", l.getSellerSku());
            }
            BigDecimal limit = limits.get(l.getId());
            if (p.getSourceType() != FbaPlanSource.MANUAL && limit == null) {
                throw new BizException("ecom.error.fbaIn.skuNotInSource", l.getSellerSku());
            }
            if (limit != null && limit.compareTo(BigDecimal.valueOf(r.qty())) < 0) {
                throw new BizException("ecom.error.catalog.planQtyExceeds", l.getSellerSku(), limit.stripTrailingZeros().toPlainString());
            }
            EcomFbaPlanItem it = new EcomFbaPlanItem();
            it.setListingId(l.getId());
            it.setSellerSku(l.getSellerSku());
            it.setQty(Decimals.qty(BigDecimal.valueOf(r.qty())));
            it.setPrepOwner(r.prepOwner());
            it.setLabelOwner(r.labelOwner());
            it.setExpiration(r.expiration());
            it.setLotCode(r.lotCode() == null || r.lotCode().isBlank() ? null : r.lotCode().trim());
            it.setShipmentPlanItemId(planItems.get(l.getId()));
            if (out.put(it.getSellerSku(), it) != null) {
                throw new BizException("ecom.error.fbaIn.skuDuplicated", it.getSellerSku());
            }
        }
        p.setPlanName(req.planName() == null || req.planName().isBlank() ? null : req.planName().trim());
        p.setStoreId(store.getId());
        p.setShipFromId(address.getId());
        p.setFromWarehouseId(from);
        p.setToWarehouseId(to);
        p.setRemark(req.remark());
        p.setTotalQty(Decimals.qty(out.values().stream().map(EcomFbaPlanItem::getQty).reduce(BigDecimal.ZERO, BigDecimal::add)));
        return new ArrayList<>(out.values());
    }

    /** 来源中各在线商品的件数上限（手工新建的不限制） */
    private Map<Long, BigDecimal> sourceLimits(EcomFbaPlan p) {
        return switch (p.getSourceType()) {
            case MANUAL -> Map.of();
            case SHIPMENT_PLAN -> remaining(shipmentPlanService.detail(p.getSourceId()));
            case INBOUND -> inboundSkus(inboundService.detail(p.getSourceId())).stream()
                    .collect(Collectors.toMap(InboundSkuLine::listingId, InboundSkuLine::qty, BigDecimal::add));
        };
    }

    private Map<Long, Long> shipmentPlanItems(Long shipmentPlanId) {
        return shipmentPlanService.detail(shipmentPlanId).getItems().stream()
                .collect(Collectors.toMap(EcomShipmentPlanItem::getListingId, EcomShipmentPlanItem::getId, (a, b) -> a));
    }

    private static Map<Long, BigDecimal> remaining(EcomShipmentPlan sp) {
        return sp.getItems().stream().collect(Collectors.toMap(EcomShipmentPlanItem::getListingId,
                i -> Decimals.nz(i.getQty()).subtract(Decimals.nz(i.getShippedQty())), BigDecimal::add));
    }

    /** 由已确认的发货计划生成草稿：各 SKU 未生成货件的件数；同一发货计划同时只能有一个进行中的入库计划 */
    @Transactional
    public Long fromShipmentPlan(Long shipmentPlanId) {
        EcomShipmentPlan sp = shipmentPlanService.detail(shipmentPlanId);
        if (sp.getStatus() != ShipmentPlanStatus.CONFIRMED) {
            throw new BizException("ecom.error.catalog.planNotConfirmed", sp.getPlanNo());
        }
        requireNoActivePlan(FbaPlanSource.SHIPMENT_PLAN, shipmentPlanId, sp.getPlanNo());
        Map<Long, BigDecimal> remaining = remaining(sp);
        List<PlanItem> items = sp.getItems().stream().filter(i -> remaining.get(i.getListingId()).signum() > 0)
                .map(i -> draftItem(i.getListingId(), i.getSellerSku(), remaining.get(i.getListingId()))).toList();
        if (items.isEmpty()) {
            throw new BizException("ecom.error.catalog.planNothingToGenerate", sp.getPlanNo());
        }
        return insert(new PlanRequest(null, sp.getStoreId(), defaultAddress(sp.getFromWarehouseId()), sp.getFromWarehouseId(), sp.getToWarehouseId(),
                sp.getRemark(), items), FbaPlanSource.SHIPMENT_PLAN, shipmentPlanId, remaining);
    }

    /** 由头程货件草稿生成：完成后回写这张货件（分成多个亚马逊货件时另外生成其余货件） */
    @Transactional
    public Long fromInbound(Long inboundId) {
        EcomInbound i = inboundService.detail(inboundId);
        if (i.getStatus() != InboundStatus.DRAFT) {
            throw new BizException("ecom.error.inboundNotDraft", i.getDocNo());
        }
        if (i.getShipmentId() != null && !i.getShipmentId().isBlank()) {
            throw new BizException("ecom.error.fbaIn.inboundHasShipment", i.getDocNo(), i.getShipmentId());
        }
        requireNoActivePlan(FbaPlanSource.INBOUND, inboundId, i.getDocNo());
        List<InboundSkuLine> lines = inboundSkus(i);
        List<PlanItem> items = lines.stream().map(l -> draftItem(l.listingId(), l.sellerSku(), l.qty())).toList();
        return insert(new PlanRequest(null, i.getStoreId(), defaultAddress(i.getFromWarehouseId()), i.getFromWarehouseId(), i.getToWarehouseId(),
                i.getRemark(), items), FbaPlanSource.INBOUND, inboundId,
                lines.stream().collect(Collectors.toMap(InboundSkuLine::listingId, InboundSkuLine::qty, BigDecimal::add)));
    }

    /** 头程货件按平台 SKU 的件数，每行都要对应在线商品 */
    private static List<InboundSkuLine> inboundSkus(EcomInbound i) {
        for (EcomInboundItem it : i.getItems()) {
            if (it.getListingId() == null) {
                throw new BizException("ecom.error.fbaIn.inboundItemNoListing", i.getDocNo(), it.getMaterialCode());
            }
        }
        return i.getSkuLines();
    }

    private void requireNoActivePlan(FbaPlanSource source, Long sourceId, String no) {
        EcomFbaPlan active = Queries.first(planMapper, Wrappers.<EcomFbaPlan>lambdaQuery().eq(EcomFbaPlan::getSourceType, source)
                .eq(EcomFbaPlan::getSourceId, sourceId).notIn(EcomFbaPlan::getStatus, CLOSED));
        if (active != null) {
            throw new BizException("ecom.error.fbaIn.sourceHasActivePlan", no, active.getPlanNo());
        }
    }

    private Long defaultAddress(Long warehouseId) {
        EcomFbaShipFrom a = shipFromService.defaultFor(warehouseId);
        if (a == null) {
            throw new BizException("ecom.error.fbaIn.addressMissing");
        }
        return a.getId();
    }

    /** 默认不需要备货、卖家贴标，提交前可用「查询备货要求」按亚马逊的要求更新 */
    private static PlanItem draftItem(Long listingId, String sku, BigDecimal qty) {
        if (qty.stripTrailingZeros().scale() > 0 || qty.signum() <= 0 || qty.compareTo(BigDecimal.valueOf(MAX_QTY)) > 0) {
            throw new BizException("ecom.error.fbaIn.qtyNotInteger", sku, qty.stripTrailingZeros().toPlainString());
        }
        return new PlanItem(listingId, qty.intValue(), FbaOwner.NONE, FbaOwner.SELLER, null, null);
    }

    /** 删除：草稿（没有提交过或提交失败）、已取消 */
    @Transactional
    public void delete(List<Long> ids) {
        for (Long id : ids) {
            EcomFbaPlan p = lock(id);
            if (p.getStatus() != FbaPlanStatus.CANCELLED) {
                requireDraft(p);
            }
            itemMapper.delete(Wrappers.<EcomFbaPlanItem>lambdaQuery().eq(EcomFbaPlanItem::getPlanId, id));
            clearBoxes(id, null);
            clearShipments(id);
            snapshots.removeAll(id);
            opMapper.delete(Wrappers.<EcomFbaPlanOp>lambdaQuery().eq(EcomFbaPlanOp::getPlanId, id));
            planMapper.deleteById(id);
        }
    }

    // ---------------------------------------------------------------- 装箱

    /** 保存一个装箱组 / 货件的箱子（整体替换，可以只保存一部分，提交到亚马逊时再校验是否装完） */
    @Transactional
    public void saveBoxes(Long id, GroupBoxes req) {
        EcomFbaPlan p = lock(id);
        if (!BOX_EDITABLE.contains(p.getStatus())) {
            throw new BizException("ecom.error.fbaIn.statusNotAllow", p.getPlanNo());
        }
        if (p.getRunningBatch() != null) {
            throw new BizException("ecom.error.fbaIn.opRunning", p.getPlanNo());
        }
        BoxGroup group = groups(p).stream().filter(g -> g.groupId().equals(req.groupId())).findFirst()
                .orElseThrow(() -> new BizException("ecom.error.fbaIn.groupNotFound"));
        Map<String, BigDecimal> limits = group.skus().stream().collect(Collectors.toMap(FbaPlanDetail.Sku::sellerSku, FbaPlanDetail.Sku::qty));
        Map<String, BigDecimal> packed = new HashMap<>();
        List<EcomFbaPlanBox> boxes = new ArrayList<>();
        for (InboundBoxRequest.Box b : req.boxes()) {
            Map<String, BigDecimal> content = new LinkedHashMap<>();
            for (InboundBoxRequest.Item i : b.items()) {
                String sku = i.sellerSku().trim();
                BigDecimal limit = limits.get(sku);
                if (limit == null) {
                    throw new BizException("ecom.error.fbaIn.boxSkuNotInGroup", sku);
                }
                if (i.qty().stripTrailingZeros().scale() > 0) {
                    throw new BizException("ecom.error.fbaIn.qtyNotInteger", sku, i.qty().stripTrailingZeros().toPlainString());
                }
                content.merge(sku, i.qty(), BigDecimal::add);
                if (packed.merge(sku, i.qty(), BigDecimal::add).compareTo(limit) > 0) {
                    throw new BizException("ecom.error.catalog.boxQtyExceeds", sku, limit.stripTrailingZeros().toPlainString());
                }
            }
            boxes.add(box(b.length(), b.width(), b.height(), b.weight(), null, content));
        }
        replaceBoxes(id, req.groupId(), boxes);
        // 分仓后改了装箱需要重新提交，运输方案按旧的装箱生成，也要重新生成
        planMapper.update(Wrappers.<EcomFbaPlan>lambdaUpdate().set(EcomFbaPlan::getPacked, 0).eq(EcomFbaPlan::getId, id));
    }

    static EcomFbaPlanBox box(BigDecimal length, BigDecimal width, BigDecimal height, BigDecimal weight, String amazonBoxId, Map<String, BigDecimal> content) {
        EcomFbaPlanBox box = new EcomFbaPlanBox();
        box.setLength(length);
        box.setWidth(width);
        box.setHeight(height);
        box.setWeight(weight);
        box.setAmazonBoxId(amazonBoxId);
        List<EcomFbaPlanBoxItem> items = new ArrayList<>();
        content.forEach((sku, qty) -> {
            EcomFbaPlanBoxItem i = new EcomFbaPlanBoxItem();
            i.setSellerSku(sku);
            i.setQty(Decimals.qty(qty));
            items.add(i);
        });
        box.setItems(items);
        return box;
    }

    /** 替换一组箱子，箱号按顺序从 1 编起（在调用方的事务中执行） */
    void replaceBoxes(Long planId, String groupId, List<EcomFbaPlanBox> boxes) {
        clearBoxes(planId, groupId);
        if (boxes.isEmpty()) {
            return;
        }
        List<EcomFbaPlanBoxItem> items = new ArrayList<>();
        int no = 0;
        for (EcomFbaPlanBox b : boxes) {
            b.setPlanId(planId);
            b.setGroupId(groupId);
            b.setBoxNo(++no);
            for (EcomFbaPlanBoxItem i : b.getItems()) {
                i.setPlanId(planId);
                i.setGroupId(groupId);
                i.setBoxNo(no);
                items.add(i);
            }
        }
        boxMapper.insertBatch(boxes);
        if (!items.isEmpty()) {
            boxItemMapper.insertBatch(items);
        }
    }

    /** 删除箱子，groupId 为空时删除计划的全部箱子 */
    void clearBoxes(Long planId, String groupId) {
        boxMapper.delete(Wrappers.<EcomFbaPlanBox>lambdaQuery().eq(EcomFbaPlanBox::getPlanId, planId).eq(groupId != null, EcomFbaPlanBox::getGroupId, groupId));
        boxItemMapper.delete(Wrappers.<EcomFbaPlanBoxItem>lambdaQuery().eq(EcomFbaPlanBoxItem::getPlanId, planId)
                .eq(groupId != null, EcomFbaPlanBoxItem::getGroupId, groupId));
    }

    void clearShipments(Long planId) {
        shipmentMapper.delete(Wrappers.<EcomFbaPlanShipment>lambdaQuery().eq(EcomFbaPlanShipment::getPlanId, planId));
        shipmentItemMapper.delete(Wrappers.<EcomFbaPlanShipmentItem>lambdaQuery().eq(EcomFbaPlanShipmentItem::getPlanId, planId));
    }
}
