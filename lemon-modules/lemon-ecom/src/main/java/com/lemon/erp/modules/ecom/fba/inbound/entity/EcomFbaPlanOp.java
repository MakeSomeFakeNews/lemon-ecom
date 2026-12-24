package com.lemon.erp.modules.ecom.fba.inbound.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.lemon.erp.common.base.BaseEntity;
import com.lemon.erp.modules.ecom.fba.inbound.model.FbaPlanOpStatus;
import com.lemon.erp.modules.ecom.fba.inbound.model.FbaPlanOpType;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 提交到亚马逊的异步操作：先登记再调接口，之后按 operationId 查询结果；同一批（如各货件的送仓时间窗）全部结束后计划才能进行下一步
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_fba_plan_op")
public class EcomFbaPlanOp extends BaseEntity {

    private Long planId;
    /** 批次（同一批第一个操作的 ID） */
    private Long batchId;
    private FbaPlanOpType opType;
    /** 按货件的操作：亚马逊货件 ID */
    private String shipmentId;
    /** 亚马逊的操作 ID */
    private String operationId;
    private FbaPlanOpStatus status;
    /** 提交的参数（JSON），成功后据此更新计划 */
    @JsonIgnore
    private String params;
    /** 亚马逊返回的问题（JSON：code、message、details、severity） */
    @JsonIgnore
    private String problems;
    @JsonIgnore
    private LocalDateTime nextPollTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime finishTime;
    private Long createBy;
}
