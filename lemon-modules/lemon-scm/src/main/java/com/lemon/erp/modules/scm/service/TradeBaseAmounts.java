package com.lemon.erp.modules.scm.service;

import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.util.Allocations;
import com.lemon.erp.common.util.Decimals;
import com.lemon.erp.modules.scm.entity.ScmOrderItem;
import com.lemon.erp.modules.scm.mapper.ScmTradeDocItemMapper.Movement;
import com.lemon.erp.modules.scm.model.TradeKind;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.lemon.erp.modules.scm.model.ScmConstants.tax;
import static com.lemon.erp.modules.scm.service.ScmTradeDocService.toBase;

/**
 * 一张单内按订单行折算。库位、批次拆开的明细共用一次折算的金额、优惠和税额，
 * 再按各自的原币金额、原币优惠和本位币金额分配到分。独立单据各自舍入。
 */
final class TradeBaseAmounts {

    /** 同汇率收发及退回的实际本位币余额，不含关单调整。 */
    record Balance(BigDecimal rate, BigDecimal issued, BigDecimal returned, BigDecimal amount, BigDecimal tax,
                   BigDecimal share, BigDecimal shareNet) {
        static Map<Long, Balance> byItem(List<Movement> movements) {
            return movements.stream().collect(Collectors.toMap(Movement::orderItemId, Balance::of, Balance::add));
        }

        static Balance of(Movement row) {
            BigDecimal sign = BigDecimal.valueOf(row.kind().sign());
            boolean returns = row.kind().isReturns();
            return new Balance(row.exchangeRate(), returns ? BigDecimal.ZERO : row.qty(), returns ? row.qty() : BigDecimal.ZERO,
                    row.amount().multiply(sign), row.taxAmount().multiply(sign),
                    row.discountShare().multiply(sign), row.discountShareNet().multiply(sign));
        }

        Balance add(Balance other) {
            BigDecimal commonRate = rate != null && other.rate != null && rate.compareTo(other.rate) == 0 ? rate : null;
            return new Balance(commonRate, issued.add(other.issued), returned.add(other.returned),
                    amount.add(other.amount), tax.add(other.tax), share.add(other.share), shareNet.add(other.shareNet));
        }

        /** 收发量和退货量分别核对，避免缺失相同数量的收发和退货记录时误用历史余额。 */
        boolean matches(ScmOrderItem item, BigDecimal exchangeRate) {
            if (rate == null || rate.compareTo(exchangeRate) != 0 || issued.compareTo(item.getDoneQty()) != 0
                    || returned.compareTo(item.getReturnQty()) != 0) {
                return false;
            }
            // 汇率为 1 时还可核对实际净额。旧记录口径不一致时保留原币金额，按本次金额计税。
            return rate.compareTo(BigDecimal.ONE) != 0 || amount.add(Decimals.nz(item.getCloseAdjust())).compareTo(
                    Decimals.nz(item.getDoneAmount()).add(Decimals.nz(item.getReceiptAdjust())).subtract(Decimals.nz(item.getReturnAmount()))) == 0;
        }
    }

    record Value(BigDecimal amountFc, BigDecimal amount, BigDecimal taxAmount, BigDecimal share, BigDecimal shareNet) {
    }

    record Result(List<Value> lines, BigDecimal discountAdjust, Map<Long, BigDecimal> receiptAdjustments) {
        BigDecimal amount() {
            return Decimals.sum(lines, Value::amount);
        }

        BigDecimal discount() {
            return Decimals.sum(lines, Value::share);
        }
    }

    private record Row(int index, ScmOrderItem source, BigDecimal qty, OrderLineAmounts.Posting posting) {
        BigDecimal gross() {
            return posting.amount().add(posting.share());
        }
    }

    private final Map<Long, List<Row>> groups = new LinkedHashMap<>();
    private int count;

    void add(ScmOrderItem source, BigDecimal qty, OrderLineAmounts.Posting posting) {
        groups.computeIfAbsent(source.getId(), k -> new ArrayList<>()).add(new Row(count++, source, qty, posting));
    }

    Collection<Long> returnIds(TradeKind kind) {
        return kind.isReturns() ? groups.keySet() : List.of();
    }

    /** 修改入库优惠时先分到订单行，再分到库位、批次。草稿允许暂存超额优惠，审核时严格校验。 */
    private List<BigDecimal> discounts(BigDecimal requested, boolean draft) {
        List<BigDecimal> gross = groups.values().stream().map(rows -> Decimals.sum(rows, Row::gross)).toList();
        BigDecimal total = Decimals.sum(gross, a -> a);
        BigDecimal discount = Decimals.money(requested);
        if (draft) {
            discount = discount.min(total).max(BigDecimal.ZERO);
        } else if (discount.signum() < 0) {
            throw new BizException("scm.error.orderDiscountNegative");
        } else if (discount.compareTo(total) > 0) {
            throw new BizException("scm.error.orderDiscountExceedsTotal", total.stripTrailingZeros().toPlainString());
        }
        return Allocations.allocate(discount, gross, 2);
    }

    /** 进销存和毛利报表使用同一份不含税优惠。退货时本次及剩余的不含税额都不能超过对应含税额。 */
    private static BigDecimal netDiscount(BigDecimal share, BigDecimal taxRate, Balance balance) {
        BigDecimal net = share.multiply(Decimals.HUNDRED).divide(Decimals.HUNDRED.add(Decimals.nz(taxRate)), 2, RoundingMode.HALF_UP);
        if (balance == null) {
            return net;
        }
        BigDecimal remaining = balance.share().max(BigDecimal.ZERO);
        BigDecimal remainingNet = balance.shareNet().max(BigDecimal.ZERO).min(remaining);
        return net.min(remainingNet).max(remainingNet.subtract(remaining.subtract(share)));
    }

    Result allocate(BigDecimal rate, BigDecimal orderDiscount, boolean draft, Map<Long, Balance> history) {
        List<BigDecimal> discounts = orderDiscount == null ? null : discounts(orderDiscount, draft);
        List<Value> values = new ArrayList<>(Collections.nCopies(count, null));
        Map<Long, BigDecimal> adjustments = new LinkedHashMap<>();
        BigDecimal adjust = BigDecimal.ZERO;
        int index = 0;
        for (List<Row> rows : groups.values()) {
            ScmOrderItem source = rows.get(0).source();
            List<BigDecimal> net = rows.stream().map(row -> row.posting().amount()).toList();
            List<BigDecimal> shares = rows.stream().map(row -> row.posting().share()).toList();
            if (discounts != null) {
                BigDecimal discount = discounts.get(index++);
                BigDecimal original = Decimals.sum(shares, a -> a);
                adjust = adjust.add(toBase(discount, rate).subtract(toBase(original, rate)));
                if (original.compareTo(discount) != 0) {
                    adjustments.put(source.getId(), original.subtract(discount));
                }
                List<BigDecimal> gross = rows.stream().map(Row::gross).toList();
                shares = Allocations.allocate(discount, gross, 2);
                net = new ArrayList<>(rows.size());
                for (int i = 0; i < rows.size(); i++) {
                    net.add(gross.get(i).subtract(shares.get(i)));
                }
            }
            // 本位币也按订单行计一次税，拆分库位、批次不应改变税额。
            boolean sameCurrencyAmount = rate.compareTo(BigDecimal.ONE) == 0;
            BigDecimal amountFc = Decimals.sum(net, a -> a);
            BigDecimal amount = toBase(amountFc, rate);
            BigDecimal share = toBase(Decimals.sum(shares, a -> a), rate);
            BigDecimal taxAmount;
            Balance balance = history.get(source.getId());
            // 历史明细完整、汇率相同才可冲回原本位币。末次退货结清多次独立收发产生的尾差和关单调整。
            if (balance == null || !balance.matches(source, rate)) {
                balance = null;
                taxAmount = tax(amount, source.getTaxRate());
            } else {
                BigDecimal close = toBase(Decimals.nz(source.getCloseAdjust()), rate);
                BigDecimal available = balance.amount().add(close).max(BigDecimal.ZERO);
                // 关单按当时的余额限制冲减。若冲完本位币余额则可退金额、税额均为零，
                // 否则用已入账的不含税调整额还原实际税额，不能再按汇率和税率重算一次。
                BigDecimal closeTax = close.subtract(Decimals.nz(source.getCloseAdjustNet()));
                BigDecimal vat = balance.tax().add(closeTax).max(BigDecimal.ZERO).min(available);
                BigDecimal refundable = OrderLineAmounts.refundableBalance(source);
                // 原币可能先于数量退清。将本位币尾差计入这张仍可核销的退货单，后续零原币行不再产生未核销余额。
                if (!sameCurrencyAmount) {
                    amount = amountFc.signum() > 0 && amountFc.compareTo(refundable) == 0 ? available : amount.min(available);
                }
                BigDecimal qty = Decimals.sum(rows, Row::qty);
                BigDecimal availableShare = balance.share().max(BigDecimal.ZERO);
                if (refundable.compareTo(OrderLineAmounts.orderBalance(source)) != 0) {
                    // 手调过入库优惠时，实际退款和优惠均按可退数量分摊，不随订单内、超收的冲回次序变化。
                    share = OrderLineAmounts.portion(availableShare, qty, source.netQty());
                    shares = rows.stream().map(Row::qty).toList();
                } else {
                    share = qty.compareTo(source.netQty()) == 0 ? availableShare : share.min(availableShare);
                }
                // 留给下次退货的税额也不能大于其价税合计。
                taxAmount = tax(amount, source.getTaxRate()).min(vat).max(vat.subtract(available.subtract(amount)));
            }
            List<BigDecimal> amounts = sameCurrencyAmount ? net : Allocations.allocate(amount, net, 2);
            List<BigDecimal> taxes = Allocations.allocate(taxAmount, amounts, 2);
            List<BigDecimal> baseShares = Allocations.allocate(share, shares, 2);
            List<BigDecimal> netShares = Allocations.allocate(netDiscount(share, source.getTaxRate(), balance), baseShares, 2);
            for (int i = 0; i < rows.size(); i++) {
                values.set(rows.get(i).index(), new Value(net.get(i), amounts.get(i), taxes.get(i), baseShares.get(i), netShares.get(i)));
            }
        }
        return new Result(values, adjust, adjustments);
    }
}
