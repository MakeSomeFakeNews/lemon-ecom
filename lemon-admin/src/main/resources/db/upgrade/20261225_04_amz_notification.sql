-- 亚马逊消息通知：店铺的 SQS 队列与访问密钥（加密）、订阅、收到的通知（按通知 ID 去重）；菜单在「运营管理 → 店铺管理」（992）
CREATE TABLE ecom_amz_notify_channel (
    id                    BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id             BIGINT       NOT NULL DEFAULT 1 COMMENT '租户ID',
    store_id              BIGINT       NOT NULL COMMENT '店铺',
    queue_arn             VARCHAR(255) NOT NULL COMMENT 'SQS 队列 ARN',
    region                VARCHAR(32)  NOT NULL COMMENT 'AWS 区域',
    endpoint_url          VARCHAR(255)          DEFAULT NULL COMMENT '自定义 SQS 服务地址，为空按区域取默认地址',
    credentials           VARCHAR(1000)         DEFAULT NULL COMMENT '访问密钥（加密保存，只写不读）',
    destination_id        VARCHAR(128)          DEFAULT NULL COMMENT '亚马逊的 SQS 目的地 ID',
    bridge_destination_id VARCHAR(128)          DEFAULT NULL COMMENT '亚马逊的 EventBridge 目的地 ID',
    status                TINYINT      NOT NULL DEFAULT 1 COMMENT '状态 1启用 0停用',
    last_poll_time        DATETIME              DEFAULT NULL COMMENT '最近收取时间',
    last_received         INT                   DEFAULT NULL COMMENT '最近一次收到的消息数',
    last_error            VARCHAR(500)          DEFAULT NULL COMMENT '最近一次收取失败的原因',
    remark                VARCHAR(255)          DEFAULT NULL COMMENT '备注',
    create_time           DATETIME              DEFAULT NULL COMMENT '创建时间',
    update_time           DATETIME              DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_ecom_amz_notify_channel (store_id, tenant_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '亚马逊通知队列（每个店铺一个）';
CREATE TABLE ecom_amz_subscription (
    id                BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id         BIGINT       NOT NULL DEFAULT 1 COMMENT '租户ID',
    store_id          BIGINT       NOT NULL COMMENT '店铺',
    notification_type VARCHAR(64)  NOT NULL COMMENT '通知类型(字典 ecom_amz_notification_type)',
    payload_version   VARCHAR(32)           DEFAULT NULL COMMENT '报文版本',
    subscription_id   VARCHAR(128) NOT NULL COMMENT '亚马逊订阅 ID',
    destination_id    VARCHAR(128)          DEFAULT NULL COMMENT '目的地 ID',
    create_time       DATETIME              DEFAULT NULL COMMENT '创建时间',
    update_time       DATETIME              DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_ecom_amz_subscription (store_id, notification_type, tenant_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '亚马逊通知订阅';
CREATE TABLE ecom_amz_notification (
    id                BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id         BIGINT       NOT NULL DEFAULT 1 COMMENT '租户ID',
    store_id          BIGINT                DEFAULT NULL COMMENT '店铺，找不到时为空',
    channel_id        BIGINT       NOT NULL COMMENT '收到通知的队列',
    notification_id   VARCHAR(128) NOT NULL COMMENT '通知 ID（去重）',
    notification_type VARCHAR(64)  NOT NULL COMMENT '通知类型',
    seller_id         VARCHAR(64)           DEFAULT NULL COMMENT '卖家 ID',
    marketplace_id    VARCHAR(32)           DEFAULT NULL COMMENT '站点 ID',
    biz_key           VARCHAR(128)          DEFAULT NULL COMMENT '通知的对象：订单号、ASIN、报告 ID、SKU',
    event_time        DATETIME              DEFAULT NULL COMMENT '事件发生时间',
    payload           MEDIUMTEXT   NOT NULL COMMENT '通知报文',
    status            VARCHAR(16)  NOT NULL COMMENT '处理状态(字典 ecom_amz_notification_status)',
    message           VARCHAR(500)          DEFAULT NULL COMMENT '处理结果 / 失败原因',
    attempts          INT          NOT NULL DEFAULT 0 COMMENT '失败次数',
    next_time         DATETIME              DEFAULT NULL COMMENT '下次处理时间，为空表示不再自动处理',
    process_time      DATETIME              DEFAULT NULL COMMENT '最近处理时间',
    create_time       DATETIME              DEFAULT NULL COMMENT '创建时间（收到时间）',
    update_time       DATETIME              DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_ecom_amz_notification (notification_id, tenant_id),
    KEY idx_ecom_amz_notification_next (status, next_time),
    KEY idx_ecom_amz_notification_key (store_id, notification_type, biz_key),
    KEY idx_ecom_amz_notification_time (create_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '收到的亚马逊通知';

INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 630, 992, '亚马逊通知', 'C', '/ecom/amz-notify', 'ecom/amz-notify/index', 'ecom:amzNotify:list', 'NotificationOutlined', 4, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 630);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6300, 630, '维护队列与订阅', 'F', NULL, NULL, 'ecom:amzNotify:edit', NULL, 1, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6300);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6301, 630, '收取 / 重新处理通知', 'F', NULL, NULL, 'ecom:amzNotify:process', NULL, 2, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6301);

INSERT INTO sys_dict_type (id, name, type, kind, status, remark, create_time, update_time)
SELECT 430, '亚马逊通知类型', 'ecom_amz_notification_type', 'SYSTEM', 1, 'Notifications API 的通知类型', NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE type = 'ecom_amz_notification_type');
INSERT INTO sys_dict_type (id, name, type, kind, status, remark, create_time, update_time)
SELECT 431, '通知处理状态', 'ecom_amz_notification_status', 'SYSTEM', 1, '亚马逊通知的处理状态', NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE type = 'ecom_amz_notification_status');

INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_amz_notification_type', '订单变化', 'ORDER_CHANGE', 'blue', 1, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_amz_notification_type' AND dict_value = 'ORDER_CHANGE');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_amz_notification_type', '报价变化', 'ANY_OFFER_CHANGED', 'orange', 2, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_amz_notification_type' AND dict_value = 'ANY_OFFER_CHANGED');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_amz_notification_type', '报告完成', 'REPORT_PROCESSING_FINISHED', 'green', 3, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_amz_notification_type' AND dict_value = 'REPORT_PROCESSING_FINISHED');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_amz_notification_type', 'FBA 库存变化', 'FBA_INVENTORY_AVAILABILITY_CHANGES', 'cyan', 4, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_amz_notification_type' AND dict_value = 'FBA_INVENTORY_AVAILABILITY_CHANGES');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_amz_notification_type', '商品状态变化', 'LISTINGS_ITEM_STATUS_CHANGE', 'purple', 5, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_amz_notification_type' AND dict_value = 'LISTINGS_ITEM_STATUS_CHANGE');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_amz_notification_status', '待处理', 'PENDING', 'processing', 1, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_amz_notification_status' AND dict_value = 'PENDING');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_amz_notification_status', '已处理', 'DONE', 'green', 2, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_amz_notification_status' AND dict_value = 'DONE');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_amz_notification_status', '已忽略', 'IGNORED', 'default', 3, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_amz_notification_status' AND dict_value = 'IGNORED');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_amz_notification_status', '失败', 'FAILED', 'red', 4, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_amz_notification_status' AND dict_value = 'FAILED');

-- 内置角色：超级管理员、电商运营全部，总经理只读
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.id, m.id FROM sys_role r JOIN sys_menu m ON m.id IN (630, 6300, 6301)
WHERE r.id IN (1, 5) AND NOT EXISTS (SELECT 1 FROM sys_role_menu x WHERE x.role_id = r.id AND x.menu_id = m.id);
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.id, m.id FROM sys_role r JOIN sys_menu m ON m.id IN (630)
WHERE r.id = 3 AND NOT EXISTS (SELECT 1 FROM sys_role_menu x WHERE x.role_id = r.id AND x.menu_id = m.id);
