ALTER TABLE scm_order_item ADD COLUMN gross_unit_price DECIMAL(18, 4) DEFAULT NULL COMMENT '普通未执行部分的整单优惠前单价' AFTER price;
-- 已改价的行保留最近生效的单价。促销前原价只有与整行优惠前金额相符时才可直接使用。
UPDATE scm_order_item SET gross_unit_price = COALESCE((
    SELECT ci.new_price FROM scm_order_change_item ci JOIN scm_order_change c
      ON c.id = ci.change_id AND c.tenant_id = ci.tenant_id
    WHERE ci.order_item_id = scm_order_item.id AND ci.tenant_id = scm_order_item.tenant_id
      AND c.order_id = scm_order_item.order_id AND c.status = 'APPROVED' AND ci.new_price IS NOT NULL
    ORDER BY c.version DESC, ci.id DESC LIMIT 1
), CASE WHEN ROUND(orig_price * qty, 2) = amount + discount_share THEN orig_price
        WHEN qty > 0 THEN ROUND((amount + discount_share) / qty, 4) ELSE price END)
WHERE gross_unit_price IS NULL AND discount_share <> 0;
-- replenish_qty 是累计退货中选择补发的数量，已经补过的不会从中扣除。单独保留尚待补发的订单内部分。
ALTER TABLE scm_order_item ADD COLUMN pending_replenish_qty DECIMAL(18, 4) NOT NULL DEFAULT 0 COMMENT '尚待补发或补收的订单内数量' AFTER replenish_qty;
ALTER TABLE scm_order_item ADD COLUMN pending_replenish_amount DECIMAL(18, 2) NOT NULL DEFAULT 0 COMMENT '待补部分的订单口径金额（订单币种）' AFTER pending_replenish_qty;
ALTER TABLE scm_order_item ADD COLUMN pending_replenish_share DECIMAL(18, 2) NOT NULL DEFAULT 0 COMMENT '待补部分的整单优惠分摊额（订单币种）' AFTER pending_replenish_amount;
ALTER TABLE scm_order_item ADD COLUMN refund_order_amount DECIMAL(18, 2) NOT NULL DEFAULT 0 COMMENT '已退款部分的订单口径金额（订单币种）' AFTER pending_replenish_share;
ALTER TABLE scm_order_item ADD COLUMN refund_order_share DECIMAL(18, 2) NOT NULL DEFAULT 0 COMMENT '已退款部分的整单优惠分摊额（订单币种）' AFTER refund_order_amount;
-- 已退款的部分不参与后续退补。无入库调整时直接取退款原币。
-- 先退款再改价的本币采购，若退款前的入库均使用同一单价且逐行无尾差，可由入库记录还原退款对应的订单金额。
-- 旧记录若混合过多种价格、优惠或汇率且无法确定，才按历史数量比例估算，另见升级说明核对语句 9。
-- 不改变 return_amount、receipt_adjust、done_amount、done_share 或任何历史财务单据。
UPDATE scm_order_item SET refund_order_amount =
    CASE WHEN receipt_adjust = 0 THEN LEAST(GREATEST(0, done_amount), GREATEST(0, return_amount))
         ELSE COALESCE((
             SELECT ROUND(h.unit_price * scm_order_item.return_qty, 2)
             FROM (
                 SELECT di.tenant_id, d.order_id, di.order_item_id, MIN(di.price) AS unit_price, SUM(di.qty) AS received_qty
                 FROM scm_trade_doc_item di
                 JOIN scm_trade_doc d ON d.id = di.doc_id AND d.tenant_id = di.tenant_id
                 JOIN (
                     SELECT r.tenant_id, t.order_id, r.order_item_id, MAX(r.doc_id) AS last_return_id
                     FROM scm_trade_doc_item r JOIN scm_trade_doc t ON t.id = r.doc_id AND t.tenant_id = r.tenant_id
                     WHERE t.kind = 'PURCHASE_RETURN' AND t.replenish = 0
                     GROUP BY r.tenant_id, t.order_id, r.order_item_id
                 ) ret ON ret.tenant_id = di.tenant_id AND ret.order_id = d.order_id
                      AND ret.order_item_id = di.order_item_id AND di.doc_id < ret.last_return_id
                 WHERE d.kind = 'PURCHASE_IN'
                 GROUP BY di.tenant_id, d.order_id, di.order_item_id
                 HAVING MIN(di.price) = MAX(di.price) AND MIN(d.exchange_rate) = 1 AND MAX(d.exchange_rate) = 1
                    AND MAX(ABS(di.qty * di.price - ROUND(di.qty * di.price, 2))) = 0
             ) h
             WHERE h.tenant_id = scm_order_item.tenant_id AND h.order_id = scm_order_item.order_id
               AND h.order_item_id = scm_order_item.id AND scm_order_item.replenish_qty = 0
               AND scm_order_item.discount_share = 0 AND h.received_qty >= scm_order_item.return_qty
               AND h.unit_price * scm_order_item.return_qty <= scm_order_item.done_amount
         ), ROUND(GREATEST(0, done_amount) * (return_qty - replenish_qty) / (done_qty - replenish_qty), 2)) END,
    refund_order_share = ROUND(GREATEST(0, done_share) * (return_qty - replenish_qty) / (done_qty - replenish_qty), 2)
WHERE return_qty > replenish_qty AND done_qty > replenish_qty AND refund_order_amount = 0 AND refund_order_share = 0;
-- 旧单按确认顺序还原执行数量峰值。先补后发时，峰值与当前执行数量之差即待补数量，超发不计入。
-- 退款不重新打开订单。金额只分配剩余订单原币余额，不改写已入账的历史单据或执行金额。
UPDATE scm_order_item SET pending_replenish_qty = LEAST(qty - done_qty + replenish_qty, replenish_qty,
    GREATEST(0, COALESCE((
        SELECT MAX(h.executed_qty)
        FROM (
            SELECT di.tenant_id, di.order_item_id,
                   SUM(CASE WHEN d.kind IN ('PURCHASE_IN', 'SALES_OUT') THEN di.qty ELSE -di.qty END)
                       OVER (PARTITION BY di.tenant_id, di.order_item_id ORDER BY di.doc_id, di.id) AS executed_qty
            FROM scm_trade_doc_item di JOIN scm_trade_doc d ON d.id = di.doc_id AND d.tenant_id = di.tenant_id
            WHERE d.kind IN ('PURCHASE_IN', 'SALES_OUT') OR d.replenish = 1
        ) h
        WHERE h.tenant_id = scm_order_item.tenant_id AND h.order_item_id = scm_order_item.id
    ), 0) - done_qty + replenish_qty))
WHERE replenish_qty > 0 AND qty - done_qty + replenish_qty > 0 AND pending_replenish_qty = 0
  AND EXISTS (SELECT 1 FROM scm_order o WHERE o.tenant_id = scm_order_item.tenant_id AND o.id = scm_order_item.order_id AND o.status IN ('PARTIAL', 'APPROVED'));
-- 旧单没有逐行原币成交记录。扣除按现价计算的普通未执行金额，余额留给待补部分，剩余优惠按未执行数量分配。
UPDATE scm_order_item SET pending_replenish_amount = GREATEST(0,
    amount - done_amount - ROUND((qty - done_qty + replenish_qty - pending_replenish_qty) * price, 2)),
    pending_replenish_share = ROUND(GREATEST(0, discount_share - done_share) * pending_replenish_qty / (qty - done_qty + replenish_qty), 2)
WHERE pending_replenish_qty > 0 AND qty - done_qty + replenish_qty > 0 AND pending_replenish_amount = 0 AND pending_replenish_share = 0;
