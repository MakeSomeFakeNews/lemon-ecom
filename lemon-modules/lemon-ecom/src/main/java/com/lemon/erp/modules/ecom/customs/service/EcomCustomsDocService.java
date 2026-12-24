package com.lemon.erp.modules.ecom.customs.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.result.PageResult;
import com.lemon.erp.framework.data.DetailLines;
import com.lemon.erp.framework.data.StatusTransitions;
import com.lemon.erp.framework.dict.DictLookup;
import com.lemon.erp.framework.finance.ExchangeRateProvider;
import com.lemon.erp.framework.security.SecurityUtils;
import com.lemon.erp.modules.ecom.customs.dto.CustomsRequests;
import com.lemon.erp.modules.ecom.customs.dto.CustomsViews;
import com.lemon.erp.modules.ecom.customs.entity.EcomCustomsDoc;
import com.lemon.erp.modules.ecom.customs.entity.EcomCustomsDocBox;
import com.lemon.erp.modules.ecom.customs.entity.EcomCustomsDocDetail;
import com.lemon.erp.modules.ecom.customs.entity.EcomCustomsDocInbound;
import com.lemon.erp.modules.ecom.customs.entity.EcomCustomsDocItem;
import com.lemon.erp.modules.ecom.customs.entity.EcomMaterialCustoms;
import com.lemon.erp.modules.ecom.customs.mapper.EcomCustomsDocBoxMapper;
import com.lemon.erp.modules.ecom.customs.mapper.EcomCustomsDocDetailMapper;
import com.lemon.erp.modules.ecom.customs.mapper.EcomCustomsDocInboundMapper;
import com.lemon.erp.modules.ecom.customs.mapper.EcomCustomsDocItemMapper;
import com.lemon.erp.modules.ecom.customs.mapper.EcomCustomsDocMapper;
import com.lemon.erp.modules.ecom.customs.model.CustomsStatus;
import com.lemon.erp.modules.ecom.entity.EcomInbound;
import com.lemon.erp.modules.ecom.entity.EcomInboundItem;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.model.EcomConstants;
import com.lemon.erp.modules.ecom.model.InboundStatus;
import com.lemon.erp.modules.ecom.oper.scope.EcomStoreScope;
import com.lemon.erp.modules.ecom.service.EcomInboundService;
import com.lemon.erp.modules.ecom.service.EcomStoreService;
import com.lemon.erp.modules.wms.service.DocNoService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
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
 * 报关单据：由一个或多个头程货件汇总生成（出口报关草单、商业发票、装箱单、申报要素共用一份数据），保存快照，之后修改物料资料、
 * 货件不影响已生成的单据；草稿可以重新取数。状态：草稿 → 已申报 → 已放行，已申报可退回草稿，草稿、已申报可取消
 */
@Service
@RequiredArgsConstructor
public class EcomCustomsDocService {

    /** 业务字典：贸易方式、成交方式 */
    private static final String TRADE_MODE_DICT = "ecom_trade_mode";
    private static final String DEAL_TERM_DICT = "ecom_deal_term";
    private static final int RATE_SCALE = 10;
    /** 错误提示中最多列出的物料数 */
    private static final int MAX_MISSING_SHOWN = 5;

    private final EcomCustomsDocMapper docMapper;
    private final EcomCustomsDocInboundMapper inboundMapper;
    private final EcomCustomsDocItemMapper itemMapper;
    private final EcomCustomsDocDetailMapper detailMapper;
    private final EcomCustomsDocBoxMapper boxMapper;
    private final EcomMaterialCustomsService customsService;
    private final EcomInboundService inboundService;
    private final EcomStoreService storeService;
    private final DocNoService docNoService;
    private final ExchangeRateProvider rateProvider;
    private final DictLookup dictLookup;

    public PageResult<EcomCustomsDoc> page(long current, long size, CustomsStatus status, String destCountry, String keyword) {
        Page<EcomCustomsDoc> page = Page.of(current, size);
        docMapper.selectPageList(page, status, EcomMaterialCustomsService.upper(destCountry), keyword, EcomStoreScope.visibleStoreIds());
        List<Long> ids = page.getRecords().stream().map(EcomCustomsDoc::getId).toList();
        if (!ids.isEmpty()) {
            Map<Long, String> nos = inboundMapper.selectList(Wrappers.<EcomCustomsDocInbound>lambdaQuery().in(EcomCustomsDocInbound::getDocId, ids)
                    .orderByAsc(EcomCustomsDocInbound::getId)).stream().collect(Collectors.groupingBy(EcomCustomsDocInbound::getDocId,
                    Collectors.mapping(EcomCustomsDocInbound::getInboundNo, Collectors.joining(", "))));
            page.getRecords().forEach(d -> d.setInboundNos(nos.get(d.getId())));
        }
        return PageResult.of(page);
    }

    public Map<String, Long> statusCounts(String destCountry, String keyword) {
        Map<String, Long> out = new LinkedHashMap<>();
        for (Map<String, Object> row : docMapper.countByStatus(null, EcomMaterialCustomsService.upper(destCountry), keyword, EcomStoreScope.visibleStoreIds())) {
            out.put(String.valueOf(row.get("status")), ((Number) row.get("cnt")).longValue());
        }
        return out;
    }

    public EcomCustomsDoc detail(Long id) {
        EcomCustomsDoc d = require(id);
        d.setItems(itemMapper.selectList(Wrappers.<EcomCustomsDocItem>lambdaQuery().eq(EcomCustomsDocItem::getDocId, id)
                .orderByAsc(EcomCustomsDocItem::getLineNo)));
        d.setDetails(detailMapper.selectList(Wrappers.<EcomCustomsDocDetail>lambdaQuery().eq(EcomCustomsDocDetail::getDocId, id)
                .orderByAsc(EcomCustomsDocDetail::getId)));
        d.setBoxes(boxMapper.selectList(Wrappers.<EcomCustomsDocBox>lambdaQuery().eq(EcomCustomsDocBox::getDocId, id)
                .orderByAsc(EcomCustomsDocBox::getId)));
        return d;
    }

    /** 读取单据与包含的货件；有不可见店铺的货件时视为没有权限 */
    private EcomCustomsDoc require(Long id) {
        EcomCustomsDoc d = docMapper.selectById(id);
        List<EcomCustomsDocInbound> inbounds = d == null ? List.of() : inboundMapper.selectList(Wrappers.<EcomCustomsDocInbound>lambdaQuery()
                .eq(EcomCustomsDocInbound::getDocId, id).orderByAsc(EcomCustomsDocInbound::getId));
        if (d == null || inbounds.stream().anyMatch(i -> !EcomStoreScope.canAccess(i.getOwnerStoreId()))) {
            throw new BizException("ecom.error.customs.docNotFound");
        }
        d.setInbounds(inbounds);
        return d;
    }

    // ---------------------------------------------------------------- 汇总

    /** 预览：不保存，返回合并后的商品行、缺少的物料资料与提示 */
    public CustomsViews.Preview preview(CustomsRequests.Preview req) {
        return build(loadInbounds(req.inboundIds()), req.destCountry(), req.currency());
    }

    private List<EcomInbound> loadInbounds(List<Long> ids) {
        List<EcomInbound> out = new ArrayList<>();
        for (Long id : ids.stream().distinct().toList()) {
            EcomInbound i = inboundService.detail(id);
            if (i.getStatus() == InboundStatus.CANCELLED) {
                throw new BizException("ecom.error.customs.inboundCancelled", i.getDocNo());
            }
            if (i.getItems().isEmpty()) {
                throw new BizException("ecom.error.inboundNoItems", i.getDocNo());
            }
            out.add(i);
        }
        return out;
    }

    private CustomsViews.Preview build(List<EcomInbound> inbounds, String destCountry, String currency) {
        Set<Long> materialIds = inbounds.stream().flatMap(i -> i.getItems().stream()).map(EcomInboundItem::getMaterialId).collect(Collectors.toSet());
        Map<Long, EcomMaterialCustoms> infos = customsService.mapByMaterials(materialIds);
        String country = EcomMaterialCustomsService.upper(destCountry);
        String cur = EcomMaterialCustomsService.upper(currency);
        if (cur == null) {
            cur = inbounds.stream().flatMap(i -> i.getItems().stream()).map(it -> infos.get(it.getMaterialId())).filter(Objects::nonNull)
                    .map(EcomMaterialCustoms::getCurrency).filter(Objects::nonNull).findFirst().orElse(ExchangeRateProvider.BASE);
        }
        customsService.checkCurrency(cur);
        String target = cur;
        Map<String, BigDecimal> rates = new HashMap<>();
        return new CustomsDocBuilder(infos, country == null ? defaultCountry(inbounds) : country, target,
                c -> rates.computeIfAbsent(c, k -> crossRate(k, target))).build(inbounds);
    }

    /** 各货件店铺的站点相同时作为目的国 */
    private String defaultCountry(List<EcomInbound> inbounds) {
        Set<String> markets = inbounds.stream().map(EcomInbound::getStoreId).distinct().map(storeService::get).map(EcomStore::getMarketplace)
                .collect(Collectors.toSet());
        return markets.size() == 1 ? markets.iterator().next() : null;
    }

    /** from → to 的汇率：都按当月记账汇率折算到本位币后相除 */
    private BigDecimal crossRate(String from, String to) {
        return from.equals(to) ? BigDecimal.ONE : baseRate(from).divide(baseRate(to), RATE_SCALE, RoundingMode.HALF_UP);
    }

    private BigDecimal baseRate(String currency) {
        LocalDate today = LocalDate.now();
        BigDecimal rate = rateProvider.rate(currency, today);
        if (rate == null) {
            throw new BizException("ecom.error.exchangeRateMissing", currency, today.getYear() + "-" + String.format("%02d", today.getMonthValue()));
        }
        return rate;
    }

    // ---------------------------------------------------------------- 生成与维护

    /** 生成报关单据（草稿）：物料资料不齐时列出缺少的内容；一个货件只能在一张未取消的单据中 */
    @Transactional
    public Long create(CustomsRequests.Create req) {
        List<EcomInbound> inbounds = loadInbounds(req.inboundIds());
        List<Long> ids = inbounds.stream().map(EcomInbound::getId).toList();
        docMapper.lockInbounds(ids);
        docMapper.selectActiveByInbounds(ids).stream().findFirst().ifPresent(x -> {
            throw new BizException("ecom.error.customs.inboundUsed", x.getInboundNo(), docMapper.selectById(x.getDocId()).getDocNo());
        });
        CustomsViews.Preview p = requireComplete(build(inbounds, req.destCountry(), req.currency()));
        EcomCustomsDoc d = new EcomCustomsDoc();
        d.setDocNo(docNoService.next(EcomCustomsDocNos.CUSTOMS_DOC));
        d.setStatus(CustomsStatus.DRAFT);
        d.setDeptId(SecurityUtils.getLoginUser().deptId());
        applyHeader(d, req.header());
        applyTotals(d, p);
        docMapper.insert(d);
        saveLines(d.getId(), p);
        List<EcomCustomsDocInbound> links = inbounds.stream().map(i -> {
            EcomCustomsDocInbound l = new EcomCustomsDocInbound();
            l.setDocId(d.getId());
            l.setInboundId(i.getId());
            l.setInboundNo(i.getDocNo());
            l.setOwnerStoreId(i.getStoreId());
            return l;
        }).toList();
        inboundMapper.insertBatch(links);
        return d.getId();
    }

    /** 修改表头（草稿） */
    public void update(Long id, CustomsRequests.Header header) {
        EcomCustomsDoc d = requireDraft(id);
        applyHeader(d, header);
        docMapper.updateById(d);
    }

    /** 重新取数（草稿）：按货件和物料资料的当前内容重新生成快照，运抵国、币种不变 */
    @Transactional
    public void rebuild(Long id) {
        EcomCustomsDoc d = requireDraft(id);
        List<EcomInbound> inbounds = loadInbounds(d.getInbounds().stream().map(EcomCustomsDocInbound::getInboundId).toList());
        CustomsViews.Preview p = requireComplete(build(inbounds, d.getDestCountry(), d.getCurrency()));
        applyTotals(d, p);
        docMapper.updateById(d);
        saveLines(id, p);
    }

    private EcomCustomsDoc requireDraft(Long id) {
        EcomCustomsDoc d = require(id);
        if (d.getStatus() != CustomsStatus.DRAFT) {
            throw new BizException("ecom.error.customs.docNotDraft", d.getDocNo());
        }
        return d;
    }

    private static CustomsViews.Preview requireComplete(CustomsViews.Preview p) {
        if (!p.missing().isEmpty()) {
            String text = p.missing().stream().limit(MAX_MISSING_SHOWN)
                    .map(m -> m.materialCode() + " (" + String.join(", ", m.fields()) + ")").collect(Collectors.joining("; "));
            throw new BizException("ecom.error.customs.infoMissing", p.missing().size(), text);
        }
        return p;
    }

    private void applyHeader(EcomCustomsDoc d, CustomsRequests.Header h) {
        d.setBroker(EcomMaterialCustomsService.text(h.broker()));
        d.setExportPort(EcomMaterialCustomsService.text(h.exportPort()));
        d.setTradeMode(EcomMaterialCustomsService.text(h.tradeMode()));
        d.setDealTerm(EcomMaterialCustomsService.text(h.dealTerm()));
        d.setTransportMode(EcomMaterialCustomsService.text(h.transportMode()));
        d.setTransportNo(EcomMaterialCustomsService.text(h.transportNo()));
        d.setPackageType(EcomMaterialCustomsService.text(h.packageType()));
        d.setContractNo(EcomMaterialCustomsService.text(h.contractNo()));
        d.setShipperName(EcomMaterialCustomsService.text(h.shipperName()));
        d.setShipperCode(EcomMaterialCustomsService.text(h.shipperCode()));
        d.setConsigneeName(EcomMaterialCustomsService.text(h.consigneeName()));
        d.setConsigneeAddress(EcomMaterialCustomsService.text(h.consigneeAddress()));
        d.setRemark(EcomMaterialCustomsService.text(h.remark()));
        dictLookup.check(TRADE_MODE_DICT, d.getTradeMode(), "ecom.label.customs.tradeMode");
        dictLookup.check(DEAL_TERM_DICT, d.getDealTerm(), "ecom.label.customs.dealTerm");
        dictLookup.check(EcomConstants.TRANSPORT_MODE_DICT, d.getTransportMode(), "ecom.label.transportMode");
    }

    private static void applyTotals(EcomCustomsDoc d, CustomsViews.Preview p) {
        d.setDestCountry(p.destCountry());
        d.setCurrency(p.currency());
        d.setBoxCount(p.boxCount());
        d.setNetWeight(p.netWeight());
        d.setGrossWeight(p.grossWeight());
        d.setVolume(p.volume());
        d.setTotalAmount(p.totalAmount());
    }

    private void saveLines(Long id, CustomsViews.Preview p) {
        DetailLines.replace(itemMapper, EcomCustomsDocItem::getDocId, id, p.items(), EcomCustomsDocItem::setDocId, itemMapper::insertBatch);
        DetailLines.replace(detailMapper, EcomCustomsDocDetail::getDocId, id, p.details(), EcomCustomsDocDetail::setDocId, detailMapper::insertBatch);
        DetailLines.replace(boxMapper, EcomCustomsDocBox::getDocId, id, p.boxes(), EcomCustomsDocBox::setDocId, boxMapper::insertBatch);
    }

    /** 登记申报：贸易方式、成交方式、出口口岸必填 */
    public void declare(Long id, CustomsRequests.Declare req) {
        EcomCustomsDoc d = requireDraft(id);
        if (d.getTradeMode() == null || d.getDealTerm() == null || d.getExportPort() == null) {
            throw new BizException("ecom.error.customs.declareHeaderRequired");
        }
        StatusTransitions.change(docMapper, EcomCustomsDoc::getId, id, EcomCustomsDoc::getStatus, CustomsStatus.DRAFT, CustomsStatus.DECLARED,
                w -> w.set(EcomCustomsDoc::getDeclareDate, req.declareDate())
                        .set(EcomCustomsDoc::getDeclarationNo, EcomMaterialCustomsService.text(req.declarationNo())), "ecom.error.customs.docStatusChanged");
    }

    /** 登记放行 */
    public void release(Long id, CustomsRequests.Release req) {
        EcomCustomsDoc d = require(id);
        if (d.getStatus() != CustomsStatus.DECLARED) {
            throw new BizException("ecom.error.customs.docNotDeclared", d.getDocNo());
        }
        if (req.releaseDate().isBefore(d.getDeclareDate())) {
            throw new BizException("ecom.error.customs.releaseBeforeDeclare");
        }
        StatusTransitions.change(docMapper, EcomCustomsDoc::getId, id, EcomCustomsDoc::getStatus, CustomsStatus.DECLARED, CustomsStatus.RELEASED,
                w -> w.set(EcomCustomsDoc::getReleaseDate, req.releaseDate()).set(EcomCustomsDoc::getDeclarationNo, req.declarationNo().trim()),
                "ecom.error.customs.docStatusChanged");
    }

    /** 退回草稿（退单修改） */
    public void withdraw(Long id) {
        EcomCustomsDoc d = require(id);
        if (d.getStatus() != CustomsStatus.DECLARED) {
            throw new BizException("ecom.error.customs.docNotDeclared", d.getDocNo());
        }
        StatusTransitions.change(docMapper, EcomCustomsDoc::getId, id, EcomCustomsDoc::getStatus, CustomsStatus.DECLARED, CustomsStatus.DRAFT,
                "ecom.error.customs.docStatusChanged");
    }

    /** 取消：草稿、已申报；取消后货件可以重新生成单据 */
    public void cancel(Long id) {
        EcomCustomsDoc d = require(id);
        if (d.getStatus() != CustomsStatus.DRAFT && d.getStatus() != CustomsStatus.DECLARED) {
            throw new BizException("ecom.error.customs.docCannotCancel", d.getDocNo());
        }
        StatusTransitions.changeFromAny(docMapper, EcomCustomsDoc::getId, id, EcomCustomsDoc::getStatus,
                EnumSet.of(CustomsStatus.DRAFT, CustomsStatus.DECLARED), CustomsStatus.CANCELLED, "ecom.error.customs.docStatusChanged");
    }

    /** 删除：草稿、已取消 */
    @Transactional
    public void delete(List<Long> ids) {
        for (Long id : ids) {
            EcomCustomsDoc d = require(id);
            if (d.getStatus() != CustomsStatus.DRAFT && d.getStatus() != CustomsStatus.CANCELLED) {
                throw new BizException("ecom.error.customs.docNotDraft", d.getDocNo());
            }
            itemMapper.delete(Wrappers.<EcomCustomsDocItem>lambdaQuery().eq(EcomCustomsDocItem::getDocId, id));
            detailMapper.delete(Wrappers.<EcomCustomsDocDetail>lambdaQuery().eq(EcomCustomsDocDetail::getDocId, id));
            boxMapper.delete(Wrappers.<EcomCustomsDocBox>lambdaQuery().eq(EcomCustomsDocBox::getDocId, id));
            inboundMapper.delete(Wrappers.<EcomCustomsDocInbound>lambdaQuery().eq(EcomCustomsDocInbound::getDocId, id));
        }
        docMapper.deleteByIds(ids);
    }
}
