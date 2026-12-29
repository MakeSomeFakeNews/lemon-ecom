-- 创建调拨出库单前登记，核实受理结果后清除。历史草稿可能已经向服务商提交，须先核对。
ALTER TABLE ecom_owh_transfer ADD COLUMN pending_push_id VARCHAR(32) DEFAULT NULL COMMENT '调拨出库创建结果待核对的请求标识';
UPDATE ecom_owh_transfer SET pending_push_id = CONCAT('legacy-', id)
WHERE status = 'DRAFT' AND from_mapping_id IS NOT NULL AND pending_push_id IS NULL
  AND (push_token IS NOT NULL OR push_time IS NOT NULL OR error_msg IS NOT NULL OR late_order_no IS NOT NULL);
