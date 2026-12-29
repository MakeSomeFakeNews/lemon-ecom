-- 当前映射可能已经换绑，占用时间也可能是重试时间，不能据此推断旧请求的账号、仓码或首次创建时间。
ALTER TABLE ecom_owh_transfer ADD COLUMN push_account_id BIGINT DEFAULT NULL COMMENT '调拨出库原服务商账号';
ALTER TABLE ecom_owh_transfer ADD COLUMN push_owh_code VARCHAR(64) DEFAULT NULL COMMENT '调拨出库原服务商仓库代码';
ALTER TABLE ecom_owh_transfer ADD COLUMN first_push_time DATETIME DEFAULT NULL COMMENT '调拨出库首次实际创建请求时间';
-- 已执行 03 的旧库也可能有确认未受理后仅保留推送时间的草稿，或中断后只剩占用 / 错误信息。
-- 无法推断当时使用的账号和仓码，统一进入原请求核实流程，不覆盖任何已存在的请求标识。
UPDATE ecom_owh_transfer SET pending_push_id = CONCAT('origin-', id)
WHERE status = 'DRAFT' AND from_mapping_id IS NOT NULL AND pending_push_id IS NULL
  AND push_account_id IS NULL AND push_owh_code IS NULL AND first_push_time IS NULL
  AND (push_token IS NOT NULL OR push_time IS NOT NULL OR error_msg IS NOT NULL OR late_order_no IS NOT NULL);

-- 多次接管可能收到不同账号的同号回执。这里只存尚未核对的迟到单，不覆盖调拨单当前的调出仓和请求。
CREATE TABLE IF NOT EXISTS ecom_owh_transfer_late (
    id              BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id       BIGINT      NOT NULL DEFAULT 1 COMMENT '租户ID',
    transfer_id     BIGINT      NOT NULL COMMENT '海外仓调拨单',
    account_id      BIGINT      NOT NULL COMMENT '原服务商账号',
    mapping_id      BIGINT               DEFAULT NULL COMMENT '原调出仓映射，旧请求无法还原时为空',
    owh_code        VARCHAR(64) NOT NULL COMMENT '原服务商仓库代码',
    first_push_time DATETIME    NOT NULL COMMENT '原创建请求时间',
    owh_out_no      VARCHAR(64) NOT NULL COMMENT '迟到的服务商出库单号',
    PRIMARY KEY (id),
    KEY idx_ecom_owh_transfer_late (transfer_id, tenant_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '海外仓调拨迟到受理单的原推送信息';
