-- 同一物料重新绑定相同的商品和规格时，也要让旧编辑和旧同步失效。
ALTER TABLE ecom_1688_offer ADD COLUMN revision BIGINT NOT NULL DEFAULT 0 COMMENT '货源关联版本' AFTER material_id;
