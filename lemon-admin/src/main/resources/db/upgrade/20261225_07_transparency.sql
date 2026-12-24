-- 亚马逊透明计划：登记加入透明计划的 SKU、导入的透明码（租户内唯一）、导入与打印批次；菜单在「商品管理 → 商品资料」（981）
CREATE TABLE ecom_transparency_sku (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id   BIGINT       NOT NULL DEFAULT 1 COMMENT '租户ID',
    store_id    BIGINT       NOT NULL COMMENT '店铺',
    listing_id  BIGINT       NOT NULL COMMENT '在线商品',
    seller_sku  VARCHAR(64)  NOT NULL COMMENT '平台 SKU',
    asin        VARCHAR(64)           DEFAULT NULL COMMENT 'ASIN',
    gtin        VARCHAR(14)           DEFAULT NULL COMMENT '登记透明计划的 GTIN，导入时核对',
    warn_qty    INT          NOT NULL DEFAULT 0 COMMENT '余量低于它时预警，0 不预警',
    status      TINYINT      NOT NULL DEFAULT 1 COMMENT '状态 1启用 0停用（已退出）',
    remark      VARCHAR(255)          DEFAULT NULL COMMENT '备注',
    create_time DATETIME              DEFAULT NULL COMMENT '创建时间',
    update_time DATETIME              DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_ecom_transparency_sku (store_id, seller_sku, tenant_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '加入透明计划的 SKU';
CREATE TABLE ecom_transparency_code (
    id              BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id       BIGINT      NOT NULL DEFAULT 1 COMMENT '租户ID',
    sku_id          BIGINT      NOT NULL COMMENT '透明计划 SKU',
    store_id        BIGINT      NOT NULL COMMENT '店铺',
    code            VARCHAR(64) NOT NULL COMMENT '透明码',
    status          VARCHAR(16) NOT NULL COMMENT '状态(字典 ecom_transparency_code_status)',
    import_batch_id BIGINT               DEFAULT NULL COMMENT '导入批次',
    print_batch_id  BIGINT               DEFAULT NULL COMMENT '打印批次',
    create_time     DATETIME             DEFAULT NULL COMMENT '创建时间',
    update_time     DATETIME             DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_ecom_transparency_code (code, tenant_id),
    KEY idx_ecom_transparency_code_sku (sku_id, status),
    KEY idx_ecom_transparency_code_print (print_batch_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '透明码';
CREATE TABLE ecom_transparency_batch (
    id          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id   BIGINT      NOT NULL DEFAULT 1 COMMENT '租户ID',
    sku_id      BIGINT      NOT NULL COMMENT '透明计划 SKU',
    store_id    BIGINT      NOT NULL COMMENT '店铺',
    batch_type  VARCHAR(16) NOT NULL COMMENT '类型(字典 ecom_transparency_batch_type)',
    qty         INT         NOT NULL COMMENT '数量',
    remark      VARCHAR(255)         DEFAULT NULL COMMENT '文件名 / 打印用途',
    print_count INT         NOT NULL DEFAULT 0 COMMENT '打印次数',
    create_by   BIGINT               DEFAULT NULL COMMENT '操作人',
    create_time DATETIME             DEFAULT NULL COMMENT '创建时间',
    update_time DATETIME             DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_ecom_transparency_batch_sku (sku_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '透明码导入 / 打印批次';

INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 633, 981, '透明计划', 'C', '/ecom/transparency', 'ecom/transparency/index', 'ecom:transparency:list', 'SafetyOutlined', 4, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 633);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6330, 633, '登记 SKU', 'F', NULL, NULL, 'ecom:transparency:edit', NULL, 1, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6330);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6331, 633, '导入 / 作废透明码', 'F', NULL, NULL, 'ecom:transparency:import', NULL, 2, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6331);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6332, 633, '分配打印', 'F', NULL, NULL, 'ecom:transparency:print', NULL, 3, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6332);

INSERT INTO sys_dict_type (id, name, type, kind, status, remark, create_time, update_time)
SELECT 436, '透明码状态', 'ecom_transparency_code_status', 'SYSTEM', 1, '亚马逊透明计划的透明码状态', NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE type = 'ecom_transparency_code_status');
INSERT INTO sys_dict_type (id, name, type, kind, status, remark, create_time, update_time)
SELECT 437, '透明码批次类型', 'ecom_transparency_batch_type', 'SYSTEM', 1, '导入 / 分配打印', NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE type = 'ecom_transparency_batch_type');

INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_transparency_code_status', '可用', 'AVAILABLE', 'green', 1, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_transparency_code_status' AND dict_value = 'AVAILABLE');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_transparency_code_status', '已使用', 'USED', 'blue', 2, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_transparency_code_status' AND dict_value = 'USED');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_transparency_code_status', '已作废', 'VOID', 'default', 3, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_transparency_code_status' AND dict_value = 'VOID');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_transparency_batch_type', '导入', 'IMPORT', 'cyan', 1, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_transparency_batch_type' AND dict_value = 'IMPORT');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_transparency_batch_type', '打印', 'PRINT', 'blue', 2, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_transparency_batch_type' AND dict_value = 'PRINT');

-- 内置角色：超级管理员、电商运营全部，总经理只读
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.id, m.id FROM sys_role r JOIN sys_menu m ON m.id IN (633, 6330, 6331, 6332)
WHERE r.id IN (1, 5) AND NOT EXISTS (SELECT 1 FROM sys_role_menu x WHERE x.role_id = r.id AND x.menu_id = m.id);
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.id, m.id FROM sys_role r JOIN sys_menu m ON m.id IN (633)
WHERE r.id = 3 AND NOT EXISTS (SELECT 1 FROM sys_role_menu x WHERE x.role_id = r.id AND x.menu_id = m.id);
