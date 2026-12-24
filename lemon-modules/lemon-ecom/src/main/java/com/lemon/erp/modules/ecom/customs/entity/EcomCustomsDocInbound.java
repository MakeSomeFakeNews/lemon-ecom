package com.lemon.erp.modules.ecom.customs.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lemon.erp.common.base.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 报关单据包含的头程货件
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_customs_doc_inbound")
public class EcomCustomsDocInbound extends BaseEntity {

    /** 报关单据 */
    private Long docId;
    /** 头程货件 */
    private Long inboundId;
    /** 货件单号 */
    private String inboundNo;
    /** 货件的店铺（报关单据可跨店铺，按全部货件的店铺判断是否可见） */
    private Long ownerStoreId;
}
