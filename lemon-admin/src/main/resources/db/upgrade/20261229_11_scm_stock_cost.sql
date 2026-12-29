-- 新单保留实际分配到明细的金额。历史明细无可靠分摊依据，保留 NULL 并沿用原报表口径。
ALTER TABLE scm_trade_doc_item ADD COLUMN discount_share_net DECIMAL(18, 2) DEFAULT NULL COMMENT '本行实际分摊的不含税优惠（本位币），旧单为空' AFTER discount_share;
ALTER TABLE scm_trade_doc_item ADD COLUMN stock_cost_amount DECIMAL(18, 2) DEFAULT NULL COMMENT '销售出库或退货的实际库存成本金额（本位币），旧单为空' AFTER freight_share;
-- 不用当前往来单位倒填旧申请。订单可能已经反审核重编。
ALTER TABLE scm_order_change ADD COLUMN basis_partner_id BIGINT DEFAULT NULL COMMENT '变更申请时的往来单位，旧申请为空' AFTER order_id;
