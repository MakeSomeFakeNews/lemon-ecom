-- 亚马逊报告：结算报告自动拉取、流量与转化、平台仓库存同步
CREATE TABLE ecom_traffic_daily (
    id                   BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id            BIGINT         NOT NULL DEFAULT 1 COMMENT '租户ID',
    store_id             BIGINT         NOT NULL COMMENT '店铺',
    traffic_date         DATE           NOT NULL COMMENT '日期（站点当地日期）',
    asin                 VARCHAR(32)    NOT NULL DEFAULT '' COMMENT '子 ASIN，空为全店合计（访客数跨 ASIN 去重，不等于各 ASIN 之和）',
    parent_asin          VARCHAR(32)             DEFAULT NULL COMMENT '父 ASIN',
    sessions             INT            NOT NULL DEFAULT 0 COMMENT '访客数（sessions）',
    page_views           INT            NOT NULL DEFAULT 0 COMMENT '浏览量（pageViews）',
    buy_box_percent      DECIMAL(9, 2)           DEFAULT NULL COMMENT '购买按钮赢得率（%）',
    units_ordered        INT            NOT NULL DEFAULT 0 COMMENT '订购件数',
    order_items          INT            NOT NULL DEFAULT 0 COMMENT '订购商品笔数（totalOrderItems）',
    ordered_sales        DECIMAL(18, 2) NOT NULL DEFAULT 0 COMMENT '订购销售额',
    currency             VARCHAR(8)              DEFAULT NULL COMMENT '币种',
    unit_session_percent DECIMAL(12, 2)          DEFAULT NULL COMMENT '转化率（%，unitSessionPercentage = 订购件数 ÷ 访客数）',
    create_time          DATETIME                DEFAULT NULL COMMENT '创建时间',
    update_time          DATETIME                DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_ecom_traffic_daily (store_id, traffic_date, asin, tenant_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '流量与转化日报（亚马逊销售与流量报告）';
ALTER TABLE ecom_amz_report ADD COLUMN ref_no VARCHAR(64) DEFAULT NULL COMMENT '报告写入的单据编号（结算报告为结算编号）';
-- 内置费用映射补充（已有亚马逊内置映射的全部租户）
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'ExportCharge', 'exportcharge', 'ORDER', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'exportcharge');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'Goodwill', 'goodwill', 'REFUND', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'goodwill');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'RestockingFee', 'restockingfee', 'REFUND', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'restockingfee');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'ReturnShipping', 'returnshipping', 'REFUND', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'returnshipping');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'ItemWithheldTax', 'itemwithheldtax', 'MARKETPLACE_TAX', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'itemwithheldtax');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'MarketplaceFacilitatorTax-Giftwrap', 'marketplacefacilitatortax-giftwrap', 'MARKETPLACE_TAX', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'marketplacefacilitatortax-giftwrap');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'MarketplaceFacilitatorTax-RestockingFee', 'marketplacefacilitatortax-restockingfee', 'MARKETPLACE_TAX', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'marketplacefacilitatortax-restockingfee');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'MarketplaceFacilitatorTax-Other', 'marketplacefacilitatortax-other', 'MARKETPLACE_TAX', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'marketplacefacilitatortax-other');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'MarketplaceFacilitatorVAT-Giftwrap', 'marketplacefacilitatorvat-giftwrap', 'MARKETPLACE_TAX', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'marketplacefacilitatorvat-giftwrap');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'LowValueGoodsTax-Shipping', 'lowvaluegoodstax-shipping', 'MARKETPLACE_TAX', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'lowvaluegoodstax-shipping');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'ShippingHB', 'shippinghb', 'COMMISSION', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'shippinghb');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'SalesTaxServiceFee', 'salestaxservicefee', 'COMMISSION', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'salestaxservicefee');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'GiftwrapChargeback', 'giftwrapchargeback', 'FULFILLMENT', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'giftwrapchargeback');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'Shipment-Fees', 'shipment-fees', 'FULFILLMENT', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'shipment-fees');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'Shipping label purchase', 'shipping label purchase', 'FULFILLMENT', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'shipping label purchase');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'ShippingServices', 'shippingservices', 'FULFILLMENT', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'shippingservices');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'ShippingServicesRefund', 'shippingservicesrefund', 'FULFILLMENT', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'shippingservicesrefund');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'FBACustomerReturnPerOrderFee', 'fbacustomerreturnperorderfee', 'RETURN_FEE', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'fbacustomerreturnperorderfee');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'FBACustomerReturnWeightBasedFee', 'fbacustomerreturnweightbasedfee', 'RETURN_FEE', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'fbacustomerreturnweightbasedfee');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'FBA Inbound Placement Service Fee', 'fba inbound placement service fee', 'INBOUND_FEE', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'fba inbound placement service fee');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'Manual Processing Fee', 'manual processing fee', 'INBOUND_FEE', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'manual processing fee');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'Manual Processing Fee Reimbursement', 'manual processing fee reimbursement', 'INBOUND_FEE', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'manual processing fee reimbursement');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'LightningDealFee Special', 'lightningdealfee special', 'DEAL', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'lightningdealfee special');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'FBA Inventory Reimbursement', 'fba inventory reimbursement', 'REIMBURSEMENT', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'fba inventory reimbursement');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'FBA Inventory Reimbursement - Customer Return', 'fba inventory reimbursement - customer return', 'REIMBURSEMENT', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'fba inventory reimbursement - customer return');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'WAREHOUSE_DAMAGE_EXCEPTION', 'warehouse_damage_exception', 'REIMBURSEMENT', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'warehouse_damage_exception');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'COMPENSATED_CLAWBACK', 'compensated_clawback', 'REIMBURSEMENT', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'compensated_clawback');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'INCORRECT_FEES_ITEMS', 'incorrect_fees_items', 'REIMBURSEMENT', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'incorrect_fees_items');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'INCORRECT_FEES_NON_ITEMIZED', 'incorrect_fees_non_itemized', 'REIMBURSEMENT', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'incorrect_fees_non_itemized');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'CS_ERROR_ITEMS', 'cs_error_items', 'REIMBURSEMENT', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'cs_error_items');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'MULTICHANNEL_ORDER_DAMAGED', 'multichannel_order_damaged', 'REIMBURSEMENT', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'multichannel_order_damaged');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'MULTICHANNEL_ORDER_LATE', 'multichannel_order_late', 'REIMBURSEMENT', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'multichannel_order_late');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'MULTICHANNEL_ORDER_LOST', 'multichannel_order_lost', 'REIMBURSEMENT', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'multichannel_order_lost');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'REMOVAL_ORDER_DAMAGED', 'removal_order_damaged', 'REIMBURSEMENT', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'removal_order_damaged');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'Refund Reimbursal', 'refund reimbursal', 'REIMBURSEMENT', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'refund reimbursal');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'BalanceAdjustment', 'balanceadjustment', 'ADJUSTMENT', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'balanceadjustment');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'Balance Adjustment', 'balance adjustment', 'ADJUSTMENT', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'balance adjustment');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'NonSubscriptionFeeAdj', 'nonsubscriptionfeeadj', 'ADJUSTMENT', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'nonsubscriptionfeeadj');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'Failed Disbursement', 'failed disbursement', 'RESERVE', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'failed disbursement');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'Payable to Amazon', 'payable to amazon', 'RESERVE', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'payable to amazon');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'Successful charge', 'successful charge', 'RESERVE', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'successful charge');
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'AMAZON', 'Amazon Capital Services', 'amazon capital services', 'RESERVE', 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE platform = 'AMAZON' AND builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'AMAZON' AND m.raw_key = 'amazon capital services');
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 600, 996, '流量转化', 'C', '/ecom/traffic', 'ecom/traffic/index', 'ecom:traffic:list', 'FundViewOutlined', 6, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 600);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6000, 600, '同步流量数据', 'F', NULL, NULL, 'ecom:traffic:sync', NULL, 1, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6000);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6001, 426, '同步平台库存', 'F', NULL, NULL, 'ecom:platformStock:sync', NULL, 2, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6001);
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_amz_report_type', '结算报告', 'SETTLEMENT', 'gold', 7, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_amz_report_type' AND dict_value = 'SETTLEMENT');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_amz_report_type', '销售与流量', 'SALES_TRAFFIC', 'magenta', 8, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_amz_report_type' AND dict_value = 'SALES_TRAFFIC');
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.id, m.id FROM sys_role r JOIN sys_menu m ON m.id IN (23, 996, 600, 6000, 6001)
WHERE r.id IN (1, 5) AND NOT EXISTS (SELECT 1 FROM sys_role_menu x WHERE x.role_id = r.id AND x.menu_id = m.id);
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.id, m.id FROM sys_role r JOIN sys_menu m ON m.id IN (23, 996, 600)
WHERE r.id = 3 AND NOT EXISTS (SELECT 1 FROM sys_role_menu x WHERE x.role_id = r.id AND x.menu_id = m.id);
-- FBA 报告每日同步改为默认启用（没有授权的店铺自动跳过）：只处理从未执行过、仍是原默认停用状态的任务，手工停用过的不变
UPDATE sys_job SET status = 1 WHERE job_key = 'ecom.fbaDailySync' AND status = 0 AND last_run_time IS NULL;
