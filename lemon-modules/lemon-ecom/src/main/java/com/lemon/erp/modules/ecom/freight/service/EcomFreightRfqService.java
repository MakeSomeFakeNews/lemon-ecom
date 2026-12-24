package com.lemon.erp.modules.ecom.freight.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lemon.erp.common.enums.EnableStatus;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.result.PageResult;
import com.lemon.erp.framework.data.StatusTransitions;
import com.lemon.erp.framework.dict.DictLookup;
import com.lemon.erp.framework.security.SecurityUtils;
import com.lemon.erp.modules.ecom.customs.entity.EcomMaterialCustoms;
import com.lemon.erp.modules.ecom.customs.service.EcomMaterialCustomsService;
import com.lemon.erp.modules.ecom.entity.EcomInbound;
import com.lemon.erp.modules.ecom.entity.EcomInboundItem;
import com.lemon.erp.modules.ecom.entity.EcomShipmentPlan;
import com.lemon.erp.modules.ecom.entity.EcomShipmentPlanItem;
import com.lemon.erp.modules.ecom.freight.dto.FreightRequests;
import com.lemon.erp.modules.ecom.freight.dto.FreightViews;
import com.lemon.erp.modules.ecom.freight.entity.EcomFreightQuote;
import com.lemon.erp.modules.ecom.freight.entity.EcomFreightRfq;
import com.lemon.erp.modules.ecom.freight.entity.EcomFreightRfqSupplier;
import com.lemon.erp.modules.ecom.freight.mapper.EcomFreightQuoteMapper;
import com.lemon.erp.modules.ecom.freight.mapper.EcomFreightRfqMapper;
import com.lemon.erp.modules.ecom.freight.mapper.EcomFreightRfqSupplierMapper;
import com.lemon.erp.modules.ecom.freight.model.FreightQuoteSource;
import com.lemon.erp.modules.ecom.freight.model.FreightRfqStatus;
import com.lemon.erp.modules.ecom.freight.model.FreightRfqSupplierStatus;
import com.lemon.erp.modules.ecom.oper.scope.EcomStoreScope;
import com.lemon.erp.modules.ecom.service.EcomInboundService;
import com.lemon.erp.modules.ecom.service.EcomLogisticsService;
import com.lemon.erp.modules.ecom.service.EcomShipmentPlanService;
import com.lemon.erp.modules.ecom.service.EcomStoreService;
import com.lemon.erp.modules.scm.entity.ScmSupplier;
import com.lemon.erp.modules.scm.service.ScmSupplierService;
import com.lemon.erp.modules.wms.service.DocNoService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 头程询价比价：由头程货件 / 发货计划带出或手工填写货物信息，给多个物流商生成独立的报价链接（免登录填写，见
 * {@link EcomFreightPortalService}），也可内部代录；比价后选定，并把运费、渠道、承运商写回头程货件
 */
@Service
@RequiredArgsConstructor
public class EcomFreightRfqService {

    private static final String CARGO_NATURE_DICT = "ecom_cargo_nature";
    /** 业务字典 ecom_cargo_nature 的内置取值：按物料报关信息的带电、带磁自动带出 */
    private static final String NATURE_GENERAL = "GENERAL";
    private static final String NATURE_BATTERY = "BATTERY";
    private static final String NATURE_MAGNETIC = "MAGNETIC";
    private static final int DEFAULT_DIVISOR = 6000;
    /** 报价链接在截止后继续可以查看的天数 */
    private static final int LINK_GRACE_DAYS = 3;
    /** 带出的品名最多列出几个 */
    private static final int MAX_CARGO_NAMES = 5;
    private static final int CARGO_DESC_MAX = 255;
    private static final int CARRIER_MAX = 64;

    private final EcomFreightRfqMapper rfqMapper;
    private final EcomFreightRfqSupplierMapper supplierMapper;
    private final EcomFreightQuoteMapper quoteMapper;
    private final EcomFreightQuoteService quoteService;
    private final EcomInboundService inboundService;
    private final EcomShipmentPlanService planService;
    private final EcomStoreService storeService;
    private final EcomLogisticsService logisticsService;
    private final EcomMaterialCustomsService customsService;
    private final ScmSupplierService scmSupplierService;
    private final DocNoService docNoService;
    private final DictLookup dictLookup;

    public PageResult<EcomFreightRfq> page(long current, long size, FreightRfqStatus status, String destCountry, String keyword) {
        Page<EcomFreightRfq> page = Page.of(current, size);
        rfqMapper.selectPageList(page, status, upper(destCountry), keyword);
        return PageResult.of(page);
    }

    public Map<String, Long> statusCounts(String destCountry, String keyword) {
        Map<String, Long> out = new LinkedHashMap<>();
        for (Map<String, Object> row : rfqMapper.countByStatus(null, upper(destCountry), keyword)) {
            out.put(String.valueOf(row.get("status")), ((Number) row.get("cnt")).longValue());
        }
        return out;
    }

    public EcomFreightRfq detail(Long id) {
        EcomFreightRfq r = EcomStoreScope.require(() -> rfqMapper.selectDetail(id), "ecom.error.freight.rfqNotFound");
        r.setSuppliers(suppliers(id));
        r.setQuotes(quoteService.compare(quoteMapper.selectByRfq(id)));
        return r;
    }

    private List<EcomFreightRfqSupplier> suppliers(Long rfqId) {
        LocalDateTime now = LocalDateTime.now();
        List<EcomFreightRfqSupplier> list = supplierMapper.selectList(Wrappers.<EcomFreightRfqSupplier>lambdaQuery()
                .eq(EcomFreightRfqSupplier::getRfqId, rfqId).orderByAsc(EcomFreightRfqSupplier::getId));
        list.forEach(s -> s.setLinkActive(s.getTokenHash() != null && s.getTokenExpireTime() != null && s.getTokenExpireTime().isAfter(now)));
        return list;
    }

    /** 历史报价：按目的国、物流商、运输方式，新的在前 */
    public PageResult<EcomFreightQuote> history(long current, long size, String destCountry, Long supplierId, String transportMode, Long excludeRfqId) {
        Page<EcomFreightQuote> page = Page.of(current, size);
        quoteMapper.selectHistory(page, upper(destCountry), supplierId, transportMode, excludeRfqId);
        quoteService.compare(page.getRecords());
        return PageResult.of(page);
    }

    /** 代录报价可用的币种 */
    public List<String> currencies() {
        return quoteService.currencies();
    }

    // ---------------------------------------------------------------- 询价单

    /** 由头程货件或发货计划带出询价内容（计划没有装箱数据，箱数、重量、体积手工填写） */
    public FreightViews.Prefill prefill(Long inboundId, Long planId) {
        if (inboundId != null) {
            EcomInbound i = inboundService.detail(inboundId);
            List<EcomMaterialCustoms> infos = customs(i.getItems().stream().map(EcomInboundItem::getMaterialId).collect(Collectors.toSet()));
            return new FreightViews.Prefill(i.getId(), i.getPlanId(), i.getDocNo(), i.getStoreName(), i.getFromWarehouseName(), market(i.getStoreId()),
                    i.getToWarehouseName(), i.getBoxCount(), i.getWeight(), i.getVolume(), natures(infos), cargoDesc(infos));
        }
        if (planId == null) {
            throw new BizException("ecom.error.freight.sourceRequired");
        }
        EcomShipmentPlan p = planService.detail(planId);
        List<EcomMaterialCustoms> infos = customs(p.getItems().stream().map(EcomShipmentPlanItem::getMaterialId).filter(Objects::nonNull)
                .collect(Collectors.toSet()));
        return new FreightViews.Prefill(null, p.getId(), p.getPlanNo(), p.getStoreName(), p.getFromWarehouseName(), market(p.getStoreId()),
                p.getToWarehouseName(), null, null, null, natures(infos), cargoDesc(infos));
    }

    private List<EcomMaterialCustoms> customs(Set<Long> materialIds) {
        return List.copyOf(customsService.mapByMaterials(materialIds).values());
    }

    private String market(Long storeId) {
        return storeService.get(storeId).getMarketplace();
    }

    private static List<String> natures(List<EcomMaterialCustoms> infos) {
        List<String> out = new ArrayList<>();
        if (infos.stream().anyMatch(c -> Integer.valueOf(1).equals(c.getHasBattery()))) out.add(NATURE_BATTERY);
        if (infos.stream().anyMatch(c -> Integer.valueOf(1).equals(c.getHasMagnet()))) out.add(NATURE_MAGNETIC);
        return out.isEmpty() ? List.of(NATURE_GENERAL) : out;
    }

    /** 品名说明只用报关品名，不带出内部的物料编码、名称 */
    private static String cargoDesc(List<EcomMaterialCustoms> infos) {
        String s = infos.stream().map(EcomMaterialCustoms::getNameCn).filter(Objects::nonNull).distinct().limit(MAX_CARGO_NAMES)
                .collect(Collectors.joining(", "));
        return s.isEmpty() ? null : s.length() > CARGO_DESC_MAX ? s.substring(0, CARGO_DESC_MAX) : s;
    }

    @Transactional
    public Long create(FreightRequests.Rfq req) {
        EcomFreightRfq r = new EcomFreightRfq();
        r.setRfqNo(docNoService.next(EcomFreightDocNos.RFQ));
        r.setStatus(FreightRfqStatus.DRAFT);
        r.setDeptId(SecurityUtils.getLoginUser().deptId());
        apply(r, req);
        rfqMapper.insert(r);
        saveSuppliers(r.getId(), req.supplierIds());
        return r.getId();
    }

    @Transactional
    public void update(Long id, FreightRequests.Rfq req) {
        EcomFreightRfq r = lock(id);
        if (r.getStatus() != FreightRfqStatus.DRAFT) {
            throw new BizException("ecom.error.freight.rfqNotDraft", r.getRfqNo());
        }
        apply(r, req);
        rfqMapper.updateById(r);
        supplierMapper.delete(Wrappers.<EcomFreightRfqSupplier>lambdaQuery().eq(EcomFreightRfqSupplier::getRfqId, id));
        saveSuppliers(id, req.supplierIds());
    }

    private void apply(EcomFreightRfq r, FreightRequests.Rfq req) {
        checkDeadline(req.deadline());
        Long storeId = null;
        if (req.inboundId() != null) {
            storeId = inboundService.detail(req.inboundId()).getStoreId();
        } else if (req.planId() != null) {
            storeId = planService.detail(req.planId()).getStoreId();
        }
        r.setStoreId(storeId);
        r.setInboundId(req.inboundId());
        r.setPlanId(req.planId());
        r.setShipFrom(text(req.shipFrom()));
        r.setDestCountry(upper(req.destCountry()));
        r.setDestWarehouse(text(req.destWarehouse()));
        r.setDestPostcode(text(req.destPostcode()));
        r.setBoxCount(req.boxCount());
        r.setWeight(req.weight());
        r.setVolume(req.volume());
        r.setVolumeDivisor(req.volumeDivisor() == null ? DEFAULT_DIVISOR : req.volumeDivisor());
        List<String> natures = req.cargoNatures() == null ? List.of() : req.cargoNatures().stream().map(String::trim).distinct().toList();
        natures.forEach(n -> dictLookup.check(CARGO_NATURE_DICT, n, "ecom.label.freight.cargoNature"));
        r.setCargoNature(natures.isEmpty() ? null : String.join(",", natures));
        r.setCargoDesc(text(req.cargoDesc()));
        r.setExpectDays(req.expectDays());
        r.setReadyDate(req.readyDate());
        r.setNote(text(req.note()));
        r.setRemark(text(req.remark()));
        r.setDeadline(req.deadline());
    }

    private static void checkDeadline(LocalDateTime deadline) {
        if (!deadline.isAfter(LocalDateTime.now())) {
            throw new BizException("ecom.error.freight.deadlinePast");
        }
    }

    private void saveSuppliers(Long rfqId, Collection<Long> supplierIds) {
        List<EcomFreightRfqSupplier> list = supplierIds.stream().distinct().map(sid -> {
            ScmSupplier s = scmSupplierService.get(sid);
            if (s.getStatus() != EnableStatus.ENABLED) {
                throw new BizException("ecom.error.freight.supplierDisabled", s.getName());
            }
            EcomFreightRfqSupplier e = new EcomFreightRfqSupplier();
            e.setRfqId(rfqId);
            e.setSupplierId(sid);
            e.setSupplierName(s.getName());
            e.setStatus(FreightRfqSupplierStatus.PENDING);
            return e;
        }).toList();
        supplierMapper.insertBatch(list);
    }

    /** 锁定询价单（店铺不可见时视为不存在） */
    private EcomFreightRfq lock(Long id) {
        return EcomStoreScope.require(() -> rfqMapper.lockById(id), "ecom.error.freight.rfqNotFound");
    }

    private EcomFreightRfq lockInquiring(Long id) {
        EcomFreightRfq r = lock(id);
        if (r.getStatus() != FreightRfqStatus.INQUIRING) {
            throw new BizException("ecom.error.freight.rfqNotInquiring", r.getRfqNo());
        }
        return r;
    }

    /** 删除：草稿、已取消 */
    @Transactional
    public void delete(List<Long> ids) {
        for (Long id : ids) {
            EcomFreightRfq r = lock(id);
            if (r.getStatus() != FreightRfqStatus.DRAFT && r.getStatus() != FreightRfqStatus.CANCELLED) {
                throw new BizException("ecom.error.freight.rfqNotDraft", r.getRfqNo());
            }
            quoteMapper.delete(Wrappers.<EcomFreightQuote>lambdaQuery().eq(EcomFreightQuote::getRfqId, id));
            supplierMapper.delete(Wrappers.<EcomFreightRfqSupplier>lambdaQuery().eq(EcomFreightRfqSupplier::getRfqId, id));
        }
        rfqMapper.deleteByIds(ids);
    }

    // ---------------------------------------------------------------- 发出询价与报价链接

    /** 发出询价：草稿 → 询价中，给每个物流商生成报价链接；令牌只在这里返回一次 */
    @Transactional
    public List<FreightViews.Link> invite(Long id) {
        EcomFreightRfq r = lock(id);
        if (r.getStatus() != FreightRfqStatus.DRAFT) {
            throw new BizException("ecom.error.freight.rfqNotDraft", r.getRfqNo());
        }
        checkDeadline(r.getDeadline());
        StatusTransitions.change(rfqMapper, EcomFreightRfq::getId, id, EcomFreightRfq::getStatus, FreightRfqStatus.DRAFT, FreightRfqStatus.INQUIRING,
                "ecom.error.freight.rfqStatusChanged");
        return suppliers(id).stream().map(s -> issue(r, s)).toList();
    }

    /** 询价中追加物流商，返回新物流商的报价链接；已在询价单中的忽略 */
    @Transactional
    public List<FreightViews.Link> addSuppliers(Long id, List<Long> supplierIds) {
        EcomFreightRfq r = lockInquiring(id);
        checkDeadline(r.getDeadline());
        Set<Long> existing = suppliers(id).stream().map(EcomFreightRfqSupplier::getSupplierId).collect(Collectors.toSet());
        List<Long> added = supplierIds.stream().distinct().filter(s -> !existing.contains(s)).toList();
        if (added.isEmpty()) {
            throw new BizException("ecom.error.freight.suppliersExist");
        }
        saveSuppliers(id, added);
        return suppliers(id).stream().filter(s -> added.contains(s.getSupplierId())).map(s -> issue(r, s)).toList();
    }

    /** 重新生成一个物流商的报价链接，原链接立即失效 */
    @Transactional
    public FreightViews.Link renewLink(Long id, Long rfqSupplierId) {
        EcomFreightRfq r = lockInquiring(id);
        checkDeadline(r.getDeadline());
        return issue(r, requireSupplier(id, rfqSupplierId));
    }

    /** 撤销报价链接（已提交的报价保留） */
    public void revokeLink(Long id, Long rfqSupplierId) {
        EcomStoreScope.require(() -> rfqMapper.selectById(id), "ecom.error.freight.rfqNotFound");
        EcomFreightRfqSupplier s = requireSupplier(id, rfqSupplierId);
        supplierMapper.update(Wrappers.<EcomFreightRfqSupplier>lambdaUpdate().set(EcomFreightRfqSupplier::getTokenHash, null)
                .set(EcomFreightRfqSupplier::getTokenExpireTime, null).eq(EcomFreightRfqSupplier::getId, s.getId()));
    }

    private FreightViews.Link issue(EcomFreightRfq r, EcomFreightRfqSupplier s) {
        String token = FreightTokens.create();
        LocalDateTime expire = r.getDeadline().plusDays(LINK_GRACE_DAYS);
        supplierMapper.update(Wrappers.<EcomFreightRfqSupplier>lambdaUpdate().set(EcomFreightRfqSupplier::getTokenHash, FreightTokens.hash(token))
                .set(EcomFreightRfqSupplier::getTokenExpireTime, expire)
                .set(s.getStatus() == FreightRfqSupplierStatus.PENDING, EcomFreightRfqSupplier::getStatus, FreightRfqSupplierStatus.INVITED)
                .eq(EcomFreightRfqSupplier::getId, s.getId()));
        return new FreightViews.Link(s.getId(), s.getSupplierName(), token, expire);
    }

    private EcomFreightRfqSupplier requireSupplier(Long rfqId, Long rfqSupplierId) {
        EcomFreightRfqSupplier s = supplierMapper.selectById(rfqSupplierId);
        if (s == null || !s.getRfqId().equals(rfqId)) {
            throw new BizException("ecom.error.freight.supplierNotFound");
        }
        return s;
    }

    /** 调整报价截止时间，未撤销的链接有效期随之调整 */
    @Transactional
    public void changeDeadline(Long id, LocalDateTime deadline) {
        lockInquiring(id);
        checkDeadline(deadline);
        rfqMapper.update(Wrappers.<EcomFreightRfq>lambdaUpdate().set(EcomFreightRfq::getDeadline, deadline).eq(EcomFreightRfq::getId, id));
        supplierMapper.update(Wrappers.<EcomFreightRfqSupplier>lambdaUpdate()
                .set(EcomFreightRfqSupplier::getTokenExpireTime, deadline.plusDays(LINK_GRACE_DAYS))
                .eq(EcomFreightRfqSupplier::getRfqId, id).isNotNull(EcomFreightRfqSupplier::getTokenHash));
    }

    /** 内部代录：替换该物流商的全部报价，截止时间之后也可以录入 */
    @Transactional
    public void saveQuotes(Long id, Long rfqSupplierId, List<FreightRequests.Quote> quotes) {
        lockInquiring(id);
        quoteService.replace(requireSupplier(id, rfqSupplierId), FreightQuoteSource.INTERNAL, null, quotes);
    }

    // ---------------------------------------------------------------- 选定与写回

    /** 选定报价：固定全部报价的计费重、汇率与本位币总价，之后汇率变化不影响比价结果 */
    @Transactional
    public void award(Long id, Long quoteId) {
        EcomFreightRfq r = lockInquiring(id);
        List<EcomFreightQuote> quotes = quoteService.compare(quoteMapper.selectByRfq(id));
        EcomFreightQuote win = quotes.stream().filter(q -> q.getId().equals(quoteId)).findFirst()
                .orElseThrow(() -> new BizException("ecom.error.freight.quoteNotFound"));
        if (win.getExpired()) {
            throw new BizException("ecom.error.freight.quoteExpired", win.getChannelName());
        }
        if (win.getRateMissing()) {
            throw new BizException("ecom.error.exchangeRateMissing", win.getCurrency(), LocalDateTime.now().toLocalDate().toString().substring(0, 7));
        }
        for (EcomFreightQuote q : quotes) {
            quoteMapper.update(Wrappers.<EcomFreightQuote>lambdaUpdate().set(EcomFreightQuote::getChargeWeight, q.getChargeWeight())
                    .set(EcomFreightQuote::getExchangeRate, q.getExchangeRate()).set(EcomFreightQuote::getTotalBase, q.getTotalBase())
                    .eq(EcomFreightQuote::getId, q.getId()));
        }
        StatusTransitions.change(rfqMapper, EcomFreightRfq::getId, id, EcomFreightRfq::getStatus, r.getStatus(), FreightRfqStatus.AWARDED,
                w -> w.set(EcomFreightRfq::getAwardedQuoteId, quoteId).set(EcomFreightRfq::getAwardTime, LocalDateTime.now()),
                "ecom.error.freight.rfqStatusChanged");
    }

    /** 撤销选定：还没有写回货件时可以重新选择 */
    @Transactional
    public void unaward(Long id) {
        EcomFreightRfq r = lock(id);
        if (r.getStatus() != FreightRfqStatus.AWARDED || r.getAppliedInboundId() != null) {
            throw new BizException("ecom.error.freight.cannotUnaward", r.getRfqNo());
        }
        quoteMapper.update(Wrappers.<EcomFreightQuote>lambdaUpdate().set(EcomFreightQuote::getChargeWeight, null)
                .set(EcomFreightQuote::getExchangeRate, null).set(EcomFreightQuote::getTotalBase, null).eq(EcomFreightQuote::getRfqId, id));
        StatusTransitions.change(rfqMapper, EcomFreightRfq::getId, id, EcomFreightRfq::getStatus, FreightRfqStatus.AWARDED, FreightRfqStatus.INQUIRING,
                w -> w.set(EcomFreightRfq::getAwardedQuoteId, null).set(EcomFreightRfq::getAwardTime, null), "ecom.error.freight.rfqStatusChanged");
    }

    /** 取消询价：草稿、询价中 */
    public void cancel(Long id) {
        EcomFreightRfq r = EcomStoreScope.require(() -> rfqMapper.selectById(id), "ecom.error.freight.rfqNotFound");
        if (r.getStatus() != FreightRfqStatus.DRAFT && r.getStatus() != FreightRfqStatus.INQUIRING) {
            throw new BizException("ecom.error.freight.rfqCannotCancel", r.getRfqNo());
        }
        StatusTransitions.changeFromAny(rfqMapper, EcomFreightRfq::getId, id, EcomFreightRfq::getStatus,
                EnumSet.of(FreightRfqStatus.DRAFT, FreightRfqStatus.INQUIRING), FreightRfqStatus.CANCELLED, "ecom.error.freight.rfqStatusChanged");
    }

    /**
     * 把选定报价的运费（本位币）、承运商、物流渠道写回头程货件（草稿 / 已发运）。渠道为空时按供应商 + 渠道名称自动匹配；
     * 由货件 / 计划发起的询价只能写回该货件 / 该计划生成的货件，一张询价单只写回一个货件
     */
    @Transactional
    public void applyToInbound(Long id, FreightRequests.Apply req) {
        EcomFreightRfq r = lock(id);
        if (r.getStatus() != FreightRfqStatus.AWARDED) {
            throw new BizException("ecom.error.freight.rfqNotAwarded", r.getRfqNo());
        }
        Long inboundId = req.inboundId() != null ? req.inboundId() : r.getInboundId();
        if (inboundId == null) {
            throw new BizException("ecom.error.freight.inboundRequired");
        }
        EcomInbound i = inboundService.detail(inboundId);
        if (r.getInboundId() != null && !r.getInboundId().equals(inboundId)
                || r.getInboundId() == null && r.getPlanId() != null && !r.getPlanId().equals(i.getPlanId())
                || r.getAppliedInboundId() != null && !r.getAppliedInboundId().equals(inboundId)) {
            throw new BizException("ecom.error.freight.inboundMismatch", i.getDocNo());
        }
        EcomFreightQuote q = quoteMapper.selectById(r.getAwardedQuoteId());
        String carrier = supplierMapper.selectById(q.getRfqSupplierId()).getSupplierName();
        Long channelId = req.channelId() != null ? logisticsService.get(req.channelId()).getId()
                : logisticsService.findChannel(q.getSupplierId(), q.getChannelName());
        inboundService.applyFreight(inboundId, channelId, carrier.length() > CARRIER_MAX ? carrier.substring(0, CARRIER_MAX) : carrier, q.getTotalBase());
        rfqMapper.update(Wrappers.<EcomFreightRfq>lambdaUpdate().set(EcomFreightRfq::getAppliedInboundId, inboundId)
                .set(EcomFreightRfq::getApplyTime, LocalDateTime.now()).eq(EcomFreightRfq::getId, id));
    }

    private static String text(String s) {
        return StringUtils.hasText(s) ? s.trim() : null;
    }

    private static String upper(String s) {
        return StringUtils.hasText(s) ? s.trim().toUpperCase(Locale.ROOT) : null;
    }
}
