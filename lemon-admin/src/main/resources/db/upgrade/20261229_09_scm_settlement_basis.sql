-- 08 已登记的库同样需要修正。只恢复计算依据，不修改已确认的数量、单据、历史账款和价格记忆。
ALTER TABLE scm_order_item ADD COLUMN settlement_start_qty DECIMAL(18, 4) NOT NULL DEFAULT 0 COMMENT '上次净额重分摊时已执行及待补的固定数量' AFTER price_start_amount;
ALTER TABLE scm_order_item ADD COLUMN settlement_start_amount DECIMAL(18, 2) NOT NULL DEFAULT 0 COMMENT '上次净额重分摊时已执行及待补的订单金额' AFTER settlement_start_qty;

-- 退款不重新打开订单。08 把有退款的行冻结在升级当天的已执行数量，可能多冻结一次舍入尾差。
-- 仅对一次明确改价、订单内正常执行且记录完整的行，按执行单据的先后及两段约定单价还原。
UPDATE scm_order_item SET price_start_qty = COALESCE((
    SELECT h.old_qty FROM (
        SELECT d.tenant_id, d.order_id, di.order_item_id, c.new_price,
               SUM(di.qty) AS total_qty, SUM(CASE WHEN di.gross_price = ROUND(c.old_price * d.exchange_rate, 4) THEN di.qty ELSE 0 END) AS old_qty,
               MAX(CASE WHEN di.gross_price = ROUND(c.old_price * d.exchange_rate, 4) THEN d.id END) AS last_old,
               MIN(CASE WHEN di.gross_price = ROUND(c.new_price * d.exchange_rate, 4) THEN d.id END) AS first_new
        FROM scm_trade_doc_item di
        JOIN scm_trade_doc d ON d.tenant_id = di.tenant_id AND d.id = di.doc_id
        JOIN (
            SELECT c.tenant_id, c.order_id, ci.order_item_id, MAX(ci.old_price) AS old_price, MAX(ci.new_price) AS new_price
            FROM scm_order_change c JOIN scm_order_change_item ci ON ci.tenant_id = c.tenant_id AND ci.change_id = c.id
            WHERE c.status = 'APPROVED' AND ci.action = 'MODIFY' AND ci.old_price <> ci.new_price
            GROUP BY c.tenant_id, c.order_id, ci.order_item_id HAVING COUNT(*) = 1
        ) c ON c.tenant_id = di.tenant_id AND c.order_id = d.order_id AND c.order_item_id = di.order_item_id
        WHERE d.kind IN ('PURCHASE_IN', 'SALES_OUT')
        GROUP BY d.tenant_id, d.order_id, di.order_item_id, c.new_price
        HAVING MIN(CASE WHEN d.exchange_rate > 0 AND di.gross_price IN
                    (ROUND(c.old_price * d.exchange_rate, 4), ROUND(c.new_price * d.exchange_rate, 4))
                    AND ROUND(c.old_price * d.exchange_rate, 4) <> ROUND(c.new_price * d.exchange_rate, 4) THEN 1 ELSE 0 END) = 1
    ) h
    WHERE h.tenant_id = scm_order_item.tenant_id AND h.order_id = scm_order_item.order_id AND h.order_item_id = scm_order_item.id
      AND h.total_qty = scm_order_item.done_qty AND h.last_old < h.first_new
      AND h.new_price = COALESCE(scm_order_item.gross_unit_price, scm_order_item.price)
), price_start_qty)
WHERE return_qty > 0 AND replenish_qty = 0 AND done_qty <= qty AND price_start_qty > 0;

UPDATE scm_order_item SET price_start_amount = GREATEST(0, amount + discount_share - ROUND((qty - price_start_qty) * COALESCE(gross_unit_price, price), 2))
WHERE return_qty > 0 AND replenish_qty = 0 AND done_qty <= qty AND price_start_qty > 0 AND price_start_qty < done_qty;

-- 先按收发、退款顺序找出可退数量最后一次归零的时点，之后的部分退款不改变同价批次的可退单价。
-- 汇率低于 1 时不能直接除回原币。若只改价一次，且两种价格折算后仍可区分，则使用明确匹配的约定价。
UPDATE scm_order_item SET executed_gross_price = COALESCE((
    SELECT h.unit_price FROM (
        SELECT r.tenant_id, r.order_id, r.order_item_id, SUM(r.issued) AS issued_qty, SUM(r.refunded) AS refunded_qty,
               MIN(CASE WHEN r.doc_id > r.cleared AND r.issued > 0 THEN r.unit_price END) AS unit_price,
               MAX(CASE WHEN r.doc_id > r.cleared AND r.issued > 0 THEN r.unit_price END) AS max_price
        FROM (
            SELECT m.*, MAX(CASE WHEN m.balance = 0 THEN m.doc_id END)
                         OVER (PARTITION BY m.tenant_id, m.order_id, m.order_item_id) AS cleared
            FROM (
                SELECT d.tenant_id, d.order_id, di.order_item_id, di.doc_id,
                       CASE WHEN d.kind IN ('PURCHASE_IN', 'SALES_OUT') THEN di.qty ELSE 0 END AS issued,
                       CASE WHEN d.kind IN ('PURCHASE_RETURN', 'SALES_RETURN') THEN di.qty ELSE 0 END AS refunded,
                       SUM(CASE WHEN d.kind IN ('PURCHASE_IN', 'SALES_OUT') THEN di.qty ELSE -di.qty END)
                         OVER (PARTITION BY d.tenant_id, d.order_id, di.order_item_id ORDER BY di.doc_id) AS balance,
                       CASE WHEN d.exchange_rate >= 1 THEN ROUND(CAST(di.gross_price AS DECIMAL(48, 20)) / d.exchange_rate, 4)
                            WHEN d.exchange_rate > 0 AND di.gross_price = ROUND(c.new_price * d.exchange_rate, 4)
                              AND di.gross_price <> ROUND(c.old_price * d.exchange_rate, 4) THEN c.new_price END AS unit_price
                FROM scm_trade_doc_item di JOIN scm_trade_doc d ON d.id = di.doc_id AND d.tenant_id = di.tenant_id
                JOIN (
                    SELECT DISTINCT ri.tenant_id, t.order_id, ri.order_item_id
                    FROM scm_trade_doc_item ri JOIN scm_trade_doc t ON t.tenant_id = ri.tenant_id AND t.id = ri.doc_id
                    WHERE t.kind IN ('PURCHASE_RETURN', 'SALES_RETURN') AND t.replenish = 0
                ) f ON f.tenant_id = di.tenant_id AND f.order_id = d.order_id AND f.order_item_id = di.order_item_id
                LEFT JOIN (
                    SELECT a.tenant_id, a.order_id, ci.order_item_id, MAX(ci.old_price) AS old_price, MAX(ci.new_price) AS new_price
                    FROM scm_order_change a JOIN scm_order_change_item ci ON ci.tenant_id = a.tenant_id AND ci.change_id = a.id
                    WHERE a.status = 'APPROVED' AND ci.action = 'MODIFY' AND ci.old_price <> ci.new_price
                    GROUP BY a.tenant_id, a.order_id, ci.order_item_id HAVING COUNT(*) = 1
                ) c ON c.tenant_id = di.tenant_id AND c.order_id = d.order_id AND c.order_item_id = di.order_item_id
                WHERE d.kind IN ('PURCHASE_IN', 'SALES_OUT', 'PURCHASE_RETURN', 'SALES_RETURN') AND d.replenish = 0
            ) m
        ) r
        GROUP BY r.tenant_id, r.order_id, r.order_item_id
        HAVING MIN(r.balance) >= 0 AND MIN(CASE WHEN r.doc_id > r.cleared AND r.issued > 0 AND r.unit_price IS NULL THEN 0 ELSE 1 END) = 1
    ) h
    WHERE h.tenant_id = scm_order_item.tenant_id AND h.order_id = scm_order_item.order_id AND h.order_item_id = scm_order_item.id
      AND h.issued_qty = scm_order_item.done_qty AND h.refunded_qty = scm_order_item.return_qty AND h.unit_price = h.max_price
), executed_gross_price)
WHERE return_qty > 0 AND replenish_qty = 0 AND done_qty > return_qty AND done_qty <= qty;

-- 无整单优惠时，改价前的固定净额等于固定的优惠前金额。
UPDATE scm_order_item SET settlement_start_qty = price_start_qty, settlement_start_amount = LEAST(amount, price_start_amount)
WHERE settlement_start_qty = 0 AND price_start_qty > 0 AND discount_share = 0;

-- 旧单未保留每次重分摊时的逐行实额。只对发生过金额变化的优惠订单保留已执行及待补部分，交期变化不触发。
UPDATE scm_order_item SET settlement_start_qty = LEAST(qty, done_qty - replenish_qty + pending_replenish_qty),
    settlement_start_amount = LEAST(amount, GREATEST(0, done_amount - close_adjust + pending_replenish_amount))
WHERE settlement_start_qty = 0 AND discount_share > 0 AND done_qty - replenish_qty + pending_replenish_qty > 0
  AND (price_start_qty > 0 OR EXISTS (
      SELECT 1 FROM scm_order_change c
      WHERE c.tenant_id = scm_order_item.tenant_id AND c.order_id = scm_order_item.order_id AND c.status = 'APPROVED'
        AND (c.old_amount <> c.new_amount OR COALESCE(c.old_whole_discount, 0) <> COALESCE(c.new_whole_discount, 0)
          -- 多行变更可能相互抵消，表头金额不能代表每一行。
          OR EXISTS (SELECT 1 FROM scm_order_change_item ci WHERE ci.tenant_id = c.tenant_id AND ci.change_id = c.id
                     AND (ci.action IN ('ADD', 'REMOVE') OR ci.old_price <> ci.new_price OR ci.old_qty <> ci.new_qty)))
  ));
