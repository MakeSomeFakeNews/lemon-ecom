-- 海外仓推送占用超时、被重推或取消接手之后才返回受理的服务商单号：单独登记待核对，处理之前包裹视为被海外仓占用
ALTER TABLE ecom_owh_outbound ADD COLUMN late_order_no VARCHAR(255) DEFAULT NULL COMMENT '占用被接手后才返回受理的服务商单号（待核对，逗号分隔）';
