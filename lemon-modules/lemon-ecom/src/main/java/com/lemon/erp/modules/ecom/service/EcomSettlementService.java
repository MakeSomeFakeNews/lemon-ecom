package com.lemon.erp.modules.ecom.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.i18n.Messages;
import com.lemon.erp.common.result.PageResult;
import com.lemon.erp.common.util.Decimals;
import com.lemon.erp.framework.data.StatusTransitions;
import com.lemon.erp.framework.excel.ImportRequest;
import com.lemon.erp.framework.excel.ImportResult;
import com.lemon.erp.framework.excel.ImportRow;
import com.lemon.erp.framework.finance.ExchangeRateProvider;
import com.lemon.erp.modules.ecom.dto.SettlementImportRow;
import com.lemon.erp.modules.ecom.entity.EcomFeeAllocation;
import com.lemon.erp.modules.ecom.entity.EcomSettlement;
import com.lemon.erp.modules.ecom.entity.EcomSettlementItem;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.mapper.EcomSettlementItemMapper;
import com.lemon.erp.modules.ecom.mapper.EcomSettlementMapper;
import com.lemon.erp.modules.ecom.model.FeeAllocMethod;
import com.lemon.erp.modules.ecom.model.SettlementItemType;
import com.lemon.erp.modules.ecom.model.SettlementStatus;
import com.lemon.erp.modules.fin.dto.SettlementItemRequest;
import com.lemon.erp.modules.fin.dto.SettlementRequest;
import com.lemon.erp.modules.fin.entity.FinBill;
import com.lemon.erp.modules.fin.model.BillKind;
import com.lemon.erp.modules.fin.model.BillSource;
import com.lemon.erp.modules.fin.model.SettleKind;
import com.lemon.erp.modules.fin.service.FinBillService;
import com.lemon.erp.modules.fin.service.FinSettlementService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 平台结算单：导入结算报告（一行一笔收入 / 费用，类型可直接填写或按「费用映射」识别原始类型名）按 店铺 + 结算编号 合并，
 * 导入时分摊不挂订单的费用（{@link EcomFeeAllocationService}）并生成应到账记录（{@link EcomPayoutService}）；
 * 确认时把佣金、配送费、退款、退货处理费、其他费用回写到订单，并可按结算净额生成收款单核销店铺客户的应收（平台费用作为折让）
 */
@Service
@RequiredArgsConstructor
public class EcomSettlementService {

    private final EcomSettlementMapper settlementMapper;
    private final EcomSettlementItemMapper itemMapper;
    private final EcomStoreService storeService;
    private final EcomOrderService orderService;
    private final ExchangeRateProvider rateProvider;
    private final FinBillService billService;
    private final FinSettlementService finSettlementService;
    private final EcomFeeMappingService feeMappingService;
    private final EcomFeeAllocationService allocationService;
    private final EcomPayoutService payoutService;
    private final EcomSettlementFees settlementFees;
    private final Validator validator;
    private final TransactionTemplate transactionTemplate;

    public PageResult<EcomSettlement> page(long current, long size, Long storeId, SettlementStatus status, String keyword) {
        Page<EcomSettlement> page = Page.of(current, size);
        settlementMapper.selectPageList(page, storeId, status, keyword);
        return PageResult.of(page);
    }

    public EcomSettlement detail(Long id) {
        EcomSettlement s = settlementMapper.selectDetail(id);
        if (s == null) {
            throw new BizException("ecom.error.settlementNotFound");
        }
        s.setItems(itemMapper.selectBySettlementId(id));
        return s;
    }

    private EcomSettlement get(Long id) {
        EcomSettlement s = settlementMapper.selectById(id);
        if (s == null) {
            throw new BizException("ecom.error.settlementNotFound");
        }
        return s;
    }

    /**
     * 导入：逐行校验，按 店铺编码 + 结算编号 合并为结算单；已导入过的结算编号整批报错，任何一行出错整批不导入
     */
    public ImportResult importRows(ImportRequest<SettlementImportRow> req) {
        List<ImportResult.RowError> errors = new ArrayList<>();
        Map<String, List<SettlementImportRow>> groups = new LinkedHashMap<>();
        Map<String, Integer> firstRow = new LinkedHashMap<>();
        Map<String, EcomStore> stores = new LinkedHashMap<>();
        EcomFeeMappingService.Resolver resolver = feeMappingService.resolver();
        for (ImportRow<SettlementImportRow> row : req.rows()) {
            if (row == null || row.data() == null) {
                continue;
            }
            var violations = validator.validate(row.data());
            if (!violations.isEmpty()) {
                errors.add(new ImportResult.RowError(row.rowNum(), violations.stream().map(ConstraintViolation::getMessage).distinct()
                        .sorted().collect(Collectors.joining("；"))));
                continue;
            }
            SettlementImportRow r = row.data();
            EcomStore store = stores.computeIfAbsent(r.getStoreCode().trim(), storeService::findByCode);
            if (store == null) {
                errors.add(new ImportResult.RowError(row.rowNum(), Messages.get("ecom.error.storeCodeNotFound", r.getStoreCode())));
                continue;
            }
            if (r.getItemType() == null) {
                // 没有填写类型：按店铺平台的费用映射识别原始类型名
                r.setItemType(resolver.resolve(store.getPlatform(), r.getRawType()));
                if (r.getItemType() == null) {
                    errors.add(new ImportResult.RowError(row.rowNum(), StringUtils.hasText(r.getRawType())
                            ? Messages.get("ecom.error.fee.rawTypeUnknown", r.getRawType().trim()) : Messages.get("ecom.valid.selectItemType")));
                    continue;
                }
                // 平台报告中退款沿用收入的类型名（商品金额、运费）、金额为负
                if (r.getItemType() == SettlementItemType.ORDER && r.getAmount().signum() < 0) {
                    r.setItemType(SettlementItemType.REFUND);
                }
            }
            String key = store.getId() + "|" + r.getSettlementNo().trim();
            groups.computeIfAbsent(key, k -> new ArrayList<>()).add(r);
            firstRow.putIfAbsent(key, row.rowNum());
        }
        if (!errors.isEmpty()) {
            return new ImportResult(req.rows().size(), 0, errors);
        }
        try {
            transactionTemplate.executeWithoutResult(status -> {
                for (Map.Entry<String, List<SettlementImportRow>> e : groups.entrySet()) {
                    try {
                        EcomStore store = stores.get(e.getValue().get(0).getStoreCode().trim());
                        save(store, e.getValue());
                    } catch (BizException ex) {
                        errors.add(new ImportResult.RowError(firstRow.get(e.getKey()), ex.getMessage()));
                    }
                }
                if (!errors.isEmpty()) {
                    status.setRollbackOnly();
                }
            });
        } catch (RuntimeException ex) {
            if (errors.isEmpty()) {
                throw ex;
            }
        }
        return errors.isEmpty() ? new ImportResult(req.rows().size(), req.rows().size(), List.of()) : new ImportResult(req.rows().size(), 0, errors);
    }

    private void save(EcomStore store, List<SettlementImportRow> rows) {
        SettlementImportRow first = rows.get(0);
        String no = first.getSettlementNo().trim();
        if (settlementMapper.exists(Wrappers.<EcomSettlement>lambdaQuery().eq(EcomSettlement::getStoreId, store.getId()).eq(EcomSettlement::getSettlementNo, no))) {
            throw new BizException("ecom.error.settlementExists", no);
        }
        EcomSettlement s = new EcomSettlement();
        s.setStoreId(store.getId());
        s.setSettlementNo(no);
        s.setPeriodStart(rows.stream().map(SettlementImportRow::getPeriodStart).min(Comparator.naturalOrder()).orElse(first.getPeriodStart()));
        s.setPeriodEnd(rows.stream().map(SettlementImportRow::getPeriodEnd).max(Comparator.naturalOrder()).orElse(first.getPeriodEnd()));
        if (rows.stream().map(r -> currencyOf(store, r)).distinct().count() > 1) {
            throw new BizException("ecom.error.settlementCurrencyMixed", no);
        }
        s.setCurrency(currencyOf(store, first));
        BigDecimal sales = BigDecimal.ZERO, refund = BigDecimal.ZERO, commission = BigDecimal.ZERO, fulfillment = BigDecimal.ZERO,
                storage = BigDecimal.ZERO, ad = BigDecimal.ZERO, other = BigDecimal.ZERO, adjustment = BigDecimal.ZERO;
        List<EcomSettlementItem> items = new ArrayList<>();
        for (SettlementImportRow r : rows) {
            BigDecimal amount = Decimals.money(r.getAmount());
            // 汇总栏：长期仓储费并入仓储费，预留 / 代收代缴税并入调整，其余细分类型并入其他费用
            switch (r.getItemType()) {
                case ORDER -> sales = sales.add(amount);
                case REFUND -> refund = refund.add(amount);
                case COMMISSION -> commission = commission.add(amount);
                case FULFILLMENT -> fulfillment = fulfillment.add(amount);
                case STORAGE, LONG_STORAGE -> storage = storage.add(amount);
                case AD -> ad = ad.add(amount);
                case ADJUSTMENT, RESERVE, MARKETPLACE_TAX -> adjustment = adjustment.add(amount);
                default -> other = other.add(amount);
            }
            EcomSettlementItem it = new EcomSettlementItem();
            it.setPostedDate(r.getPostedDate());
            it.setItemType(r.getItemType());
            it.setPlatformOrderNo(StringUtils.hasText(r.getPlatformOrderNo()) ? r.getPlatformOrderNo().trim() : null);
            it.setSellerSku(StringUtils.hasText(r.getSellerSku()) ? r.getSellerSku().trim() : null);
            it.setAmount(amount);
            it.setDescription(r.getDescription());
            it.setRawType(StringUtils.hasText(r.getRawType()) ? r.getRawType().trim() : null);
            items.add(it);
        }
        s.setSalesAmount(sales);
        s.setRefundAmount(refund);
        s.setCommissionFee(commission);
        s.setFulfillmentFee(fulfillment);
        s.setStorageFee(storage);
        s.setAdFee(ad);
        s.setOtherFee(other);
        s.setAdjustment(adjustment);
        s.setNetAmount(sales.add(refund).add(commission).add(fulfillment).add(storage).add(ad).add(other).add(adjustment));
        BigDecimal rate = rateProvider.rate(s.getCurrency(), s.getPeriodEnd());
        if (rate == null) {
            throw new BizException("ecom.error.exchangeRateMissing", s.getCurrency(), s.getPeriodEnd().toString().substring(0, 7));
        }
        s.setExchangeRate(rate);
        s.setNetBase(Decimals.money(s.getNetAmount().multiply(rate)));
        s.setStatus(SettlementStatus.IMPORTED);
        settlementMapper.insert(s);
        items.forEach(i -> i.setSettlementId(s.getId()));
        for (int i = 0; i < items.size(); i += 500) {
            itemMapper.insertBatch(items.subList(i, Math.min(items.size(), i + 500)));
        }
        allocationService.allocate(s);
        payoutService.createPending(s);
    }

    private static String currencyOf(EcomStore store, SettlementImportRow r) {
        return StringUtils.hasText(r.getCurrency()) ? r.getCurrency().trim().toUpperCase() : store.getCurrency();
    }

    /**
     * 确认：按平台订单号把佣金、配送费、退款回写到订单；传入收款账户时按结算净额生成收款单，
     * 平台费用（订单收入 − 退款 − 净额）按凭证科目设置生成红字应收（借 费用 / 贷 应收账款，日期为结算周期结束日，见 EcomSettlementFees）并在收款单中冲抵，
     * 先到期的应收先核销；净额超过未核销应收的部分转预收。净额不是正数时不收款，只确认平台费用
     *
     * @param accountId 收款账户（现金 / 银行末级科目），为空只回写费用不生成收款
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void confirm(Long id, Long accountId) {
        settlementMapper.selectForUpdate(id);
        EcomSettlement s = get(id);
        if (s.getStatus() != SettlementStatus.IMPORTED) {
            throw new BizException("ecom.error.settlementConfirmed", s.getSettlementNo());
        }
        // 订单可能在导入结算单之后才写入：按当前的订单重新分摊不挂订单的费用，避免与回写到订单的费用重复
        allocationService.allocate(s);
        // 先锁定本单的全部订单再汇总：同一订单在另一张结算单中同时确认时，后取得锁的能读到对方已确认的费用
        orderService.lockByOrderNos(s.getStoreId(), itemMapper.selectOrderNos(id));
        Map<String, List<Map<String, Object>>> byOrder = itemMapper.selectOrderFees(id, s.getStoreId()).stream()
                .collect(Collectors.groupingBy(r -> (String) r.get("platformOrderNo"), LinkedHashMap::new, Collectors.toList()));
        byOrder.forEach((no, rows) -> {
            List<EcomOrderService.SettledFee> fees = EcomOrderService.settledFees(rows);
            if (!fees.isEmpty()) {
                orderService.applySettlementFees(s.getStoreId(), no, fees);
            }
        });
        // 净额不是正数时没有收款：平台费用照常入账，应收余额留待以后的回款冲抵
        boolean collectible = s.getNetBase().signum() > 0;
        Long finId = accountId == null || !collectible ? null : receipt(s, accountId);
        if (!collectible) {
            EcomStore store = storeService.get(s.getStoreId());
            if (store.getCustomerId() != null) {
                settlementFees.createFeeBills(s, store, feeBase(s));
            }
        }
        StatusTransitions.change(settlementMapper, EcomSettlement::getId, id, EcomSettlement::getStatus, SettlementStatus.IMPORTED, SettlementStatus.CONFIRMED,
                w -> w.set(EcomSettlement::getFinSettlementId, finId), "ecom.error.settlementConfirmed", s.getSettlementNo());
        if (finId != null) {
            payoutService.afterSettlementConfirmed(id);
        }
    }

    /**
     * 修改不挂订单费用的分摊方式并重新分摊（已确认的也可以）
     *
     * @param method QTY 按销量 / SALES 按销售额，为空按类型默认
     * @return 分摊结果行数
     */
    @Transactional
    public int reallocate(Long id, FeeAllocMethod method) {
        EcomSettlement s = get(id);
        if (method != null && method != FeeAllocMethod.QTY && method != FeeAllocMethod.SALES) {
            throw new BizException("ecom.error.fee.allocMethodInvalid");
        }
        s.setAllocMethod(method);
        settlementMapper.update(Wrappers.<EcomSettlement>lambdaUpdate().set(EcomSettlement::getAllocMethod, method).eq(EcomSettlement::getId, id));
        return allocationService.allocate(s);
    }

    /** 结算单的费用分摊结果 */
    public List<EcomFeeAllocation> allocations(Long id) {
        get(id);
        return allocationService.list(id);
    }

    private Long receipt(EcomSettlement s, Long accountId) {
        EcomStore store = storeService.get(s.getStoreId());
        if (store.getCustomerId() == null) {
            throw new BizException("ecom.error.storeCustomerMissing", store.getName());
        }
        if (s.getNetBase().signum() <= 0) {
            throw new BizException("ecom.error.settlementNetNotPositive", s.getSettlementNo());
        }
        List<FinBill> bills = billService.unsettled(BillKind.AR, store.getCustomerId()).stream()
                .filter(b -> Decimals.nz(b.getAmount()).signum() > 0)
                .filter(b -> b.getSourceType() != BillSource.PLATFORM_FEE || !s.getId().equals(b.getSourceId()))
                .sorted(Comparator.comparing(FinBill::getBillDate, Comparator.nullsLast(Comparator.naturalOrder())).thenComparing(FinBill::getId))
                .toList();
        if (bills.isEmpty()) {
            throw new BizException("ecom.error.noOpenReceivable", store.getName());
        }
        // 平台费用确认为红字应收（借 费用科目 / 贷 应收账款，见 EcomSettlementFees），收款只按净额收款并用它们冲抵应收
        BigDecimal blueOpen = Decimals.sum(bills, b -> Decimals.nz(b.getAmount()).subtract(Decimals.nz(b.getSettledAmount())).max(BigDecimal.ZERO));
        // 重新生成收款单（原收款单已删除）时沿用之前生成、没能随收款单删除的平台费用应收（凭证已审核等），补齐已删除的科目，只冲抵未核销部分
        List<FinBill> feeBills = settlementFees.createFeeBills(s, store, feeBase(s)).stream().filter(b -> openOf(b).signum() != 0).toList();
        BigDecimal feeTotal = Decimals.sum(feeBills, b -> openOf(b).negate());
        List<SettlementItemRequest> items = new ArrayList<>();
        BigDecimal remaining = s.getNetBase();
        // 应收不够冲抵时（如应收已在别处核销）费用红字应收留待以后的收款冲抵
        if (!feeBills.isEmpty() && remaining.add(feeTotal).signum() >= 0 && blueOpen.compareTo(remaining.add(feeTotal)) >= 0) {
            feeBills.forEach(b -> items.add(new SettlementItemRequest(b.getId(), openOf(b))));
            remaining = remaining.add(feeTotal);
        }
        for (FinBill b : bills) {
            BigDecimal open = Decimals.nz(b.getAmount()).subtract(Decimals.nz(b.getSettledAmount()));
            if (open.signum() <= 0) {
                continue;
            }
            BigDecimal amount = remaining.min(open);
            if (amount.signum() == 0) {
                break;
            }
            items.add(new SettlementItemRequest(b.getId(), amount));
            remaining = remaining.subtract(amount);
        }
        if (items.isEmpty()) {
            throw new BizException("ecom.error.noOpenReceivable", store.getName());
        }
        boolean toAdvance = remaining.signum() > 0;
        SettlementRequest req = new SettlementRequest(SettleKind.RECEIPT, store.getCustomerId(), LocalDate.now(), accountId, null,
                Messages.get("ecom.text.settlementReceiptRemark", store.getName(), s.getSettlementNo()), items, null,
                toAdvance ? s.getNetBase() : null, toAdvance ? Boolean.TRUE : null, null, Boolean.TRUE);
        return finSettlementService.create(req);
    }

    /** 平台费用合计（本位币）= （订单收入 + 退款）− 结算净额 */
    private static BigDecimal feeBase(EcomSettlement s) {
        BigDecimal gross = Decimals.nz(s.getSalesAmount()).add(Decimals.nz(s.getRefundAmount()));
        return Decimals.money(gross.multiply(Decimals.nz(s.getExchangeRate()))).subtract(s.getNetBase());
    }

    /** 单据的未核销余额（红字单据为负数） */
    private static BigDecimal openOf(FinBill b) {
        return Decimals.nz(b.getAmount()).subtract(Decimals.nz(b.getSettledAmount()));
    }

    /**
     * 已确认、收款单已删除（或确认时没有生成收款单）的结算单补生成收款单：规则同确认时生成
     *
     * @param accountId 收款账户（现金 / 银行末级科目）
     */
    @Transactional
    public Long createReceipt(Long id, Long accountId) {
        EcomSettlement s = get(id);
        if (s.getStatus() != SettlementStatus.CONFIRMED) {
            throw new BizException("ecom.error.fixa.settlementNotConfirmed", s.getSettlementNo());
        }
        if (s.getFinSettlementId() != null) {
            throw new BizException("ecom.error.fixa.settlementHasReceipt", s.getSettlementNo());
        }
        Long finId = receipt(s, accountId);
        int n = settlementMapper.update(Wrappers.<EcomSettlement>lambdaUpdate().set(EcomSettlement::getFinSettlementId, finId)
                .eq(EcomSettlement::getId, id).isNull(EcomSettlement::getFinSettlementId));
        if (n == 0) {
            throw new BizException("ecom.error.fixa.settlementHasReceipt", s.getSettlementNo());
        }
        payoutService.afterSettlementConfirmed(id);
        return finId;
    }

    /**
     * 结算单生成的收款单在财务中被删除后（同一事务）：回款对账已生成差额凭证的不允许删除（先撤销到账）；
     * 删除该结算单生成、未核销且凭证未审核的平台费用应收（其他的保留，补生成收款单时继续冲抵），清空收款单关联。
     * 结算单保持已确认（费用已回写订单），可在结算单中重新生成收款单
     */
    @Transactional
    public void onReceiptDeleted(Long finSettlementId, String settleNo) {
        List<EcomSettlement> list = settlementMapper.selectList(Wrappers.<EcomSettlement>lambdaQuery()
                .eq(EcomSettlement::getFinSettlementId, finSettlementId));
        for (EcomSettlement s : list) {
            payoutService.checkReceiptDeletable(s, settleNo);
            for (FinBill b : billService.listBySource(BillSource.PLATFORM_FEE, s.getId())) {
                billService.deleteGeneratedIfUnused(b.getId());
            }
            settlementMapper.update(Wrappers.<EcomSettlement>lambdaUpdate().set(EcomSettlement::getFinSettlementId, null)
                    .eq(EcomSettlement::getId, s.getId()));
        }
    }

    /** 只能删除未确认的结算单：按状态条件删除，与确认并发时只有一个成功 */
    @Transactional
    public void delete(List<Long> ids) {
        for (Long id : ids.stream().distinct().sorted().toList()) {
            EcomSettlement s = get(id);
            if (settlementMapper.delete(Wrappers.<EcomSettlement>lambdaQuery().eq(EcomSettlement::getId, id)
                    .eq(EcomSettlement::getStatus, SettlementStatus.IMPORTED)) == 0) {
                throw new BizException("ecom.error.settlementConfirmed", s.getSettlementNo());
            }
            payoutService.deleteBySettlement(id, s.getSettlementNo());
            allocationService.deleteBySettlement(id);
            itemMapper.delete(Wrappers.<EcomSettlementItem>lambdaQuery().eq(EcomSettlementItem::getSettlementId, id));
        }
    }

    /** 结算明细类型（导入模板的下拉） */
    public List<SettlementItemType> itemTypes() {
        return List.of(SettlementItemType.values());
    }
}
