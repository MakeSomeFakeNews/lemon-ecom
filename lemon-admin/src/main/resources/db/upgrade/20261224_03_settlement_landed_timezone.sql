-- 头程费用分摊方式
ALTER TABLE ecom_inbound ADD COLUMN cost_alloc VARCHAR(16) NOT NULL DEFAULT 'QTY' COMMENT '头程费用分摊方式(字典 ecom_inbound_cost_alloc) QTY数量 WEIGHT重量 VOLUME体积 VALUE货值';
INSERT INTO sys_dict_type (id, name, type, kind, status, remark, create_time, update_time)
SELECT 396, '头程费用分摊方式', 'ecom_inbound_cost_alloc', 'SYSTEM', 1, '头程运费、关税分摊到各明细的方式', NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE type = 'ecom_inbound_cost_alloc');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, builtin, status, create_time, update_time)
SELECT 'ecom_inbound_cost_alloc', '按数量', 'QTY', 'default', 1, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_inbound_cost_alloc' AND dict_value = 'QTY');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, builtin, status, create_time, update_time)
SELECT 'ecom_inbound_cost_alloc', '按重量', 'WEIGHT', 'default', 2, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_inbound_cost_alloc' AND dict_value = 'WEIGHT');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, builtin, status, create_time, update_time)
SELECT 'ecom_inbound_cost_alloc', '按体积', 'VOLUME', 'default', 3, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_inbound_cost_alloc' AND dict_value = 'VOLUME');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, builtin, status, create_time, update_time)
SELECT 'ecom_inbound_cost_alloc', '按货值', 'VALUE', 'default', 4, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_inbound_cost_alloc' AND dict_value = 'VALUE');
-- 平台配送订单自动出库（已有店铺默认关闭，在店铺上开启）
ALTER TABLE ecom_store ADD COLUMN auto_outbound TINYINT NOT NULL DEFAULT 0 COMMENT '平台配送订单平台发货后自动从平台仓出库 1是 0否';
-- 订单的店铺当地时间：利润、销量统计按它归日归月。已有订单先与下单时间相同，重新保存店铺时区后按新时区重算
ALTER TABLE ecom_order ADD COLUMN store_time DATETIME DEFAULT NULL COMMENT '下单时间（店铺时区），利润与销量统计按它归日归月';
UPDATE ecom_order SET store_time = order_time WHERE store_time IS NULL;
CREATE INDEX idx_ecom_order_store_time ON ecom_order (store_time);
