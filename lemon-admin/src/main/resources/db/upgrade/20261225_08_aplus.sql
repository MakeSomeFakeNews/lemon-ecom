-- 亚马逊 A+ 页面：A+ 页面内容（按亚马逊 contentDocument 原样保存）、上传的图片；菜单在「商品管理 → 刊登定价」（991）
CREATE TABLE ecom_aplus_content (
    id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id       BIGINT       NOT NULL DEFAULT 1 COMMENT '租户ID',
    store_id        BIGINT       NOT NULL COMMENT '店铺',
    content_key     VARCHAR(255)          DEFAULT NULL COMMENT '亚马逊内容标识 contentReferenceKey',
    name            VARCHAR(100) NOT NULL COMMENT '名称',
    locale          VARCHAR(16)           DEFAULT NULL COMMENT '语言，如 en-US',
    content_type    VARCHAR(32)           DEFAULT NULL COMMENT '内容类型 EBC / EMC / BrandStory',
    status          VARCHAR(16)  NOT NULL COMMENT '状态(字典 ecom_aplus_status)',
    dirty           TINYINT      NOT NULL DEFAULT 0 COMMENT '本地有修改没有保存到亚马逊 1是',
    document_json   MEDIUMTEXT            DEFAULT NULL COMMENT '内容 contentDocument（JSON）',
    asins           MEDIUMTEXT            DEFAULT NULL COMMENT '关联的 ASIN（逗号分隔）',
    asin_count      INT          NOT NULL DEFAULT 0 COMMENT '关联的 ASIN 数',
    amz_update_time DATETIME              DEFAULT NULL COMMENT '亚马逊的更新时间',
    submit_time     DATETIME              DEFAULT NULL COMMENT '提交审核时间',
    sync_time       DATETIME              DEFAULT NULL COMMENT '最近同步时间',
    error_msg       VARCHAR(1000)         DEFAULT NULL COMMENT '校验、保存、提交失败的原因',
    remark          VARCHAR(255)          DEFAULT NULL COMMENT '备注',
    create_by       BIGINT                DEFAULT NULL COMMENT '创建人',
    create_time     DATETIME              DEFAULT NULL COMMENT '创建时间',
    update_time     DATETIME              DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_ecom_aplus_content_key (store_id, content_key),
    KEY idx_ecom_aplus_content_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '亚马逊 A+ 页面';
CREATE TABLE ecom_aplus_image (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id   BIGINT       NOT NULL DEFAULT 1 COMMENT '租户ID',
    store_id    BIGINT       NOT NULL COMMENT '店铺',
    upload_id   VARCHAR(255) NOT NULL COMMENT '亚马逊上传标识 uploadDestinationId',
    url         VARCHAR(255) NOT NULL COMMENT '本地预览地址',
    name        VARCHAR(128)          DEFAULT NULL COMMENT '文件名',
    width       INT                   DEFAULT NULL COMMENT '宽（像素）',
    height      INT                   DEFAULT NULL COMMENT '高（像素）',
    create_time DATETIME              DEFAULT NULL COMMENT '创建时间',
    update_time DATETIME              DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_ecom_aplus_image (store_id, upload_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '上传到亚马逊的 A+ 图片';

INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 634, 991, 'A+ 页面', 'C', '/ecom/aplus', 'ecom/aplus/index', 'ecom:aplus:list', 'LayoutOutlined', 7, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 634);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6340, 634, '编辑 / 同步', 'F', NULL, NULL, 'ecom:aplus:edit', NULL, 1, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6340);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6341, 634, '保存到亚马逊 / 提交审核', 'F', NULL, NULL, 'ecom:aplus:submit', NULL, 2, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6341);

INSERT INTO sys_dict_type (id, name, type, kind, status, remark, create_time, update_time)
SELECT 438, 'A+ 页面状态', 'ecom_aplus_status', 'SYSTEM', 1, '亚马逊 A+ 页面的状态', NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE type = 'ecom_aplus_status');

INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_aplus_status', '本地草稿', 'LOCAL', 'default', 1, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_aplus_status' AND dict_value = 'LOCAL');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_aplus_status', '亚马逊草稿', 'DRAFT', 'cyan', 2, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_aplus_status' AND dict_value = 'DRAFT');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_aplus_status', '审核中', 'SUBMITTED', 'processing', 3, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_aplus_status' AND dict_value = 'SUBMITTED');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_aplus_status', '已发布', 'APPROVED', 'green', 4, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_aplus_status' AND dict_value = 'APPROVED');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_aplus_status', '未通过', 'REJECTED', 'red', 5, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_aplus_status' AND dict_value = 'REJECTED');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_aplus_status', '亚马逊已删除', 'REMOVED', 'default', 6, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_aplus_status' AND dict_value = 'REMOVED');

-- 内置角色：超级管理员、电商运营全部，总经理只读
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.id, m.id FROM sys_role r JOIN sys_menu m ON m.id IN (634, 6340, 6341)
WHERE r.id IN (1, 5) AND NOT EXISTS (SELECT 1 FROM sys_role_menu x WHERE x.role_id = r.id AND x.menu_id = m.id);
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.id, m.id FROM sys_role r JOIN sys_menu m ON m.id IN (634)
WHERE r.id = 3 AND NOT EXISTS (SELECT 1 FROM sys_role_menu x WHERE x.role_id = r.id AND x.menu_id = m.id);
