-- 定时任务：按计划触发时间判断同一轮是否已由其他实例执行
ALTER TABLE sys_job ADD COLUMN last_fire_time DATETIME DEFAULT NULL COMMENT '最近一次定时触发的计划时间，多实例据此判断同一轮是否已执行' AFTER update_time;
-- 采购入库时修改订单优惠的差额：退货按实际入库净额计算
ALTER TABLE scm_order_item ADD COLUMN receipt_adjust DECIMAL(18, 2) NOT NULL DEFAULT 0 COMMENT '入库时修改订单优惠的差额累计（订单币种）：实际入库金额 − 按订单计算的金额，退货按实际入库净额计算' AFTER done_amount;
-- 回填修改过订单优惠的历史入库：差额 = 实际入库金额合计 − 补发退货冲减的金额合计 − 按订单计算的已出入库金额（不含关闭订单的尾差，补发的退货已从中扣减）。
-- 退款的退货另记在 return_amount，不影响差额。以下两条都按单据的实际金额计算，不估算
-- 本位币订单：明细金额即订单币种金额
UPDATE scm_order_item SET receipt_adjust = (
    SELECT COALESCE(SUM(CASE WHEN d.kind = 'PURCHASE_IN' THEN di.amount ELSE -di.amount END), 0)
    FROM scm_trade_doc_item di JOIN scm_trade_doc d ON d.id = di.doc_id
    WHERE di.order_item_id = scm_order_item.id AND (d.kind = 'PURCHASE_IN' OR (d.kind = 'PURCHASE_RETURN' AND d.replenish = 1)))
    - (done_amount - close_adjust)
WHERE receipt_adjust = 0
  AND order_id IN (SELECT d.order_id FROM scm_trade_doc d WHERE d.kind = 'PURCHASE_IN' AND d.discount_adjust <> 0 AND d.exchange_rate = 1);
-- 外币订单：明细只存了折算后的本位币，原币只在表头，所以只回填相关单据都只含这一个订单行的（表头原币即该行金额）；
-- 其余的无法还原，保持 0（仍按订单价退货），查询方法见 docs/upgrade.md
UPDATE scm_order_item SET receipt_adjust = (
    SELECT COALESCE(SUM(CASE WHEN d.kind = 'PURCHASE_IN' THEN d.amount_fc ELSE -d.amount_fc END), 0)
    FROM scm_trade_doc d
    WHERE d.order_id = scm_order_item.order_id AND (d.kind = 'PURCHASE_IN' OR (d.kind = 'PURCHASE_RETURN' AND d.replenish = 1))
      AND EXISTS (SELECT 1 FROM scm_trade_doc_item di WHERE di.doc_id = d.id AND di.order_item_id = scm_order_item.id))
    - (done_amount - close_adjust)
WHERE receipt_adjust = 0
  AND order_id IN (SELECT d.order_id FROM scm_trade_doc d WHERE d.kind = 'PURCHASE_IN' AND d.discount_adjust <> 0 AND d.exchange_rate <> 1)
  AND id IN (SELECT di.order_item_id FROM scm_trade_doc_item di JOIN scm_trade_doc d ON d.id = di.doc_id WHERE d.kind = 'PURCHASE_IN')
  AND NOT EXISTS (
    SELECT 1 FROM scm_trade_doc d JOIN scm_trade_doc_item own ON own.doc_id = d.id JOIN scm_trade_doc_item other ON other.doc_id = d.id
    WHERE own.order_item_id = scm_order_item.id AND other.order_item_id <> own.order_item_id
      AND (d.kind = 'PURCHASE_IN' OR (d.kind = 'PURCHASE_RETURN' AND d.replenish = 1)));
-- 已删除的物料、账号遗留的包装条码和企业通讯录绑定
DELETE FROM wms_material_unit WHERE material_id NOT IN (SELECT id FROM wms_material);
DELETE FROM sys_im_user WHERE user_id NOT IN (SELECT id FROM sys_user);
