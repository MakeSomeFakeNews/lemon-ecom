-- 补齐采购入库改过优惠的差额：执行过较早版本 20261228_03 的库，有补发退货的行、外币订单没有回填。
-- 任何时候都有：已出入库金额 − 关闭尾差 + 差额 = 实际入库金额合计 − 补发退货金额合计，所以按单据的实际金额重算：
-- 已回填过的、升级后又有新入库 / 退货的行，重算结果与现有的值相同，可重复执行。退款的退货另记在 return_amount，不影响差额
-- 本位币订单：明细金额即订单币种金额。只处理出现在改过优惠的入库单中的行，相关单据有外币的不处理
UPDATE scm_order_item SET receipt_adjust = (
    SELECT COALESCE(SUM(CASE WHEN d.kind = 'PURCHASE_IN' THEN di.amount ELSE -di.amount END), 0)
    FROM scm_trade_doc_item di JOIN scm_trade_doc d ON d.id = di.doc_id
    WHERE di.order_item_id = scm_order_item.id AND (d.kind = 'PURCHASE_IN' OR (d.kind = 'PURCHASE_RETURN' AND d.replenish = 1)))
    - (done_amount - close_adjust)
WHERE id IN (SELECT di.order_item_id FROM scm_trade_doc_item di JOIN scm_trade_doc d ON d.id = di.doc_id WHERE d.kind = 'PURCHASE_IN' AND d.discount_adjust <> 0)
  AND NOT EXISTS (SELECT 1 FROM scm_trade_doc d WHERE d.order_id = scm_order_item.order_id AND d.exchange_rate <> 1);
-- 外币订单：明细只存了折算后的本位币，原币只在表头，所以只处理相关单据都只含这一个订单行的（表头原币即该行金额）；
-- 其余的无法精确还原，不修改，用 docs/upgrade.md 的语句查出后人工核对
UPDATE scm_order_item SET receipt_adjust = (
    SELECT COALESCE(SUM(CASE WHEN d.kind = 'PURCHASE_IN' THEN d.amount_fc ELSE -d.amount_fc END), 0)
    FROM scm_trade_doc d
    WHERE d.order_id = scm_order_item.order_id AND (d.kind = 'PURCHASE_IN' OR (d.kind = 'PURCHASE_RETURN' AND d.replenish = 1))
      AND EXISTS (SELECT 1 FROM scm_trade_doc_item di WHERE di.doc_id = d.id AND di.order_item_id = scm_order_item.id))
    - (done_amount - close_adjust)
WHERE id IN (SELECT di.order_item_id FROM scm_trade_doc_item di JOIN scm_trade_doc d ON d.id = di.doc_id
             WHERE d.kind = 'PURCHASE_IN' AND d.discount_adjust <> 0 AND d.exchange_rate <> 1)
  AND NOT EXISTS (
    SELECT 1 FROM scm_trade_doc d JOIN scm_trade_doc_item own ON own.doc_id = d.id JOIN scm_trade_doc_item other ON other.doc_id = d.id
    WHERE own.order_item_id = scm_order_item.id AND other.order_item_id <> own.order_item_id
      AND (d.kind = 'PURCHASE_IN' OR (d.kind = 'PURCHASE_RETURN' AND d.replenish = 1)));
-- 出入库草稿的合计改为本位币：记下折算使用的汇率，没有汇率的是以前保存的，折算一次
ALTER TABLE scm_trade_draft ADD COLUMN exchange_rate DECIMAL(18, 6) DEFAULT NULL COMMENT '合计折算本位币使用的订单汇率，为空是升级前保存、合计还是订单币种的' AFTER total_amount;
UPDATE scm_trade_draft SET total_amount = ROUND(total_amount * COALESCE((SELECT o.exchange_rate FROM scm_order o WHERE o.id = scm_trade_draft.order_id), 1), 2),
    exchange_rate = COALESCE((SELECT o.exchange_rate FROM scm_order o WHERE o.id = scm_trade_draft.order_id), 1)
WHERE exchange_rate IS NULL;
