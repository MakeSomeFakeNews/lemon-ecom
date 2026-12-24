-- FBA 入库计划：发货地址、计划、装箱、亚马逊货件、异步操作与方案快照，菜单、字典与内置角色授权
CREATE TABLE ecom_fba_ship_from (
    id                    BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id             BIGINT         NOT NULL DEFAULT 1 COMMENT '租户ID',
    alias                 VARCHAR(64)    NOT NULL COMMENT '地址名称',
    contact_name          VARCHAR(50)    NOT NULL COMMENT '联系人',
    company_name          VARCHAR(50)    DEFAULT NULL COMMENT '公司名称',
    phone                 VARCHAR(20)    NOT NULL COMMENT '电话',
    email                 VARCHAR(128)   DEFAULT NULL COMMENT '邮箱',
    country_code          VARCHAR(2)     NOT NULL COMMENT '国家代码',
    state                 VARCHAR(64)    DEFAULT NULL COMMENT '省 / 州',
    city                  VARCHAR(30)    NOT NULL COMMENT '城市',
    district              VARCHAR(50)    DEFAULT NULL COMMENT '区县',
    address_line1         VARCHAR(180)   NOT NULL COMMENT '地址行 1',
    address_line2         VARCHAR(60)    DEFAULT NULL COMMENT '地址行 2',
    postcode              VARCHAR(32)    NOT NULL COMMENT '邮编',
    warehouse_id          BIGINT         DEFAULT NULL COMMENT '对应的发货仓',
    is_default            INT            NOT NULL DEFAULT 0 COMMENT '默认地址 1是 0否',
    status                INT            NOT NULL DEFAULT 1 COMMENT '状态 1启用 0停用',
    create_time           DATETIME       DEFAULT NULL COMMENT '创建时间',
    update_time           DATETIME       DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_ecom_fba_ship_from (alias, tenant_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = 'FBA 发货地址';

CREATE TABLE ecom_fba_plan (
    id                    BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id             BIGINT         NOT NULL DEFAULT 1 COMMENT '租户ID',
    plan_no               VARCHAR(32)    NOT NULL COMMENT '计划号',
    plan_name             VARCHAR(64)    DEFAULT NULL COMMENT '计划名称',
    store_id              BIGINT         NOT NULL COMMENT '店铺',
    ship_from_id          BIGINT         NOT NULL COMMENT '发货地址',
    ship_from             TEXT           DEFAULT NULL COMMENT '提交时的发货地址（JSON）',
    marketplace_id        VARCHAR(32)    DEFAULT NULL COMMENT '亚马逊站点 ID',
    from_warehouse_id     BIGINT         NOT NULL COMMENT '发货仓（本地仓）',
    to_warehouse_id       BIGINT         NOT NULL COMMENT '平台仓',
    source_type           VARCHAR(16)    NOT NULL DEFAULT 'MANUAL' COMMENT '来源(字典 ecom_fba_plan_source) MANUAL手工 SHIPMENT_PLAN发货计划 INBOUND头程货件',
    source_id             BIGINT         DEFAULT NULL COMMENT '来源单据',
    inbound_plan_id       VARCHAR(64)    DEFAULT NULL COMMENT '亚马逊入库计划 ID',
    status                VARCHAR(16)    NOT NULL DEFAULT 'DRAFT' COMMENT '状态(字典 ecom_fba_plan_status) DRAFT草稿 CREATED已建计划 PACKING待装箱 PACKED已装箱 PLACED已分仓 TRANSPORTED已确认运输 DONE已完成 CANCELLED已取消',
    packed                INT            NOT NULL DEFAULT 0 COMMENT '已提交装箱信息 1是 0否',
    packing_option_id     VARCHAR(64)    DEFAULT NULL COMMENT '已确认的装箱方案',
    placement_option_id   VARCHAR(64)    DEFAULT NULL COMMENT '已确认的分仓方案',
    placement_fee         DECIMAL(18, 2) DEFAULT NULL COMMENT '入库配置费（原币）',
    placement_currency    VARCHAR(8)     DEFAULT NULL COMMENT '入库配置费币种',
    transport_fee         DECIMAL(18, 2) DEFAULT NULL COMMENT '亚马逊合作承运商运费合计（原币）',
    transport_currency    VARCHAR(8)     DEFAULT NULL COMMENT '运费币种',
    ready_date            DATE           DEFAULT NULL COMMENT '备货完成（可发货）日期',
    total_qty             DECIMAL(18, 4) NOT NULL DEFAULT 0 COMMENT '件数合计',
    running_batch         BIGINT         DEFAULT NULL COMMENT '正在执行的操作批次，为空时才能提交下一个操作',
    remark                VARCHAR(255)   DEFAULT NULL COMMENT '备注',
    dept_id               BIGINT         DEFAULT NULL COMMENT '制单部门',
    create_by             BIGINT         DEFAULT NULL COMMENT '制单人',
    create_time           DATETIME       DEFAULT NULL COMMENT '创建时间',
    update_time           DATETIME       DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_ecom_fba_plan (plan_no, tenant_id),
    KEY idx_ecom_fba_plan_store (store_id, status),
    KEY idx_ecom_fba_plan_source (source_type, source_id),
    KEY idx_ecom_fba_plan_address (ship_from_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = 'FBA 入库计划';

CREATE TABLE ecom_fba_plan_item (
    id                    BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id             BIGINT         NOT NULL DEFAULT 1 COMMENT '租户ID',
    plan_id               BIGINT         NOT NULL COMMENT '入库计划',
    listing_id            BIGINT         NOT NULL COMMENT '在线商品',
    seller_sku            VARCHAR(64)    NOT NULL COMMENT '平台 SKU',
    qty                   DECIMAL(18, 4) NOT NULL COMMENT '件数',
    prep_owner            VARCHAR(16)    NOT NULL DEFAULT 'NONE' COMMENT '备货负责方(字典 ecom_fba_owner)',
    label_owner           VARCHAR(16)    NOT NULL DEFAULT 'SELLER' COMMENT '贴标负责方(字典 ecom_fba_owner)',
    expiration            DATE           DEFAULT NULL COMMENT '有效期',
    lot_code              VARCHAR(64)    DEFAULT NULL COMMENT '生产批号',
    shipment_plan_item_id BIGINT         DEFAULT NULL COMMENT '来源发货计划明细',
    create_time           DATETIME       DEFAULT NULL COMMENT '创建时间',
    update_time           DATETIME       DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_ecom_fba_plan_item (plan_id, seller_sku, tenant_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = 'FBA 入库计划明细';

CREATE TABLE ecom_fba_plan_box (
    id                    BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id             BIGINT         NOT NULL DEFAULT 1 COMMENT '租户ID',
    plan_id               BIGINT         NOT NULL COMMENT '入库计划',
    group_id              VARCHAR(64)    NOT NULL COMMENT '装箱组 ID，分仓后为亚马逊货件 ID',
    box_no                INT            NOT NULL COMMENT '箱号（组内从 1 开始）',
    length                DECIMAL(10, 2) DEFAULT NULL COMMENT '长（cm）',
    width                 DECIMAL(10, 2) DEFAULT NULL COMMENT '宽（cm）',
    height                DECIMAL(10, 2) DEFAULT NULL COMMENT '高（cm）',
    weight                DECIMAL(18, 3) DEFAULT NULL COMMENT '毛重（kg）',
    amazon_box_id         VARCHAR(64)    DEFAULT NULL COMMENT '亚马逊箱号',
    tracking_no           VARCHAR(64)    DEFAULT NULL COMMENT '已回传的运单号',
    create_time           DATETIME       DEFAULT NULL COMMENT '创建时间',
    update_time           DATETIME       DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_ecom_fba_plan_box (plan_id, group_id, box_no, tenant_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = 'FBA 入库计划的箱子';

CREATE TABLE ecom_fba_plan_box_item (
    id                    BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id             BIGINT         NOT NULL DEFAULT 1 COMMENT '租户ID',
    plan_id               BIGINT         NOT NULL COMMENT '入库计划',
    group_id              VARCHAR(64)    NOT NULL COMMENT '装箱组 ID，分仓后为亚马逊货件 ID',
    box_no                INT            NOT NULL COMMENT '箱号',
    seller_sku            VARCHAR(64)    NOT NULL COMMENT '平台 SKU',
    qty                   DECIMAL(18, 4) NOT NULL COMMENT '件数',
    create_time           DATETIME       DEFAULT NULL COMMENT '创建时间',
    update_time           DATETIME       DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_ecom_fba_plan_box_item (plan_id, group_id, box_no)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = 'FBA 入库计划箱内的平台 SKU 与件数';

CREATE TABLE ecom_fba_plan_shipment (
    id                    BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id             BIGINT         NOT NULL DEFAULT 1 COMMENT '租户ID',
    plan_id               BIGINT         NOT NULL COMMENT '入库计划',
    shipment_id           VARCHAR(64)    NOT NULL COMMENT '亚马逊货件 ID（接口使用）',
    confirmation_id       VARCHAR(32)    DEFAULT NULL COMMENT 'FBA 货件号',
    shipment_name         VARCHAR(128)   DEFAULT NULL COMMENT '货件名称',
    dest_warehouse        VARCHAR(32)    DEFAULT NULL COMMENT '目的仓代码',
    dest_address          VARCHAR(500)   DEFAULT NULL COMMENT '目的仓地址',
    amazon_status         VARCHAR(32)    DEFAULT NULL COMMENT '亚马逊货件状态(字典 ecom_fba_shipment_status)',
    total_qty             DECIMAL(18, 4) NOT NULL DEFAULT 0 COMMENT '件数合计',
    transport_option_id   VARCHAR(64)    DEFAULT NULL COMMENT '已确认的运输方案',
    shipping_mode         VARCHAR(32)    DEFAULT NULL COMMENT '运输方式(字典 ecom_fba_shipping_mode)',
    shipping_solution     VARCHAR(32)    DEFAULT NULL COMMENT '承运方案(字典 ecom_fba_shipping_solution)',
    carrier_name          VARCHAR(128)   DEFAULT NULL COMMENT '承运商',
    carrier_code          VARCHAR(32)    DEFAULT NULL COMMENT '承运商代码',
    quote_amount          DECIMAL(18, 2) DEFAULT NULL COMMENT '运费报价（原币）',
    quote_currency        VARCHAR(8)     DEFAULT NULL COMMENT '报价币种',
    voidable_until        DATETIME       DEFAULT NULL COMMENT '免费取消的截止时间',
    window_option_id      VARCHAR(64)    DEFAULT NULL COMMENT '已确认的送仓时间窗',
    window_start          DATETIME       DEFAULT NULL COMMENT '送仓时间窗开始',
    window_end            DATETIME       DEFAULT NULL COMMENT '送仓时间窗结束',
    tracking_no           VARCHAR(64)    DEFAULT NULL COMMENT '已回传的运单号',
    inbound_id            BIGINT         DEFAULT NULL COMMENT '对应的头程货件',
    receipt_sync_time     DATETIME       DEFAULT NULL COMMENT '最近同步接收数量的时间',
    create_time           DATETIME       DEFAULT NULL COMMENT '创建时间',
    update_time           DATETIME       DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_ecom_fba_plan_shipment (plan_id, shipment_id, tenant_id),
    KEY idx_ecom_fba_plan_shipment_inbound (inbound_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = 'FBA 入库计划分仓后的亚马逊货件';

CREATE TABLE ecom_fba_plan_shipment_item (
    id                    BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id             BIGINT         NOT NULL DEFAULT 1 COMMENT '租户ID',
    plan_id               BIGINT         NOT NULL COMMENT '入库计划',
    shipment_id           VARCHAR(64)    NOT NULL COMMENT '亚马逊货件 ID',
    seller_sku            VARCHAR(64)    NOT NULL COMMENT '平台 SKU',
    fnsku                 VARCHAR(32)    DEFAULT NULL COMMENT 'FNSKU',
    qty                   DECIMAL(18, 4) NOT NULL COMMENT '件数',
    received_qty          DECIMAL(18, 4) DEFAULT NULL COMMENT '亚马逊已接收件数',
    create_time           DATETIME       DEFAULT NULL COMMENT '创建时间',
    update_time           DATETIME       DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_ecom_fba_plan_shipment_item (plan_id, shipment_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '亚马逊货件明细';

CREATE TABLE ecom_fba_plan_op (
    id                    BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id             BIGINT         NOT NULL DEFAULT 1 COMMENT '租户ID',
    plan_id               BIGINT         NOT NULL COMMENT '入库计划',
    batch_id              BIGINT         DEFAULT NULL COMMENT '批次（同一批第一个操作的 ID）',
    op_type               VARCHAR(32)    NOT NULL COMMENT '操作(字典 ecom_fba_plan_op)',
    shipment_id           VARCHAR(64)    DEFAULT NULL COMMENT '亚马逊货件 ID（按货件的操作）',
    operation_id          VARCHAR(64)    DEFAULT NULL COMMENT '亚马逊操作 ID',
    status                VARCHAR(16)    NOT NULL COMMENT '状态(字典 ecom_fba_plan_op_status) SUBMITTING提交中 IN_PROGRESS处理中 SUCCESS成功 FAILED失败 UNKNOWN结果未知',
    params                MEDIUMTEXT     DEFAULT NULL COMMENT '提交的参数（JSON）',
    problems              MEDIUMTEXT     DEFAULT NULL COMMENT '亚马逊返回的问题（JSON）',
    next_poll_time        DATETIME       DEFAULT NULL COMMENT '下次查询时间',
    finish_time           DATETIME       DEFAULT NULL COMMENT '结束时间',
    create_by             BIGINT         DEFAULT NULL COMMENT '操作人',
    create_time           DATETIME       DEFAULT NULL COMMENT '创建时间',
    update_time           DATETIME       DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_ecom_fba_plan_op_plan (plan_id, status),
    KEY idx_ecom_fba_plan_op_poll (status, next_poll_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = 'FBA 入库计划提交到亚马逊的异步操作';

CREATE TABLE ecom_fba_plan_option (
    id                    BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id             BIGINT         NOT NULL DEFAULT 1 COMMENT '租户ID',
    plan_id               BIGINT         NOT NULL COMMENT '入库计划',
    kind                  VARCHAR(16)    NOT NULL COMMENT '种类 PREP备货要求 PACKING装箱方案 PLACEMENT分仓方案 TRANSPORT运输方案 WINDOW送仓时间窗',
    ref_key               VARCHAR(64)    NOT NULL DEFAULT '' COMMENT '送仓时间窗为亚马逊货件 ID，其他为空串',
    content               MEDIUMTEXT     NOT NULL COMMENT '内容（JSON）',
    create_time           DATETIME       DEFAULT NULL COMMENT '创建时间',
    update_time           DATETIME       DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_ecom_fba_plan_option (plan_id, kind, ref_key, tenant_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = 'FBA 入库计划从亚马逊取回的方案快照';

INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 610, 983, 'FBA 入库计划', 'C', '/ecom/fba-inbound', 'ecom/fba-inbound/index', 'ecom:fbaInbound:list', 'DeploymentUnitOutlined', 4, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 610);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6100, 610, '入库计划新增', 'F', NULL, NULL, 'ecom:fbaInbound:add', NULL, 1, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6100);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6101, 610, '入库计划修改', 'F', NULL, NULL, 'ecom:fbaInbound:edit', NULL, 2, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6101);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6102, 610, '入库计划删除', 'F', NULL, NULL, 'ecom:fbaInbound:remove', NULL, 3, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6102);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6103, 610, '提交与生成方案', 'F', NULL, NULL, 'ecom:fbaInbound:submit', NULL, 4, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6103);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6104, 610, '确认分仓与运输（产生费用）', 'F', NULL, NULL, 'ecom:fbaInbound:confirm', NULL, 5, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6104);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6105, 610, '取消计划', 'F', NULL, NULL, 'ecom:fbaInbound:cancel', NULL, 6, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6105);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6106, 610, '生成头程货件', 'F', NULL, NULL, 'ecom:fbaInbound:generate', NULL, 7, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6106);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6107, 610, '维护发货地址', 'F', NULL, NULL, 'ecom:fbaInbound:address', NULL, 8, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6107);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6108, 610, '箱标、运单号与接收数量', 'F', NULL, NULL, 'ecom:fbaInbound:track', NULL, 9, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6108);

INSERT INTO sys_dict_type (id, name, type, kind, status, remark, create_time, update_time)
SELECT 410, 'FBA 入库计划状态', 'ecom_fba_plan_status', 'SYSTEM', 1, 'FBA 入库计划的状态', NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE type = 'ecom_fba_plan_status');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_fba_plan_status', t.dict_label, t.dict_value, t.tag_color, t.sort, 1, 1, NOW(), NOW()
FROM (
    SELECT '草稿' AS dict_label, 'DRAFT' AS dict_value, 'default' AS tag_color, 1 AS sort
    UNION ALL SELECT '已建计划', 'CREATED', 'blue', 2
    UNION ALL SELECT '待装箱', 'PACKING', 'cyan', 3
    UNION ALL SELECT '已装箱', 'PACKED', 'geekblue', 4
    UNION ALL SELECT '已分仓', 'PLACED', 'purple', 5
    UNION ALL SELECT '已确认运输', 'TRANSPORTED', 'orange', 6
    UNION ALL SELECT '已完成', 'DONE', 'green', 7
    UNION ALL SELECT '已取消', 'CANCELLED', 'red', 8
) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_fba_plan_status' AND x.dict_value = t.dict_value);
INSERT INTO sys_dict_type (id, name, type, kind, status, remark, create_time, update_time)
SELECT 411, '备货 / 贴标负责方', 'ecom_fba_owner', 'SYSTEM', 1, 'FBA 商品备货、贴标由谁负责', NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE type = 'ecom_fba_owner');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_fba_owner', t.dict_label, t.dict_value, t.tag_color, t.sort, 1, 1, NOW(), NOW()
FROM (
    SELECT '卖家' AS dict_label, 'SELLER' AS dict_value, 'blue' AS tag_color, 1 AS sort
    UNION ALL SELECT '亚马逊', 'AMAZON', 'orange', 2
    UNION ALL SELECT '不需要', 'NONE', 'default', 3
) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_fba_owner' AND x.dict_value = t.dict_value);
INSERT INTO sys_dict_type (id, name, type, kind, status, remark, create_time, update_time)
SELECT 412, 'FBA 入库操作', 'ecom_fba_plan_op', 'SYSTEM', 1, 'FBA 入库计划提交到亚马逊的操作', NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE type = 'ecom_fba_plan_op');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_fba_plan_op', t.dict_label, t.dict_value, t.tag_color, t.sort, 1, 1, NOW(), NOW()
FROM (
    SELECT '设置备货分类' AS dict_label, 'SET_PREP' AS dict_value, 'default' AS tag_color, 1 AS sort
    UNION ALL SELECT '创建计划', 'CREATE_PLAN', 'blue', 2
    UNION ALL SELECT '生成装箱方案', 'GENERATE_PACKING', 'default', 3
    UNION ALL SELECT '确认装箱方案', 'CONFIRM_PACKING', 'cyan', 4
    UNION ALL SELECT '提交装箱', 'SET_PACKING', 'cyan', 5
    UNION ALL SELECT '生成分仓方案', 'GENERATE_PLACEMENT', 'default', 6
    UNION ALL SELECT '确认分仓', 'CONFIRM_PLACEMENT', 'purple', 7
    UNION ALL SELECT '生成运输方案', 'GENERATE_TRANSPORT', 'default', 8
    UNION ALL SELECT '查询送仓时间窗', 'GENERATE_WINDOW', 'default', 9
    UNION ALL SELECT '确认送仓时间窗', 'CONFIRM_WINDOW', 'cyan', 10
    UNION ALL SELECT '确认运输', 'CONFIRM_TRANSPORT', 'orange', 11
    UNION ALL SELECT '回传运单号', 'UPDATE_TRACKING', 'green', 12
    UNION ALL SELECT '取消计划', 'CANCEL_PLAN', 'red', 13
) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_fba_plan_op' AND x.dict_value = t.dict_value);
INSERT INTO sys_dict_type (id, name, type, kind, status, remark, create_time, update_time)
SELECT 413, 'FBA 入库操作状态', 'ecom_fba_plan_op_status', 'SYSTEM', 1, 'FBA 入库操作的执行状态', NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE type = 'ecom_fba_plan_op_status');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_fba_plan_op_status', t.dict_label, t.dict_value, t.tag_color, t.sort, 1, 1, NOW(), NOW()
FROM (
    SELECT '提交中' AS dict_label, 'SUBMITTING' AS dict_value, 'processing' AS tag_color, 1 AS sort
    UNION ALL SELECT '亚马逊处理中', 'IN_PROGRESS', 'processing', 2
    UNION ALL SELECT '成功', 'SUCCESS', 'green', 3
    UNION ALL SELECT '失败', 'FAILED', 'red', 4
    UNION ALL SELECT '结果未知', 'UNKNOWN', 'orange', 5
) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_fba_plan_op_status' AND x.dict_value = t.dict_value);
INSERT INTO sys_dict_type (id, name, type, kind, status, remark, create_time, update_time)
SELECT 414, '亚马逊货件状态', 'ecom_fba_shipment_status', 'SYSTEM', 1, '亚马逊返回的入库货件状态', NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE type = 'ecom_fba_shipment_status');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_fba_shipment_status', t.dict_label, t.dict_value, t.tag_color, t.sort, 1, 1, NOW(), NOW()
FROM (
    SELECT '未确认' AS dict_label, 'UNCONFIRMED' AS dict_value, 'default' AS tag_color, 1 AS sort
    UNION ALL SELECT '处理中', 'WORKING', 'processing', 2
    UNION ALL SELECT '待发货', 'READY_TO_SHIP', 'cyan', 3
    UNION ALL SELECT '已发货', 'SHIPPED', 'blue', 4
    UNION ALL SELECT '运输中', 'IN_TRANSIT', 'orange', 5
    UNION ALL SELECT '已送达', 'DELIVERED', 'geekblue', 6
    UNION ALL SELECT '已登记', 'CHECKED_IN', 'purple', 7
    UNION ALL SELECT '接收中', 'RECEIVING', 'processing', 8
    UNION ALL SELECT '已完成', 'CLOSED', 'green', 9
    UNION ALL SELECT '多种状态', 'MIXED', 'default', 10
    UNION ALL SELECT '已取消', 'CANCELLED', 'red', 11
    UNION ALL SELECT '已删除', 'DELETED', 'red', 12
    UNION ALL SELECT '已放弃', 'ABANDONED', 'red', 13
) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_fba_shipment_status' AND x.dict_value = t.dict_value);
INSERT INTO sys_dict_type (id, name, type, kind, status, remark, create_time, update_time)
SELECT 415, 'FBA 运输方式', 'ecom_fba_shipping_mode', 'SYSTEM', 1, 'FBA 入库货件的运输方式', NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE type = 'ecom_fba_shipping_mode');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_fba_shipping_mode', t.dict_label, t.dict_value, t.tag_color, t.sort, 1, 1, NOW(), NOW()
FROM (
    SELECT '陆运小包裹' AS dict_label, 'GROUND_SMALL_PARCEL' AS dict_value, 'blue' AS tag_color, 1 AS sort
    UNION ALL SELECT '零担', 'FREIGHT_LTL', 'cyan', 2
    UNION ALL SELECT '整车（托盘）', 'FREIGHT_FTL_PALLET', 'geekblue', 3
    UNION ALL SELECT '整车（非托盘）', 'FREIGHT_FTL_NONPALLET', 'geekblue', 4
    UNION ALL SELECT '海运拼箱', 'OCEAN_LCL', 'purple', 5
    UNION ALL SELECT '海运整箱', 'OCEAN_FCL', 'purple', 6
    UNION ALL SELECT '空运小包裹', 'AIR_SMALL_PARCEL', 'orange', 7
    UNION ALL SELECT '空运快递', 'AIR_SMALL_PARCEL_EXPRESS', 'red', 8
) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_fba_shipping_mode' AND x.dict_value = t.dict_value);
INSERT INTO sys_dict_type (id, name, type, kind, status, remark, create_time, update_time)
SELECT 416, 'FBA 承运方案', 'ecom_fba_shipping_solution', 'SYSTEM', 1, 'FBA 入库货件由谁承运', NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE type = 'ecom_fba_shipping_solution');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_fba_shipping_solution', t.dict_label, t.dict_value, t.tag_color, t.sort, 1, 1, NOW(), NOW()
FROM (
    SELECT '自选承运商' AS dict_label, 'USE_YOUR_OWN_CARRIER' AS dict_value, 'blue' AS tag_color, 1 AS sort
    UNION ALL SELECT '亚马逊合作承运商', 'AMAZON_PARTNERED_CARRIER', 'orange', 2
) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_fba_shipping_solution' AND x.dict_value = t.dict_value);
INSERT INTO sys_dict_type (id, name, type, kind, status, remark, create_time, update_time)
SELECT 417, 'FBA 备货分类', 'ecom_fba_prep_category', 'SYSTEM', 1, 'FBA 商品的备货分类', NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE type = 'ecom_fba_prep_category');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_fba_prep_category', t.dict_label, t.dict_value, t.tag_color, t.sort, 1, 1, NOW(), NOW()
FROM (
    SELECT '不需要备货' AS dict_label, 'NONE' AS dict_value, 'default' AS tag_color, 1 AS sort
    UNION ALL SELECT '成人用品', 'ADULT', 'default', 2
    UNION ALL SELECT '母婴用品', 'BABY', 'default', 3
    UNION ALL SELECT '亚马逊提供', 'FC_PROVIDED', 'default', 4
    UNION ALL SELECT '易碎品', 'FRAGILE', 'default', 5
    UNION ALL SELECT '颗粒 / 粉末', 'GRANULAR', 'default', 6
    UNION ALL SELECT '挂装', 'HANGER', 'default', 7
    UNION ALL SELECT '液体', 'LIQUID', 'default', 8
    UNION ALL SELECT '有孔包装', 'PERFORATED', 'default', 9
    UNION ALL SELECT '套装', 'SET', 'default', 10
    UNION ALL SELECT '尖锐物品', 'SHARP', 'default', 11
    UNION ALL SELECT '小件', 'SMALL', 'default', 12
    UNION ALL SELECT '纺织品', 'TEXTILE', 'default', 13
    UNION ALL SELECT '未分类', 'UNKNOWN', 'red', 14
) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_fba_prep_category' AND x.dict_value = t.dict_value);
INSERT INTO sys_dict_type (id, name, type, kind, status, remark, create_time, update_time)
SELECT 418, 'FBA 备货方式', 'ecom_fba_prep_type', 'SYSTEM', 1, 'FBA 商品的备货方式', NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE type = 'ecom_fba_prep_type');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_fba_prep_type', t.dict_label, t.dict_value, t.tag_color, t.sort, 1, 1, NOW(), NOW()
FROM (
    SELECT '无需处理' AS dict_label, 'ITEM_NO_PREP' AS dict_value, 'default' AS tag_color, 1 AS sort
    UNION ALL SELECT '贴标签', 'ITEM_LABELING', 'default', 2
    UNION ALL SELECT '装塑料袋', 'ITEM_POLYBAGGING', 'default', 3
    UNION ALL SELECT '气泡膜包装', 'ITEM_BUBBLEWRAP', 'default', 4
    UNION ALL SELECT '胶带封装', 'ITEM_TAPING', 'default', 5
    UNION ALL SELECT '黑色收缩膜', 'ITEM_BLACK_SHRINKWRAP', 'default', 6
    UNION ALL SELECT '装盒', 'ITEM_BOXING', 'default', 7
    UNION ALL SELECT '服装挂装', 'ITEM_HANG_GARMENT', 'default', 8
    UNION ALL SELECT '去除衣架', 'ITEM_RMOVHANG', 'default', 9
    UNION ALL SELECT '瓶盖密封', 'ITEM_CAP_SEALING', 'default', 10
    UNION ALL SELECT '拆分组合', 'ITEM_DEBUNDLE', 'default', 11
    UNION ALL SELECT '组成套装', 'ITEM_SETCREAT', 'default', 12
    UNION ALL SELECT '贴套装标签', 'ITEM_SETSTK', 'default', 13
    UNION ALL SELECT '贴窒息警告标签', 'ITEM_SUFFOSTK', 'default', 14
    UNION ALL SELECT '原包装发货', 'ITEM_SIOC', 'default', 15
    UNION ALL SELECT '贴空白标签', 'ITEM_BLANKSTK', 'default', 16
) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_fba_prep_type' AND x.dict_value = t.dict_value);
INSERT INTO sys_dict_type (id, name, type, kind, status, remark, create_time, update_time)
SELECT 419, 'FBA 入库计划来源', 'ecom_fba_plan_source', 'SYSTEM', 1, 'FBA 入库计划由什么生成', NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE type = 'ecom_fba_plan_source');
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_fba_plan_source', t.dict_label, t.dict_value, t.tag_color, t.sort, 1, 1, NOW(), NOW()
FROM (
    SELECT '手工新建' AS dict_label, 'MANUAL' AS dict_value, 'default' AS tag_color, 1 AS sort
    UNION ALL SELECT '发货计划', 'SHIPMENT_PLAN', 'blue', 2
    UNION ALL SELECT '头程货件', 'INBOUND', 'cyan', 3
) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data x WHERE x.dict_type = 'ecom_fba_plan_source' AND x.dict_value = t.dict_value);

-- 内置角色：超级管理员、电商运营全部，总经理只读
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.id, m.id FROM sys_role r JOIN sys_menu m ON (m.id = 610 OR m.parent_id = 610)
WHERE r.id IN (1, 5) AND NOT EXISTS (SELECT 1 FROM sys_role_menu x WHERE x.role_id = r.id AND x.menu_id = m.id);
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.id, m.id FROM sys_role r JOIN sys_menu m ON m.id = 610
WHERE r.id = 3 AND NOT EXISTS (SELECT 1 FROM sys_role_menu x WHERE x.role_id = r.id AND x.menu_id = m.id);
