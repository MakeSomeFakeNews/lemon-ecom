-- 亚马逊多渠道配送（MCF）：其他平台的订单用亚马逊店铺的 FBA 库存配送；菜单在「物流管理 → FBA」（997）
CREATE TABLE ecom_mcf_order (
    id                  BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id           BIGINT         NOT NULL DEFAULT 1 COMMENT '租户ID',
    mcf_no              VARCHAR(32)    NOT NULL COMMENT '配送单号（编码规则 MCF）',
    seller_order_id     VARCHAR(40)    NOT NULL COMMENT '向亚马逊提交的订单号 sellerFulfillmentOrderId',
    package_id          BIGINT         NOT NULL COMMENT '包裹',
    store_id            BIGINT         NOT NULL COMMENT '订单所属店铺',
    amz_store_id        BIGINT         NOT NULL COMMENT '使用 FBA 库存的亚马逊店铺',
    warehouse_id        BIGINT         NOT NULL COMMENT '平台仓（出库仓）',
    origin_warehouse_id BIGINT                  DEFAULT NULL COMMENT '包裹原来的发货仓，取消后恢复',
    speed               VARCHAR(16)    NOT NULL COMMENT '时效(字典 ecom_mcf_speed)',
    blank_box           TINYINT        NOT NULL DEFAULT 0 COMMENT '无亚马逊标识包装 1是',
    block_amzl          TINYINT        NOT NULL DEFAULT 0 COMMENT '不使用亚马逊自有物流 1是',
    status              VARCHAR(16)    NOT NULL COMMENT '状态(字典 ecom_mcf_status)',
    amz_status          VARCHAR(32)             DEFAULT NULL COMMENT '亚马逊的订单状态',
    est_fee             DECIMAL(18, 2)          DEFAULT NULL COMMENT '预估费用',
    fee_currency        VARCHAR(8)              DEFAULT NULL COMMENT '费用币种',
    est_fee_base        DECIMAL(18, 2)          DEFAULT NULL COMMENT '预估费用（本位币），发货时计入订单物流成本',
    est_arrival         DATETIME                DEFAULT NULL COMMENT '预计最晚送达',
    carrier_name        VARCHAR(64)             DEFAULT NULL COMMENT '承运商',
    tracking_no         VARCHAR(64)             DEFAULT NULL COMMENT '运单号',
    tracking_nos        VARCHAR(500)            DEFAULT NULL COMMENT '全部运单号（亚马逊拆成多个包裹时）',
    submit_time         DATETIME                DEFAULT NULL COMMENT '提交时间',
    ship_time           DATETIME                DEFAULT NULL COMMENT '亚马逊发货时间',
    sync_time           DATETIME                DEFAULT NULL COMMENT '最近同步时间',
    error_msg           VARCHAR(500)            DEFAULT NULL COMMENT '失败原因',
    remark              VARCHAR(255)            DEFAULT NULL COMMENT '备注',
    create_by           BIGINT                  DEFAULT NULL COMMENT '提交人',
    create_time         DATETIME                DEFAULT NULL COMMENT '创建时间',
    update_time         DATETIME                DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_ecom_mcf_order_no (mcf_no, tenant_id),
    KEY idx_ecom_mcf_order_seller (seller_order_id),
    KEY idx_ecom_mcf_order_package (package_id),
    KEY idx_ecom_mcf_order_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '亚马逊多渠道配送单';
CREATE TABLE ecom_mcf_item (
    id           BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id    BIGINT         NOT NULL DEFAULT 1 COMMENT '租户ID',
    mcf_id       BIGINT         NOT NULL COMMENT '配送单',
    material_id  BIGINT         NOT NULL COMMENT '物料',
    material_qty DECIMAL(18, 4) NOT NULL COMMENT '物料数量',
    seller_sku   VARCHAR(64)    NOT NULL COMMENT '亚马逊平台 SKU',
    qty          INT            NOT NULL COMMENT '件数',
    create_time  DATETIME                DEFAULT NULL COMMENT '创建时间',
    update_time  DATETIME                DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_ecom_mcf_item (mcf_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '亚马逊多渠道配送单明细';

INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 631, 997, '多渠道配送', 'C', '/ecom/mcf', 'ecom/mcf/index', 'ecom:mcf:list', 'DeliveredProcedureOutlined', 7, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 631);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6310, 631, '提交 / 同步配送', 'F', NULL, NULL, 'ecom:mcf:add', NULL, 1, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6310);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6311, 631, '取消 / 处理异常', 'F', NULL, NULL, 'ecom:mcf:cancel', NULL, 2, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6311);

INSERT INTO sys_dict_type (id, name, type, kind, status, remark, create_time, update_time)
SELECT 432, '多渠道配送状态', 'ecom_mcf_status', 'SYSTEM', 1, '亚马逊多渠道配送单的状态', NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE type = 'ecom_mcf_status');
INSERT INTO sys_dict_type (id, name, type, kind, status, remark, create_time, update_time)
SELECT 433, '多渠道配送时效', 'ecom_mcf_speed', 'SYSTEM', 1, '亚马逊多渠道配送的时效', NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE type = 'ecom_mcf_speed');

INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_amz_notification_type', '配送状态变化', 'FULFILLMENT_ORDER_STATUS', 'geekblue', 6, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_amz_notification_type' AND dict_value = 'FULFILLMENT_ORDER_STATUS');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_mcf_status', '提交中', 'SUBMITTING', 'default', 1, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_mcf_status' AND dict_value = 'SUBMITTING');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_mcf_status', '已提交', 'SUBMITTED', 'processing', 2, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_mcf_status' AND dict_value = 'SUBMITTED');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_mcf_status', '亚马逊已发货', 'OUTBOUND', 'cyan', 3, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_mcf_status' AND dict_value = 'OUTBOUND');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_mcf_status', '已发货', 'SHIPPED', 'green', 4, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_mcf_status' AND dict_value = 'SHIPPED');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_mcf_status', '需人工处理', 'EXCEPTION', 'orange', 5, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_mcf_status' AND dict_value = 'EXCEPTION');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_mcf_status', '已取消', 'CANCELLED', 'default', 6, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_mcf_status' AND dict_value = 'CANCELLED');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_mcf_status', '失败', 'FAILED', 'red', 7, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_mcf_status' AND dict_value = 'FAILED');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_mcf_speed', '标准', 'STANDARD', 'blue', 1, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_mcf_speed' AND dict_value = 'STANDARD');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_mcf_speed', '加急', 'EXPEDITED', 'orange', 2, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_mcf_speed' AND dict_value = 'EXPEDITED');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_mcf_speed', '优先', 'PRIORITY', 'red', 3, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_mcf_speed' AND dict_value = 'PRIORITY');

-- 内置角色：超级管理员、电商运营全部，总经理只读
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.id, m.id FROM sys_role r JOIN sys_menu m ON m.id IN (631, 6310, 6311)
WHERE r.id IN (1, 5) AND NOT EXISTS (SELECT 1 FROM sys_role_menu x WHERE x.role_id = r.id AND x.menu_id = m.id);
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.id, m.id FROM sys_role r JOIN sys_menu m ON m.id IN (631)
WHERE r.id = 3 AND NOT EXISTS (SELECT 1 FROM sys_role_menu x WHERE x.role_id = r.id AND x.menu_id = m.id);
