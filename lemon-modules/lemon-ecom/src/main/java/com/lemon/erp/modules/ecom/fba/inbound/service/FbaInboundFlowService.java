package com.lemon.erp.modules.ecom.fba.inbound.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.i18n.Messages;
import com.lemon.erp.common.util.Decimals;
import com.lemon.erp.modules.ecom.connector.ConnectorContext;
import com.lemon.erp.modules.ecom.connector.HttpJson;
import com.lemon.erp.modules.ecom.entity.EcomInbound;
import com.lemon.erp.modules.ecom.entity.EcomInboundBox;
import com.lemon.erp.modules.ecom.fba.connector.AmazonReportsClient;
import com.lemon.erp.modules.ecom.fba.inbound.connector.FbaUnits;
import com.lemon.erp.modules.ecom.fba.inbound.connector.FulfillmentInboundClient;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.Address;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.Box;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.BoxInput;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.CreatedPlan;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.ItemInput;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.OperationState;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.PackingGroup;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.PackingOption;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.PlacementOption;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.PlanState;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.PrepDetail;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.Problem;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.Shipment;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.SkuQty;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.TransportOption;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundData.WindowOption;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundRequests.BoxTracking;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundRequests.ConfirmOption;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundRequests.PrepRequest;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundRequests.Selection;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundRequests.Tracking;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundRequests.TransportConfirm;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaPlanDetail.BoxGroup;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaPlanDetail.Sku;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlan;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlanBox;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlanItem;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlanOp;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlanShipment;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlanShipmentItem;
import com.lemon.erp.modules.ecom.fba.inbound.mapper.EcomFbaPlanBoxMapper;
import com.lemon.erp.modules.ecom.fba.inbound.mapper.EcomFbaPlanItemMapper;
import com.lemon.erp.modules.ecom.fba.inbound.mapper.EcomFbaPlanMapper;
import com.lemon.erp.modules.ecom.fba.inbound.mapper.EcomFbaPlanShipmentItemMapper;
import com.lemon.erp.modules.ecom.fba.inbound.mapper.EcomFbaPlanShipmentMapper;
import com.lemon.erp.modules.ecom.fba.inbound.model.FbaOwner;
import com.lemon.erp.modules.ecom.fba.inbound.model.FbaOwnerConstraint;
import com.lemon.erp.modules.ecom.fba.inbound.model.FbaPlanOpStatus;
import com.lemon.erp.modules.ecom.fba.inbound.model.FbaPlanOpType;
import com.lemon.erp.modules.ecom.fba.inbound.model.FbaPlanOptionKind;
import com.lemon.erp.modules.ecom.fba.inbound.model.FbaPlanSource;
import com.lemon.erp.modules.ecom.fba.inbound.model.FbaPlanStatus;
import com.lemon.erp.modules.ecom.fba.inbound.model.FbaPrepCategory;
import com.lemon.erp.modules.ecom.fba.inbound.model.FbaShippingSolution;
import com.lemon.erp.modules.ecom.fba.inbound.service.FbaInboundOpService.Call;
import com.lemon.erp.modules.ecom.fba.service.FbaClaimService;
import com.lemon.erp.modules.ecom.fba.service.FbaSupport;
import com.lemon.erp.modules.ecom.mapper.EcomInboundMapper;
import com.lemon.erp.modules.ecom.model.InboundStatus;
import com.lemon.erp.modules.ecom.service.EcomBundleService;
import com.lemon.erp.modules.ecom.service.EcomInboundService;
import com.lemon.erp.modules.ecom.service.EcomSyncService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * FBA 入库计划与亚马逊的交互（Fulfillment Inbound API v2024-03-20）。每一步都是「生成方案 → 查看 → 确认」，写操作异步执行：
 * 提交后由页面刷新（{@link #refresh}）和定时任务（{@link #pollDue}）查询结果，成功后取回数据并推进计划状态，因此中途关闭页面、重启服务都能继续。
 * <p>
 * 亚马逊可能已受理但本系统没有收到结果（网络中断、长时间没有结果、在卖家后台继续操作）时，用 {@link #reconcile} 按亚马逊的实际状态推进；
 * 有「结果未知」的操作时，提交下一步之前会自动核对一次。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FbaInboundFlowService {

    /** 超过该时间仍没有结果的操作记为结果未知，释放计划 */
    private static final int OP_TIMEOUT_MINUTES = 120;
    private static final int POLL_LIMIT = 100;
    private static final int RECEIPT_DAYS = 180;
    /** 亚马逊计划名称的长度上限 */
    private static final int NAME_MAX = 40;
    private static final String OP_SUCCESS = "SUCCESS";
    private static final String OP_FAILED = "FAILED";
    private static final String OFFERED = "OFFERED";
    private static final String PLAN_ACTIVE = "ACTIVE";
    private static final String PLAN_VOIDED = "VOIDED";
    private static final String WINDOW_BLOCKED = "BLOCKED";
    private static final String P_OPTION = "optionId";
    private static final String P_FEE = "fee";
    private static final String P_CURRENCY = "currency";
    private static final String P_TRACKING = "trackingNo";
    /** 小包裹的运输方式，回传运单号时逐箱填写 */
    private static final Set<String> SMALL_PARCEL = Set.of("GROUND_SMALL_PARCEL", "AIR_SMALL_PARCEL", "AIR_SMALL_PARCEL_EXPRESS");
    private static final Set<FbaPlanStatus> BEFORE_PLACEMENT = EnumSet.of(FbaPlanStatus.CREATED, FbaPlanStatus.PACKING, FbaPlanStatus.PACKED);
    private static final Set<InboundStatus> INBOUND_LOCKED = EnumSet.of(InboundStatus.APPROVING, InboundStatus.SHIPPED, InboundStatus.RECEIVED);

    private final FbaInboundPlanService planService;
    private final FbaInboundOpService opService;
    private final FbaPlanSnapshots snapshots;
    private final FulfillmentInboundClient client;
    private final AmazonReportsClient reportsClient;
    private final EcomSyncService syncService;
    private final FbaSupport support;
    private final FbaClaimService claimService;
    private final FbaShipFromService shipFromService;
    private final EcomInboundService inboundService;
    private final EcomBundleService bundleService;
    private final EcomInboundMapper inboundMapper;
    private final EcomFbaPlanMapper planMapper;
    private final EcomFbaPlanItemMapper itemMapper;
    private final EcomFbaPlanBoxMapper boxMapper;
    private final EcomFbaPlanShipmentMapper shipmentMapper;
    private final EcomFbaPlanShipmentItemMapper shipmentItemMapper;
    private final TransactionTemplate transactionTemplate;

    // ---------------------------------------------------------------- 备货要求与创建计划

    /** 查询各 SKU 的备货要求，并按要求更新草稿的备货、贴标负责方 */
    public void queryPrep(Long id) {
        EcomFbaPlan p = planService.require(id);
        requireStatus(p, FbaPlanOpType.SET_PREP);
        ConnectorContext ctx = context(p);
        List<EcomFbaPlanItem> items = planService.items(id);
        List<PrepDetail> details = fetchPrep(ctx, items);
        transactionTemplate.executeWithoutResult(st -> {
            requireStatus(planService.lock(id), FbaPlanOpType.SET_PREP);
            applyPrep(id, items, details);
        });
    }

    private List<PrepDetail> fetchPrep(ConnectorContext ctx, List<EcomFbaPlanItem> items) {
        List<String> skus = items.stream().map(EcomFbaPlanItem::getSellerSku).toList();
        List<PrepDetail> out = new ArrayList<>();
        for (int i = 0; i < skus.size(); i += FulfillmentInboundClient.PREP_BATCH) {
            out.addAll(client.prepDetails(ctx, skus.subList(i, Math.min(skus.size(), i + FulfillmentInboundClient.PREP_BATCH))));
        }
        return out;
    }

    private void applyPrep(Long planId, List<EcomFbaPlanItem> items, List<PrepDetail> details) {
        snapshots.save(planId, FbaPlanOptionKind.PREP, details);
        Map<String, PrepDetail> bySku = details.stream().collect(Collectors.toMap(PrepDetail::sellerSku, d -> d, (a, b) -> a));
        for (EcomFbaPlanItem i : items) {
            PrepDetail d = bySku.get(i.getSellerSku());
            if (d == null) {
                continue;
            }
            boolean noPrep = FbaPrepCategory.NONE.name().equals(d.category());
            FbaOwner label = owner(d.labelOwnerConstraint(), i.getLabelOwner(), false);
            FbaOwner prep = owner(d.prepOwnerConstraint(), i.getPrepOwner(), noPrep);
            if (d.ownersMustMatch() && prep != label && prep != FbaOwner.NONE && label != FbaOwner.NONE) {
                prep = label;
            }
            if (label != i.getLabelOwner() || prep != i.getPrepOwner()) {
                itemMapper.update(Wrappers.<EcomFbaPlanItem>lambdaUpdate().set(EcomFbaPlanItem::getLabelOwner, label).set(EcomFbaPlanItem::getPrepOwner, prep)
                        .eq(EcomFbaPlanItem::getId, i.getId()));
            }
        }
    }

    /** 按限制取负责方；没有限制时卖家、亚马逊都可以，当前为「不需要」的改为卖家（notNeeded 时保持不需要） */
    private static FbaOwner owner(String constraint, FbaOwner current, boolean notNeeded) {
        FbaOwnerConstraint c = FbaOwnerConstraint.of(constraint);
        if (c != null) {
            return c.owner();
        }
        return notNeeded ? FbaOwner.NONE : current == FbaOwner.NONE ? FbaOwner.SELLER : current;
    }

    /** 设置商品的备货分类（没有分类的新品不能创建入库计划） */
    public void setPrep(Long id, PrepRequest req) {
        EcomFbaPlan p = planService.require(id);
        Set<String> skus = planService.items(id).stream().map(EcomFbaPlanItem::getSellerSku).collect(Collectors.toSet());
        List<PrepDetail> details = req.items().stream().map(i -> {
            if (!skus.contains(i.sellerSku())) {
                throw new BizException("ecom.error.fbaIn.skuNotInPlan", i.sellerSku());
            }
            return new PrepDetail(i.sellerSku(), i.category().name(), i.types().stream().map(Enum::name).toList(), false, null, null);
        }).toList();
        submit(p, FbaPlanOpType.SET_PREP, Map.of(), ctx -> client.setPrepDetails(ctx, details));
    }

    /**
     * 提交草稿：创建亚马逊入库计划。上次提交结果未知时先按计划名称核对，亚马逊已建好（商品一致）就直接采用，避免重复创建
     */
    public void submitPlan(Long id) {
        EcomFbaPlan p = planService.require(id);
        requireStatus(p, FbaPlanOpType.CREATE_PLAN);
        ConnectorContext ctx = context(p);
        String marketplace = ctx.credentials().require("marketplaceId");
        List<EcomFbaPlanItem> items = planService.items(id);
        checkItems(items, marketplace);
        String name = remoteName(p);
        EcomFbaPlanOp last = opService.last(id);
        if (last != null && last.getOpType() == FbaPlanOpType.CREATE_PLAN && last.getStatus() == FbaPlanOpStatus.UNKNOWN) {
            if (adopt(p, ctx, name, items)) {
                return;
            }
            opService.settleUnknown(id, FbaPlanOpStatus.FAILED);
        }
        Address address = FbaShipFromService.snapshot(shipFromService.get(p.getShipFromId()));
        List<ItemInput> inputs = items.stream().map(i -> input(i, i.getQty())).toList();
        opService.submit(id, FbaPlanOpType.CREATE_PLAN, List.of(new Call(null, Map.of(), () -> {
            // 名称、地址、站点在提交前保存：结果未知时按它们核对
            planMapper.update(Wrappers.<EcomFbaPlan>lambdaUpdate().set(EcomFbaPlan::getShipFrom, HttpJson.MAPPER.writeValueAsString(address))
                    .set(EcomFbaPlan::getMarketplaceId, marketplace).set(EcomFbaPlan::getInboundPlanId, null).eq(EcomFbaPlan::getId, id));
            CreatedPlan created = client.createPlan(ctx, name, address, inputs);
            planMapper.update(Wrappers.<EcomFbaPlan>lambdaUpdate().set(EcomFbaPlan::getInboundPlanId, created.inboundPlanId()).eq(EcomFbaPlan::getId, id));
            return created.operationId();
        })));
    }

    private void checkItems(List<EcomFbaPlanItem> items, String marketplace) {
        Set<Long> mapped = bundleService.componentsOf(items.stream().map(EcomFbaPlanItem::getListingId).toList()).keySet();
        for (EcomFbaPlanItem i : items) {
            if (!mapped.contains(i.getListingId())) {
                throw new BizException("ecom.error.catalog.planSkuUnmapped", i.getSellerSku());
            }
            if (FbaUnits.isUs(marketplace) && (i.getPrepOwner() == FbaOwner.AMAZON || i.getLabelOwner() == FbaOwner.AMAZON)) {
                throw new BizException("ecom.error.fbaIn.amazonOwnerNotInUs", i.getSellerSku());
            }
            if (i.getExpiration() != null && !i.getExpiration().isAfter(LocalDate.now())) {
                throw new BizException("ecom.error.fbaIn.expired", i.getSellerSku());
            }
        }
    }

    /** 亚马逊的计划名称：计划号 + 名称，最长 40 个字符；计划号保证唯一，用于核对 */
    private static String remoteName(EcomFbaPlan p) {
        String name = p.getPlanName() == null ? p.getPlanNo() : p.getPlanNo() + " " + p.getPlanName();
        return name.length() <= NAME_MAX ? name : name.substring(0, NAME_MAX).trim();
    }

    private boolean adopt(EcomFbaPlan p, ConnectorContext ctx, String name, List<EcomFbaPlanItem> items) {
        String remoteId = p.getInboundPlanId() != null ? p.getInboundPlanId() : client.findActivePlan(ctx, name);
        if (remoteId == null || !PLAN_ACTIVE.equals(client.plan(ctx, remoteId).status()) || !sameItems(items, client.planItems(ctx, remoteId))) {
            return false;
        }
        transactionTemplate.executeWithoutResult(st -> {
            EcomFbaPlan locked = planService.lock(p.getId());
            requireStatus(locked, FbaPlanOpType.CREATE_PLAN);
            planMapper.update(Wrappers.<EcomFbaPlan>lambdaUpdate().set(EcomFbaPlan::getInboundPlanId, remoteId).eq(EcomFbaPlan::getId, p.getId()));
            opService.settleUnknown(p.getId(), FbaPlanOpStatus.SUCCESS);
            moveTo(p.getId(), FbaPlanStatus.CREATED);
        });
        return true;
    }

    private static boolean sameItems(List<EcomFbaPlanItem> local, List<SkuQty> remote) {
        Map<String, BigDecimal> qty = remote.stream().collect(Collectors.toMap(SkuQty::sellerSku, SkuQty::qty));
        return qty.size() == local.size() && local.stream().allMatch(i -> qty.containsKey(i.getSellerSku()) && qty.get(i.getSellerSku()).compareTo(i.getQty()) == 0);
    }

    private static ItemInput input(EcomFbaPlanItem i, BigDecimal qty) {
        return new ItemInput(i.getSellerSku(), qty.intValueExact(), i.getPrepOwner().name(), i.getLabelOwner().name(), i.getExpiration(), i.getLotCode());
    }

    // ---------------------------------------------------------------- 装箱

    public void generatePacking(Long id) {
        EcomFbaPlan p = planService.require(id);
        submit(p, FbaPlanOpType.GENERATE_PACKING, Map.of(), ctx -> client.generatePackingOptions(ctx, p.getInboundPlanId()));
    }

    public void confirmPacking(Long id, ConfirmOption req) {
        EcomFbaPlan p = planService.require(id);
        PackingOption o = snapshots.packing(id).stream().filter(x -> x.id().equals(req.optionId())).findFirst().orElseThrow(FbaInboundFlowService::optionGone);
        checkOffer(o.status(), o.expiration());
        checkAmount(o.feeTotal(), req.amount(), o.currency());
        submit(p, FbaPlanOpType.CONFIRM_PACKING, Map.of(P_OPTION, o.id()), ctx -> client.confirmPackingOption(ctx, p.getInboundPlanId(), o.id()));
    }

    /** 提交装箱信息：各装箱组（分仓后为各货件）的商品必须全部装完，每箱都要有尺寸和重量 */
    public void submitPacking(Long id) {
        EcomFbaPlan p = planService.require(id);
        requireStatus(p, FbaPlanOpType.SET_PACKING);
        List<BoxGroup> groups = planService.groups(p);
        if (groups.isEmpty()) {
            throw new BizException("ecom.error.fbaIn.groupNotFound");
        }
        Map<String, EcomFbaPlanItem> items = planService.items(id).stream().collect(Collectors.toMap(EcomFbaPlanItem::getSellerSku, i -> i));
        Map<String, List<BoxInput>> input = new LinkedHashMap<>();
        for (BoxGroup g : groups) {
            for (Sku s : g.skus()) {
                if (s.boxedQty().compareTo(s.qty()) != 0) {
                    throw new BizException("ecom.error.fbaIn.boxQtyMismatch", s.sellerSku(), text(s.boxedQty()), text(s.qty()));
                }
            }
            List<BoxInput> boxes = new ArrayList<>();
            for (EcomFbaPlanBox b : g.boxes()) {
                if (!positive(b.getLength()) || !positive(b.getWidth()) || !positive(b.getHeight()) || !positive(b.getWeight())) {
                    throw new BizException("ecom.error.fbaIn.boxSizeMissing", b.getBoxNo());
                }
                boxes.add(new BoxInput(b.getLength(), b.getWidth(), b.getHeight(), b.getWeight(), b.getItems().stream().map(i -> {
                    EcomFbaPlanItem item = items.get(i.getSellerSku());
                    if (item == null) {
                        throw new BizException("ecom.error.fbaIn.skuNotInPlan", i.getSellerSku());
                    }
                    return input(item, i.getQty());
                }).toList()));
            }
            input.put(g.groupId(), boxes);
        }
        boolean byShipment = p.getStatus() == FbaPlanStatus.PLACED;
        submit(p, FbaPlanOpType.SET_PACKING, Map.of(), ctx -> client.setPackingInformation(ctx, p.getInboundPlanId(), byShipment, input));
    }

    // ---------------------------------------------------------------- 分仓

    /** 生成分仓方案：已装箱，或「已建计划」时跳过装箱（分仓后再按货件装箱） */
    public void generatePlacement(Long id) {
        EcomFbaPlan p = planService.require(id);
        requireStatus(p, FbaPlanOpType.GENERATE_PLACEMENT);
        requirePacked(p);
        submit(p, FbaPlanOpType.GENERATE_PLACEMENT, Map.of(), ctx -> client.generatePlacementOptions(ctx, p.getInboundPlanId()));
    }

    /** 确认分仓：不可撤销，入库配置费按方案收取；amount 必须与方案的费用一致 */
    public void confirmPlacement(Long id, ConfirmOption req) {
        EcomFbaPlan p = planService.require(id);
        requireStatus(p, FbaPlanOpType.CONFIRM_PLACEMENT);
        requirePacked(p);
        PlacementOption o = snapshots.placement(id).stream().filter(x -> x.id().equals(req.optionId())).findFirst().orElseThrow(FbaInboundFlowService::optionGone);
        checkOffer(o.status(), o.expiration());
        checkAmount(o.feeTotal(), req.amount(), o.currency());
        submit(p, FbaPlanOpType.CONFIRM_PLACEMENT, feeParams(o), ctx -> client.confirmPlacementOption(ctx, p.getInboundPlanId(), o.id()));
    }

    private static Map<String, String> feeParams(PlacementOption o) {
        Map<String, String> params = new HashMap<>();
        params.put(P_OPTION, o.id());
        params.put(P_FEE, o.feeTotal().toPlainString());
        params.put(P_CURRENCY, o.currency());
        return params;
    }

    private static void requirePacked(EcomFbaPlan p) {
        if (p.getStatus() != FbaPlanStatus.CREATED && !p.packedDone()) {
            throw new BizException("ecom.error.fbaIn.packingNotSubmitted", p.getPlanNo());
        }
    }

    // ---------------------------------------------------------------- 运输

    public void generateTransport(Long id, LocalDate readyDate) {
        EcomFbaPlan p = planService.require(id);
        requireStatus(p, FbaPlanOpType.GENERATE_TRANSPORT);
        requirePacked(p);
        if (readyDate.isBefore(LocalDate.now())) {
            throw new BizException("ecom.error.fbaIn.readyDatePast");
        }
        // 接口要求晚于当前时间、精确到分钟：取当天 9 点，当天已过时取 2 小时后
        LocalDateTime earliest = LocalDateTime.now().plusHours(2).truncatedTo(ChronoUnit.HOURS);
        LocalDateTime start = readyDate.atTime(9, 0).isBefore(earliest) ? earliest : readyDate.atTime(9, 0);
        List<String> shipments = planService.shipments(id).stream().map(EcomFbaPlanShipment::getShipmentId).toList();
        Address contact = contact(p);
        submit(p, FbaPlanOpType.GENERATE_TRANSPORT, Map.of("readyDate", readyDate.toString()),
                ctx -> client.generateTransportationOptions(ctx, p.getInboundPlanId(), p.getPlacementOptionId(), shipments, start, contact));
    }

    /** 查询送仓时间窗：每个货件一个异步操作 */
    public void generateWindows(Long id, List<String> shipmentIds) {
        EcomFbaPlan p = planService.require(id);
        List<EcomFbaPlanShipment> shipments = planService.shipments(id).stream()
                .filter(s -> shipmentIds == null || shipmentIds.isEmpty() || shipmentIds.contains(s.getShipmentId())).toList();
        if (shipments.isEmpty()) {
            throw new BizException("ecom.error.fbaIn.shipmentNotFound");
        }
        submitAll(p, FbaPlanOpType.GENERATE_WINDOW, ctx -> shipments.stream().map(s -> new Call(s.getShipmentId(), Map.of(),
                () -> client.generateDeliveryWindowOptions(ctx, p.getInboundPlanId(), s.getShipmentId()))).toList());
    }

    public void confirmWindows(Long id, List<Selection> selections) {
        EcomFbaPlan p = planService.require(id);
        Map<String, List<WindowOption>> windows = snapshots.windows(id);
        for (Selection s : selections) {
            WindowOption w = windows.getOrDefault(s.shipmentId(), List.of()).stream().filter(x -> x.id().equals(s.optionId())).findFirst()
                    .orElseThrow(FbaInboundFlowService::optionGone);
            checkOffer(WINDOW_BLOCKED.equals(w.availability()) ? WINDOW_BLOCKED : OFFERED, w.validUntil());
        }
        submitAll(p, FbaPlanOpType.CONFIRM_WINDOW, ctx -> selections.stream().map(s -> new Call(s.shipmentId(), Map.of(P_OPTION, s.optionId()),
                () -> client.confirmDeliveryWindow(ctx, p.getInboundPlanId(), s.shipmentId(), s.optionId()))).toList());
    }

    /**
     * 确认运输：一次确认全部货件的运输方案，不可更改，亚马逊合作承运商按报价收取运费；amount 必须与所选方案的运费合计一致，
     * 要求送仓时间窗的方案必须先确认时间窗
     */
    public void confirmTransport(Long id, TransportConfirm req) {
        EcomFbaPlan p = planService.require(id);
        requireStatus(p, FbaPlanOpType.CONFIRM_TRANSPORT);
        requirePacked(p);
        Map<String, TransportOption> options = snapshots.transport(id).stream().collect(Collectors.toMap(TransportOption::id, o -> o, (a, b) -> a));
        Map<String, String> selected = req.selections().stream().collect(Collectors.toMap(Selection::shipmentId, Selection::optionId, (a, b) -> b, LinkedHashMap::new));
        List<EcomFbaPlanShipment> shipments = planService.shipments(id);
        if (selected.size() != shipments.size()) {
            throw new BizException("ecom.error.fbaIn.transportNotAllSelected");
        }
        BigDecimal total = BigDecimal.ZERO;
        String currency = null;
        for (EcomFbaPlanShipment s : shipments) {
            String optionId = selected.get(s.getShipmentId());
            TransportOption o = optionId == null ? null : options.get(optionId);
            if (o == null || !s.getShipmentId().equals(o.shipmentId())) {
                throw optionGone();
            }
            checkOffer(OFFERED, o.quoteExpiration());
            if (o.windowRequired() && s.getWindowOptionId() == null) {
                throw new BizException("ecom.error.fbaIn.windowRequired", s.getShipmentName() == null ? s.getShipmentId() : s.getShipmentName());
            }
            total = total.add(Decimals.nz(o.quoteAmount()));
            currency = currency == null ? o.quoteCurrency() : currency;
        }
        checkAmount(total, req.amount(), currency);
        Address contact = contact(p);
        submit(p, FbaPlanOpType.CONFIRM_TRANSPORT, selected, ctx -> client.confirmTransportationOptions(ctx, p.getInboundPlanId(), selected, contact));
    }

    // ---------------------------------------------------------------- 运单号、取消

    /** 回传运单号：只用于自选承运商的货件 */
    public void updateTracking(Long id, Tracking req) {
        EcomFbaPlan p = planService.require(id);
        EcomFbaPlanShipment s = shipment(id, req.shipmentId());
        if (!FbaShippingSolution.USE_YOUR_OWN_CARRIER.is(s.getShippingSolution())) {
            throw new BizException("ecom.error.fbaIn.trackingPartnered");
        }
        String common = blankToNull(req.trackingNo());
        if (!smallParcel(s.getShippingMode())) {
            if (common == null) {
                throw new BizException("ecom.error.fbaIn.trackingRequired");
            }
            submitAll(p, FbaPlanOpType.UPDATE_TRACKING, ctx -> List.of(new Call(s.getShipmentId(), Map.of(P_TRACKING, common),
                    () -> client.updateLtlTracking(ctx, p.getInboundPlanId(), s.getShipmentId(), common, blankToNull(req.billOfLading())))));
            return;
        }
        Map<Integer, String> byBox = req.boxes() == null ? Map.of()
                : req.boxes().stream().filter(b -> blankToNull(b.trackingNo()) != null).collect(Collectors.toMap(BoxTracking::boxNo, b -> b.trackingNo().trim(), (a, b) -> b));
        Map<String, String> tracking = new LinkedHashMap<>();
        for (EcomFbaPlanBox b : boxesOf(id, s.getShipmentId())) {
            String no = byBox.getOrDefault(b.getBoxNo(), common);
            if (no == null) {
                throw new BizException("ecom.error.fbaIn.boxTrackingRequired", b.getBoxNo());
            }
            if (b.getAmazonBoxId() == null) {
                throw new BizException("ecom.error.fbaIn.boxIdMissing", b.getBoxNo());
            }
            tracking.put(b.getAmazonBoxId(), no);
        }
        if (tracking.isEmpty()) {
            throw new BizException("ecom.error.fbaIn.boxIdMissing", 1);
        }
        submitAll(p, FbaPlanOpType.UPDATE_TRACKING, ctx -> List.of(new Call(s.getShipmentId(), tracking,
                () -> client.updateSpdTracking(ctx, p.getInboundPlanId(), s.getShipmentId(), tracking))));
    }

    /** 取消计划：草稿直接取消；已提交的调用接口，有货件已发运时不能取消 */
    public void cancel(Long id) {
        EcomFbaPlan p = planService.require(id);
        if (p.getStatus() == FbaPlanStatus.DRAFT) {
            transactionTemplate.executeWithoutResult(st -> {
                EcomFbaPlan locked = planService.lock(id);
                if (locked.getStatus() != FbaPlanStatus.DRAFT || locked.getRunningBatch() != null) {
                    throw new BizException("ecom.error.fbaIn.opRunning", locked.getPlanNo());
                }
                moveTo(id, FbaPlanStatus.CANCELLED);
            });
            return;
        }
        for (EcomFbaPlanShipment s : planService.shipments(id)) {
            if (s.getInboundStatus() != null && INBOUND_LOCKED.contains(s.getInboundStatus())) {
                throw new BizException("ecom.error.fbaIn.inboundShipped", s.getInboundNo());
            }
        }
        submit(p, FbaPlanOpType.CANCEL_PLAN, Map.of(), ctx -> client.cancelPlan(ctx, p.getInboundPlanId()));
    }

    // ---------------------------------------------------------------- 提交

    private void submit(EcomFbaPlan p, FbaPlanOpType type, Map<String, String> params, Function<ConnectorContext, String> remote) {
        submitAll(p, type, ctx -> List.of(new Call(null, params, () -> remote.apply(ctx))));
    }

    /** 提交前检查状态与授权；上一次操作结果未知时先按亚马逊的状态核对，状态有变化时提示重新确认 */
    private void submitAll(EcomFbaPlan p, FbaPlanOpType type, Function<ConnectorContext, List<Call>> calls) {
        requireStatus(p, type);
        ConnectorContext ctx = context(p);
        EcomFbaPlanOp last = opService.last(p.getId());
        if (last != null && last.getStatus() == FbaPlanOpStatus.UNKNOWN && p.getStatus() != FbaPlanStatus.DRAFT) {
            boolean changed = reconcile(p, ctx);
            opService.settleUnknown(p.getId(), changed ? FbaPlanOpStatus.SUCCESS : FbaPlanOpStatus.FAILED);
            if (changed) {
                throw new BizException("ecom.error.fbaIn.reconciled", p.getPlanNo());
            }
        }
        opService.submit(p.getId(), type, calls.apply(ctx));
    }

    private static void requireStatus(EcomFbaPlan p, FbaPlanOpType type) {
        if (p.getRunningBatch() != null) {
            throw new BizException("ecom.error.fbaIn.opRunning", p.getPlanNo());
        }
        if (!type.allowedFrom(p.getStatus())) {
            throw new BizException("ecom.error.fbaIn.statusNotAllow", p.getPlanNo());
        }
    }

    private ConnectorContext context(EcomFbaPlan p) {
        return syncService.requireContext(support.amazonStore(p.getStoreId()));
    }

    // ---------------------------------------------------------------- 查询结果

    /** 查询进行中的操作（页面定时刷新）；没有进行中的操作时不调用接口 */
    public void refresh(Long id) {
        planService.require(id);
        poll(id);
    }

    /** 定时任务：查询到期的操作，返回处理的计划数；单个计划失败不影响其他 */
    public int pollDue() {
        List<Long> ids = planMapper.selectPollDue(LocalDateTime.now(), POLL_LIMIT);
        for (Long id : ids) {
            try {
                poll(id);
            } catch (RuntimeException e) {
                log.warn("poll fba inbound plan {} failed: {}", id, e.getMessage());
            }
        }
        return ids.size();
    }

    private void poll(Long planId) {
        List<EcomFbaPlanOp> ops = opService.open(planId);
        if (ops.isEmpty()) {
            return;
        }
        EcomFbaPlan p = planMapper.selectById(planId);
        ConnectorContext ctx = null;
        for (EcomFbaPlanOp op : ops) {
            if (op.getStatus() == FbaPlanOpStatus.SUBMITTING) {
                // 正在调用接口；超过提交时限仍没有返回，说明提交过程中断
                if (op.getNextPollTime() != null && op.getNextPollTime().isBefore(LocalDateTime.now())) {
                    unknown(op, "ecom.text.fbaIn.submitInterrupted");
                }
                continue;
            }
            try {
                ctx = ctx == null ? context(p) : ctx;
                OperationState state = client.operation(ctx, op.getOperationId());
                if (OP_FAILED.equals(state.status())) {
                    opService.finish(op, FbaPlanOpStatus.FAILED, state.problems(), op.getOpType() == FbaPlanOpType.CREATE_PLAN ? () -> planMapper.update(
                            Wrappers.<EcomFbaPlan>lambdaUpdate().set(EcomFbaPlan::getInboundPlanId, null).eq(EcomFbaPlan::getId, planId)) : null);
                } else if (OP_SUCCESS.equals(state.status())) {
                    opService.finish(op, FbaPlanOpStatus.SUCCESS, state.problems(), effect(p, ctx, op));
                } else {
                    waitOrTimeout(op, null);
                }
            } catch (RuntimeException e) {
                log.warn("query operation {} of fba inbound plan {} failed: {}", op.getOperationId(), planId, e.getMessage());
                waitOrTimeout(op, e.getMessage());
            }
        }
    }

    private void waitOrTimeout(EcomFbaPlanOp op, String problem) {
        if (op.getCreateTime().plusMinutes(OP_TIMEOUT_MINUTES).isBefore(LocalDateTime.now())) {
            unknown(op, "ecom.text.fbaIn.opTimeout");
        } else {
            opService.postpone(op, problem);
        }
    }

    private void unknown(EcomFbaPlanOp op, String messageKey) {
        opService.finish(op, FbaPlanOpStatus.UNKNOWN, List.of(new Problem(null, Messages.get(Messages.DEFAULT_LOCALE, messageKey), null, null)), null);
    }

    /** 操作成功后先从亚马逊取回需要的数据（不在事务中），返回在事务中执行的更新 */
    private Runnable effect(EcomFbaPlan p, ConnectorContext ctx, EcomFbaPlanOp op) {
        Long id = p.getId();
        String remoteId = p.getInboundPlanId();
        Map<String, String> params = params(op);
        return switch (op.getOpType()) {
            case SET_PREP -> {
                List<EcomFbaPlanItem> items = planService.items(id);
                List<PrepDetail> details = fetchPrep(ctx, items);
                yield () -> applyPrep(id, items, details);
            }
            case CREATE_PLAN -> () -> moveTo(id, FbaPlanStatus.CREATED);
            case GENERATE_PACKING -> {
                List<PackingOption> options = client.packingOptions(ctx, remoteId);
                yield () -> snapshots.save(id, FbaPlanOptionKind.PACKING, options);
            }
            case CONFIRM_PACKING -> packingConfirmed(p, params.get(P_OPTION), snapshots.packing(id));
            case SET_PACKING -> () -> {
                snapshots.remove(id, FbaPlanOptionKind.PLACEMENT, FbaPlanOptionKind.TRANSPORT, FbaPlanOptionKind.WINDOW);
                planMapper.update(Wrappers.<EcomFbaPlan>lambdaUpdate().set(EcomFbaPlan::getPacked, 1)
                        .set(p.getStatus() == FbaPlanStatus.PACKING, EcomFbaPlan::getStatus, FbaPlanStatus.PACKED).eq(EcomFbaPlan::getId, id));
            };
            case GENERATE_PLACEMENT -> {
                List<PlacementOption> options = client.placementOptions(ctx, remoteId);
                yield () -> snapshots.save(id, FbaPlanOptionKind.PLACEMENT, options);
            }
            case CONFIRM_PLACEMENT -> {
                List<String> shipmentIds = client.plan(ctx, remoteId).shipmentIds();
                if (shipmentIds.isEmpty()) {
                    shipmentIds = snapshots.placement(id).stream().filter(o -> o.id().equals(params.get(P_OPTION))).flatMap(o -> o.shipments().stream())
                            .map(Shipment::shipmentId).toList();
                }
                yield placementConfirmed(p, ctx, params, shipmentIds, p.packedDone());
            }
            case GENERATE_TRANSPORT -> {
                List<TransportOption> options = client.transportationOptions(ctx, remoteId, p.getPlacementOptionId());
                yield () -> {
                    snapshots.save(id, FbaPlanOptionKind.TRANSPORT, options);
                    planMapper.update(Wrappers.<EcomFbaPlan>lambdaUpdate().set(EcomFbaPlan::getReadyDate, LocalDate.parse(params.get("readyDate")))
                            .eq(EcomFbaPlan::getId, id));
                };
            }
            case GENERATE_WINDOW -> {
                List<WindowOption> options = client.deliveryWindowOptions(ctx, remoteId, op.getShipmentId());
                yield () -> snapshots.save(id, FbaPlanOptionKind.WINDOW, op.getShipmentId(), options);
            }
            case CONFIRM_WINDOW -> () -> {
                WindowOption w = snapshots.windows(id).getOrDefault(op.getShipmentId(), List.of()).stream()
                        .filter(x -> x.id().equals(params.get(P_OPTION))).findFirst().orElse(null);
                shipmentMapper.update(Wrappers.<EcomFbaPlanShipment>lambdaUpdate().set(EcomFbaPlanShipment::getWindowOptionId, params.get(P_OPTION))
                        .set(EcomFbaPlanShipment::getWindowStart, w == null ? null : w.start()).set(EcomFbaPlanShipment::getWindowEnd, w == null ? null : w.end())
                        .eq(EcomFbaPlanShipment::getPlanId, id).eq(EcomFbaPlanShipment::getShipmentId, op.getShipmentId()));
            };
            case CONFIRM_TRANSPORT -> transportConfirmed(p, ctx, params);
            case UPDATE_TRACKING -> () -> trackingUpdated(id, op.getShipmentId(), params);
            case CANCEL_PLAN -> () -> cancelled(id);
        };
    }

    private static Map<String, String> params(EcomFbaPlanOp op) {
        Map<String, String> out = new LinkedHashMap<>();
        if (op.getParams() != null) {
            HttpJson.MAPPER.readTree(op.getParams()).properties().forEach(e -> out.put(e.getKey(), e.getValue().isNull() ? null : e.getValue().asString()));
        }
        return out;
    }

    // ---------------------------------------------------------------- 推进计划

    private void moveTo(Long id, FbaPlanStatus status) {
        planMapper.update(Wrappers.<EcomFbaPlan>lambdaUpdate().set(EcomFbaPlan::getStatus, status).eq(EcomFbaPlan::getId, id));
    }

    /** 装箱方案已确认：来源头程货件已有装箱时带入（每箱的商品都在同一装箱组中） */
    private Runnable packingConfirmed(EcomFbaPlan p, String optionId, List<PackingOption> options) {
        PackingOption option = options.stream().filter(o -> o.id().equals(optionId)).findFirst().orElse(null);
        List<EcomInboundBox> source = sourceBoxes(p);
        return () -> {
            snapshots.save(p.getId(), FbaPlanOptionKind.PACKING, options);
            planMapper.update(Wrappers.<EcomFbaPlan>lambdaUpdate().set(EcomFbaPlan::getStatus, FbaPlanStatus.PACKING)
                    .set(EcomFbaPlan::getPackingOptionId, optionId).set(EcomFbaPlan::getPacked, 0).eq(EcomFbaPlan::getId, p.getId()));
            planService.clearBoxes(p.getId(), null);
            if (option != null && !source.isEmpty()) {
                option.groups().forEach(g -> prefill(p.getId(), g, source));
            }
        };
    }

    private List<EcomInboundBox> sourceBoxes(EcomFbaPlan p) {
        if (p.getSourceType() != FbaPlanSource.INBOUND || inboundMapper.selectById(p.getSourceId()) == null) {
            return List.of();
        }
        return inboundService.detail(p.getSourceId()).getBoxes();
    }

    private void prefill(Long planId, PackingGroup g, List<EcomInboundBox> source) {
        Map<String, BigDecimal> left = g.items().stream().collect(Collectors.toMap(SkuQty::sellerSku, SkuQty::qty));
        List<EcomFbaPlanBox> boxes = new ArrayList<>();
        for (EcomInboundBox b : source) {
            if (b.getItems().isEmpty() || !b.getItems().stream().allMatch(i -> left.getOrDefault(i.getSellerSku(), BigDecimal.ZERO).compareTo(i.getQty()) >= 0
                    && i.getQty().stripTrailingZeros().scale() <= 0)) {
                continue;
            }
            Map<String, BigDecimal> content = new LinkedHashMap<>();
            b.getItems().forEach(i -> {
                content.merge(i.getSellerSku(), i.getQty(), BigDecimal::add);
                left.merge(i.getSellerSku(), i.getQty().negate(), BigDecimal::add);
            });
            boxes.add(FbaInboundPlanService.box(b.getLength(), b.getWidth(), b.getHeight(), b.getWeight(), null, content));
        }
        planService.replaceBoxes(planId, g.groupId(), boxes);
    }

    /** 分仓已确认：保存各亚马逊货件（目的仓、商品），装箱按货件重新归组 */
    private Runnable placementConfirmed(EcomFbaPlan p, ConnectorContext ctx, Map<String, String> params, List<String> shipmentIds, boolean packed) {
        Long id = p.getId();
        List<Shipment> shipments = shipmentIds.stream().map(s -> client.shipment(ctx, p.getInboundPlanId(), s, true)).toList();
        if (shipments.isEmpty()) {
            throw new BizException("ecom.error.fbaIn.shipmentNotFound");
        }
        Map<String, List<Box>> boxes = new LinkedHashMap<>();
        if (packed) {
            shipments.forEach(s -> boxes.put(s.shipmentId(), client.shipmentBoxes(ctx, p.getInboundPlanId(), s.shipmentId())));
        }
        String fee = params.get(P_FEE);
        return () -> {
            planService.clearShipments(id);
            for (Shipment s : shipments) {
                EcomFbaPlanShipment e = new EcomFbaPlanShipment();
                e.setPlanId(id);
                e.setShipmentId(s.shipmentId());
                e.setConfirmationId(s.confirmationId());
                e.setShipmentName(s.name());
                e.setDestWarehouse(s.warehouse());
                e.setDestAddress(s.address());
                e.setAmazonStatus(s.status());
                e.setTotalQty(sum(s.items()));
                shipmentMapper.insert(e);
                saveShipmentItems(id, s);
            }
            planService.clearBoxes(id, null);
            boxes.forEach((shipmentId, list) -> planService.replaceBoxes(id, shipmentId, toBoxes(list)));
            snapshots.remove(id, FbaPlanOptionKind.TRANSPORT, FbaPlanOptionKind.WINDOW);
            planMapper.update(Wrappers.<EcomFbaPlan>lambdaUpdate().set(EcomFbaPlan::getStatus, FbaPlanStatus.PLACED)
                    .set(EcomFbaPlan::getPlacementOptionId, params.get(P_OPTION)).set(EcomFbaPlan::getPacked, packed ? 1 : 0)
                    .set(fee != null, EcomFbaPlan::getPlacementFee, fee == null ? null : new BigDecimal(fee))
                    .set(EcomFbaPlan::getPlacementCurrency, params.get(P_CURRENCY)).eq(EcomFbaPlan::getId, id));
        };
    }

    private void saveShipmentItems(Long planId, Shipment s) {
        shipmentItemMapper.delete(Wrappers.<EcomFbaPlanShipmentItem>lambdaQuery().eq(EcomFbaPlanShipmentItem::getPlanId, planId)
                .eq(EcomFbaPlanShipmentItem::getShipmentId, s.shipmentId()));
        List<EcomFbaPlanShipmentItem> items = s.items().stream().map(i -> {
            EcomFbaPlanShipmentItem e = new EcomFbaPlanShipmentItem();
            e.setPlanId(planId);
            e.setShipmentId(s.shipmentId());
            e.setSellerSku(i.sellerSku());
            e.setFnsku(i.fnsku());
            e.setQty(i.qty());
            return e;
        }).toList();
        if (!items.isEmpty()) {
            shipmentItemMapper.insertBatch(items);
        }
    }

    /** 亚马逊返回的箱子展开为一箱一行（相同箱子合并返回时只有第一箱有亚马逊箱号） */
    private static List<EcomFbaPlanBox> toBoxes(List<Box> boxes) {
        List<EcomFbaPlanBox> out = new ArrayList<>();
        for (Box b : boxes) {
            Map<String, BigDecimal> content = b.items().stream().collect(Collectors.toMap(SkuQty::sellerSku, SkuQty::qty, BigDecimal::add, LinkedHashMap::new));
            for (int i = 0; i < b.count(); i++) {
                out.add(FbaInboundPlanService.box(b.length(), b.width(), b.height(), b.weight(), i == 0 ? b.boxId() : null, content));
            }
        }
        return out;
    }

    private static BigDecimal sum(List<SkuQty> items) {
        return Decimals.qty(items.stream().map(SkuQty::qty).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    /** 运输已确认：保存运输方案、FBA 货件号和亚马逊箱号 */
    private Runnable transportConfirmed(EcomFbaPlan p, ConnectorContext ctx, Map<String, String> selections) {
        Long id = p.getId();
        Map<String, TransportOption> options = snapshots.transport(id).stream().collect(Collectors.toMap(TransportOption::id, o -> o, (a, b) -> a));
        List<Shipment> shipments = new ArrayList<>();
        Map<String, List<Box>> boxes = new LinkedHashMap<>();
        for (String shipmentId : selections.keySet()) {
            shipments.add(client.shipment(ctx, p.getInboundPlanId(), shipmentId, true));
            boxes.put(shipmentId, client.shipmentBoxes(ctx, p.getInboundPlanId(), shipmentId));
        }
        BigDecimal fee = BigDecimal.ZERO;
        String currency = null;
        for (String optionId : selections.values()) {
            TransportOption o = options.get(optionId);
            if (o != null && o.quoteAmount() != null) {
                fee = fee.add(o.quoteAmount());
                currency = o.quoteCurrency();
            }
        }
        BigDecimal total = fee;
        String code = currency;
        return () -> {
            for (Shipment s : shipments) {
                TransportOption o = options.get(selections.get(s.shipmentId()));
                shipmentMapper.update(Wrappers.<EcomFbaPlanShipment>lambdaUpdate().set(EcomFbaPlanShipment::getTransportOptionId, selections.get(s.shipmentId()))
                        .set(EcomFbaPlanShipment::getConfirmationId, s.confirmationId()).set(EcomFbaPlanShipment::getAmazonStatus, s.status())
                        .set(s.warehouse() != null, EcomFbaPlanShipment::getDestWarehouse, s.warehouse())
                        .set(EcomFbaPlanShipment::getShippingMode, o == null ? null : o.shippingMode())
                        .set(EcomFbaPlanShipment::getShippingSolution, o == null ? null : o.shippingSolution())
                        .set(EcomFbaPlanShipment::getCarrierName, o == null ? null : o.carrierName())
                        .set(EcomFbaPlanShipment::getCarrierCode, o == null ? null : o.carrierCode())
                        .set(EcomFbaPlanShipment::getQuoteAmount, o == null ? null : o.quoteAmount())
                        .set(EcomFbaPlanShipment::getQuoteCurrency, o == null ? null : o.quoteCurrency())
                        .set(EcomFbaPlanShipment::getVoidableUntil, o == null ? null : o.voidableUntil())
                        .eq(EcomFbaPlanShipment::getPlanId, id).eq(EcomFbaPlanShipment::getShipmentId, s.shipmentId()));
                List<Box> list = boxes.get(s.shipmentId());
                if (!list.isEmpty()) {
                    planService.replaceBoxes(id, s.shipmentId(), toBoxes(list));
                }
            }
            planMapper.update(Wrappers.<EcomFbaPlan>lambdaUpdate().set(EcomFbaPlan::getStatus, FbaPlanStatus.TRANSPORTED)
                    .set(EcomFbaPlan::getTransportFee, total).set(EcomFbaPlan::getTransportCurrency, code).eq(EcomFbaPlan::getId, id));
        };
    }

    /** 运单号已回传：记到箱子、货件上，头程货件没有运单号时一并带入 */
    private void trackingUpdated(Long planId, String shipmentId, Map<String, String> params) {
        String first = params.values().iterator().next();
        if (!params.containsKey(P_TRACKING)) {
            params.forEach((boxId, no) -> boxMapper.update(Wrappers.<EcomFbaPlanBox>lambdaUpdate().set(EcomFbaPlanBox::getTrackingNo, no)
                    .eq(EcomFbaPlanBox::getPlanId, planId).eq(EcomFbaPlanBox::getGroupId, shipmentId).eq(EcomFbaPlanBox::getAmazonBoxId, boxId)));
        }
        EcomFbaPlanShipment s = shipment(planId, shipmentId);
        shipmentMapper.update(Wrappers.<EcomFbaPlanShipment>lambdaUpdate().set(EcomFbaPlanShipment::getTrackingNo, first).eq(EcomFbaPlanShipment::getId, s.getId()));
        if (s.linked() && blankToNull(s.getInboundTrackingNo()) == null) {
            inboundMapper.update(Wrappers.<EcomInbound>lambdaUpdate().set(EcomInbound::getTrackingNo, first).eq(EcomInbound::getId, s.getInboundId()));
        }
    }

    /** 已取消：头程货件草稿保留，去掉 FBA 货件号（可以重新建入库计划） */
    private void cancelled(Long id) {
        for (EcomFbaPlanShipment s : planService.shipments(id)) {
            if (s.getInboundId() != null) {
                inboundMapper.update(Wrappers.<EcomInbound>lambdaUpdate().set(EcomInbound::getShipmentId, null).eq(EcomInbound::getId, s.getInboundId())
                        .eq(EcomInbound::getStatus, InboundStatus.DRAFT));
            }
        }
        shipmentMapper.update(Wrappers.<EcomFbaPlanShipment>lambdaUpdate().set(EcomFbaPlanShipment::getInboundId, null).eq(EcomFbaPlanShipment::getPlanId, id));
        moveTo(id, FbaPlanStatus.CANCELLED);
    }

    // ---------------------------------------------------------------- 按亚马逊的状态核对

    /** 与亚马逊核对：计划在卖家后台继续操作过、或有结果未知的操作时，按亚马逊的实际状态推进；返回是否有变化 */
    public boolean reconcile(Long id) {
        EcomFbaPlan p = planService.require(id);
        if (p.getRunningBatch() != null) {
            throw new BizException("ecom.error.fbaIn.opRunning", p.getPlanNo());
        }
        if (p.getStatus() == FbaPlanStatus.DRAFT || p.getStatus() == FbaPlanStatus.CANCELLED) {
            throw new BizException("ecom.error.fbaIn.statusNotAllow", p.getPlanNo());
        }
        ConnectorContext ctx = context(p);
        boolean changed = reconcile(p, ctx);
        if (!changed) {
            refreshShipments(p, ctx);
        }
        opService.settleUnknown(id, changed ? FbaPlanOpStatus.SUCCESS : FbaPlanOpStatus.FAILED);
        return changed;
    }

    private boolean reconcile(EcomFbaPlan p, ConnectorContext ctx) {
        PlanState remote = client.plan(ctx, p.getInboundPlanId());
        if (PLAN_VOIDED.equals(remote.status())) {
            return advance(p, () -> cancelled(p.getId()));
        }
        boolean changed = false;
        EcomFbaPlan current = p;
        if (BEFORE_PLACEMENT.contains(p.getStatus()) && remote.acceptedPlacement() != null) {
            Map<String, String> params = snapshots.placement(p.getId()).stream().filter(o -> o.id().equals(remote.acceptedPlacement())).findFirst()
                    .map(FbaInboundFlowService::feeParams).orElseGet(() -> client.placementOptions(ctx, p.getInboundPlanId()).stream()
                            .filter(o -> o.id().equals(remote.acceptedPlacement())).findFirst().map(FbaInboundFlowService::feeParams)
                            .orElseGet(() -> Map.of(P_OPTION, remote.acceptedPlacement())));
            changed = advance(p, placementConfirmed(p, ctx, params, remote.shipmentIds(), client.hasBoxes(ctx, p.getInboundPlanId())));
            current = planMapper.selectById(p.getId());
        } else if (p.getStatus() == FbaPlanStatus.CREATED && remote.acceptedPacking() != null) {
            return advance(p, packingConfirmed(p, remote.acceptedPacking(), client.packingOptions(ctx, p.getInboundPlanId())));
        } else if (p.getStatus() == FbaPlanStatus.PACKING && client.hasBoxes(ctx, p.getInboundPlanId())) {
            return advance(p, () -> planMapper.update(Wrappers.<EcomFbaPlan>lambdaUpdate().set(EcomFbaPlan::getPacked, 1)
                    .set(EcomFbaPlan::getStatus, FbaPlanStatus.PACKED).eq(EcomFbaPlan::getId, p.getId())));
        }
        if (current.getStatus() == FbaPlanStatus.PLACED) {
            Map<String, String> selected = new LinkedHashMap<>();
            List<EcomFbaPlanShipment> shipments = planService.shipments(p.getId());
            for (EcomFbaPlanShipment s : shipments) {
                Shipment r = client.shipment(ctx, p.getInboundPlanId(), s.getShipmentId(), false);
                if (r.transportOptionId() != null && r.confirmationId() != null) {
                    selected.put(s.getShipmentId(), r.transportOptionId());
                }
            }
            if (!shipments.isEmpty() && selected.size() == shipments.size()) {
                if (snapshots.transport(p.getId()).isEmpty()) {
                    List<TransportOption> options = client.transportationOptions(ctx, p.getInboundPlanId(), current.getPlacementOptionId());
                    transactionTemplate.executeWithoutResult(st -> snapshots.save(p.getId(), FbaPlanOptionKind.TRANSPORT, options));
                }
                changed |= advance(current, transportConfirmed(current, ctx, selected));
            }
        }
        return changed;
    }

    /** 锁定计划，状态没有被其他人改变、没有进行中的操作时执行 */
    private boolean advance(EcomFbaPlan p, Runnable effect) {
        return Boolean.TRUE.equals(transactionTemplate.execute(st -> {
            EcomFbaPlan locked = planService.lock(p.getId());
            if (locked.getStatus() != p.getStatus() || locked.getRunningBatch() != null) {
                return false;
            }
            effect.run();
            return true;
        }));
    }

    // ---------------------------------------------------------------- 箱标与接收数量

    /** 箱标 PDF 的下载地址（亚马逊返回的临时地址） */
    public String labels(Long id, String shipmentId, String pageType, int pageStart) {
        EcomFbaPlan p = planService.require(id);
        EcomFbaPlanShipment s = shipment(id, shipmentId);
        if (s.getConfirmationId() == null || s.getTransportOptionId() == null) {
            throw new BizException("ecom.error.fbaIn.confirmationIdMissing");
        }
        List<String> boxIds = boxesOf(id, shipmentId).stream().map(EcomFbaPlanBox::getAmazonBoxId).filter(Objects::nonNull).toList();
        return client.labels(context(p), s.getConfirmationId(), pageType, smallParcel(s.getShippingMode()), boxIds, pageStart);
    }

    /** 同步各货件的状态与接收数量；已关联头程货件的同时更新「货件对账」的实收数量 */
    public void syncReceipts(Long id) {
        EcomFbaPlan p = planService.require(id);
        if (p.getStatus() != FbaPlanStatus.TRANSPORTED && p.getStatus() != FbaPlanStatus.DONE) {
            throw new BizException("ecom.error.fbaIn.statusNotAllow", p.getPlanNo());
        }
        ConnectorContext ctx = context(p);
        refreshShipments(p, ctx);
        for (EcomFbaPlanShipment s : planService.shipments(id)) {
            if (s.getConfirmationId() == null) {
                continue;
            }
            Map<String, BigDecimal> received = new HashMap<>();
            for (AmazonReportsClient.ShipmentItem i : reportsClient.shipmentItems(ctx, s.getConfirmationId())) {
                if (i.sellerSku() != null) {
                    received.merge(i.sellerSku(), i.receivedQty(), BigDecimal::add);
                }
            }
            transactionTemplate.executeWithoutResult(st -> {
                for (EcomFbaPlanShipmentItem i : s.getItems()) {
                    BigDecimal qty = received.get(i.getSellerSku());
                    if (qty != null) {
                        shipmentItemMapper.update(Wrappers.<EcomFbaPlanShipmentItem>lambdaUpdate().set(EcomFbaPlanShipmentItem::getReceivedQty, qty)
                                .eq(EcomFbaPlanShipmentItem::getId, i.getId()));
                    }
                }
                shipmentMapper.update(Wrappers.<EcomFbaPlanShipment>lambdaUpdate().set(EcomFbaPlanShipment::getReceiptSyncTime, LocalDateTime.now())
                        .eq(EcomFbaPlanShipment::getId, s.getId()));
            });
            if (s.linked()) {
                claimService.syncReceipts(s.getInboundId());
            }
        }
    }

    /** 定时任务：同步最近 180 天内还没有结束的货件，返回 [成功, 失败] 的计划数 */
    public int[] syncAllReceipts() {
        int ok = 0;
        int failed = 0;
        for (Long id : planMapper.selectReceiptDue(LocalDateTime.now().minusDays(RECEIPT_DAYS))) {
            try {
                syncReceipts(id);
                ok++;
            } catch (RuntimeException e) {
                log.warn("sync receipts of fba inbound plan {} failed: {}", id, e.getMessage());
                failed++;
            }
        }
        return new int[]{ok, failed};
    }

    /** 更新货件的亚马逊状态，补上还没有取到的 FBA 货件号、箱号 */
    private void refreshShipments(EcomFbaPlan p, ConnectorContext ctx) {
        for (EcomFbaPlanShipment s : planService.shipments(p.getId())) {
            Shipment r = client.shipment(ctx, p.getInboundPlanId(), s.getShipmentId(), false);
            boolean needBoxes = s.getTransportOptionId() != null && boxesOf(p.getId(), s.getShipmentId()).stream().allMatch(b -> b.getAmazonBoxId() == null);
            List<Box> boxes = needBoxes ? client.shipmentBoxes(ctx, p.getInboundPlanId(), s.getShipmentId()) : List.of();
            transactionTemplate.executeWithoutResult(st -> {
                shipmentMapper.update(Wrappers.<EcomFbaPlanShipment>lambdaUpdate().set(EcomFbaPlanShipment::getAmazonStatus, r.status())
                        .set(r.confirmationId() != null, EcomFbaPlanShipment::getConfirmationId, r.confirmationId())
                        .set(r.warehouse() != null, EcomFbaPlanShipment::getDestWarehouse, r.warehouse()).eq(EcomFbaPlanShipment::getId, s.getId()));
                if (boxes.stream().anyMatch(b -> b.boxId() != null)) {
                    planService.replaceBoxes(p.getId(), s.getShipmentId(), toBoxes(boxes));
                }
            });
        }
    }

    // ---------------------------------------------------------------- 工具

    private EcomFbaPlanShipment shipment(Long planId, String shipmentId) {
        return planService.shipments(planId).stream().filter(s -> s.getShipmentId().equals(shipmentId)).findFirst()
                .orElseThrow(() -> new BizException("ecom.error.fbaIn.shipmentNotFound"));
    }

    private List<EcomFbaPlanBox> boxesOf(Long planId, String shipmentId) {
        return boxMapper.selectList(Wrappers.<EcomFbaPlanBox>lambdaQuery().eq(EcomFbaPlanBox::getPlanId, planId).eq(EcomFbaPlanBox::getGroupId, shipmentId)
                .orderByAsc(EcomFbaPlanBox::getBoxNo));
    }

    private static Address contact(EcomFbaPlan p) {
        return HttpJson.MAPPER.readValue(p.getShipFrom(), Address.class);
    }

    private static boolean smallParcel(String mode) {
        return mode != null && SMALL_PARCEL.contains(mode);
    }

    private static BizException optionGone() {
        return new BizException("ecom.error.fbaIn.optionNotFound");
    }

    /** 方案必须仍可选择且没有过期 */
    private static void checkOffer(String status, LocalDateTime expiration) {
        if ((status != null && !OFFERED.equals(status)) || (expiration != null && expiration.isBefore(LocalDateTime.now()))) {
            throw new BizException("ecom.error.fbaIn.optionExpired");
        }
    }

    /** 用户确认的金额必须与方案一致（方案重新生成后金额可能变化） */
    private static void checkAmount(BigDecimal expected, BigDecimal confirmed, String currency) {
        if (Decimals.nz(expected).compareTo(Decimals.nz(confirmed)) != 0) {
            throw new BizException("ecom.error.fbaIn.amountChanged", currency == null ? "" : currency, text(Decimals.nz(expected)));
        }
    }

    private static boolean positive(BigDecimal v) {
        return v != null && v.signum() > 0;
    }

    private static String text(BigDecimal v) {
        return v.stripTrailingZeros().toPlainString();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
