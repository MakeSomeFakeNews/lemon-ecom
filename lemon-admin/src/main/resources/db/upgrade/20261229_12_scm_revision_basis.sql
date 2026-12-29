-- 08 至 10 的脚本可能已登记。只修正仍可由实际记录确认的计算依据，保留历史账款、单据及价格记忆。
-- 只有一条参与计价的行时，零价行的增删或改量不改变它的优惠。多条正价行仍可能重分摊。
-- 同秒内若有多个起点都能解释现有单价，不作推断。
CREATE TEMPORARY TABLE IF NOT EXISTS tmp_scm_revision_20261229_12 (
    tenant_id BIGINT NOT NULL, item_id BIGINT NOT NULL, PRIMARY KEY (tenant_id, item_id)
);
DELETE FROM tmp_scm_revision_20261229_12;
INSERT INTO tmp_scm_revision_20261229_12 (tenant_id, item_id)
SELECT i.tenant_id, i.id
FROM scm_order_item i
JOIN (
    SELECT a.tenant_id, a.order_id, MAX(CASE WHEN a.affects = 1 THEN a.approve_time END) AS changed
    FROM (
        SELECT c.tenant_id, c.order_id, c.id, c.approve_time,
               MAX(CASE WHEN c.old_amount <> c.new_amount OR COALESCE(c.old_whole_discount,0) <> COALESCE(c.new_whole_discount,0)
                        OR (ci.action = 'ADD' AND (ci.new_price IS NULL OR ci.new_price <> 0))
                        OR (ci.action = 'REMOVE' AND (ci.old_price IS NULL OR ci.old_price <> 0))
                        OR (ci.action = 'MODIFY' AND (ci.old_price IS NULL OR ci.new_price IS NULL
                            OR ci.old_price <> ci.new_price OR (ci.old_qty <> ci.new_qty AND ci.new_price <> 0)))
                        THEN 1 ELSE 0 END) AS affects
        FROM scm_order_change c LEFT JOIN scm_order_change_item ci ON ci.tenant_id = c.tenant_id AND ci.change_id = c.id
        WHERE c.status = 'APPROVED'
        GROUP BY c.tenant_id, c.order_id, c.id, c.approve_time
    ) a
    GROUP BY a.tenant_id, a.order_id
    HAVING MIN(a.affects) = 0 AND COUNT(a.approve_time) = COUNT(*)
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
  AND i.price = ROUND(CAST(i.amount AS DECIMAL(38,12)) / NULLIF(i.qty,0),4)
  AND NOT EXISTS (SELECT 1 FROM scm_order_item other WHERE other.tenant_id=i.tenant_id AND other.order_id=i.order_id
                  AND other.id<>i.id AND COALESCE(other.gross_unit_price,other.price)<>0)
GROUP BY i.tenant_id, i.id, i.done_qty, i.qty, i.amount, i.price, i.receipt_adjust, i.replenish_qty, c.changed
HAVING SUM(p.qty) = i.done_qty AND COUNT(*) = COUNT(p.post_time)
   AND (c.changed IS NULL OR MIN(p.post_time) > c.changed OR
       (MIN(p.post_time) = c.changed AND i.replenish_qty = 0 AND i.receipt_adjust = 0
        AND i.price = ROUND(CAST(i.amount AS DECIMAL(38,12)) / NULLIF(i.qty,0),4)
        AND MAX(CASE WHEN p.post_time = c.changed AND (p.exchange_rate <> 1 OR p.discount_adjust <> 0
                 OR p.running_qty >= i.qty
                 OR ROUND(CAST(i.amount - p.running_net AS DECIMAL(38,12)) / NULLIF(i.qty - p.running_qty,0),4) = i.price)
                 THEN 1 ELSE 0 END) = 0));

UPDATE scm_order_item SET settlement_start_qty = 0, settlement_start_amount = 0
WHERE EXISTS (SELECT 1 FROM tmp_scm_revision_20261229_12 t WHERE t.tenant_id = scm_order_item.tenant_id AND t.item_id = scm_order_item.id);
DROP TABLE tmp_scm_revision_20261229_12;

-- 单次改价前已全部退款，后续退补又改量。以旧价段实际收发的原价总额修正价格起点。
-- 不能从已带尾差的扩量后行总额倒推旧段，也不覆盖独立确认过的结算起点。
UPDATE scm_order_item SET price_start_amount = COALESCE((
    SELECT h.old_gross FROM (
        SELECT s.tenant_id,s.order_id,s.id AS item_id,
               SUM(CASE WHEN di.gross_price = ROUND(c.old_price * d.exchange_rate,4) THEN di.qty ELSE 0 END) AS old_qty,
               SUM(CASE WHEN di.gross_price = ROUND(c.old_price * d.exchange_rate,4)
                        THEN CASE WHEN d.exchange_rate = 1 THEN di.amount + di.discount_share
                                  WHEN d.total_qty = di.qty AND d.discount_amount = 0 AND d.discount_adjust = 0
                                       AND c.old_discount = 0 THEN ROUND(di.qty * c.old_price,2) END ELSE 0 END) AS old_gross,
               SUM(di.qty) AS issued,
               MAX(CASE WHEN di.gross_price = ROUND(c.old_price * d.exchange_rate,4) THEN d.id END) AS last_old,
               MIN(CASE WHEN di.gross_price = ROUND(c.new_price * d.exchange_rate,4) THEN d.id END) AS first_new
        FROM scm_trade_doc d JOIN scm_trade_doc_item di ON di.tenant_id = d.tenant_id AND di.doc_id = d.id
        JOIN (
            SELECT a.tenant_id,a.order_id,ci.order_item_id AS id
            FROM scm_order_change a JOIN scm_order_change_item ci ON ci.tenant_id = a.tenant_id AND ci.change_id = a.id
            WHERE a.status = 'APPROVED' AND ci.action = 'MODIFY'
            GROUP BY a.tenant_id,a.order_id,ci.order_item_id
            HAVING COUNT(CASE WHEN ci.old_price <> ci.new_price THEN 1 END) = 1
               AND MAX(CASE WHEN ci.old_qty <> ci.new_qty THEN a.version END) > MAX(CASE WHEN ci.old_price <> ci.new_price THEN a.version END)
        ) s ON s.tenant_id = di.tenant_id AND s.order_id = d.order_id AND s.id = di.order_item_id
        JOIN (
            SELECT a.tenant_id,a.order_id,ci.order_item_id,ci.old_price,ci.new_price,a.old_whole_discount AS old_discount
            FROM scm_order_change a JOIN scm_order_change_item ci ON ci.tenant_id = a.tenant_id AND ci.change_id = a.id
            WHERE a.status = 'APPROVED' AND ci.action = 'MODIFY' AND ci.old_price <> ci.new_price
        ) c ON c.tenant_id = di.tenant_id AND c.order_id = d.order_id AND c.order_item_id = di.order_item_id
        WHERE d.kind IN ('PURCHASE_IN','SALES_OUT')
        GROUP BY s.tenant_id,s.order_id,s.id
        HAVING MIN(CASE WHEN d.exchange_rate > 0 AND ROUND(c.old_price*d.exchange_rate,4) <> ROUND(c.new_price*d.exchange_rate,4)
                      AND (di.gross_price = ROUND(c.new_price*d.exchange_rate,4)
                           OR (di.gross_price = ROUND(c.old_price*d.exchange_rate,4) AND (d.exchange_rate = 1
                               OR (d.total_qty = di.qty AND d.discount_amount = 0 AND d.discount_adjust = 0 AND c.old_discount = 0))))
                     THEN 1 ELSE 0 END) = 1
    ) h
    WHERE h.tenant_id = scm_order_item.tenant_id AND h.order_id = scm_order_item.order_id AND h.item_id = scm_order_item.id
      AND h.issued = scm_order_item.done_qty AND h.old_qty = scm_order_item.price_start_qty AND h.last_old < h.first_new
      AND h.old_qty = (SELECT SUM(ri.qty) FROM scm_trade_doc_item ri JOIN scm_trade_doc rd ON rd.tenant_id = ri.tenant_id AND rd.id = ri.doc_id
           WHERE ri.tenant_id = h.tenant_id AND rd.order_id = h.order_id AND ri.order_item_id = h.item_id
             AND rd.kind IN ('PURCHASE_RETURN','SALES_RETURN') AND rd.replenish = 0 AND rd.id < h.first_new)
), price_start_amount)
WHERE price_start_qty > 0 AND replenish_qty > 0 AND return_qty > replenish_qty;

-- 扩量已吸收全部超量后才发生退款，按比例退款不会改变其余各件的均价。
-- 限于完整收发、仅一次单价变更、一次扩量的未退补行。若同秒则还需退款额能区分扩量前后。
UPDATE scm_order_item SET executed_gross_price = COALESCE((
    SELECT h.weighted_price FROM (
        SELECT m.tenant_id,m.order_id,m.item_id, SUM(m.issued) AS issued_qty,SUM(m.refunded) AS refunded_qty,
               ROUND(CAST(SUM(m.issued*m.unit_price) AS DECIMAL(50,16))/NULLIF(SUM(m.issued),0),12) AS weighted_price,
               MAX(m.expanded) AS expanded, MIN(CASE WHEN m.refunded>0 THEN m.posted END) AS first_refund,
               MAX(m.old_qty) AS old_qty, MAX(m.price_at_expansion) AS price_at_expansion,
               COUNT(DISTINCT CASE WHEN m.refunded>0 THEN m.doc_id END) AS refund_docs
        FROM (
            SELECT d.tenant_id,d.order_id,di.order_item_id AS item_id,d.id AS doc_id,d.post_time AS posted,
                   c.expanded,c.old_qty,c.price_at_expansion,
                   CASE WHEN d.kind IN ('PURCHASE_IN','SALES_OUT') THEN di.qty ELSE 0 END AS issued,
                   CASE WHEN d.kind IN ('PURCHASE_RETURN','SALES_RETURN') THEN di.qty ELSE 0 END AS refunded,
                   CASE WHEN d.kind IN ('PURCHASE_RETURN','SALES_RETURN') THEN 0
                        WHEN d.exchange_rate >= 1 THEN ROUND(CAST(di.gross_price AS DECIMAL(48,20))/d.exchange_rate,4)
                        WHEN d.exchange_rate > 0 AND ROUND(c.old_price*d.exchange_rate,4) <> ROUND(c.new_price*d.exchange_rate,4)
                        THEN CASE di.gross_price WHEN ROUND(c.old_price*d.exchange_rate,4) THEN c.old_price
                                                 WHEN ROUND(c.new_price*d.exchange_rate,4) THEN c.new_price END
                   END AS unit_price
            FROM scm_trade_doc d JOIN scm_trade_doc_item di ON di.tenant_id=d.tenant_id AND di.doc_id=d.id
            JOIN (
                SELECT a.tenant_id,a.order_id,ci.order_item_id,
                       MAX(CASE WHEN ci.new_qty>ci.old_qty THEN a.approve_time END) AS expanded,
                       MAX(CASE WHEN ci.new_qty>ci.old_qty THEN ci.old_qty END) AS old_qty,
                       MAX(CASE WHEN ci.new_qty>ci.old_qty THEN ci.old_price END) AS price_at_expansion,
                       MAX(CASE WHEN ci.old_price<>ci.new_price THEN ci.old_price END) AS old_price,
                       MAX(CASE WHEN ci.old_price<>ci.new_price THEN ci.new_price END) AS new_price
                FROM scm_order_change a JOIN scm_order_change_item ci ON ci.tenant_id=a.tenant_id AND ci.change_id=a.id
                WHERE a.status='APPROVED' AND ci.action='MODIFY'
                GROUP BY a.tenant_id,a.order_id,ci.order_item_id
                HAVING COUNT(CASE WHEN ci.new_qty<>ci.old_qty THEN 1 END)=1
                   AND COUNT(CASE WHEN ci.old_price<>ci.new_price THEN 1 END)=1
            ) c ON c.tenant_id=di.tenant_id AND c.order_id=d.order_id AND c.order_item_id=di.order_item_id
            WHERE d.kind IN ('PURCHASE_IN','SALES_OUT','PURCHASE_RETURN','SALES_RETURN')
        ) m GROUP BY m.tenant_id,m.order_id,m.item_id
        HAVING COUNT(m.unit_price)=COUNT(*) AND COUNT(m.posted)=COUNT(*)
           AND MAX(CASE WHEN m.issued>0 THEN m.doc_id END)<MIN(CASE WHEN m.refunded>0 THEN m.doc_id END)
    ) h
    WHERE h.tenant_id=scm_order_item.tenant_id AND h.order_id=scm_order_item.order_id AND h.item_id=scm_order_item.id
      AND h.issued_qty=scm_order_item.done_qty AND h.refunded_qty=scm_order_item.return_qty
      AND h.issued_qty>h.old_qty AND h.expanded IS NOT NULL
      AND (h.first_refund>h.expanded OR (h.first_refund=h.expanded AND h.refund_docs=1 AND h.refunded_qty<=h.old_qty
           AND scm_order_item.discount_share=0 AND scm_order_item.receipt_adjust=0 AND scm_order_item.close_adjust=0
           AND scm_order_item.refund_order_amount=ROUND(CAST(scm_order_item.done_amount*h.refunded_qty AS DECIMAL(50,16))/h.issued_qty,2)
           AND scm_order_item.refund_order_amount<>ROUND(CAST((scm_order_item.done_amount-ROUND((h.issued_qty-h.old_qty)*h.price_at_expansion,2))
                      *h.refunded_qty AS DECIMAL(50,16))/NULLIF(h.old_qty,0),2)))
),executed_gross_price)
WHERE done_qty<=qty AND done_qty>return_qty AND return_qty>0 AND replenish_qty=0 AND price_start_qty>0;
