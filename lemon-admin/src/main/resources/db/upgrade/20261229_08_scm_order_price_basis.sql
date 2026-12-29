ALTER TABLE scm_order_item ADD COLUMN price_start_qty DECIMAL(18, 4) NOT NULL DEFAULT 0 COMMENT '上次改价时已执行及待补的固定数量' AFTER gross_unit_price;
ALTER TABLE scm_order_item ADD COLUMN price_start_amount DECIMAL(18, 2) NOT NULL DEFAULT 0 COMMENT '上次改价时已执行及待补的优惠前金额' AFTER price_start_qty;
ALTER TABLE scm_order_item ADD COLUMN executed_gross_price DECIMAL(26, 12) DEFAULT NULL COMMENT '可退部分的加权优惠前单价' AFTER price_start_amount;
ALTER TABLE scm_order_item ADD COLUMN pending_gross_price DECIMAL(26, 12) DEFAULT NULL COMMENT '待补部分的加权优惠前单价' AFTER executed_gross_price;

-- 旧变更单没有生效时的执行进度。曾明确改价的行从升级时的执行及待补数量起算，保留现有行总额。
-- 同价扩缩、只改交期和只调优惠的行仍从零累计。所有回填均不改写历史单据、价格记忆及结算金额。
UPDATE scm_order_item SET price_start_qty = LEAST(qty, done_qty - replenish_qty + pending_replenish_qty)
WHERE price_start_qty = 0 AND done_qty - replenish_qty + pending_replenish_qty > 0
  AND (amount + discount_share <> ROUND(qty * COALESCE(gross_unit_price, price), 2)
       OR EXISTS (SELECT 1 FROM scm_trade_doc_item di JOIN scm_trade_doc d ON d.id = di.doc_id AND d.tenant_id = di.tenant_id
                  WHERE di.tenant_id = scm_order_item.tenant_id AND di.order_item_id = scm_order_item.id AND d.order_id = scm_order_item.order_id
                    AND d.kind IN ('PURCHASE_IN', 'SALES_OUT')
                    AND di.gross_price <> ROUND(COALESCE(scm_order_item.gross_unit_price, scm_order_item.price) * d.exchange_rate, 4)))
  AND EXISTS (SELECT 1 FROM scm_order_change_item ci JOIN scm_order_change c ON c.id = ci.change_id AND c.tenant_id = ci.tenant_id
              WHERE ci.tenant_id = scm_order_item.tenant_id AND ci.order_item_id = scm_order_item.id AND c.order_id = scm_order_item.order_id
                AND c.status = 'APPROVED' AND ci.action = 'MODIFY' AND ci.old_price <> ci.new_price);
-- 仅改过一次单价、没有退货且执行记录完整，可按原单价确认定价前已执行数量。
-- 改价后又入库的部分属于新价格段，不能将其累计尾差固化为下一次扩单的起点。
UPDATE scm_order_item SET price_start_qty = COALESCE((
    SELECT SUM(di.qty)
    FROM scm_trade_doc_item di JOIN scm_trade_doc d ON d.id = di.doc_id AND d.tenant_id = di.tenant_id
    WHERE di.tenant_id = scm_order_item.tenant_id AND di.order_item_id = scm_order_item.id
      AND d.order_id = scm_order_item.order_id AND d.kind IN ('PURCHASE_IN', 'SALES_OUT')
      AND di.gross_price <> ROUND(COALESCE(scm_order_item.gross_unit_price, scm_order_item.price) * d.exchange_rate, 4)
), price_start_qty)
WHERE price_start_qty > 0 AND price_start_amount = 0 AND return_qty = 0 AND done_qty <= qty
  AND (SELECT COUNT(*) FROM scm_order_change_item ci JOIN scm_order_change c ON c.id = ci.change_id AND c.tenant_id = ci.tenant_id
       WHERE ci.tenant_id = scm_order_item.tenant_id AND ci.order_item_id = scm_order_item.id AND c.order_id = scm_order_item.order_id
         AND c.status = 'APPROVED' AND ci.action = 'MODIFY' AND ci.old_price <> ci.new_price) = 1
  AND done_qty = (SELECT SUM(di.qty) FROM scm_trade_doc_item di JOIN scm_trade_doc d ON d.id = di.doc_id AND d.tenant_id = di.tenant_id
       WHERE di.tenant_id = scm_order_item.tenant_id AND di.order_item_id = scm_order_item.id
         AND d.order_id = scm_order_item.order_id AND d.kind IN ('PURCHASE_IN', 'SALES_OUT')
         AND di.gross_price IS NOT NULL AND d.exchange_rate >= 1);
UPDATE scm_order_item SET price_start_amount = GREATEST(0, amount + discount_share - ROUND((qty - price_start_qty) * COALESCE(gross_unit_price, price), 2))
WHERE price_start_qty > 0 AND price_start_amount = 0;

-- 已改价时先将逐行本位币单价折回原币并保留 4 位，再按数量加权，不能按舍入后的行金额反推单价。
-- 汇率不小于 1 时可唯一还原原币单价。其余或历史记录不完整时，在下文按原币余额估算。
UPDATE scm_order_item SET executed_gross_price = CASE WHEN price_start_qty = 0 THEN COALESCE(gross_unit_price, price)
    ELSE (SELECT h.unit_price FROM (
              SELECT tenant_id, order_id, order_item_id, SUM(qty) AS qty, MAX(doc_id) AS last_doc,
                     MIN(price_fc) AS low_price, MAX(price_fc) AS high_price,
                     ROUND(CAST(SUM(qty * price_fc) AS DECIMAL(50, 12)) / NULLIF(SUM(qty), 0), 12) AS unit_price
              FROM (
                  SELECT di.tenant_id, d.order_id, di.order_item_id, di.doc_id, di.qty,
                         CASE WHEN d.exchange_rate >= 1 THEN ROUND(CAST(di.gross_price AS DECIMAL(48, 20)) / d.exchange_rate, 4) END AS price_fc
                  FROM scm_trade_doc_item di JOIN scm_trade_doc d ON d.id = di.doc_id AND d.tenant_id = di.tenant_id
                  WHERE d.kind IN ('PURCHASE_IN', 'SALES_OUT')
              ) priced
              GROUP BY tenant_id, order_id, order_item_id
              HAVING COUNT(price_fc) = COUNT(*)
          ) h
          WHERE h.tenant_id = scm_order_item.tenant_id AND h.order_id = scm_order_item.order_id AND h.order_item_id = scm_order_item.id
            AND (h.low_price = h.high_price OR (h.qty = scm_order_item.done_qty AND h.qty <= scm_order_item.qty
              AND h.last_doc < COALESCE((
                  SELECT MIN(ri.doc_id) FROM scm_trade_doc_item ri JOIN scm_trade_doc r ON r.id = ri.doc_id AND r.tenant_id = ri.tenant_id
                  WHERE ri.tenant_id = h.tenant_id AND ri.order_item_id = h.order_item_id AND r.order_id = h.order_id
                    AND r.kind IN ('PURCHASE_RETURN', 'SALES_RETURN')
              ), 9223372036854775807)))) END
WHERE executed_gross_price IS NULL AND pending_gross_price IS NULL AND (done_qty > return_qty OR pending_replenish_qty > 0);

-- 旧单存在混价或缺少原币单价时，分别按待补、可退的订单原币余额估算，扣除已退款和超发。
UPDATE scm_order_item SET pending_gross_price = COALESCE(executed_gross_price,
    LEAST(99999999999999.9999, ROUND(CAST(pending_replenish_amount + pending_replenish_share AS DECIMAL(38, 12)) / pending_replenish_qty, 12)))
WHERE pending_replenish_qty > 0 AND pending_gross_price IS NULL;
UPDATE scm_order_item SET executed_gross_price = NULL WHERE done_qty - return_qty <= GREATEST(0, done_qty - replenish_qty - qty);
UPDATE scm_order_item SET executed_gross_price = LEAST(99999999999999.9999, ROUND(CAST(GREATEST(0,
    LEAST(done_amount, amount) + done_share - refund_order_amount - refund_order_share) AS DECIMAL(38, 12))
    / (done_qty - return_qty - GREATEST(0, done_qty - replenish_qty - qty)), 12))
WHERE done_qty - return_qty > GREATEST(0, done_qty - replenish_qty - qty) AND executed_gross_price IS NULL;
