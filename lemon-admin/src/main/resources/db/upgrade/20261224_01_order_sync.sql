-- 订单同步：没有拉完时的续拉位置；没有写入的订单保留内容供下次重试
ALTER TABLE ecom_store ADD COLUMN order_cursor VARCHAR(2000) DEFAULT NULL COMMENT '订单没有拉完时的续拉位置';
ALTER TABLE ecom_store ADD COLUMN order_cursor_since DATETIME DEFAULT NULL COMMENT '续拉的起始时间条件';
ALTER TABLE ecom_store ADD COLUMN order_cursor_start DATETIME DEFAULT NULL COMMENT '这一轮拉取开始的时间，拉完后作为订单同步时间';
CREATE TABLE ecom_order_sync_failure (
    id                BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id         BIGINT       NOT NULL DEFAULT 1 COMMENT '租户ID',
    store_id          BIGINT       NOT NULL COMMENT '店铺',
    platform_order_no VARCHAR(64)  NOT NULL COMMENT '平台订单号',
    payload           MEDIUMTEXT   NOT NULL COMMENT '取到的订单内容（JSON）',
    message           VARCHAR(500)          DEFAULT NULL COMMENT '没有写入的原因',
    create_time       DATETIME              DEFAULT NULL COMMENT '创建时间',
    update_time       DATETIME              DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_ecom_order_sync_failure (store_id, platform_order_no, tenant_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '同步时没有写入的平台订单（下次同步重试）';
