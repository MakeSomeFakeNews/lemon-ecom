-- 按原币修正历史外币单据：含折为本位币 0 的蓝字、红字，保留已经核销的金额及凭证
UPDATE fin_bill SET status = CASE WHEN settled_fc = 0 THEN 'UNSETTLED' ELSE 'PARTIAL' END
WHERE currency <> 'CNY' AND status = 'SETTLED' AND ABS(settled_fc) < ABS(amount_fc);

-- 多收转预收、多付转预付的来源查询
ALTER TABLE fin_settlement ADD INDEX idx_settlement_advance (advance_id, tenant_id);
