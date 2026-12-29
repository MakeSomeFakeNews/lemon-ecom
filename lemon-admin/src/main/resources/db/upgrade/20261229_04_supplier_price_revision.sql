-- 供货价格和阶梯价作为一个整体编辑，写入时校验页面读到的版本。
ALTER TABLE scm_supplier_price ADD COLUMN revision BIGINT NOT NULL DEFAULT 0 COMMENT '供货价格和阶梯价的编辑版本' AFTER valid_to;
