package com.lemon.erp.modules.scm.service;

import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.util.Decimals;
import com.lemon.erp.modules.scm.entity.ScmOrderItem;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

import static com.lemon.erp.modules.scm.model.ScmConstants.amount;

/**
 * 订单行金额的分批计算与变更重新分摊，金额均为订单币种的含税金额。
 * 已执行、退回待补和普通未执行的数量分别计价。退货未指定原执行批次，按剩余执行净额分摊。
 * 试算与正式单均在数量更新后计算本次金额，依次回写到订单行副本或已锁定的订单行。
 */
public final class OrderLineAmounts {

    private OrderLineAmounts() {
    }

    /** 以剩余金额按量分摊，最后一批结清。 */
    static BigDecimal portion(BigDecimal balance, BigDecimal qty, BigDecimal remaining) {
        if (qty.signum() <= 0 || remaining.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        return qty.compareTo(remaining) >= 0 ? balance : balance.multiply(qty).divide(remaining, 2, RoundingMode.HALF_UP);
    }

    /** 尚待补收 / 补发的订单内部分。退补累计量 replenishQty 包含已补过的数量，不能用作待补量。 */
    record Pending(BigDecimal qty, BigDecimal amount, BigDecimal share, BigDecimal price) {
        static Pending of(ScmOrderItem item) {
            return new Pending(Decimals.nz(item.getPendingReplenishQty()), Decimals.nz(item.getPendingReplenishAmount()),
                    Decimals.nz(item.getPendingReplenishShare()), item.getPendingGrossPrice());
        }

        Pending take(BigDecimal limit) {
            // 净额与优惠分别取整会把两笔半分都进位，分批补回时必须保留原价合计。
            BigDecimal net = portion(amount, limit, qty);
            BigDecimal gross = portion(amount.add(share), limit, qty);
            return new Pending(qty.min(limit), net, gross.subtract(net), price);
        }

        Pending minus(Pending part) {
            return new Pending(qty.subtract(part.qty), amount.subtract(part.amount), share.subtract(part.share), price);
        }

        /** 保留本单未涉及的余额，防止拆行改变下张单的计价依据。 */
        Pending takeWithin(Pending initial, BigDecimal total, BigDecimal limit) {
            return minus(initial.minus(initial.take(total))).take(limit);
        }
    }

    /** 待补是未完成数量的子集，完结时数量、金额与优惠必须同时清零。 */
    static void checkPending(ScmOrderItem item) {
        Pending pending = Pending.of(item);
        if (pending.qty().signum() < 0 || pending.qty().compareTo(item.remainingQty()) > 0
                || pending.amount().signum() < 0 || pending.share().signum() < 0
                || (pending.qty().signum() == 0 && (pending.amount().signum() != 0 || pending.share().signum() != 0))) {
            throw new BizException("scm.error.orderStatusHasChangedRefresh");
        }
    }

    /** 单价独立于金额分摊。只有两部分都有数量且单价不同才加权，中间结果保留 12 位。 */
    private static BigDecimal weighted(BigDecimal price, BigDecimal qty, BigDecimal other, BigDecimal otherQty) {
        if (qty.signum() == 0 || price == null) {
            return other;
        }
        if (otherQty.signum() == 0 || price.compareTo(other) == 0) {
            return price;
        }
        return price.multiply(qty).add(other.multiply(otherQty)).divide(qty.add(otherQty), 12, RoundingMode.HALF_UP);
    }

    enum Action { SHIP, REFUND, REPLENISH }

    /**
     * 一笔单据的实际金额、显示优惠和对应的订单口径金额、优惠，及执行后的待补余额。
     * 退款不改变执行进度，另记已退款的订单口径，后续退补才能排除这些已退款的历史价格。
     */
    record Posting(BigDecimal amount, BigDecimal share, BigDecimal orderAmount, BigDecimal orderShare, Pending pending, Action action,
                   boolean includesReplenishment, BigDecimal grossPrice, BigDecimal executedPrice) {
        void applyTo(ScmOrderItem item) {
            item.setExecutedGrossPrice(executedPrice);
            if (action == Action.REFUND) {
                item.setRefundOrderAmount(refundedBasis(item).add(orderAmount));
                item.setRefundOrderShare(Decimals.nz(item.getRefundOrderShare()).add(orderShare));
                item.setReturnAmount(Decimals.nz(item.getReturnAmount()).add(amount));
                return;
            }
            boolean replenish = action == Action.REPLENISH;
            item.setDoneAmount(Decimals.nz(item.getDoneAmount()).add(replenish ? orderAmount.negate() : orderAmount));
            item.setDoneShare(Decimals.nz(item.getDoneShare()).add(replenish ? orderShare.negate() : orderShare));
            if (replenish) {
                item.setReceiptAdjust(Decimals.nz(item.getReceiptAdjust()).add(orderAmount).subtract(amount));
            }
            item.setPendingGrossPrice(pending.qty().signum() == 0 ? null : pending.price());
            item.setPendingReplenishQty(pending.qty());
            item.setPendingReplenishAmount(pending.amount());
            item.setPendingReplenishShare(pending.share());
        }
    }

    private static BigDecimal refundedBasis(ScmOrderItem item) {
        return item.getRefundOrderAmount() == null ? Decimals.nz(item.getReturnAmount()) : item.getRefundOrderAmount();
    }

    /** 已执行且尚未退款的订单口径金额，不含入库时另改的优惠。 */
    static BigDecimal orderBalance(ScmOrderItem item) {
        return Decimals.nz(item.getDoneAmount()).subtract(refundedBasis(item)).max(BigDecimal.ZERO);
    }

    private static BigDecimal orderShareBalance(ScmOrderItem item) {
        return Decimals.nz(item.getDoneShare()).subtract(Decimals.nz(item.getRefundOrderShare())).max(BigDecimal.ZERO);
    }

    /** 当前计价段只分摊变更时尚未执行的净额。先折成四位单价再乘数量会在大批量时放大尾差。 */
    private static BigDecimal segmentNet(ScmOrderItem item, BigDecimal qty) {
        return portion(item.getAmount().subtract(Decimals.nz(item.getSettlementStartAmount())), qty,
                item.getQty().subtract(Decimals.nz(item.getSettlementStartQty())));
    }

    static Posting shipment(ScmOrderItem item, BigDecimal qty) {
        return shipment(item, qty, null, qty);
    }

    /** 先按整张单据确定此次要补的金额，保留本次未补的部分，再在各行之间分配。 */
    private static Pending restore(Pending pending, BigDecimal inside, ScmOrderItem before, BigDecimal total) {
        if (before == null || pending.qty().signum() == 0) {
            return pending.take(inside);
        }
        return pending.takeWithin(Pending.of(before), total, inside);
    }

    /** 同单拆行应与合并录入等额。独立单据仍分别取整，最后一批或关单结清。 */
    private static BigDecimal netWithin(BigDecimal net, BigDecimal gross, BigDecimal available, BigDecimal share) {
        return net.min(available).min(gross).max(gross.subtract(share)).max(BigDecimal.ZERO);
    }

    /** 按单价执行的普通量和超量各自从本单的第一件起算，累计舍入的差额即本行金额。 */
    private static BigDecimal pricedIncrement(BigDecimal qty, BigDecimal previous, BigDecimal price) {
        if (qty.signum() == 0 || previous.signum() <= 0) {
            return amount(qty, price);
        }
        return amount(previous.add(qty), price).subtract(amount(previous, price));
    }

    private static Pending discounted(ScmOrderItem item, Pending pending, BigDecimal regular, BigDecimal open,
                                      BigDecimal openAmount, BigDecimal openShare, ScmOrderItem before, BigDecimal total) {
        BigDecimal price = grossPrice(item);
        BigDecimal previous = item.getQty().subtract(open);
        BigDecimal start = previous;
        BigDecimal posted = BigDecimal.ZERO;
        if (before != null) {
            Pending initial = Pending.of(before);
            start = shippedQty(before).add(initial.qty());
            posted = Decimals.nz(item.getDoneAmount()).add(pending.amount())
                    .subtract(Decimals.nz(before.getDoneAmount())).subtract(initial.amount());
            // 先算本单中尚未分配的全部原价、净额和优惠，避免首行提前用掉后续行所需的一分钱。
            BigDecimal end = shippedQty(before).add(total);
            if (end.compareTo(item.getQty()) < 0) {
                BigDecimal gross = grossIncrement(item, pending, end, price).min(openAmount.add(openShare));
                BigDecimal due = segmentNet(item, end.subtract(start)).subtract(posted);
                openAmount = netWithin(due, gross, openAmount, openShare);
                openShare = gross.subtract(openAmount);
            }
        }
        BigDecimal progress = previous.add(regular);
        BigDecimal gross = grossIncrement(item, pending, progress, price).min(openAmount.add(openShare));
        BigDecimal due = segmentNet(item, progress.subtract(start)).subtract(posted);
        BigDecimal net = netWithin(due, gross, openAmount, openShare);
        return new Pending(regular, net, gross.subtract(net), price);
    }

    /** 先补回退货时冲减的金额及分摊额，再按现价履行普通未执行部分。before 是本张单据首行执行前的快照。 */
    static Posting shipment(ScmOrderItem item, BigDecimal qty, ScmOrderItem before, BigDecimal total) {
        BigDecimal previous = shippedQty(item).subtract(qty);
        BigDecimal start = before == null ? previous : shippedQty(before);
        BigDecimal remaining = item.getQty().subtract(previous).max(BigDecimal.ZERO);
        BigDecimal inside = qty.min(remaining);
        Pending pending = Pending.of(item);
        Pending restored = restore(pending, inside, before, total);
        Pending left = pending.minus(restored);
        BigDecimal regular = inside.subtract(restored.qty());
        BigDecimal open = remaining.subtract(pending.qty());
        BigDecimal balance = item.getAmount() == null ? amount(remaining, item.getPrice())
                : item.getAmount().subtract(Decimals.nz(item.getDoneAmount())).max(BigDecimal.ZERO);
        BigDecimal shareBalance = Decimals.nz(item.getDiscountShare()).subtract(Decimals.nz(item.getDoneShare())).max(BigDecimal.ZERO);
        BigDecimal openAmount = balance.subtract(pending.amount()).max(BigDecimal.ZERO);
        BigDecimal openShare = shareBalance.subtract(pending.share()).max(BigDecimal.ZERO);
        BigDecimal price = grossPrice(item);
        BigDecimal normal;
        BigDecimal normalShare;
        if (regular.signum() == 0) {
            normal = BigDecimal.ZERO;
            normalShare = BigDecimal.ZERO;
        } else if (regular.compareTo(open) >= 0) {
            normal = openAmount;
            normalShare = openShare;
        } else if (item.getAmount() != null && Decimals.nz(item.getDiscountShare()).signum() > 0) {
            Pending allocation = discounted(item, pending, regular, open, openAmount, openShare, before, total);
            normal = allocation.amount();
            normalShare = allocation.share();
        } else {
            BigDecimal priorPending = before == null ? BigDecimal.ZERO : Decimals.nz(before.getPendingReplenishQty());
            normal = pricedIncrement(regular, previous.subtract(start).subtract(priorPending), item.getPrice());
            normalShare = portion(openShare, regular, open);
        }
        BigDecimal excess = pricedIncrement(qty.subtract(inside), previous.subtract(start.max(item.getQty())), item.getPrice());
        BigDecimal net = (inside.signum() == 0 ? BigDecimal.ZERO : restored.amount().add(normal).min(balance))
                .add(excess);
        BigDecimal share = restored.share().add(normalShare).min(shareBalance);
        // 超发按现价另计，不并入订单内的可退均价。已退款的数量也不参与后续退补。
        BigDecimal gross = weighted(restored.price(), restored.qty(), price, qty.subtract(restored.qty()));
        BigDecimal insidePrice = weighted(restored.price(), restored.qty(), price, regular);
        BigDecimal prior = item.getDoneQty().subtract(Decimals.nz(item.getReturnQty())).subtract(qty);
        BigDecimal executed = inside.signum() == 0 ? item.getExecutedGrossPrice()
                : weighted(item.getExecutedGrossPrice(), prior, insidePrice, inside);
        return new Posting(net, share, net, share, left, Action.SHIP, restored.qty().signum() > 0, gross, executed);
    }

    /** 退款先冲订单内数量，退补先冲超发。超发中已经退掉的部分不能再计入可退均价。 */
    private static BigDecimal returnableExcess(ScmOrderItem item, BigDecimal shipped, BigDecimal returnable) {
        return shipped.subtract(item.getQty()).max(BigDecimal.ZERO).min(returnable);
    }

    /** 扩量不得小于已执行数量，因此原超发全部纳入订单。仍可退的超发沿用变更前的约定价。 */
    static BigDecimal absorbedPrice(ScmOrderItem item) {
        BigDecimal net = item.netQty();
        BigDecimal excess = returnableExcess(item, shippedQty(item), net);
        if (excess.signum() == 0) {
            return item.getExecutedGrossPrice();
        }
        return weighted(item.getExecutedGrossPrice(), net.subtract(excess), grossPrice(item), excess);
    }

    /** 超发按当时的成交价另计，没有另扣整单优惠。扩量时保留其实际金额，不能把价差加到新增数量上。 */
    static boolean hasDiscountedExcess(ScmOrderItem item) {
        return shippedQty(item).compareTo(item.getQty()) > 0 && item.getPrice().compareTo(grossPrice(item)) != 0;
    }

    /** 退款不会重新打开订单，退补则先冲销真实超发，再把订单内的冲减转入待补余额。 */
    static Posting returned(ScmOrderItem item, BigDecimal qty, boolean replenish) {
        return returned(item, qty, replenish, null, qty);
    }

    static Posting returned(ScmOrderItem item, BigDecimal qty, boolean replenish, ScmOrderItem before, BigDecimal total) {
        BigDecimal netBefore = item.netQty().add(qty);
        BigDecimal shippedBefore = replenish ? shippedQty(item).add(qty) : shippedQty(item);
        BigDecimal balance = refundableBalance(item);
        BigDecimal done = Decimals.nz(item.getDoneAmount());
        BigDecimal available = orderBalance(item);
        BigDecimal availableShare = orderShareBalance(item);
        // 退款优先冲订单内部分，退补优先冲超发。只有真正重新打开的订单内数量才转为待补。
        BigDecimal excess = returnableExcess(item, shippedBefore, netBefore);
        BigDecimal excessAmount = excess.signum() > 0 ? done.subtract(item.getAmount()).max(BigDecimal.ZERO).min(available) : BigDecimal.ZERO;
        BigDecimal regularBefore = netBefore.subtract(excess);
        BigDecimal regular = replenish ? qty.subtract(excess).max(BigDecimal.ZERO) : qty.min(regularBefore);
        BigDecimal regularBalance = available.subtract(excessAmount);
        Pending regularPool = new Pending(regularBefore, regularBalance, availableShare, item.getExecutedGrossPrice());
        Pending part = regularPool.take(regular);
        BigDecimal extra = qty.subtract(regular);
        BigDecimal extraDone = portion(excessAmount, extra, excess);
        if (before != null && total.compareTo(qty) > 0) {
            BigDecimal initialNet = before.netQty();
            BigDecimal initialExcess = returnableExcess(before, shippedQty(before), initialNet);
            BigDecimal initialDone = Decimals.nz(before.getDoneAmount());
            BigDecimal initialBalance = orderBalance(before);
            BigDecimal initialExtra = initialExcess.signum() > 0
                    ? initialDone.subtract(before.getAmount()).max(BigDecimal.ZERO).min(initialBalance) : BigDecimal.ZERO;
            BigDecimal initialRegular = initialNet.subtract(initialExcess);
            if (regular.signum() > 0) {
                Pending initial = new Pending(initialRegular, initialBalance.subtract(initialExtra), orderShareBalance(before),
                        before.getExecutedGrossPrice());
                part = regularPool.takeWithin(initial, replenish ? total.subtract(initialExcess) : total, regular);
            }
            if (extra.signum() > 0) {
                // 超量没有优惠，也不转为待补。留足本单不退的超量金额后才在明细间分配。
                BigDecimal totalExtra = replenish ? total.min(initialExcess) : total.subtract(initialRegular);
                BigDecimal reserve = initialExtra.subtract(portion(initialExtra, totalExtra, initialExcess));
                extraDone = portion(excessAmount.subtract(reserve), extra, excess.subtract(initialExcess.subtract(totalExtra)));
            }
        }
        BigDecimal regularDone = part.amount();
        BigDecimal reversed = regularDone.add(extraDone);
        BigDecimal share = part.share();
        // 只在曾改过入库优惠且尚未退清差额时按实际入库净额分摊，避免冲减已退款的差额。
        BigDecimal actual = reversed;
        BigDecimal displayShare = share;
        ScmOrderItem initial = before == null ? item : before;
        BigDecimal original = refundableBalance(initial);
        BigDecimal basis = orderBalance(initial);
        if (original.compareTo(basis) != 0) {
            // 同一单的后续行沿用最初的分摊依据，即使某一行恰好结清价差也不改为按订单价退。
            BigDecimal returnable = before == null ? netBefore : before.netQty();
            BigDecimal reserve = original.subtract(portion(original, total, returnable));
            BigDecimal unreturned = returnable.subtract(total).max(BigDecimal.ZERO);
            actual = portion(balance.subtract(reserve).max(BigDecimal.ZERO), qty, netBefore.subtract(unreturned));
            // 订单内和超量的冲回次序不同，不能用每行冲回额减实际退款推算优惠。
            // 原币估算按量分配，原单齐全时 TradeBaseAmounts 使用实际过账的优惠余额。
            BigDecimal discount = orderShareBalance(initial).add(basis).subtract(original).max(BigDecimal.ZERO);
            BigDecimal prior = returnable.subtract(netBefore);
            displayShare = portion(discount, prior.add(qty), returnable).subtract(portion(discount, prior, returnable));
        }
        if (item.getDoneAmount() == null && Decimals.nz(item.getReceiptAdjust()).signum() == 0 && Decimals.nz(item.getReturnAmount()).signum() == 0) {
            actual = amount(qty, item.getPrice());
        }
        Pending pending = Pending.of(item);
        BigDecimal executed = item.getExecutedGrossPrice() == null ? grossPrice(item) : item.getExecutedGrossPrice();
        BigDecimal gross = weighted(executed, regular, grossPrice(item), qty.subtract(regular));
        BigDecimal left = regularBefore.compareTo(regular) == 0 ? null : executed;
        if (!replenish) {
            return new Posting(actual, displayShare, reversed, share, pending, Action.REFUND, false, gross, left);
        }
        Pending next = new Pending(pending.qty().add(regular), pending.amount().add(regularDone), pending.share().add(share),
                weighted(pending.price(), pending.qty(), executed, regular));
        return new Posting(actual, displayShare, reversed, share, next, Action.REPLENISH, false, gross, left);
    }

    /** 单项金额查询沿用数量已更新、金额未更新的调用约定，整笔回写使用 Posting。 */
    public static BigDecimal outbound(ScmOrderItem item, BigDecimal qty) {
        return shipment(item, qty).amount();
    }

    public static BigDecimal outboundShare(ScmOrderItem item, BigDecimal qty) {
        return shipment(item, qty).share();
    }

    public static BigDecimal returned(ScmOrderItem item, BigDecimal qty) {
        return returned(item, qty, false).amount();
    }

    public static BigDecimal replenishDone(ScmOrderItem item, BigDecimal qty, BigDecimal returned) {
        return returned(item, qty, true).orderAmount();
    }

    public static BigDecimal replenishShare(ScmOrderItem item, BigDecimal qty) {
        return returned(item, qty, true).orderShare().negate();
    }

    /** 只有订单单价而没有执行信息时按优惠前单价估算。正式单按执行记录中的分摊额计算。 */
    public static BigDecimal returnShare(ScmOrderItem item, BigDecimal qty, BigDecimal amount) {
        if (Decimals.nz(item.getDiscountShare()).signum() == 0 && Decimals.nz(item.getReceiptAdjust()).signum() == 0) {
            return BigDecimal.ZERO;
        }
        return amount(qty, grossPrice(item)).subtract(amount).max(BigDecimal.ZERO);
    }

    /** 退款和关单冲减都不能超过尚未退回的实际净额。 */
    static BigDecimal refundableBalance(ScmOrderItem item) {
        return Decimals.nz(item.getDoneAmount()).add(Decimals.nz(item.getReceiptAdjust()))
                .subtract(Decimals.nz(item.getReturnAmount())).max(BigDecimal.ZERO);
    }

    private static BigDecimal settledNet(ScmOrderItem item, BigDecimal progress) {
        return Decimals.nz(item.getSettlementStartAmount())
                .add(segmentNet(item, progress.subtract(Decimals.nz(item.getSettlementStartQty()))));
    }

    /** 退补只在已执行与待补之间移动数量、金额。先合并两者计算当前段进度，再扣掉仍未补回的实际金额。 */
    public static BigDecimal closeAdjust(ScmOrderItem item) {
        return calculateCloseAdjust(item, false);
    }

    /**
     * 保留旧调用方传入的改价标记。只有缺少分摊起点的旧对象才需要它，已落库的订单以明细起点为准。
     * @deprecated 使用 {@link #closeAdjust(ScmOrderItem)} 并提供明细的结算起点。
     */
    @Deprecated
    public static BigDecimal closeAdjust(ScmOrderItem item, boolean repriced) {
        return calculateCloseAdjust(item, repriced && item.getSettlementStartQty() == null
                && item.getSettlementStartAmount() == null && Decimals.nz(item.getDiscountShare()).signum() == 0);
    }

    private static BigDecimal calculateCloseAdjust(ScmOrderItem item, boolean legacyRepriced) {
        if (item.getAmount() == null || item.getQty() == null || item.getQty().signum() <= 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal shipped = shippedQty(item);
        if (shipped.signum() <= 0 || shipped.compareTo(item.getQty()) >= 0
                || item.getDoneQty().compareTo(Decimals.nz(item.getReturnQty())) <= 0) {
            return BigDecimal.ZERO;
        }
        Pending pending = Pending.of(item);
        BigDecimal progress = shipped.add(pending.qty());
        BigDecimal accrued = legacyRepriced ? item.getAmount().subtract(amount(item.getQty().subtract(progress), item.getPrice()))
                : settledNet(item, progress);
        BigDecimal expected = accrued.subtract(pending.amount());
        BigDecimal diff = expected.subtract(Decimals.nz(item.getDoneAmount())).setScale(2, RoundingMode.HALF_UP);
        return diff.max(refundableBalance(item).negate());
    }

    /**
     * 订单变更后的一行
     *
     * @param qty           变更后的数量
     * @param grossPrice    变更后的优惠前单价（没有整单优惠时即单价）
     * @param openQty       变更后未出入库的数量
     * @param doneAmount    已出入库金额
     * @param consumedShare 已出入库部分已分摊的整单优惠
     * @param keep          保持原金额、原分摊额不变（没有影响金额的变更，或已出完且没改的行）
     * @param keepAmount    keep 时的行金额
     * @param keepShare     keep 时的分摊额
     */
    public record ChangeLine(BigDecimal qty, BigDecimal grossPrice, BigDecimal openQty, BigDecimal doneAmount, BigDecimal consumedShare,
                             boolean keep, BigDecimal keepAmount, BigDecimal keepShare, BigDecimal openGross) {

        public ChangeLine(BigDecimal qty, BigDecimal grossPrice, BigDecimal openQty, BigDecimal doneAmount, BigDecimal consumedShare,
                          boolean keep, BigDecimal keepAmount, BigDecimal keepShare) {
            this(qty, grossPrice, openQty, doneAmount, consumedShare, keep, keepAmount, keepShare, null);
        }

        /** 新增的行 */
        public static ChangeLine added(BigDecimal qty, BigDecimal price) {
            return new ChangeLine(qty, price, qty, BigDecimal.ZERO, BigDecimal.ZERO, false, null, null);
        }

        /** 保持不变的行 */
        public static ChangeLine kept(BigDecimal amount, BigDecimal share) {
            return new ChangeLine(null, null, null, null, null, true, amount, Decimals.nz(share));
        }
    }

    /**
     * 变更后的行金额
     *
     * @param price 单价：未出入库部分的成交单价（4 位小数），keep 的行为 null（不变）
     */
    public record LineResult(BigDecimal amount, BigDecimal share, BigDecimal price) {
    }

    /**
     * 订单变更：已出入库的部分不变，未出入库部分 = 未出入库数量 × 优惠前单价，剩余的整单优惠（优惠 − 已出入库部分已分摊的 − 不变行的）
     * 按未出入库部分的金额比例分摊
     *
     * @param discount 变更后的整单优惠
     */
    public static List<LineResult> reallocate(List<ChangeLine> lines, BigDecimal discount) {
        BigDecimal off = Decimals.money(discount);
        if (off.signum() < 0) {
            throw new BizException("scm.error.wholeDiscountNegative");
        }
        BigDecimal fixed = BigDecimal.ZERO;
        List<BigDecimal> open = new ArrayList<>();
        for (ChangeLine l : lines) {
            if (l.keep()) {
                fixed = fixed.add(l.keepShare());
            } else {
                fixed = fixed.add(Decimals.nz(l.consumedShare()));
                open.add(l.openGross() != null ? l.openGross() : amount(l.openQty(), l.grossPrice()));
            }
        }
        BigDecimal pool = off.subtract(fixed);
        if (pool.signum() < 0) {
            throw new BizException("scm.error.wholeDiscountBelowDone", plain(fixed));
        }
        BigDecimal openTotal = Decimals.sum(open, a -> a);
        if (pool.compareTo(openTotal) > 0) {
            throw new BizException("scm.error.wholeDiscountExceedsOpen", plain(fixed.add(openTotal)));
        }
        List<BigDecimal> net = WholeDiscounts.allocate(open, pool);
        List<LineResult> result = new ArrayList<>(lines.size());
        int k = 0;
        for (ChangeLine l : lines) {
            if (l.keep()) {
                result.add(new LineResult(l.keepAmount(), l.keepShare(), null));
                continue;
            }
            BigDecimal gross = open.get(k);
            BigDecimal lineNet = net.get(k++);
            BigDecimal share = Decimals.nz(l.consumedShare()).add(gross.subtract(lineNet));
            BigDecimal amount = Decimals.nz(l.doneAmount()).add(lineNet);
            BigDecimal price = lineNet.compareTo(gross) == 0 || l.openQty().signum() == 0 ? l.grossPrice()
                    : lineNet.divide(l.openQty(), 4, RoundingMode.HALF_UP);
            result.add(new LineResult(amount, share, price));
        }
        return result;
    }

    /**
     * 已出入库部分已分摊的整单优惠（出入库时累计的 doneShare，不超过分摊额）；没有未完成数量时为全部分摊额
     *
     * @param item 变更前的订单行
     */
    public static BigDecimal consumedShare(ScmOrderItem item) {
        BigDecimal share = Decimals.nz(item.getDiscountShare());
        if (share.signum() == 0) {
            return BigDecimal.ZERO;
        }
        if (openQty(item, item.getQty()).signum() == 0) {
            return share;
        }
        BigDecimal done = Decimals.nz(item.getDoneShare());
        return done.signum() < 0 ? BigDecimal.ZERO : done.min(share);
    }

    /** 同一次定价的数量合并舍入一次，再扣掉已执行和待补的实际分摊额。改价只影响普通未执行部分。 */
    static BigDecimal openGross(ScmOrderItem item, BigDecimal regular, BigDecimal price) {
        if (regular.signum() == 0 || price.compareTo(grossPrice(item)) != 0 || hasDiscountedExcess(item)) {
            return amount(regular, price);
        }
        Pending pending = Pending.of(item);
        BigDecimal qty = shippedQty(item).add(pending.qty()).add(regular);
        return grossIncrement(item, pending, qty, price);
    }

    private static BigDecimal grossIncrement(ScmOrderItem item, Pending pending, BigDecimal qty, BigDecimal price) {
        BigDecimal target = Decimals.nz(item.getPriceStartAmount())
                .add(amount(qty.subtract(Decimals.nz(item.getPriceStartQty())), price));
        return target.subtract(Decimals.nz(item.getDoneAmount())).subtract(Decimals.nz(item.getDoneShare()))
                .subtract(pending.amount()).subtract(pending.share()).max(BigDecimal.ZERO);
    }

    /** 没有保存单价的旧行使用整行口径，不能用最后一批余额推断新增数量的价格。 */
    public static BigDecimal grossPrice(ScmOrderItem item) {
        if (item.getGrossUnitPrice() != null) {
            return item.getGrossUnitPrice();
        }
        BigDecimal share = Decimals.nz(item.getDiscountShare());
        if (share.signum() == 0 || item.getQty().signum() == 0) {
            return item.getPrice();
        }
        return item.getAmount().add(share).divide(item.getQty(), 4, RoundingMode.HALF_UP);
    }

    /** 已出入库数量（已完成 − 需要补发的退货） */
    public static BigDecimal shippedQty(ScmOrderItem item) {
        BigDecimal shipped = item.getDoneQty().subtract(Decimals.nz(item.getReplenishQty()));
        return shipped.signum() < 0 ? BigDecimal.ZERO : shipped;
    }

    /** 变更后未出入库的数量 */
    public static BigDecimal openQty(ScmOrderItem item, BigDecimal newQty) {
        BigDecimal open = newQty.subtract(shippedQty(item));
        return open.signum() < 0 ? BigDecimal.ZERO : open;
    }

    private static String plain(BigDecimal v) {
        return v.stripTrailingZeros().toPlainString();
    }
}
