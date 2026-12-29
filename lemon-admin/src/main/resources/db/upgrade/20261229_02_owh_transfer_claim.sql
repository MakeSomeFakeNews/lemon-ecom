-- 调拨提交、取消和修改互斥。旧草稿没有占用标识，推送失败的仍先按调拨单号核实
ALTER TABLE ecom_owh_transfer ADD COLUMN push_token VARCHAR(32) DEFAULT NULL COMMENT '调拨草稿操作占用标识';
ALTER TABLE ecom_owh_transfer ADD COLUMN late_order_no VARCHAR(255) DEFAULT NULL COMMENT '迟到受理待核对的服务商出库单号，逗号分隔';
