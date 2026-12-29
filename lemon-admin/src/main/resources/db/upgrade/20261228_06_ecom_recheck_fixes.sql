-- 海外仓出库区分「没有提交」与「已发出、结果未确认」。以前没有记录，推送失败、推送中的都按未确认处理：重推或取消时向服务商核实
ALTER TABLE ecom_owh_outbound ADD COLUMN unconfirmed TINYINT NOT NULL DEFAULT 0 COMMENT '推送请求已发出、结果未确认 1是（服务商可能已收到，核实前包裹不能取消、改仓、拆合）';
ALTER TABLE ecom_owh_outbound ADD COLUMN push_token VARCHAR(32) DEFAULT NULL COMMENT '推送中占用者的标识';
UPDATE ecom_owh_outbound SET unconfirmed = 1 WHERE status IN ('PUSHING', 'FAILED');
-- 回款流水号唯一：同一流水号只归属一笔到账。已有的重复流水只给最早的一条写标识，其余保留供人工核对
ALTER TABLE ecom_payout ADD COLUMN ref_key VARCHAR(64) DEFAULT NULL COMMENT '流水号占用标识（同一流水号只能归属一笔到账，升级前已重复的为空）';
UPDATE ecom_payout SET ref_key = TRIM(bank_ref)
WHERE id IN (SELECT id FROM (SELECT MIN(id) AS id FROM ecom_payout WHERE TRIM(bank_ref) <> '' GROUP BY TRIM(bank_ref), tenant_id) f);
ALTER TABLE ecom_payout ADD UNIQUE KEY uk_ecom_payout_ref_key (ref_key, tenant_id);
