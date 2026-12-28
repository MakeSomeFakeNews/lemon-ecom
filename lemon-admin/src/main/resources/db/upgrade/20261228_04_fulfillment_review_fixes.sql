-- 海外仓出库先登记推送中再调用服务商；自动化规则执行前登记执行中（占用每日上限）
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_owh_outbound_status', '推送中', 'PUSHING', 'blue', 0, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_owh_outbound_status' AND dict_value = 'PUSHING');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_auto_result', '执行中', 'RUNNING', 'processing', 0, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_auto_result' AND dict_value = 'RUNNING');
-- VAT 发票防重复：一个订单一张发票、一张退货单一张贷项发票。已有的重复数据只给最早的一张写标识，其余保留供人工核对
ALTER TABLE ecom_vat_invoice ADD COLUMN uniq_key VARCHAR(32) DEFAULT NULL COMMENT '防重复标识：发票 O:订单、按退货单开的贷项发票 R:退货单';
UPDATE ecom_vat_invoice i
JOIN (SELECT MIN(id) AS id FROM ecom_vat_invoice WHERE invoice_type = 'INVOICE' GROUP BY order_id, tenant_id) f ON f.id = i.id
SET i.uniq_key = CONCAT('O:', i.order_id);
UPDATE ecom_vat_invoice i
JOIN (SELECT MIN(id) AS id FROM ecom_vat_invoice WHERE return_id IS NOT NULL GROUP BY return_id, tenant_id) f ON f.id = i.id
SET i.uniq_key = CONCAT('R:', i.return_id);
ALTER TABLE ecom_vat_invoice ADD UNIQUE KEY uk_ecom_vat_invoice_uniq (uniq_key, tenant_id);
