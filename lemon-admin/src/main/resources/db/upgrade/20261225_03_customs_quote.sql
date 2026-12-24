-- 报关资料与货代询价：物料报关信息、报关单据（快照）、出口退税测算、头程询价比价
CREATE TABLE ecom_material_customs (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT '租户ID',
    material_id BIGINT NOT NULL COMMENT '物料',
    name_cn VARCHAR(128) DEFAULT NULL COMMENT '中文报关品名',
    name_en VARCHAR(128) DEFAULT NULL COMMENT '英文报关品名',
    hs_code VARCHAR(16) DEFAULT NULL COMMENT '出口国 HS 编码（10 位，或带检验检疫附加码 13 位）',
    declare_elements VARCHAR(1000) DEFAULT NULL COMMENT '申报要素',
    texture VARCHAR(128) DEFAULT NULL COMMENT '材质',
    purpose VARCHAR(128) DEFAULT NULL COMMENT '用途',
    brand_type VARCHAR(24) DEFAULT NULL COMMENT '品牌类型(字典 ecom_customs_brand_type)',
    export_preference VARCHAR(24) DEFAULT NULL COMMENT '出口享惠情况(字典 ecom_export_preference)',
    origin_country VARCHAR(8) DEFAULT NULL COMMENT '原产国代码，如 CN',
    declare_price DECIMAL(18, 4) DEFAULT NULL COMMENT '申报单价（每报关单位，申报币种）',
    currency VARCHAR(8) DEFAULT NULL COMMENT '申报币种',
    customs_unit VARCHAR(16) DEFAULT NULL COMMENT '报关单位，如 个、千克',
    unit_ratio DECIMAL(18, 6) NOT NULL DEFAULT 1 COMMENT '1 个物料单位等于多少报关单位',
    net_weight DECIMAL(18, 4) DEFAULT NULL COMMENT '净重（kg，每物料单位）',
    gross_weight DECIMAL(18, 4) DEFAULT NULL COMMENT '毛重（kg，每物料单位）',
    has_battery TINYINT NOT NULL DEFAULT 0 COMMENT '是否带电 1是 0否',
    has_magnet TINYINT NOT NULL DEFAULT 0 COMMENT '是否带磁 1是 0否',
    refund_rate DECIMAL(5, 2) DEFAULT NULL COMMENT '出口退税率（%）',
    remark VARCHAR(255) DEFAULT NULL COMMENT '备注',
    create_time DATETIME DEFAULT NULL COMMENT '创建时间',
    update_time DATETIME DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_ecom_material_customs (material_id, tenant_id),
    KEY idx_ecom_material_customs_hs (hs_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '物料报关信息：出口报关与目的国清关用的品名、HS 编码、申报要素等，每个物料一条';

CREATE TABLE ecom_material_customs_dest (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT '租户ID',
    material_id BIGINT NOT NULL COMMENT '物料',
    country VARCHAR(8) NOT NULL COMMENT '目的国代码，如 US',
    hs_code VARCHAR(16) NOT NULL COMMENT '目的国 HS 编码',
    duty_rate DECIMAL(6, 2) DEFAULT NULL COMMENT '关税率（%）',
    create_time DATETIME DEFAULT NULL COMMENT '创建时间',
    update_time DATETIME DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_ecom_material_customs_dest (material_id, country, tenant_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '物料的目的国 HS 编码与关税率';

CREATE TABLE ecom_customs_doc (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT '租户ID',
    doc_no VARCHAR(32) NOT NULL COMMENT '单据号',
    status VARCHAR(16) NOT NULL DEFAULT 'DRAFT' COMMENT '状态(字典 ecom_customs_status) DRAFT草稿 DECLARED已申报 RELEASED已放行 CANCELLED已取消',
    dest_country VARCHAR(8) NOT NULL COMMENT '运抵国（目的国代码）',
    currency VARCHAR(8) NOT NULL COMMENT '申报币种',
    declaration_no VARCHAR(32) DEFAULT NULL COMMENT '报关单号',
    broker VARCHAR(128) DEFAULT NULL COMMENT '报关行',
    declare_date DATE DEFAULT NULL COMMENT '申报日期',
    release_date DATE DEFAULT NULL COMMENT '放行日期',
    export_port VARCHAR(64) DEFAULT NULL COMMENT '出口口岸',
    trade_mode VARCHAR(16) DEFAULT NULL COMMENT '贸易方式(业务字典 ecom_trade_mode)',
    deal_term VARCHAR(16) DEFAULT NULL COMMENT '成交方式(业务字典 ecom_deal_term)',
    transport_mode VARCHAR(16) DEFAULT NULL COMMENT '运输方式(业务字典 ecom_transport_mode)',
    transport_no VARCHAR(64) DEFAULT NULL COMMENT '提运单号',
    package_type VARCHAR(32) DEFAULT NULL COMMENT '包装种类',
    contract_no VARCHAR(64) DEFAULT NULL COMMENT '合同协议号',
    shipper_name VARCHAR(128) DEFAULT NULL COMMENT '境内发货人',
    shipper_code VARCHAR(32) DEFAULT NULL COMMENT '发货人统一社会信用代码 / 海关编码',
    consignee_name VARCHAR(128) DEFAULT NULL COMMENT '境外收货人',
    consignee_address VARCHAR(255) DEFAULT NULL COMMENT '境外收货人地址',
    box_count INT DEFAULT NULL COMMENT '件数（箱）',
    net_weight DECIMAL(18, 3) DEFAULT NULL COMMENT '净重合计（kg）',
    gross_weight DECIMAL(18, 3) DEFAULT NULL COMMENT '毛重合计（kg）',
    volume DECIMAL(18, 4) DEFAULT NULL COMMENT '体积合计（m³）',
    total_amount DECIMAL(18, 2) NOT NULL DEFAULT 0 COMMENT '申报总价（申报币种）',
    remark VARCHAR(255) DEFAULT NULL COMMENT '备注',
    dept_id BIGINT DEFAULT NULL COMMENT '制单人部门',
    create_by BIGINT DEFAULT NULL COMMENT '制单人',
    create_time DATETIME DEFAULT NULL COMMENT '创建时间',
    update_time DATETIME DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_ecom_customs_doc_no (doc_no, tenant_id),
    KEY idx_ecom_customs_doc_status (status, declare_date)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '报关单据：由头程货件生成的出口报关草单、商业发票、装箱单、申报要素，内容为生成时的快照';

CREATE TABLE ecom_customs_doc_inbound (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT '租户ID',
    doc_id BIGINT NOT NULL COMMENT '报关单据',
    inbound_id BIGINT NOT NULL COMMENT '头程货件',
    inbound_no VARCHAR(32) NOT NULL COMMENT '货件单号',
    owner_store_id BIGINT NOT NULL COMMENT '货件的店铺（报关单据可跨店铺，按全部货件的店铺判断是否可见）',
    create_time DATETIME DEFAULT NULL COMMENT '创建时间',
    update_time DATETIME DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_ecom_customs_doc_inbound (doc_id, inbound_id, tenant_id),
    KEY idx_ecom_customs_doc_inbound (inbound_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '报关单据包含的头程货件';

CREATE TABLE ecom_customs_doc_item (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT '租户ID',
    doc_id BIGINT NOT NULL COMMENT '报关单据',
    line_no INT NOT NULL COMMENT '项号',
    hs_code VARCHAR(16) NOT NULL COMMENT 'HS 编码',
    dest_hs_code VARCHAR(16) DEFAULT NULL COMMENT '目的国 HS 编码',
    dest_duty_rate DECIMAL(6, 2) DEFAULT NULL COMMENT '目的国关税率（%）',
    name_cn VARCHAR(128) NOT NULL COMMENT '中文品名',
    name_en VARCHAR(128) DEFAULT NULL COMMENT '英文品名',
    declare_elements TEXT COMMENT '申报要素',
    texture VARCHAR(255) DEFAULT NULL COMMENT '材质',
    purpose VARCHAR(255) DEFAULT NULL COMMENT '用途',
    brand_type VARCHAR(24) DEFAULT NULL COMMENT '品牌类型',
    export_preference VARCHAR(24) DEFAULT NULL COMMENT '出口享惠情况',
    origin_country VARCHAR(8) DEFAULT NULL COMMENT '原产国',
    qty DECIMAL(18, 4) NOT NULL COMMENT '数量（报关单位）',
    unit VARCHAR(16) DEFAULT NULL COMMENT '报关单位',
    unit_price DECIMAL(18, 4) NOT NULL COMMENT '单价（申报币种）',
    amount DECIMAL(18, 2) NOT NULL COMMENT '总价（申报币种）',
    net_weight DECIMAL(18, 3) DEFAULT NULL COMMENT '净重（kg）',
    gross_weight DECIMAL(18, 3) DEFAULT NULL COMMENT '毛重（kg）',
    box_count INT DEFAULT NULL COMMENT '箱数：混装箱计入箱内毛重最大的一行',
    create_time DATETIME DEFAULT NULL COMMENT '创建时间',
    update_time DATETIME DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_ecom_customs_doc_item (doc_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '报关单据商品行：按 HS 编码 + 品名合并（快照）';

CREATE TABLE ecom_customs_doc_detail (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT '租户ID',
    doc_id BIGINT NOT NULL COMMENT '报关单据',
    line_no INT NOT NULL COMMENT '所属商品行的项号',
    inbound_id BIGINT NOT NULL COMMENT '头程货件',
    inbound_no VARCHAR(32) NOT NULL COMMENT '货件单号',
    material_id BIGINT NOT NULL COMMENT '物料',
    material_code VARCHAR(64) DEFAULT NULL COMMENT '物料编码',
    material_name VARCHAR(128) DEFAULT NULL COMMENT '物料名称',
    qty DECIMAL(18, 4) NOT NULL COMMENT '数量（物料单位）',
    customs_qty DECIMAL(18, 4) NOT NULL COMMENT '数量（报关单位）',
    declare_price DECIMAL(18, 4) DEFAULT NULL COMMENT '申报单价（资料中的币种）',
    currency VARCHAR(8) DEFAULT NULL COMMENT '资料中的申报币种',
    amount DECIMAL(18, 2) NOT NULL DEFAULT 0 COMMENT '申报金额（单据币种）',
    net_weight DECIMAL(18, 4) DEFAULT NULL COMMENT '净重（kg）',
    gross_weight DECIMAL(18, 4) DEFAULT NULL COMMENT '毛重（kg）',
    refund_rate DECIMAL(5, 2) DEFAULT NULL COMMENT '出口退税率（%）',
    create_time DATETIME DEFAULT NULL COMMENT '创建时间',
    update_time DATETIME DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_ecom_customs_doc_detail (doc_id),
    KEY idx_ecom_customs_doc_detail_material (material_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '报关单据的物料明细（快照）：每个货件每个物料一行，退税测算按它统计';

CREATE TABLE ecom_customs_doc_box (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT '租户ID',
    doc_id BIGINT NOT NULL COMMENT '报关单据',
    inbound_no VARCHAR(32) NOT NULL COMMENT '货件单号',
    box_no INT NOT NULL COMMENT '箱号',
    line_no INT NOT NULL COMMENT '商品行的项号',
    name_cn VARCHAR(128) DEFAULT NULL COMMENT '中文品名',
    name_en VARCHAR(128) DEFAULT NULL COMMENT '英文品名',
    qty DECIMAL(18, 4) NOT NULL COMMENT '数量（报关单位）',
    unit VARCHAR(16) DEFAULT NULL COMMENT '报关单位',
    length DECIMAL(10, 2) DEFAULT NULL COMMENT '长（cm）',
    width DECIMAL(10, 2) DEFAULT NULL COMMENT '宽（cm）',
    height DECIMAL(10, 2) DEFAULT NULL COMMENT '高（cm）',
    net_weight DECIMAL(18, 4) DEFAULT NULL COMMENT '本行净重（kg）',
    gross_weight DECIMAL(18, 3) DEFAULT NULL COMMENT '整箱毛重（kg）',
    create_time DATETIME DEFAULT NULL COMMENT '创建时间',
    update_time DATETIME DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_ecom_customs_doc_box (doc_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '报关单据的装箱明细（快照）：每箱每个商品行一行';

CREATE TABLE ecom_freight_rfq (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT '租户ID',
    rfq_no VARCHAR(32) NOT NULL COMMENT '询价单号',
    store_id BIGINT DEFAULT NULL COMMENT '店铺（由头程货件 / 发货计划带出，手工询价为空）',
    inbound_id BIGINT DEFAULT NULL COMMENT '来源头程货件',
    plan_id BIGINT DEFAULT NULL COMMENT '来源发货计划',
    ship_from VARCHAR(128) DEFAULT NULL COMMENT '起运地',
    dest_country VARCHAR(8) NOT NULL COMMENT '目的国代码',
    dest_warehouse VARCHAR(128) DEFAULT NULL COMMENT '目的仓',
    dest_postcode VARCHAR(16) DEFAULT NULL COMMENT '目的地邮编',
    box_count INT DEFAULT NULL COMMENT '箱数',
    weight DECIMAL(18, 3) DEFAULT NULL COMMENT '毛重（kg）',
    volume DECIMAL(18, 4) DEFAULT NULL COMMENT '体积（m³）',
    volume_divisor INT NOT NULL DEFAULT 6000 COMMENT '体积重系数（cm³ / kg）',
    cargo_nature VARCHAR(128) DEFAULT NULL COMMENT '货物性质(业务字典 ecom_cargo_nature)，多个用逗号分隔',
    cargo_desc VARCHAR(255) DEFAULT NULL COMMENT '品名说明（物流商可见）',
    expect_days INT DEFAULT NULL COMMENT '期望时效（天）',
    ready_date DATE DEFAULT NULL COMMENT '备货完成日期',
    note VARCHAR(500) DEFAULT NULL COMMENT '给物流商的说明（物流商可见）',
    remark VARCHAR(255) DEFAULT NULL COMMENT '内部备注',
    deadline DATETIME NOT NULL COMMENT '报价截止时间',
    status VARCHAR(16) NOT NULL DEFAULT 'DRAFT' COMMENT '状态(字典 ecom_freight_rfq_status) DRAFT草稿 INQUIRING询价中 AWARDED已选定 CANCELLED已取消',
    awarded_quote_id BIGINT DEFAULT NULL COMMENT '选定的报价',
    award_time DATETIME DEFAULT NULL COMMENT '选定时间',
    applied_inbound_id BIGINT DEFAULT NULL COMMENT '费用已写回的头程货件',
    apply_time DATETIME DEFAULT NULL COMMENT '写回时间',
    dept_id BIGINT DEFAULT NULL COMMENT '制单人部门',
    create_by BIGINT DEFAULT NULL COMMENT '制单人',
    create_time DATETIME DEFAULT NULL COMMENT '创建时间',
    update_time DATETIME DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_ecom_freight_rfq_no (rfq_no, tenant_id),
    KEY idx_ecom_freight_rfq_status (status),
    KEY idx_ecom_freight_rfq_dest (dest_country),
    KEY idx_ecom_freight_rfq_inbound (inbound_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '头程询价单：向多个物流商询价、比价、选定';

CREATE TABLE ecom_freight_rfq_supplier (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT '租户ID',
    rfq_id BIGINT NOT NULL COMMENT '询价单',
    supplier_id BIGINT NOT NULL COMMENT '物流商（供应商）',
    supplier_name VARCHAR(128) NOT NULL COMMENT '物流商名称（快照）',
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT '状态(字典 ecom_freight_rfq_supplier_status) PENDING未发出 INVITED待报价 QUOTED已报价',
    token_hash VARCHAR(64) DEFAULT NULL COMMENT '报价链接令牌的 SHA-256，没有链接或已撤销为空',
    token_expire_time DATETIME DEFAULT NULL COMMENT '链接有效期',
    last_view_time DATETIME DEFAULT NULL COMMENT '物流商最近打开时间',
    last_quote_time DATETIME DEFAULT NULL COMMENT '最近报价时间',
    create_time DATETIME DEFAULT NULL COMMENT '创建时间',
    update_time DATETIME DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_ecom_freight_rfq_supplier (rfq_id, supplier_id, tenant_id),
    UNIQUE KEY uk_ecom_freight_rfq_token (token_hash, tenant_id),
    KEY idx_ecom_freight_rfq_supplier (supplier_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '询价单的物流商与报价链接：令牌只保存 SHA-256 哈希';

CREATE TABLE ecom_freight_quote (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id BIGINT NOT NULL DEFAULT 1 COMMENT '租户ID',
    rfq_id BIGINT NOT NULL COMMENT '询价单',
    rfq_supplier_id BIGINT NOT NULL COMMENT '询价单的物流商',
    supplier_id BIGINT NOT NULL COMMENT '物流商（供应商）',
    source VARCHAR(16) NOT NULL COMMENT '来源(字典 ecom_freight_quote_source) PORTAL物流商报价 INTERNAL内部代录',
    channel_name VARCHAR(64) NOT NULL COMMENT '渠道名称',
    transport_mode VARCHAR(16) DEFAULT NULL COMMENT '运输方式(业务字典 ecom_transport_mode)',
    charge_mode VARCHAR(16) NOT NULL COMMENT '计费方式(字典 ecom_freight_charge_mode) PER_KG按毛重 PER_VOLUME_KG按体积重（与毛重取大） PER_SHIPMENT整票',
    unit_price DECIMAL(18, 4) NOT NULL COMMENT '单价（每 kg，或整票价）',
    surcharge DECIMAL(18, 2) NOT NULL DEFAULT 0 COMMENT '附加费合计（报价币种）',
    currency VARCHAR(8) NOT NULL COMMENT '报价币种',
    volume_divisor INT DEFAULT NULL COMMENT '该渠道的体积重系数，为空取询价单',
    days_min INT DEFAULT NULL COMMENT '时效下限（天）',
    days_max INT DEFAULT NULL COMMENT '时效上限（天）',
    valid_until DATE DEFAULT NULL COMMENT '报价有效期',
    remark VARCHAR(255) DEFAULT NULL COMMENT '备注',
    charge_weight DECIMAL(18, 3) DEFAULT NULL COMMENT '计费重（kg），选定时保存',
    exchange_rate DECIMAL(18, 6) DEFAULT NULL COMMENT '折算汇率，选定时保存',
    total_base DECIMAL(18, 2) DEFAULT NULL COMMENT '本位币总价，选定时保存',
    create_time DATETIME DEFAULT NULL COMMENT '创建时间',
    update_time DATETIME DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_ecom_freight_quote_rfq (rfq_id),
    KEY idx_ecom_freight_quote_rfq_supplier (rfq_supplier_id),
    KEY idx_ecom_freight_quote_supplier (supplier_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '头程报价：物流商对一张询价单的一个渠道报价';

INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 620, 983, '物料报关信息', 'C', '/ecom/customs-info', 'ecom/customs-info/index', 'ecom:customsInfo:list', 'ProfileOutlined', 4, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 620);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 621, 983, '报关单据', 'C', '/ecom/customs-doc', 'ecom/customs-doc/index', 'ecom:customsDoc:list', 'FileProtectOutlined', 5, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 621);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 622, 983, '出口退税测算', 'C', '/ecom/customs-refund', 'ecom/customs-refund/index', 'ecom:customsRefund:list', 'CalculatorOutlined', 6, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 622);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 623, 983, '货代询价', 'C', '/ecom/freight-rfq', 'ecom/freight-rfq/index', 'ecom:freightRfq:list', 'AuditOutlined', 7, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 623);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6200, 620, '新增报关信息', 'F', NULL, NULL, 'ecom:customsInfo:add', NULL, 1, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6200);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6201, 620, '修改报关信息', 'F', NULL, NULL, 'ecom:customsInfo:edit', NULL, 2, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6201);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6202, 620, '删除报关信息', 'F', NULL, NULL, 'ecom:customsInfo:remove', NULL, 3, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6202);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6203, 620, '导入报关信息', 'F', NULL, NULL, 'ecom:customsInfo:import', NULL, 4, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6203);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6210, 621, '生成报关单据', 'F', NULL, NULL, 'ecom:customsDoc:add', NULL, 1, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6210);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6211, 621, '修改报关单据', 'F', NULL, NULL, 'ecom:customsDoc:edit', NULL, 2, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6211);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6212, 621, '删除报关单据', 'F', NULL, NULL, 'ecom:customsDoc:remove', NULL, 3, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6212);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6213, 621, '申报 / 放行 / 取消', 'F', NULL, NULL, 'ecom:customsDoc:declare', NULL, 4, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6213);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6230, 623, '新增询价', 'F', NULL, NULL, 'ecom:freightRfq:add', NULL, 1, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6230);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6231, 623, '修改询价', 'F', NULL, NULL, 'ecom:freightRfq:edit', NULL, 2, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6231);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6232, 623, '删除询价', 'F', NULL, NULL, 'ecom:freightRfq:remove', NULL, 3, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6232);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6233, 623, '发出询价 / 报价链接', 'F', NULL, NULL, 'ecom:freightRfq:invite', NULL, 4, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6233);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6234, 623, '代录报价', 'F', NULL, NULL, 'ecom:freightRfq:quote', NULL, 5, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6234);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6235, 623, '选定报价', 'F', NULL, NULL, 'ecom:freightRfq:award', NULL, 6, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6235);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6236, 623, '写回头程货件', 'F', NULL, NULL, 'ecom:freightRfq:apply', NULL, 7, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6236);
-- 授权：超级管理员、电商运营全部，总经理只读（页面）；连带分组 983 和模块 22
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.id, m.id FROM sys_role r JOIN sys_menu m ON m.id IN (22, 983, 620, 621, 622, 623, 6200, 6201, 6202, 6203, 6210, 6211, 6212, 6213, 6230, 6231, 6232, 6233, 6234, 6235, 6236)
WHERE r.id IN (1, 5) AND NOT EXISTS (SELECT 1 FROM sys_role_menu x WHERE x.role_id = r.id AND x.menu_id = m.id);
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.id, m.id FROM sys_role r JOIN sys_menu m ON m.id IN (22, 983, 620, 621, 622, 623)
WHERE r.id = 3 AND NOT EXISTS (SELECT 1 FROM sys_role_menu x WHERE x.role_id = r.id AND x.menu_id = m.id);
INSERT INTO sys_dict_type (id, name, type, kind, status, remark, create_time, update_time)
SELECT 420, '报关单据状态', 'ecom_customs_status', 'SYSTEM', 1, '报关单据的状态', NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE type = 'ecom_customs_status');
INSERT INTO sys_dict_type (id, name, type, kind, status, remark, create_time, update_time)
SELECT 421, '报关品牌类型', 'ecom_customs_brand_type', 'SYSTEM', 1, '出口报关申报要素中的品牌类型', NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE type = 'ecom_customs_brand_type');
INSERT INTO sys_dict_type (id, name, type, kind, status, remark, create_time, update_time)
SELECT 422, '出口享惠情况', 'ecom_export_preference', 'SYSTEM', 1, '出口报关申报要素中的出口享惠情况', NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE type = 'ecom_export_preference');
INSERT INTO sys_dict_type (id, name, type, kind, status, remark, create_time, update_time)
SELECT 423, '贸易方式', 'ecom_trade_mode', 'BUSINESS', 1, '报关的监管（贸易）方式，可自行扩展', NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE type = 'ecom_trade_mode');
INSERT INTO sys_dict_type (id, name, type, kind, status, remark, create_time, update_time)
SELECT 424, '成交方式', 'ecom_deal_term', 'BUSINESS', 1, '报关的成交方式，可自行扩展', NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE type = 'ecom_deal_term');
INSERT INTO sys_dict_type (id, name, type, kind, status, remark, create_time, update_time)
SELECT 425, '货物性质', 'ecom_cargo_nature', 'BUSINESS', 1, '头程询价的货物性质，可自行扩展', NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE type = 'ecom_cargo_nature');
INSERT INTO sys_dict_type (id, name, type, kind, status, remark, create_time, update_time)
SELECT 426, '头程询价状态', 'ecom_freight_rfq_status', 'SYSTEM', 1, '头程询价单的状态', NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE type = 'ecom_freight_rfq_status');
INSERT INTO sys_dict_type (id, name, type, kind, status, remark, create_time, update_time)
SELECT 427, '物流商报价状态', 'ecom_freight_rfq_supplier_status', 'SYSTEM', 1, '询价单中各物流商的报价状态', NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE type = 'ecom_freight_rfq_supplier_status');
INSERT INTO sys_dict_type (id, name, type, kind, status, remark, create_time, update_time)
SELECT 428, '头程计费方式', 'ecom_freight_charge_mode', 'SYSTEM', 1, '头程报价的计费方式', NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE type = 'ecom_freight_charge_mode');
INSERT INTO sys_dict_type (id, name, type, kind, status, remark, create_time, update_time)
SELECT 429, '报价来源', 'ecom_freight_quote_source', 'SYSTEM', 1, '头程报价由物流商填写还是内部代录', NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE type = 'ecom_freight_quote_source');
-- 系统字典只有平台一份；业务字典每个租户一份
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_customs_status', '草稿', 'DRAFT', 'default', 1, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_customs_status' AND x.dict_value = 'DRAFT' AND x.tenant_id = 1);
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_customs_status', '已申报', 'DECLARED', 'processing', 2, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_customs_status' AND x.dict_value = 'DECLARED' AND x.tenant_id = 1);
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_customs_status', '已放行', 'RELEASED', 'green', 3, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_customs_status' AND x.dict_value = 'RELEASED' AND x.tenant_id = 1);
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_customs_status', '已取消', 'CANCELLED', 'red', 4, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_customs_status' AND x.dict_value = 'CANCELLED' AND x.tenant_id = 1);
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_customs_brand_type', '无品牌', 'NONE', 'default', 1, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_customs_brand_type' AND x.dict_value = 'NONE' AND x.tenant_id = 1);
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_customs_brand_type', '境内自主品牌', 'DOMESTIC_OWN', 'blue', 2, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_customs_brand_type' AND x.dict_value = 'DOMESTIC_OWN' AND x.tenant_id = 1);
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_customs_brand_type', '境内收购品牌', 'DOMESTIC_ACQUIRED', 'cyan', 3, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_customs_brand_type' AND x.dict_value = 'DOMESTIC_ACQUIRED' AND x.tenant_id = 1);
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_customs_brand_type', '境外品牌（贴牌生产）', 'OVERSEAS_OEM', 'orange', 4, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_customs_brand_type' AND x.dict_value = 'OVERSEAS_OEM' AND x.tenant_id = 1);
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_customs_brand_type', '境外品牌（其他）', 'OVERSEAS_OTHER', 'purple', 5, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_customs_brand_type' AND x.dict_value = 'OVERSEAS_OTHER' AND x.tenant_id = 1);
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_export_preference', '不享惠', 'NO', 'default', 1, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_export_preference' AND x.dict_value = 'NO' AND x.tenant_id = 1);
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_export_preference', '享惠', 'YES', 'green', 2, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_export_preference' AND x.dict_value = 'YES' AND x.tenant_id = 1);
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_export_preference', '不能确定', 'UNCERTAIN', 'orange', 3, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_export_preference' AND x.dict_value = 'UNCERTAIN' AND x.tenant_id = 1);
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_export_preference', '不适用', 'NOT_APPLICABLE', 'default', 4, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_export_preference' AND x.dict_value = 'NOT_APPLICABLE' AND x.tenant_id = 1);
INSERT INTO sys_dict_data (tenant_id, dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT t.id, 'ecom_trade_mode', '一般贸易 0110', '0110', 'blue', 1, 1, 0, NOW(), NOW() FROM sys_tenant t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_trade_mode' AND x.dict_value = '0110' AND x.tenant_id = t.id);
INSERT INTO sys_dict_data (tenant_id, dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT t.id, 'ecom_trade_mode', '跨境电商 B2B 直接出口 9710', '9710', 'cyan', 2, 1, 0, NOW(), NOW() FROM sys_tenant t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_trade_mode' AND x.dict_value = '9710' AND x.tenant_id = t.id);
INSERT INTO sys_dict_data (tenant_id, dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT t.id, 'ecom_trade_mode', '跨境电商出口海外仓 9810', '9810', 'green', 3, 1, 0, NOW(), NOW() FROM sys_tenant t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_trade_mode' AND x.dict_value = '9810' AND x.tenant_id = t.id);
INSERT INTO sys_dict_data (tenant_id, dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT t.id, 'ecom_trade_mode', '跨境贸易电子商务 9610', '9610', 'purple', 4, 1, 0, NOW(), NOW() FROM sys_tenant t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_trade_mode' AND x.dict_value = '9610' AND x.tenant_id = t.id);
INSERT INTO sys_dict_data (tenant_id, dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT t.id, 'ecom_trade_mode', '市场采购 1039', '1039', 'orange', 5, 1, 0, NOW(), NOW() FROM sys_tenant t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_trade_mode' AND x.dict_value = '1039' AND x.tenant_id = t.id);
INSERT INTO sys_dict_data (tenant_id, dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT t.id, 'ecom_deal_term', 'FOB', 'FOB', 'blue', 1, 1, 0, NOW(), NOW() FROM sys_tenant t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_deal_term' AND x.dict_value = 'FOB' AND x.tenant_id = t.id);
INSERT INTO sys_dict_data (tenant_id, dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT t.id, 'ecom_deal_term', 'CIF', 'CIF', 'cyan', 2, 1, 0, NOW(), NOW() FROM sys_tenant t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_deal_term' AND x.dict_value = 'CIF' AND x.tenant_id = t.id);
INSERT INTO sys_dict_data (tenant_id, dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT t.id, 'ecom_deal_term', 'C&F', 'CFR', 'green', 3, 1, 0, NOW(), NOW() FROM sys_tenant t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_deal_term' AND x.dict_value = 'CFR' AND x.tenant_id = t.id);
INSERT INTO sys_dict_data (tenant_id, dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT t.id, 'ecom_deal_term', 'EXW', 'EXW', 'orange', 4, 1, 0, NOW(), NOW() FROM sys_tenant t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_deal_term' AND x.dict_value = 'EXW' AND x.tenant_id = t.id);
INSERT INTO sys_dict_data (tenant_id, dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT t.id, 'ecom_cargo_nature', '普货', 'GENERAL', 'default', 1, 1, 1, NOW(), NOW() FROM sys_tenant t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_cargo_nature' AND x.dict_value = 'GENERAL' AND x.tenant_id = t.id);
INSERT INTO sys_dict_data (tenant_id, dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT t.id, 'ecom_cargo_nature', '带电', 'BATTERY', 'orange', 2, 1, 1, NOW(), NOW() FROM sys_tenant t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_cargo_nature' AND x.dict_value = 'BATTERY' AND x.tenant_id = t.id);
INSERT INTO sys_dict_data (tenant_id, dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT t.id, 'ecom_cargo_nature', '带磁', 'MAGNETIC', 'purple', 3, 1, 1, NOW(), NOW() FROM sys_tenant t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_cargo_nature' AND x.dict_value = 'MAGNETIC' AND x.tenant_id = t.id);
INSERT INTO sys_dict_data (tenant_id, dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT t.id, 'ecom_cargo_nature', '液体 / 粉末 / 膏体', 'LIQUID', 'cyan', 4, 1, 0, NOW(), NOW() FROM sys_tenant t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_cargo_nature' AND x.dict_value = 'LIQUID' AND x.tenant_id = t.id);
INSERT INTO sys_dict_data (tenant_id, dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT t.id, 'ecom_cargo_nature', '敏感货', 'SENSITIVE', 'red', 5, 1, 0, NOW(), NOW() FROM sys_tenant t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_cargo_nature' AND x.dict_value = 'SENSITIVE' AND x.tenant_id = t.id);
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_freight_rfq_status', '草稿', 'DRAFT', 'default', 1, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_freight_rfq_status' AND x.dict_value = 'DRAFT' AND x.tenant_id = 1);
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_freight_rfq_status', '询价中', 'INQUIRING', 'processing', 2, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_freight_rfq_status' AND x.dict_value = 'INQUIRING' AND x.tenant_id = 1);
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_freight_rfq_status', '已选定', 'AWARDED', 'green', 3, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_freight_rfq_status' AND x.dict_value = 'AWARDED' AND x.tenant_id = 1);
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_freight_rfq_status', '已取消', 'CANCELLED', 'red', 4, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_freight_rfq_status' AND x.dict_value = 'CANCELLED' AND x.tenant_id = 1);
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_freight_rfq_supplier_status', '未发出', 'PENDING', 'default', 1, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_freight_rfq_supplier_status' AND x.dict_value = 'PENDING' AND x.tenant_id = 1);
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_freight_rfq_supplier_status', '待报价', 'INVITED', 'processing', 2, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_freight_rfq_supplier_status' AND x.dict_value = 'INVITED' AND x.tenant_id = 1);
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_freight_rfq_supplier_status', '已报价', 'QUOTED', 'green', 3, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_freight_rfq_supplier_status' AND x.dict_value = 'QUOTED' AND x.tenant_id = 1);
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_freight_charge_mode', '按毛重 kg', 'PER_KG', 'blue', 1, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_freight_charge_mode' AND x.dict_value = 'PER_KG' AND x.tenant_id = 1);
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_freight_charge_mode', '按体积重（与毛重取大）', 'PER_VOLUME_KG', 'cyan', 2, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_freight_charge_mode' AND x.dict_value = 'PER_VOLUME_KG' AND x.tenant_id = 1);
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_freight_charge_mode', '整票', 'PER_SHIPMENT', 'purple', 3, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_freight_charge_mode' AND x.dict_value = 'PER_SHIPMENT' AND x.tenant_id = 1);
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_freight_quote_source', '物流商填写', 'PORTAL', 'blue', 1, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_freight_quote_source' AND x.dict_value = 'PORTAL' AND x.tenant_id = 1);
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_freight_quote_source', '内部代录', 'INTERNAL', 'default', 2, 1, 1, NOW(), NOW() FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_freight_quote_source' AND x.dict_value = 'INTERNAL' AND x.tenant_id = 1);
