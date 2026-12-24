-- 野莓 Wildberries：平台、站点、币种、佣金费率、费用映射、供货单页面
INSERT INTO sys_dict_data (dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT 'ecom_platform', '野莓', 'WILDBERRIES', 'magenta', 13, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'ecom_platform' AND dict_value = 'WILDBERRIES');
-- 站点、币种为各租户自己的数据：已有该字典 / 币种的租户都补上
INSERT INTO sys_dict_data (tenant_id, dict_type, dict_label, dict_value, tag_color, sort, status, builtin, create_time, update_time)
SELECT t.tenant_id, 'ecom_marketplace', '俄罗斯', 'RU', 'default', 30, 1, 0, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM sys_dict_data WHERE dict_type = 'ecom_marketplace') t
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data d WHERE d.tenant_id = t.tenant_id AND d.dict_type = 'ecom_marketplace' AND d.dict_value = 'RU');
INSERT INTO fin_currency (tenant_id, code, name, symbol, is_base, status, sort, create_time, update_time)
SELECT t.tenant_id, 'RUB', '俄罗斯卢布', '₽', 0, 1, 18, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM fin_currency) t
WHERE NOT EXISTS (SELECT 1 FROM fin_currency c WHERE c.tenant_id = t.tenant_id AND c.code = 'RUB');
INSERT INTO ecom_commission_rate (tenant_id, platform, marketplace, category, rate, min_fee, fixed_fee, currency, vat_rate, builtin, status, remark, create_time, update_time)
SELECT t.tenant_id, 'WILDBERRIES', '', '', 20.00, NULL, NULL, NULL, NULL, 1, 1, '各类目差别较大，请按野莓后台公布的佣金表维护', NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_commission_rate WHERE builtin = 1) t
WHERE NOT EXISTS (SELECT 1 FROM ecom_commission_rate c WHERE c.tenant_id = t.tenant_id AND c.platform = 'WILDBERRIES' AND c.marketplace = '' AND c.category = '');
-- 费用映射：销售报告中的付款原因与收费列（已有内置映射的租户）
INSERT INTO ecom_fee_mapping (tenant_id, platform, raw_type, raw_key, item_type, builtin, status, create_time, update_time)
SELECT t.tenant_id, 'WILDBERRIES', r.raw_type, r.raw_key, r.item_type, 1, 1, NOW(), NOW()
FROM (SELECT DISTINCT tenant_id FROM ecom_fee_mapping WHERE builtin = 1) t
CROSS JOIN (
    SELECT 'Продажа' AS raw_type, 'продажа' AS raw_key, 'ORDER' AS item_type
    UNION ALL SELECT 'Возврат', 'возврат', 'REFUND'
    UNION ALL SELECT 'Вознаграждение Вайлдберриз (ВВ)', 'вознаграждение вайлдберриз (вв)', 'COMMISSION'
    UNION ALL SELECT 'Услуги по доставке товара покупателю', 'услуги по доставке товара покупателю', 'FULFILLMENT'
    UNION ALL SELECT 'Логистика', 'логистика', 'FULFILLMENT'
    UNION ALL SELECT 'Доставка', 'доставка', 'FULFILLMENT'
    UNION ALL SELECT 'Услуги по доставке товара (возврат)', 'услуги по доставке товара (возврат)', 'RETURN_FEE'
    UNION ALL SELECT 'Хранение', 'хранение', 'STORAGE'
    UNION ALL SELECT 'Операции на приемке', 'операции на приемке', 'INBOUND_FEE'
    UNION ALL SELECT 'Платная приемка', 'платная приемка', 'INBOUND_FEE'
    UNION ALL SELECT 'Обработка товара', 'обработка товара', 'INBOUND_FEE'
    UNION ALL SELECT 'Общая сумма штрафов', 'общая сумма штрафов', 'OTHER'
    UNION ALL SELECT 'Штраф', 'штраф', 'OTHER'
    UNION ALL SELECT 'Удержания', 'удержания', 'OTHER'
    UNION ALL SELECT 'Удержание', 'удержание', 'OTHER'
    UNION ALL SELECT 'ВБ.Продвижение', 'вб.продвижение', 'AD'
    UNION ALL SELECT 'Корректировка Вознаграждения Вайлдберриз (ВВ)', 'корректировка вознаграждения вайлдберриз (вв)', 'ADJUSTMENT'
    UNION ALL SELECT 'Коррекция продаж', 'коррекция продаж', 'ADJUSTMENT'
    UNION ALL SELECT 'Корректировка эквайринга', 'корректировка эквайринга', 'COMMISSION'
    UNION ALL SELECT 'Компенсация скидки по программе лояльности', 'компенсация скидки по программе лояльности', 'PROMOTION'
    UNION ALL SELECT 'Стоимость участия в программе лояльности', 'стоимость участия в программе лояльности', 'PROMOTION'
    UNION ALL SELECT 'Сумма удержанная за начисленные баллы программы лояльности', 'сумма удержанная за начисленные баллы программы лояльности', 'PROMOTION'
    UNION ALL SELECT 'Разовое изменение срока перечисления денежных средств', 'разовое изменение срока перечисления денежных средств', 'OTHER'
    UNION ALL SELECT 'Компенсация ущерба', 'компенсация ущерба', 'REIMBURSEMENT'
    UNION ALL SELECT 'Добровольная компенсация при возврате', 'добровольная компенсация при возврате', 'REIMBURSEMENT'
) r
WHERE NOT EXISTS (SELECT 1 FROM ecom_fee_mapping m WHERE m.tenant_id = t.tenant_id AND m.platform = 'WILDBERRIES' AND m.raw_key = r.raw_key);
-- 菜单：订单处理下的「野莓供货单」
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6510, 982, '野莓供货单', 'C', '/ecom/wb-supply', 'ecom/wb-supply/index', 'ecom:wbSupply:list', 'ContainerOutlined', 8, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6510);
INSERT INTO sys_menu (id, parent_id, name, type, path, component, perms, icon, sort, visible, status, create_time, update_time)
SELECT 6511, 6510, '交付供货单', 'F', NULL, NULL, 'ecom:wbSupply:deliver', NULL, 1, 1, 1, NOW(), NOW()
FROM (SELECT 1 AS x) t WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6511);
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.id, m.id FROM sys_role r JOIN sys_menu m ON m.id IN (6510, 6511)
WHERE r.id IN (1, 5) AND NOT EXISTS (SELECT 1 FROM sys_role_menu x WHERE x.role_id = r.id AND x.menu_id = m.id);
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.id, m.id FROM sys_role r JOIN sys_menu m ON m.id = 6510
WHERE r.id = 3 AND NOT EXISTS (SELECT 1 FROM sys_role_menu x WHERE x.role_id = r.id AND x.menu_id = m.id);
