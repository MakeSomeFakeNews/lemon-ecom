-- VAT 发票：卖家税号（按站点）、按订单开具的 VAT 发票与贷项发票、上传到亚马逊的结果；菜单在「财务管理 → 平台结算」（990）
CREATE TABLE ecom_vat_profile (
    id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id      BIGINT       NOT NULL DEFAULT 1 COMMENT '租户ID',
    marketplace    VARCHAR(16)  NOT NULL COMMENT '站点(业务字典 ecom_marketplace)',
    store_id       BIGINT                DEFAULT NULL COMMENT '只用于该店铺，为空适用于站点的全部店铺',
    legal_name     VARCHAR(128) NOT NULL COMMENT '开票名称',
    vat_no         VARCHAR(20)  NOT NULL COMMENT 'VAT 税号',
    address        VARCHAR(255) NOT NULL COMMENT '开票地址',
    invoice_prefix VARCHAR(16)  NOT NULL COMMENT '发票号前缀',
    credit_prefix  VARCHAR(16)  NOT NULL COMMENT '贷项发票号前缀',
    invoice_seq    INT          NOT NULL DEFAULT 0 COMMENT '最近使用的发票流水号',
    credit_seq     INT          NOT NULL DEFAULT 0 COMMENT '最近使用的贷项发票流水号',
    note           VARCHAR(500)          DEFAULT NULL COMMENT '发票底部的说明',
    status         TINYINT      NOT NULL DEFAULT 1 COMMENT '状态 1启用 0停用',
    create_time    DATETIME              DEFAULT NULL COMMENT '创建时间',
    update_time    DATETIME              DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_ecom_vat_profile (marketplace)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '卖家 VAT 税号与发票号规则';
CREATE TABLE ecom_vat_invoice (
    id                BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id         BIGINT         NOT NULL DEFAULT 1 COMMENT '租户ID',
    invoice_no        VARCHAR(32)    NOT NULL COMMENT '发票号（税号信息的前缀 + 连续流水）',
    invoice_type      VARCHAR(16)    NOT NULL COMMENT '类型(字典 ecom_vat_invoice_type)',
    store_id          BIGINT         NOT NULL COMMENT '店铺',
    order_id          BIGINT         NOT NULL COMMENT '平台订单',
    platform_order_no VARCHAR(64)    NOT NULL COMMENT '平台订单号',
    origin_id         BIGINT                  DEFAULT NULL COMMENT '贷项发票冲减的发票',
    return_id         BIGINT                  DEFAULT NULL COMMENT '贷项发票对应的退货退款单',
    marketplace       VARCHAR(16)    NOT NULL COMMENT '站点',
    seller_name       VARCHAR(128)   NOT NULL COMMENT '卖家名称',
    seller_vat_no     VARCHAR(20)    NOT NULL COMMENT '卖家税号',
    seller_address    VARCHAR(255)            DEFAULT NULL COMMENT '卖家地址',
    buyer_name        VARCHAR(128)            DEFAULT NULL COMMENT '买家',
    buyer_address     VARCHAR(500)            DEFAULT NULL COMMENT '买家地址',
    buyer_country     VARCHAR(8)              DEFAULT NULL COMMENT '买家国家',
    buyer_vat_no      VARCHAR(32)             DEFAULT NULL COMMENT '买家税号',
    currency          VARCHAR(8)     NOT NULL COMMENT '币种',
    vat_rate          DECIMAL(5, 2)  NOT NULL DEFAULT 0 COMMENT '税率(%)',
    net_amount        DECIMAL(18, 2) NOT NULL COMMENT '不含税金额',
    vat_amount        DECIMAL(18, 2) NOT NULL COMMENT '税额',
    gross_amount      DECIMAL(18, 2) NOT NULL COMMENT '含税金额',
    invoice_date      DATE           NOT NULL COMMENT '开票日期',
    reason            VARCHAR(255)            DEFAULT NULL COMMENT '贷项原因',
    note              VARCHAR(500)            DEFAULT NULL COMMENT '发票底部的说明',
    lines_json        MEDIUMTEXT     NOT NULL COMMENT '明细快照（JSON）',
    pdf_file          VARCHAR(255)            DEFAULT NULL COMMENT 'PDF（附件目录下的相对路径）',
    upload_status     VARCHAR(16)    NOT NULL DEFAULT 'NONE' COMMENT '上传亚马逊的状态(字典 ecom_vat_upload_status)',
    transaction_id    VARCHAR(64)             DEFAULT NULL COMMENT '亚马逊交易号（上传贷项发票需要）',
    feed_id           VARCHAR(64)             DEFAULT NULL COMMENT '亚马逊 Feed ID',
    upload_msg        VARCHAR(500)            DEFAULT NULL COMMENT '上传失败的原因',
    upload_time       DATETIME                DEFAULT NULL COMMENT '提交时间',
    next_time         DATETIME                DEFAULT NULL COMMENT '下次提交 / 查询时间',
    poll_count        INT            NOT NULL DEFAULT 0 COMMENT '查询次数',
    create_by         BIGINT                  DEFAULT NULL COMMENT '开票人',
    create_time       DATETIME                DEFAULT NULL COMMENT '创建时间',
    update_time       DATETIME                DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_ecom_vat_invoice_no (invoice_no, seller_vat_no, tenant_id),
    KEY idx_ecom_vat_invoice_order (order_id),
    KEY idx_ecom_vat_invoice_origin (origin_id),
    KEY idx_ecom_vat_invoice_upload (upload_status, next_time),
    KEY idx_ecom_vat_invoice_feed (feed_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = 'VAT 发票与贷项发票';

INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 632, 990, 'VAT 发票', 'C', '/ecom/vat-invoice', 'ecom/vat-invoice/index', 'ecom:vatInvoice:list', 'FileDoneOutlined', 5, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 632);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6320, 632, '开票 / 贷项发票', 'F', NULL, NULL, 'ecom:vatInvoice:add', NULL, 1, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6320);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6321, 632, '上传到亚马逊', 'F', NULL, NULL, 'ecom:vatInvoice:upload', NULL, 2, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6321);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6322, 632, '维护卖家税号', 'F', NULL, NULL, 'ecom:vatInvoice:profile', NULL, 3, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6322);

INSERT INTO sys_dict_type (id, name, type, kind, status, remark, create_time, update_time)
SELECT 434, 'VAT 发票类型', 'ecom_vat_invoice_type', 'SYSTEM', 1, 'VAT 发票 / 贷项发票', NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE type = 'ecom_vat_invoice_type');
INSERT INTO sys_dict_type (id, name, type, kind, status, remark, create_time, update_time)
SELECT 435, 'VAT 发票上传状态', 'ecom_vat_upload_status', 'SYSTEM', 1, 'VAT 发票上传到亚马逊的状态', NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE type = 'ecom_vat_upload_status');

INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_amz_notification_type', '文件处理完成', 'FEED_PROCESSING_FINISHED', 'lime', 7, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_amz_notification_type' AND dict_value = 'FEED_PROCESSING_FINISHED');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_vat_invoice_type', '发票', 'INVOICE', 'blue', 1, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_vat_invoice_type' AND dict_value = 'INVOICE');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_vat_invoice_type', '贷项发票', 'CREDIT_NOTE', 'orange', 2, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_vat_invoice_type' AND dict_value = 'CREDIT_NOTE');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_vat_upload_status', '未上传', 'NONE', 'default', 1, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_vat_upload_status' AND dict_value = 'NONE');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_vat_upload_status', '待上传', 'PENDING', 'cyan', 2, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_vat_upload_status' AND dict_value = 'PENDING');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_vat_upload_status', '处理中', 'SUBMITTED', 'processing', 3, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_vat_upload_status' AND dict_value = 'SUBMITTED');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_vat_upload_status', '已上传', 'DONE', 'green', 4, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_vat_upload_status' AND dict_value = 'DONE');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_vat_upload_status', '失败', 'FAILED', 'red', 5, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_vat_upload_status' AND dict_value = 'FAILED');

-- 内置角色：超级管理员、电商运营全部，总经理只读
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.id, m.id FROM sys_role r JOIN sys_menu m ON m.id IN (632, 6320, 6321, 6322)
WHERE r.id IN (1, 5) AND NOT EXISTS (SELECT 1 FROM sys_role_menu x WHERE x.role_id = r.id AND x.menu_id = m.id);
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.id, m.id FROM sys_role r JOIN sys_menu m ON m.id IN (632)
WHERE r.id = 3 AND NOT EXISTS (SELECT 1 FROM sys_role_menu x WHERE x.role_id = r.id AND x.menu_id = m.id);
