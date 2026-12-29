-- 既有库按真实收发记录修正 08/09 的计算依据。不改已过账的金额、账款、单价记忆或合同数量。
-- 升级脚本使用同一个数据库连接。中断后重新生成暂存结果，避免把上次中间状态当作历史。
CREATE TEMPORARY TABLE IF NOT EXISTS tmp_scm_basis_20261229_10 (
    tenant_id BIGINT NOT NULL, item_id BIGINT NOT NULL, basis_qty DECIMAL(18,4),
    align_settlement TINYINT NOT NULL DEFAULT 0, PRIMARY KEY (tenant_id, item_id)
);
DELETE FROM tmp_scm_basis_20261229_10;

-- 09 把升级日已执行净额冻结在最后一次变更处。若所有金额变更都早于首次执行，应由整行净额起算。
-- 时间只精确到秒。同秒时只接受有唯一依据的本币单：整行单价吻合，且没有任何已执行前缀能解释该单价。
INSERT INTO tmp_scm_basis_20261229_10 (tenant_id, item_id, basis_qty)
SELECT i.tenant_id, i.id, 0
FROM scm_order_item i
JOIN (
    SELECT c.tenant_id, c.order_id, MAX(c.approve_time) AS changed
    FROM scm_order_change c
    WHERE c.status = 'APPROVED' AND (c.old_amount <> c.new_amount
       OR COALESCE(c.old_whole_discount, 0) <> COALESCE(c.new_whole_discount, 0)
       OR EXISTS (SELECT 1 FROM scm_order_change_item ci WHERE ci.tenant_id = c.tenant_id AND ci.change_id = c.id
                  AND (ci.action IN ('ADD', 'REMOVE') OR ci.old_price <> ci.new_price OR ci.old_qty <> ci.new_qty)))
    GROUP BY c.tenant_id, c.order_id HAVING COUNT(*) = COUNT(c.approve_time)
) c ON c.tenant_id = i.tenant_id AND c.order_id = i.order_id
JOIN (
    SELECT h.*, SUM(h.qty) OVER (PARTITION BY h.tenant_id,h.order_id,h.item_id ORDER BY h.doc_id) AS running_qty,
           SUM(h.net) OVER (PARTITION BY h.tenant_id,h.order_id,h.item_id ORDER BY h.doc_id) AS running_net
    FROM (
        SELECT d.tenant_id, d.order_id, di.order_item_id AS item_id, d.id AS doc_id, d.post_time, d.exchange_rate,
               d.discount_adjust, SUM(di.qty) AS qty, SUM(di.amount) AS net
        FROM scm_trade_doc d JOIN scm_trade_doc_item di ON di.tenant_id = d.tenant_id AND di.doc_id = d.id
        JOIN scm_order_item s ON s.tenant_id = di.tenant_id AND s.id = di.order_item_id AND s.order_id = d.order_id
        WHERE d.kind IN ('PURCHASE_IN', 'SALES_OUT') AND s.discount_share > 0 AND s.settlement_start_qty > 0 AND s.price_start_qty = 0
        GROUP BY d.tenant_id, d.order_id, di.order_item_id, d.id, d.post_time, d.exchange_rate, d.discount_adjust
    ) h
) p ON p.tenant_id = i.tenant_id AND p.order_id = i.order_id AND p.item_id = i.id
WHERE i.done_qty > 0 AND i.done_qty - i.replenish_qty + i.pending_replenish_qty <= i.qty
GROUP BY i.tenant_id, i.id, i.done_qty, i.qty, i.amount, i.price, i.receipt_adjust, i.replenish_qty, c.changed
HAVING SUM(p.qty) = i.done_qty AND COUNT(*) = COUNT(p.post_time)
   AND (MIN(p.post_time) > c.changed OR
       (MIN(p.post_time) = c.changed AND i.replenish_qty = 0 AND i.receipt_adjust = 0
        AND i.price = ROUND(CAST(i.amount AS DECIMAL(38,12)) / NULLIF(i.qty,0),4)
        AND MAX(CASE WHEN p.post_time = c.changed AND (p.exchange_rate <> 1 OR p.discount_adjust <> 0
                 OR p.running_qty >= i.qty
                 OR ROUND(CAST(i.amount - p.running_net AS DECIMAL(38,12)) / NULLIF(i.qty - p.running_qty,0),4) = i.price)
                 THEN 1 ELSE 0 END) = 0));

UPDATE scm_order_item SET settlement_start_qty = 0, settlement_start_amount = 0
WHERE EXISTS (SELECT 1 FROM tmp_scm_basis_20261229_10 t WHERE t.tenant_id = scm_order_item.tenant_id AND t.item_id = scm_order_item.id);
DELETE FROM tmp_scm_basis_20261229_10;

-- 单次改价前的收发已全额退款，改价后发生退补。退补是同一价格段的移入和移出，不另起价格段。
-- 原价和新价折成本位币后仍须可区分。先按收发单号排序，再核对退款、待补与实际执行数量。
INSERT INTO tmp_scm_basis_20261229_10 (tenant_id, item_id, basis_qty, align_settlement)
SELECT i.tenant_id, i.id, h.old_qty,
       CASE WHEN i.discount_share = 0 AND i.price_start_qty > h.old_qty
             AND i.settlement_start_qty IN (i.price_start_qty, h.old_qty)
             AND i.settlement_start_amount = i.price_start_amount
             AND NOT EXISTS (SELECT 1 FROM scm_order_change a WHERE a.tenant_id = i.tenant_id AND a.order_id = i.order_id
                             AND a.status = 'APPROVED' AND (COALESCE(a.old_whole_discount,0) <> COALESCE(a.new_whole_discount,0)
                               OR (a.version > h.price_version AND (h.first_new_time IS NULL OR a.approve_time IS NULL OR a.approve_time >= h.first_new_time)
                                   AND EXISTS (SELECT 1 FROM scm_order_change_item q WHERE q.tenant_id = a.tenant_id AND q.change_id = a.id
                                               AND q.order_item_id = i.id AND q.action = 'MODIFY' AND q.old_qty <> q.new_qty))))
            THEN 1 ELSE 0 END
FROM scm_order_item i
JOIN (
    SELECT r.tenant_id, r.order_id, r.item_id, r.new_price, SUM(r.old_qty) AS old_qty,
           MAX(r.price_version) AS price_version, MIN(CASE WHEN r.doc_id = r.first_new THEN r.post_time END) AS first_new_time,
           SUM(r.issued) AS issued, SUM(r.returned) AS returned_qty, SUM(r.replaced) AS replaced
    FROM (
        SELECT e.*, MIN(CASE WHEN e.issued > 0 AND e.old_qty = 0 THEN e.doc_id END)
                  OVER (PARTITION BY e.tenant_id, e.order_id, e.item_id) AS first_new
        FROM (
            SELECT d.tenant_id, d.order_id, di.order_item_id AS item_id, d.id AS doc_id, d.post_time, c.new_price, c.price_version,
                   CASE WHEN d.kind IN ('PURCHASE_IN','SALES_OUT') THEN di.qty ELSE 0 END AS issued,
                   CASE WHEN d.kind IN ('PURCHASE_IN','SALES_OUT') AND di.gross_price = ROUND(c.old_price * d.exchange_rate,4)
                        THEN di.qty ELSE 0 END AS old_qty,
                   CASE WHEN d.kind IN ('PURCHASE_RETURN','SALES_RETURN') THEN di.qty ELSE 0 END AS returned,
                   CASE WHEN d.kind IN ('PURCHASE_RETURN','SALES_RETURN') AND d.replenish = 1 THEN di.qty ELSE 0 END AS replaced,
                   CASE WHEN d.kind IN ('PURCHASE_RETURN','SALES_RETURN') OR (d.exchange_rate > 0
                       AND ROUND(c.old_price * d.exchange_rate,4) <> ROUND(c.new_price * d.exchange_rate,4)
                       AND di.gross_price IN (ROUND(c.old_price * d.exchange_rate,4),ROUND(c.new_price * d.exchange_rate,4)))
                       THEN 1 ELSE 0 END AS known_price
            FROM scm_trade_doc_item di JOIN scm_trade_doc d ON d.tenant_id = di.tenant_id AND d.id = di.doc_id
            JOIN (
                SELECT a.tenant_id, a.order_id, ci.order_item_id, MAX(a.version) AS price_version,
                       MAX(ci.old_price) AS old_price, MAX(ci.new_price) AS new_price
                FROM scm_order_change a JOIN scm_order_change_item ci ON ci.tenant_id = a.tenant_id AND ci.change_id = a.id
                JOIN scm_order_item s ON s.tenant_id = a.tenant_id AND s.id = ci.order_item_id AND s.order_id = a.order_id
                WHERE a.status = 'APPROVED' AND ci.action = 'MODIFY' AND ci.old_price <> ci.new_price AND s.replenish_qty > 0
                GROUP BY a.tenant_id, a.order_id, ci.order_item_id HAVING COUNT(*) = 1
            ) c ON c.tenant_id = di.tenant_id AND c.order_id = d.order_id AND c.order_item_id = di.order_item_id
            WHERE d.kind IN ('PURCHASE_IN','SALES_OUT','PURCHASE_RETURN','SALES_RETURN')
        ) e
    ) r
    GROUP BY r.tenant_id, r.order_id, r.item_id, r.new_price
    HAVING MIN(r.known_price) = 1 AND SUM(r.old_qty) > 0
       AND MAX(CASE WHEN r.old_qty > 0 THEN r.doc_id END) < MIN(r.first_new)
       AND MIN(CASE WHEN r.replaced > 0 THEN r.doc_id END) > MIN(r.first_new)
       AND SUM(CASE WHEN r.doc_id < r.first_new THEN r.returned ELSE 0 END) = SUM(r.old_qty)
) h ON h.tenant_id = i.tenant_id AND h.order_id = i.order_id AND h.item_id = i.id
WHERE h.new_price = COALESCE(i.gross_unit_price,i.price)
  AND h.issued = i.done_qty AND h.returned_qty = i.return_qty AND h.replaced = i.replenish_qty
  AND i.done_qty - i.replenish_qty + i.pending_replenish_qty <= i.qty AND i.qty >= h.old_qty;

-- 仅修正 09 照抄了旧起点的未分摊行。优惠曾经重分摊后又归零，仍须保留已经确认的净额依据。
-- 先更新净额起点，再更新价格段。中途重启时允许已写入新数量、还没写入新金额的情况。
UPDATE scm_order_item SET settlement_start_qty = COALESCE((
    SELECT t.basis_qty FROM tmp_scm_basis_20261229_10 t
    WHERE t.tenant_id = scm_order_item.tenant_id AND t.item_id = scm_order_item.id AND t.align_settlement = 1
),settlement_start_qty)
WHERE replenish_qty > 0 AND return_qty > replenish_qty AND discount_share = 0;

UPDATE scm_order_item SET settlement_start_amount = GREATEST(0,amount - ROUND((qty - settlement_start_qty) * COALESCE(gross_unit_price,price),2))
WHERE EXISTS (SELECT 1 FROM tmp_scm_basis_20261229_10 t
              WHERE t.tenant_id = scm_order_item.tenant_id AND t.item_id = scm_order_item.id AND t.align_settlement = 1);

UPDATE scm_order_item SET price_start_qty = COALESCE((
    SELECT t.basis_qty FROM tmp_scm_basis_20261229_10 t
    WHERE t.tenant_id = scm_order_item.tenant_id AND t.item_id = scm_order_item.id
),price_start_qty)
WHERE replenish_qty > 0 AND return_qty > replenish_qty;

UPDATE scm_order_item SET
    executed_gross_price = CASE WHEN done_qty > return_qty THEN COALESCE(gross_unit_price,price) END,
    pending_gross_price = CASE WHEN pending_replenish_qty > 0 THEN COALESCE(gross_unit_price,price) END,
    price_start_amount = GREATEST(0,amount + discount_share - ROUND((qty - price_start_qty) * COALESCE(gross_unit_price,price),2))
WHERE EXISTS (SELECT 1 FROM tmp_scm_basis_20261229_10 t WHERE t.tenant_id = scm_order_item.tenant_id AND t.item_id = scm_order_item.id);

DROP TABLE tmp_scm_basis_20261229_10;

-- 08 库已扩量吸收超量，仍未退货。全部收发均能还原原币约定价时按数量重算可退均价。
-- 整体尚有超量、存在退货或单价记录缺失时，不用行金额倒推原币单价。
-- 汇率低于 1 时只用唯一一次改价可明确区分的两个合同价，不能用折算后单价直接除以汇率。
UPDATE scm_order_item SET executed_gross_price = COALESCE((
    SELECT v.avg_price FROM (
        SELECT h.tenant_id, h.order_id, h.order_item_id, SUM(h.qty) AS issued,
               ROUND(CAST(SUM(h.qty * h.unit_price) AS DECIMAL(50,16)) / NULLIF(SUM(h.qty),0),12) AS avg_price
        FROM (
            SELECT d.tenant_id, d.order_id, di.order_item_id, di.qty,
                   CASE WHEN d.exchange_rate >= 1 THEN ROUND(CAST(di.gross_price AS DECIMAL(48,20)) / d.exchange_rate,4)
                        WHEN d.exchange_rate > 0 AND x.price_changes = 1
                             AND ROUND(x.old_price * d.exchange_rate,4) <> ROUND(x.new_price * d.exchange_rate,4)
                        THEN CASE di.gross_price WHEN ROUND(x.old_price * d.exchange_rate,4) THEN x.old_price
                                                 WHEN ROUND(x.new_price * d.exchange_rate,4) THEN x.new_price END
                   END AS unit_price
            FROM scm_trade_doc d JOIN scm_trade_doc_item di ON di.tenant_id = d.tenant_id AND di.doc_id = d.id
            JOIN (
                SELECT c.tenant_id,c.order_id,ci.order_item_id,
                       COUNT(CASE WHEN ci.old_price <> ci.new_price THEN 1 END) AS price_changes,
                       MAX(CASE WHEN ci.old_price <> ci.new_price THEN ci.old_price END) AS old_price,
                       MAX(CASE WHEN ci.old_price <> ci.new_price THEN ci.new_price END) AS new_price
                FROM scm_order_change c JOIN scm_order_change_item ci ON ci.change_id = c.id AND ci.tenant_id = c.tenant_id
                WHERE c.status = 'APPROVED' AND ci.action = 'MODIFY'
                GROUP BY c.tenant_id,c.order_id,ci.order_item_id HAVING MAX(ci.new_qty - ci.old_qty) > 0
            ) x ON x.tenant_id = d.tenant_id AND x.order_id = d.order_id AND x.order_item_id = di.order_item_id
            WHERE d.kind IN ('PURCHASE_IN','SALES_OUT')
        ) h
        GROUP BY h.tenant_id,h.order_id,h.order_item_id
        HAVING COUNT(h.unit_price) = COUNT(*)
    ) v
    WHERE v.tenant_id = scm_order_item.tenant_id AND v.order_id = scm_order_item.order_id
      AND v.order_item_id = scm_order_item.id AND v.issued = scm_order_item.done_qty
),executed_gross_price)
WHERE return_qty = 0 AND replenish_qty = 0 AND done_qty > 0 AND done_qty <= qty AND price_start_qty > 0;
