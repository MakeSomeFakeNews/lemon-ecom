-- 定时任务：按计划触发时间判断同一轮是否已由其他实例执行
ALTER TABLE sys_job ADD COLUMN last_fire_time DATETIME DEFAULT NULL COMMENT '最近一次定时触发的计划时间，多实例据此判断同一轮是否已执行' AFTER update_time;
-- 采购入库时修改订单优惠的差额：退货按实际入库净额计算
ALTER TABLE scm_order_item ADD COLUMN receipt_adjust DECIMAL(18, 2) NOT NULL DEFAULT 0 COMMENT '入库时修改订单优惠的差额累计（订单币种）：实际入库金额 − 按订单计算的金额，退货按实际入库净额计算' AFTER done_amount;
-- 回填修改过订单优惠的历史入库（本位币订单、没有补发退货的行）：实际入库金额合计 − 按订单计算的入库金额（不含关闭订单的尾差）
UPDATE scm_order_item SET receipt_adjust = (
    SELECT COALESCE(SUM(di.amount), 0) FROM scm_trade_doc_item di JOIN scm_trade_doc d ON d.id = di.doc_id
    WHERE di.order_item_id = scm_order_item.id AND d.kind = 'PURCHASE_IN') - (done_amount - close_adjust)
WHERE receipt_adjust = 0 AND replenish_qty = 0
  AND order_id IN (SELECT d.order_id FROM scm_trade_doc d WHERE d.kind = 'PURCHASE_IN' AND d.discount_adjust <> 0 AND d.exchange_rate = 1);
-- 已删除的物料、账号遗留的包装条码和企业通讯录绑定
DELETE FROM wms_material_unit WHERE material_id NOT IN (SELECT id FROM wms_material);
DELETE FROM sys_im_user WHERE user_id NOT IN (SELECT id FROM sys_user);
