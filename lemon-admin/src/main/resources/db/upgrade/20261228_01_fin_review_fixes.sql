-- 银行流水与凭证分录一一对应：先解除指向已不存在分录的勾对，重复勾对同一分录的只保留最早的一条，再加唯一约束
UPDATE fin_bank_statement SET entry_id = NULL
WHERE entry_id IS NOT NULL AND entry_id NOT IN (SELECT e.id FROM fin_voucher_entry e);
UPDATE fin_bank_statement SET entry_id = NULL
WHERE entry_id IS NOT NULL AND id NOT IN (
    SELECT k.keep_id FROM (SELECT MIN(s.id) AS keep_id FROM fin_bank_statement s WHERE s.entry_id IS NOT NULL GROUP BY s.entry_id, s.tenant_id) k);
ALTER TABLE fin_bank_statement ADD UNIQUE KEY uk_bank_statement_entry (entry_id, tenant_id);
-- 外币应收应付：原币没有核销完、只因本位币四舍五入后相等而标为已核销的，恢复为部分核销
UPDATE fin_bill SET status = 'PARTIAL'
WHERE currency <> 'CNY' AND status = 'SETTLED' AND settled_fc <> 0 AND ABS(settled_fc) < ABS(amount_fc);
-- 原普通索引由唯一约束代替（放在最后；中断后重新执行时索引已删除，升级程序会跳过）
ALTER TABLE fin_bank_statement DROP INDEX idx_bank_statement_entry;
