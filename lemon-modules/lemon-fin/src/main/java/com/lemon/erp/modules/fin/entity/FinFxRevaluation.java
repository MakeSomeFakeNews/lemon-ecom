package com.lemon.erp.modules.fin.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lemon.erp.common.base.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 期末调汇批次：每个期间一条（唯一约束），记录调汇凭证和次月冲回凭证的配对关系；凭证删除后批次一并删除，可以重新调汇
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("fin_fx_revaluation")
public class FinFxRevaluation extends BaseEntity {

    /** 调汇的期间 yyyyMM */
    private Integer period;

    /** 期末调汇凭证 */
    private Long voucherId;

    /** 次月 1 日的冲回凭证 */
    private Long reverseVoucherId;
}
