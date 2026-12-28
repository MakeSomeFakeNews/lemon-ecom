package com.lemon.erp.modules.ecom.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lemon.erp.common.i18n.Messages;
import com.lemon.erp.common.util.Decimals;
import com.lemon.erp.modules.ecom.entity.EcomSettlement;
import com.lemon.erp.modules.ecom.entity.EcomSettlementItem;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.mapper.EcomSettlementItemMapper;
import com.lemon.erp.modules.ecom.model.SettlementItemType;
import com.lemon.erp.modules.fin.entity.FinBill;
import com.lemon.erp.modules.fin.model.AccountRole;
import com.lemon.erp.modules.fin.model.BillSource;
import com.lemon.erp.modules.fin.service.FinAccountRuleService;
import com.lemon.erp.modules.fin.service.FinBillService;
import com.lemon.erp.modules.fin.service.FinPeriodService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 平台结算的费用确认（财务凭证侧）：结算单中订单收入、退款以外的明细（佣金、配送费、仓储费、广告费、退货处理费、订阅费、赔偿冲减等）
 * 按凭证科目设置「电商平台费用」（{@link AccountRole#PLATFORM_FEE}，按结算明细类型分别设置，默认销售费用）取科目，
 * 预留 / 释放默认其他应收款、代收代缴税默认其他应付款（都不是费用）。每个科目生成一张红字应收（来源 PLATFORM_FEE，凭证 借 费用科目 / 贷 应收账款-店铺客户），日期为结算周期结束日（该期间已结账时为今天）。
 * 金额合计 = 本位币的（订单收入 + 退款）− 结算净额，各科目按结算汇率折算，尾差计入金额最大的科目；
 * 收款单只按结算净额收款、用这些红字应收冲抵应收，平台费用不再作为收款折让计入财务费用。电商利润分析的口径不受影响
 */
@Component
@RequiredArgsConstructor
public class EcomSettlementFees {

    private final EcomSettlementItemMapper itemMapper;
    private final FinAccountRuleService accountRules;
    private final FinBillService billService;
    private final FinPeriodService periodService;

    /**
     * 按科目生成平台费用应收：费用为红字（负数）；预留释放、赔偿等平台付给卖家的合计为正时为蓝字。
     * 该结算单已有费用应收时（收款单删除后凭证已审核的保留、其他的已删除）只按科目补差额
     *
     * @param feeBase 平台费用合计（本位币）= （订单收入 + 退款）− 结算净额，平台付给卖家的多于费用时为负数
     * @return 该结算单的全部费用应收（已有的和新生成的），合计等于 −feeBase
     */
    public List<FinBill> createFeeBills(EcomSettlement s, EcomStore store, BigDecimal feeBase) {
        List<FinBill> bills = new ArrayList<>(billService.listBySource(BillSource.PLATFORM_FEE, s.getId()));
        if (!bills.isEmpty() && Decimals.sum(bills, FinBill::getAmount).negate().compareTo(feeBase) == 0) {
            return bills;
        }
        BigDecimal rate = Decimals.nz(s.getExchangeRate());
        Map<Long, BigDecimal> byAccount = new LinkedHashMap<>();
        for (EcomSettlementItem it : itemMapper.selectList(Wrappers.<EcomSettlementItem>lambdaQuery().eq(EcomSettlementItem::getSettlementId, s.getId()))) {
            SettlementItemType type = it.getItemType();
            if (type == null || type == SettlementItemType.ORDER || type == SettlementItemType.REFUND) {
                continue;
            }
            byAccount.merge(accountRules.accountId(AccountRole.PLATFORM_FEE, type.name()), Decimals.nz(it.getAmount()).negate(), BigDecimal::add);
        }
        byAccount.replaceAll((k, v) -> Decimals.money(v.multiply(rate)));
        // 折算的尾差并入金额最大的科目
        BigDecimal diff = feeBase.subtract(byAccount.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add));
        if (diff.signum() != 0) {
            Long target = byAccount.entrySet().stream().max(Comparator.comparing(e -> e.getValue().abs())).map(Map.Entry::getKey)
                    .orElseGet(() -> accountRules.accountId(AccountRole.PLATFORM_FEE));
            byAccount.merge(target, diff, BigDecimal::add);
        }
        for (FinBill b : bills) {
            byAccount.merge(b.getExpenseAccountId() != null ? b.getExpenseAccountId() : accountRules.accountId(AccountRole.PLATFORM_FEE),
                    b.getAmount(), BigDecimal::add);
        }
        LocalDate date = s.getPeriodEnd() == null || periodService.isClosed(s.getPeriodEnd().getYear() * 100 + s.getPeriodEnd().getMonthValue())
                ? LocalDate.now() : s.getPeriodEnd();
        String remark = Messages.get("ecom.text.settlementFeeRemark", store.getName(), s.getSettlementNo());
        byAccount.forEach((account, amount) -> {
            if (amount.signum() != 0) {
                bills.add(billService.createPlatformFeeBill(store.getCustomerId(), s.getId(), s.getSettlementNo(), date, amount, account, remark));
            }
        });
        return bills;
    }
}
