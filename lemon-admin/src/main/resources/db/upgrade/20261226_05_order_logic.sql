-- 发货回传自动重试
CREATE TABLE ecom_ship_retry (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id   BIGINT       NOT NULL DEFAULT 1 COMMENT '租户ID',
    store_id    BIGINT       NOT NULL COMMENT '店铺',
    order_id    BIGINT       NOT NULL DEFAULT 0 COMMENT '平台订单，合包一次提交的为 0',
    package_id  BIGINT       NOT NULL DEFAULT 0 COMMENT '包裹，整单回传的为 0',
    tries       INT          NOT NULL DEFAULT 0 COMMENT '已自动重试的次数',
    next_time   DATETIME     NOT NULL COMMENT '下次重试时间',
    message     VARCHAR(255)          DEFAULT NULL COMMENT '最近一次失败的原因',
    create_time DATETIME              DEFAULT NULL COMMENT '创建时间',
    update_time DATETIME              DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_ecom_ship_retry (order_id, package_id, tenant_id),
    KEY idx_ecom_ship_retry_time (next_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '发货回传自动重试（成功或停止重试后删除）';
-- 接口令牌刷新互斥
CREATE TABLE ecom_token_lock (
    lock_key   VARCHAR(64) NOT NULL COMMENT '锁：授权类型 + ID，如 STORE:12',
    tenant_id  BIGINT      NOT NULL DEFAULT 1 COMMENT '租户ID',
    lock_owner VARCHAR(64)          DEFAULT NULL COMMENT '持有者（每次占用随机生成），空闲时为空',
    lock_until DATETIME             DEFAULT NULL COMMENT '到期时间，持有者异常退出后到期自动失效',
    PRIMARY KEY (lock_key, tenant_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '接口令牌刷新的互斥锁（多线程、多实例同时刷新会互相作废）';
-- Lazada、沃尔玛、eBay、Ozon 结算费用映射（平台租户；已有的同名映射保留不变）
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'WALMART', 'Product Price', 'product price', 'ORDER', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'WALMART' AND raw_key = 'product price');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'WALMART', 'Shipping', 'shipping', 'ORDER', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'WALMART' AND raw_key = 'shipping');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'WALMART', 'Total Walmart Funded Savings', 'total walmart funded savings', 'ORDER', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'WALMART' AND raw_key = 'total walmart funded savings');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'WALMART', 'Commission on Product', 'commission on product', 'COMMISSION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'WALMART' AND raw_key = 'commission on product');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'WALMART', 'Commission on Shipping', 'commission on shipping', 'COMMISSION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'WALMART' AND raw_key = 'commission on shipping');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'WALMART', 'Product tax', 'product tax', 'MARKETPLACE_TAX', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'WALMART' AND raw_key = 'product tax');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'WALMART', 'Shipping tax', 'shipping tax', 'MARKETPLACE_TAX', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'WALMART' AND raw_key = 'shipping tax');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'WALMART', 'Product tax withheld', 'product tax withheld', 'MARKETPLACE_TAX', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'WALMART' AND raw_key = 'product tax withheld');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'WALMART', 'Shipping tax withheld', 'shipping tax withheld', 'MARKETPLACE_TAX', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'WALMART' AND raw_key = 'shipping tax withheld');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Item Price Credit', 'item price credit', 'ORDER', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'item price credit');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Item Price', 'item price', 'ORDER', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'item price');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Item Price Subsidy', 'item price subsidy', 'ORDER', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'item price subsidy');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Lazada Subsidy on Item Price', 'lazada subsidy on item price', 'ORDER', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'lazada subsidy on item price');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Shipping Fee (Paid By Customer)', 'shipping fee (paid by customer)', 'ORDER', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'shipping fee (paid by customer)');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Reversal Item Price', 'reversal item price', 'REFUND', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'reversal item price');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Reversal Lazada Subsidy on Item Price', 'reversal lazada subsidy on item price', 'REFUND', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'reversal lazada subsidy on item price');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Reversal shipping Fee (Paid by Customer)', 'reversal shipping fee (paid by customer)', 'REFUND', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'reversal shipping fee (paid by customer)');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Commission', 'commission', 'COMMISSION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'commission');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Payment Fee', 'payment fee', 'COMMISSION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'payment fee');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Payment Fee Credit', 'payment fee credit', 'COMMISSION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'payment fee credit');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Reversal Commission', 'reversal commission', 'COMMISSION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'reversal commission');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Commission Rebate', 'commission rebate', 'COMMISSION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'commission rebate');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'LazChoice Commission', 'lazchoice commission', 'COMMISSION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'lazchoice commission');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Reversal of LazChoice Commission', 'reversal of lazchoice commission', 'COMMISSION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'reversal of lazchoice commission');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Commission fee - correction for undercharge', 'commission fee - correction for undercharge', 'COMMISSION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'commission fee - correction for undercharge');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Commission fee refund - correction for overcharge', 'commission fee refund - correction for overcharge', 'COMMISSION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'commission fee refund - correction for overcharge');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Payment fee - correction for undercharge', 'payment fee - correction for undercharge', 'COMMISSION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'payment fee - correction for undercharge');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Payment fee refund - correction for overcharge', 'payment fee refund - correction for overcharge', 'COMMISSION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'payment fee refund - correction for overcharge');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Shipping Fee Paid by Seller', 'shipping fee paid by seller', 'FULFILLMENT', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'shipping fee paid by seller');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Reversal Shipping Fee Paid by Seller', 'reversal shipping fee paid by seller', 'FULFILLMENT', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'reversal shipping fee paid by seller');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Shipping Fee (Charged By 3P)', 'shipping fee (charged by 3p)', 'FULFILLMENT', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'shipping fee (charged by 3p)');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'FBL Handling Fee', 'fbl handling fee', 'FULFILLMENT', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'fbl handling fee');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'FBL Outbound Fee', 'fbl outbound fee', 'FULFILLMENT', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'fbl outbound fee');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'International Shipping fees', 'international shipping fees', 'FULFILLMENT', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'international shipping fees');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Domestic Shipping fees', 'domestic shipping fees', 'FULFILLMENT', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'domestic shipping fees');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Shipping Fee Subsidy by Lazada', 'shipping fee subsidy by lazada', 'FULFILLMENT', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'shipping fee subsidy by lazada');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Reversal Shipping Fee Subsidy by Lazada', 'reversal shipping fee subsidy by lazada', 'FULFILLMENT', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'reversal shipping fee subsidy by lazada');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Shipping Fee Voucher (by Lazada)', 'shipping fee voucher (by lazada)', 'FULFILLMENT', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'shipping fee voucher (by lazada)');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Return To Seller Fee', 'return to seller fee', 'RETURN_FEE', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'return to seller fee');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Return Shipping Fees', 'return shipping fees', 'RETURN_FEE', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'return shipping fees');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Returned QC Fee', 'returned qc fee', 'RETURN_FEE', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'returned qc fee');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Failed Delivery Fee', 'failed delivery fee', 'RETURN_FEE', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'failed delivery fee');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'FBL Inbound Fee', 'fbl inbound fee', 'INBOUND_FEE', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'fbl inbound fee');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Inventory Storage Fees', 'inventory storage fees', 'STORAGE', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'inventory storage fees');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Disposal Charge', 'disposal charge', 'REMOVAL', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'disposal charge');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Pullout Charge', 'pullout charge', 'REMOVAL', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'pullout charge');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Promotional Charges Flexi-Combo', 'promotional charges flexi-combo', 'PROMOTION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'promotional charges flexi-combo');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Reversal Promotional Charges Flexi-Combo', 'reversal promotional charges flexi-combo', 'PROMOTION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'reversal promotional charges flexi-combo');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Promotional Charges Bundles', 'promotional charges bundles', 'PROMOTION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'promotional charges bundles');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Reversal Promotional Charges Bundles', 'reversal promotional charges bundles', 'PROMOTION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'reversal promotional charges bundles');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Free Shipping Max Fee', 'free shipping max fee', 'PROMOTION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'free shipping max fee');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Reversal of Free Shipping Max Fee', 'reversal of free shipping max fee', 'PROMOTION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'reversal of free shipping max fee');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Lazcoin discount', 'lazcoin discount', 'PROMOTION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'lazcoin discount');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Reversal Lazcoin discount', 'reversal lazcoin discount', 'PROMOTION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'reversal lazcoin discount');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Sponsored Affiliates', 'sponsored affiliates', 'PROMOTION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'sponsored affiliates');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Promotional Charges Vouchers', 'promotional charges vouchers', 'COUPON', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'promotional charges vouchers');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Reversal Promotional Charges Vouchers', 'reversal promotional charges vouchers', 'COUPON', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'reversal promotional charges vouchers');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Seller Funded Marketing Voucher', 'seller funded marketing voucher', 'COUPON', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'seller funded marketing voucher');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Reversal Seller Funded Marketing Voucher', 'reversal seller funded marketing voucher', 'COUPON', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'reversal seller funded marketing voucher');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Sponsored Product Fee', 'sponsored product fee', 'AD', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'sponsored product fee');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Sponsored Solutions Top-up', 'sponsored solutions top-up', 'AD', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'sponsored solutions top-up');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Lost Claim', 'lost claim', 'REIMBURSEMENT', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'lost claim');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Damaged Claim', 'damaged claim', 'REIMBURSEMENT', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'damaged claim');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Lost & Damaged FBL Inventories', 'lost & damaged fbl inventories', 'REIMBURSEMENT', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'lost & damaged fbl inventories');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Lost Or Damaged - Product', 'lost or damaged - product', 'REIMBURSEMENT', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'lost or damaged - product');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Penalty', 'penalty', 'OTHER', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'penalty');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'LAZADA', 'Penalty Charges', 'penalty charges', 'OTHER', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'LAZADA' AND raw_key = 'penalty charges');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'EBAY', 'FINAL_VALUE_FEE', 'final_value_fee', 'COMMISSION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'EBAY' AND raw_key = 'final_value_fee');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'EBAY', 'FINAL_VALUE_FEE_FIXED_PER_ORDER', 'final_value_fee_fixed_per_order', 'COMMISSION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'EBAY' AND raw_key = 'final_value_fee_fixed_per_order');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'EBAY', 'INTERNATIONAL_FEE', 'international_fee', 'COMMISSION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'EBAY' AND raw_key = 'international_fee');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'EBAY', 'REGULATORY_OPERATING_FEE', 'regulatory_operating_fee', 'COMMISSION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'EBAY' AND raw_key = 'regulatory_operating_fee');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'EBAY', 'BELOW_STANDARD_FEE', 'below_standard_fee', 'COMMISSION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'EBAY' AND raw_key = 'below_standard_fee');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'EBAY', 'HIGH_ITEM_NOT_AS_DESCRIBED_FEE', 'high_item_not_as_described_fee', 'COMMISSION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'EBAY' AND raw_key = 'high_item_not_as_described_fee');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'EBAY', 'Final Value Fee - fixed', 'final value fee - fixed', 'COMMISSION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'EBAY' AND raw_key = 'final value fee - fixed');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'EBAY', 'Final Value Fee - variable', 'final value fee - variable', 'COMMISSION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'EBAY' AND raw_key = 'final value fee - variable');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'EBAY', 'SHIPPING_LABEL', 'shipping_label', 'FULFILLMENT', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'EBAY' AND raw_key = 'shipping_label');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'EBAY', 'INSERTION_FEE', 'insertion_fee', 'OTHER', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'EBAY' AND raw_key = 'insertion_fee');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'EBAY', 'AD_FEE', 'ad_fee', 'AD', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'EBAY' AND raw_key = 'ad_fee');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'EBAY', 'VAT_WITHHOLDING', 'vat_withholding', 'MARKETPLACE_TAX', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'EBAY' AND raw_key = 'vat_withholding');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'EBAY', 'INCOME_TAX_WITHHOLDING', 'income_tax_withholding', 'MARKETPLACE_TAX', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'EBAY' AND raw_key = 'income_tax_withholding');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'EBAY', 'TAX_DEDUCTION_AT_SOURCE', 'tax_deduction_at_source', 'MARKETPLACE_TAX', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'EBAY' AND raw_key = 'tax_deduction_at_source');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'OZON', 'OperationAgentDeliveredToCustomer', 'operationagentdeliveredtocustomer', 'ORDER', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'OZON' AND raw_key = 'operationagentdeliveredtocustomer');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'OZON', 'ClientReturnAgentOperation', 'clientreturnagentoperation', 'REFUND', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'OZON' AND raw_key = 'clientreturnagentoperation');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'OZON', 'MarketplaceRedistributionOfAcquiringOperation', 'marketplaceredistributionofacquiringoperation', 'COMMISSION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'OZON' AND raw_key = 'marketplaceredistributionofacquiringoperation');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'OZON', 'MarketplaceServiceItemDirectFlowLogistic', 'marketplaceserviceitemdirectflowlogistic', 'FULFILLMENT', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'OZON' AND raw_key = 'marketplaceserviceitemdirectflowlogistic');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'OZON', 'MarketplaceServiceItemDeliveryKGT', 'marketplaceserviceitemdeliverykgt', 'FULFILLMENT', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'OZON' AND raw_key = 'marketplaceserviceitemdeliverykgt');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'OZON', 'OperationItemReturn', 'operationitemreturn', 'RETURN_FEE', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'OZON' AND raw_key = 'operationitemreturn');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'OZON', 'OperationReturnGoodsFBSofRMS', 'operationreturngoodsfbsofrms', 'RETURN_FEE', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'OZON' AND raw_key = 'operationreturngoodsfbsofrms');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'OZON', 'MarketplaceServiceItemReturnFlowLogistic', 'marketplaceserviceitemreturnflowlogistic', 'RETURN_FEE', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'OZON' AND raw_key = 'marketplaceserviceitemreturnflowlogistic');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'OZON', 'MarketplaceServiceItemRedistributionReturnsPVZ', 'marketplaceserviceitemredistributionreturnspvz', 'RETURN_FEE', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'OZON' AND raw_key = 'marketplaceserviceitemredistributionreturnspvz');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'OZON', 'OperationMarketplaceServiceStorage', 'operationmarketplaceservicestorage', 'STORAGE', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'OZON' AND raw_key = 'operationmarketplaceservicestorage');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'OZON', 'OperationMarketplaceCrossDockServiceWriteOff', 'operationmarketplacecrossdockservicewriteoff', 'INBOUND_FEE', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'OZON' AND raw_key = 'operationmarketplacecrossdockservicewriteoff');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'OZON', 'MarketplaceMarketingActionCostOperation', 'marketplacemarketingactioncostoperation', 'PROMOTION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'OZON' AND raw_key = 'marketplacemarketingactioncostoperation');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'OZON', 'OperationMarketplaceServicePremiumCashback', 'operationmarketplaceservicepremiumcashback', 'PROMOTION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'OZON' AND raw_key = 'operationmarketplaceservicepremiumcashback');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'OZON', 'MarketplaceServicePremiumCashbackIndividualPoints', 'marketplaceservicepremiumcashbackindividualpoints', 'PROMOTION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'OZON' AND raw_key = 'marketplaceservicepremiumcashbackindividualpoints');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'OZON', 'OperationElectronicServicesPromotionInSearch', 'operationelectronicservicespromotioninsearch', 'AD', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'OZON' AND raw_key = 'operationelectronicservicespromotioninsearch');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'OZON', 'OperationSubscriptionPremium', 'operationsubscriptionpremium', 'SUBSCRIPTION', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'OZON' AND raw_key = 'operationsubscriptionpremium');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'OZON', 'OperationDefectiveWriteOff', 'operationdefectivewriteoff', 'REIMBURSEMENT', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'OZON' AND raw_key = 'operationdefectivewriteoff');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'OZON', 'OperationLackWriteOff', 'operationlackwriteoff', 'REIMBURSEMENT', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'OZON' AND raw_key = 'operationlackwriteoff');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT 1, 'OZON', 'OperationClaim', 'operationclaim', 'REIMBURSEMENT', 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping WHERE tenant_id = 1 AND platform = 'OZON' AND raw_key = 'operationclaim');
