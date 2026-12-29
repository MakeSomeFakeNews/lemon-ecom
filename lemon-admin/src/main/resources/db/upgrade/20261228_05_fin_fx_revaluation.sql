-- 期末调汇批次：每个期间只能调汇一次，并记录调汇凭证与次月冲回凭证的配对关系
CREATE TABLE fin_fx_revaluation (
    id                 BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
    tenant_id          BIGINT NOT NULL DEFAULT 1 COMMENT '租户ID',
    period             INT    NOT NULL COMMENT '调汇的期间 yyyyMM',
    voucher_id         BIGINT          DEFAULT NULL COMMENT '期末调汇凭证',
    reverse_voucher_id BIGINT          DEFAULT NULL COMMENT '次月冲回凭证',
    create_time        DATETIME        DEFAULT NULL COMMENT '创建时间',
    update_time        DATETIME        DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_fx_revaluation (period, tenant_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '期末调汇批次';
-- 已有的调汇凭证按来源单号（FX-年月、FX-年月-R）登记，同一期间有多张时取最早的；电商回款差额凭证不登记
INSERT INTO fin_fx_revaluation (tenant_id, period, voucher_id, reverse_voucher_id, create_time, update_time)
SELECT t.tenant_id, t.fx_period, t.voucher_id, t.reverse_id, NOW(), NOW()
FROM (SELECT v.tenant_id, SUBSTRING(v.source_no, 4, 6) AS fx_period,
             MIN(CASE WHEN CHAR_LENGTH(v.source_no) = 9 THEN v.id END) AS voucher_id,
             MIN(CASE WHEN CHAR_LENGTH(v.source_no) = 11 THEN v.id END) AS reverse_id
      FROM fin_voucher v
      WHERE v.source_type = 'FX' AND v.source_no REGEXP '^FX-[0-9]{6}(-R)?$'
        AND NOT EXISTS (SELECT 1 FROM ecom_payout p WHERE p.voucher_id = v.id)
      GROUP BY v.tenant_id, SUBSTRING(v.source_no, 4, 6)) t
WHERE NOT EXISTS (SELECT 1 FROM fin_fx_revaluation r WHERE r.period = t.fx_period AND r.tenant_id = t.tenant_id);
