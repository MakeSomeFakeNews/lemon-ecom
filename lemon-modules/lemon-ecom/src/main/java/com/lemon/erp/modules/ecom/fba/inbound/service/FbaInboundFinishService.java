package com.lemon.erp.modules.ecom.fba.inbound.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.i18n.Messages;
import com.lemon.erp.common.util.Decimals;
import com.lemon.erp.framework.data.Queries;
import com.lemon.erp.modules.ecom.dto.BundleComponent;
import com.lemon.erp.modules.ecom.dto.GenerateInboundRequest;
import com.lemon.erp.modules.ecom.dto.InboundBoxRequest;
import com.lemon.erp.modules.ecom.dto.InboundRequest;
import com.lemon.erp.modules.ecom.dto.InboundSkuLine;
import com.lemon.erp.modules.ecom.entity.EcomInbound;
import com.lemon.erp.modules.ecom.entity.EcomInboundItem;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundRequests.GenerateInbounds;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundRequests.Link;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaPlanDetail.BoxGroup;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlan;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlanBox;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlanItem;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlanShipment;
import com.lemon.erp.modules.ecom.fba.inbound.mapper.EcomFbaPlanMapper;
import com.lemon.erp.modules.ecom.fba.inbound.mapper.EcomFbaPlanShipmentMapper;
import com.lemon.erp.modules.ecom.fba.inbound.model.FbaPlanSource;
import com.lemon.erp.modules.ecom.fba.inbound.model.FbaPlanStatus;
import com.lemon.erp.modules.ecom.mapper.EcomInboundMapper;
import com.lemon.erp.modules.ecom.model.InboundStatus;
import com.lemon.erp.modules.ecom.service.EcomBundleService;
import com.lemon.erp.modules.ecom.service.EcomInboundService;
import com.lemon.erp.modules.ecom.service.EcomShipmentPlanService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 完成入库计划：为每个亚马逊货件生成（或关联）本系统的头程货件草稿，写入 FBA 货件号、目的仓、明细、装箱；
 * 之后按头程货件原有流程发运（生成在途调拨、扣减本地仓库存）、签收，这里不动库存。
 * <ul>
 *   <li>来源为发货计划：经 {@link EcomShipmentPlanService#generate} 生成，发货计划的已生成件数、状态随之更新</li>
 *   <li>来源为头程货件：仍是草稿时改写为第一个亚马逊货件的内容，其余货件另外生成；已发运的只能关联（内容一致），避免重复扣库存</li>
 *   <li>手工新建：每个亚马逊货件生成一张</li>
 * </ul>
 * 头程货件被取消或删除后可以再次生成
 */
@Service
@RequiredArgsConstructor
public class FbaInboundFinishService {

    private static final int MAX_BOXES = 500;

    private final FbaInboundPlanService planService;
    private final EcomFbaPlanMapper planMapper;
    private final EcomFbaPlanShipmentMapper shipmentMapper;
    private final EcomInboundService inboundService;
    private final EcomInboundMapper inboundMapper;
    private final EcomShipmentPlanService shipmentPlanService;
    private final EcomBundleService bundleService;
    private final ApplicationEventPublisher eventPublisher;

    /** 生成 / 关联头程货件，返回头程货件 ID；已有有效头程货件的亚马逊货件跳过 */
    @Transactional
    public List<Long> generate(Long planId, GenerateInbounds req) {
        EcomFbaPlan p = planService.lock(planId);
        if (p.getStatus() != FbaPlanStatus.TRANSPORTED && p.getStatus() != FbaPlanStatus.DONE) {
            throw new BizException("ecom.error.fbaIn.statusNotAllow", p.getPlanNo());
        }
        if (p.getRunningBatch() != null) {
            throw new BizException("ecom.error.fbaIn.opRunning", p.getPlanNo());
        }
        List<EcomFbaPlanShipment> all = planService.shipments(planId);
        List<EcomFbaPlanShipment> pending = all.stream().filter(s -> !s.linked()).toList();
        if (pending.isEmpty()) {
            throw new BizException("ecom.error.fbaIn.allInboundsGenerated", p.getPlanNo());
        }
        if (pending.stream().anyMatch(s -> s.getConfirmationId() == null)) {
            throw new BizException("ecom.error.fbaIn.confirmationIdMissing");
        }
        Map<String, Long> links = req == null || req.links() == null ? Map.of()
                : req.links().stream().collect(Collectors.toMap(Link::shipmentId, Link::inboundId, (a, b) -> b));
        Map<String, BoxGroup> groups = planService.groups(p).stream().collect(Collectors.toMap(BoxGroup::groupId, g -> g));
        Set<Long> used = all.stream().filter(EcomFbaPlanShipment::linked).map(EcomFbaPlanShipment::getInboundId).collect(Collectors.toCollection(HashSet::new));
        List<Long> result = new ArrayList<>();
        List<EcomFbaPlanShipment> rest = new ArrayList<>();
        for (EcomFbaPlanShipment s : pending) {
            Long inboundId = links.get(s.getShipmentId());
            if (inboundId == null) {
                rest.add(s);
                continue;
            }
            if (!used.add(inboundId)) {
                throw new BizException("ecom.error.fbaIn.inboundLinkedTwice");
            }
            link(p, s, inboundId);
            attach(s, inboundId, p, groups);
            result.add(inboundId);
        }
        if (!rest.isEmpty()) {
            List<Long> ids = createFor(p, rest, used);
            for (int i = 0; i < ids.size(); i++) {
                attach(rest.get(i), ids.get(i), p, groups);
            }
            result.addAll(ids);
        }
        planMapper.update(Wrappers.<EcomFbaPlan>lambdaUpdate().set(EcomFbaPlan::getStatus, FbaPlanStatus.DONE).eq(EcomFbaPlan::getId, planId));
        return result;
    }

    /** 为各亚马逊货件准备头程货件，返回的 ID 与 shipments 顺序一致 */
    private List<Long> createFor(EcomFbaPlan p, List<EcomFbaPlanShipment> shipments, Set<Long> used) {
        Map<String, EcomFbaPlanItem> items = planService.items(p.getId()).stream().collect(Collectors.toMap(EcomFbaPlanItem::getSellerSku, i -> i));
        if (p.getSourceType() == FbaPlanSource.SHIPMENT_PLAN) {
            return shipmentPlanService.generate(p.getSourceId(), new GenerateInboundRequest(shipments.stream()
                    .map(s -> new GenerateInboundRequest.Shipment(s.getConfirmationId(), null, s.getItems().stream()
                            .map(i -> new GenerateInboundRequest.Line(item(items, i.getSellerSku()).getShipmentPlanItemId(), i.getQty())).toList())).toList()));
        }
        EcomInbound source = p.getSourceType() == FbaPlanSource.INBOUND ? inboundMapper.selectById(p.getSourceId()) : null;
        boolean reusable = source != null && source.getStatus() != InboundStatus.CANCELLED && !used.contains(source.getId());
        if (reusable && source.getStatus() != InboundStatus.DRAFT) {
            if (shipments.size() != 1) {
                throw new BizException("ecom.error.fbaIn.sourceInboundShipped", source.getDocNo());
            }
            link(p, shipments.get(0), source.getId());
            return List.of(source.getId());
        }
        EcomInbound head = reusable ? inboundService.detail(source.getId()) : null;
        Long planId = source == null ? null : source.getPlanId();
        // 来源货件明细上的发货计划明细：改写、拆分后保持对应关系
        Map<String, Long> planItems = head == null ? Map.of() : planItems(head);
        List<Long> ids = new ArrayList<>();
        for (EcomFbaPlanShipment s : shipments) {
            InboundRequest req = request(p, s, items, planItems, ids.isEmpty() ? head : null);
            if (ids.isEmpty() && head != null) {
                inboundService.update(head.getId(), req);
                ids.add(head.getId());
            } else {
                ids.add(inboundService.create(req, planId));
            }
        }
        if (planId != null) {
            // 件数可能比来源少，按最新的货件重新计算发货计划的状态
            eventPublisher.publishEvent(new EcomInboundService.InboundReleasedEvent(planId));
        }
        return ids;
    }

    private static Map<String, Long> planItems(EcomInbound i) {
        Map<String, Long> out = new HashMap<>();
        for (EcomInboundItem it : i.getItems()) {
            if (it.getSellerSku() != null && it.getPlanItemId() != null) {
                out.putIfAbsent(it.getSellerSku(), it.getPlanItemId());
            }
        }
        return out;
    }

    private InboundRequest request(EcomFbaPlan p, EcomFbaPlanShipment s, Map<String, EcomFbaPlanItem> items, Map<String, Long> planItems, EcomInbound head) {
        Map<Long, List<BundleComponent>> comps = bundleService.componentsOf(items.values().stream().map(EcomFbaPlanItem::getListingId).toList());
        List<InboundRequest.Item> lines = new ArrayList<>();
        s.getItems().forEach(i -> {
            EcomFbaPlanItem item = item(items, i.getSellerSku());
            List<BundleComponent> c = comps.get(item.getListingId());
            if (c == null || c.isEmpty()) {
                throw new BizException("ecom.error.catalog.planSkuUnmapped", i.getSellerSku());
            }
            c.forEach(bc -> lines.add(new InboundRequest.Item(bc.materialId(), i.getSellerSku(), Decimals.qty(i.getQty().multiply(bc.qty())), null,
                    item.getListingId(), planItems.get(i.getSellerSku()))));
        });
        if (head == null) {
            return new InboundRequest(p.getStoreId(), s.getConfirmationId(), p.getFromWarehouseId(), p.getToWarehouseId(), null, null, null, null, null,
                    null, null, null, null, null, null, null, lines, head.getCostAlloc());
        }
        return new InboundRequest(head.getStoreId(), s.getConfirmationId(), head.getFromWarehouseId(), head.getToWarehouseId(), head.getChannelId(),
                head.getCarrier(), head.getTrackingNo(), head.getShipDate(), head.getEtaDate(), null, null, null, head.getFreight(), head.getDuty(),
                head.getOtherCost(), head.getRemark(), lines, head.getImportVat());
    }

    private static EcomFbaPlanItem item(Map<String, EcomFbaPlanItem> items, String sku) {
        EcomFbaPlanItem i = items.get(sku);
        if (i == null) {
            throw new BizException("ecom.error.fbaIn.skuNotInPlan", sku);
        }
        return i;
    }

    /** 关联已有头程货件：同一店铺、没有其他货件号、各平台 SKU 的件数与亚马逊货件一致 */
    private void link(EcomFbaPlan p, EcomFbaPlanShipment s, Long inboundId) {
        EcomInbound i = inboundService.detail(inboundId);
        boolean otherShipment = i.getShipmentId() != null && !i.getShipmentId().isBlank() && !i.getShipmentId().equals(s.getConfirmationId());
        EcomFbaPlanShipment linked = Queries.first(shipmentMapper, Wrappers.<EcomFbaPlanShipment>lambdaQuery().eq(EcomFbaPlanShipment::getInboundId, inboundId)
                .ne(EcomFbaPlanShipment::getId, s.getId()));
        if (!Objects.equals(i.getStoreId(), p.getStoreId()) || i.getStatus() == InboundStatus.CANCELLED || otherShipment || linked != null) {
            throw new BizException("ecom.error.fbaIn.inboundNotLinkable", i.getDocNo());
        }
        Map<String, BigDecimal> local = i.getSkuLines().stream().collect(Collectors.toMap(InboundSkuLine::sellerSku, InboundSkuLine::qty, BigDecimal::add));
        boolean same = local.size() == s.getItems().size()
                && s.getItems().stream().allMatch(x -> local.getOrDefault(x.getSellerSku(), BigDecimal.ZERO).compareTo(x.getQty()) == 0);
        if (!same) {
            throw new BizException("ecom.error.fbaIn.inboundItemsDiffer", i.getDocNo(), s.getConfirmationId());
        }
    }

    /** 写入 FBA 货件号、承运商、目的仓、装箱，并记下对应关系；已签收的货件不改装箱 */
    private void attach(EcomFbaPlanShipment s, Long inboundId, EcomFbaPlan p, Map<String, BoxGroup> groups) {
        EcomInbound i = inboundMapper.selectById(inboundId);
        String remark = i.getRemark() != null && !i.getRemark().isBlank() ? i.getRemark()
                : Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.fbaIn.inboundRemark", p.getPlanNo(), s.getDestWarehouse() == null ? "-" : s.getDestWarehouse());
        inboundMapper.update(Wrappers.<EcomInbound>lambdaUpdate().set(EcomInbound::getShipmentId, s.getConfirmationId()).set(EcomInbound::getRemark, remark)
                .set(i.getCarrier() == null && s.getCarrierName() != null, EcomInbound::getCarrier, cut(s.getCarrierName()))
                .set(i.getTrackingNo() == null && s.getTrackingNo() != null, EcomInbound::getTrackingNo, s.getTrackingNo())
                .eq(EcomInbound::getId, inboundId));
        BoxGroup g = groups.get(s.getShipmentId());
        if (g != null && !g.boxes().isEmpty() && g.boxes().size() <= MAX_BOXES && i.getStatus() != InboundStatus.RECEIVED) {
            inboundService.saveBoxes(inboundId, new InboundBoxRequest(g.boxes().stream().map(FbaInboundFinishService::box).toList()));
        }
        shipmentMapper.update(Wrappers.<EcomFbaPlanShipment>lambdaUpdate().set(EcomFbaPlanShipment::getInboundId, inboundId).eq(EcomFbaPlanShipment::getId, s.getId()));
    }

    private static InboundBoxRequest.Box box(EcomFbaPlanBox b) {
        return new InboundBoxRequest.Box(b.getLength(), b.getWidth(), b.getHeight(), b.getWeight(), b.getAmazonBoxId(),
                b.getItems().stream().map(i -> new InboundBoxRequest.Item(i.getSellerSku(), i.getQty())).toList());
    }

    private static String cut(String s) {
        return s == null || s.length() <= 64 ? s : s.substring(0, 64);
    }
}
