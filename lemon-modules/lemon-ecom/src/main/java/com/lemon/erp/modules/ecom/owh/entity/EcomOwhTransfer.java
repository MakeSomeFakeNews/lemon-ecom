package com.lemon.erp.modules.ecom.owh.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.lemon.erp.common.base.BaseEntity;
import com.lemon.erp.modules.ecom.owh.model.OwhInboundStatus;
import com.lemon.erp.modules.ecom.owh.model.OwhTransferStatus;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 海外仓调拨单：海外仓之间、海外仓与本地仓之间的调拨。调出仓是海外仓时向服务商推送调拨出库单，出库后生成 ERP 在途调拨单；
 * 调入仓是海外仓时由在途调拨单生成并推送海外仓入库单，收货后在途转可用；调入仓是本地仓时确认收货
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_owh_transfer")
public class EcomOwhTransfer extends BaseEntity {

    private String transferNo;
    private Long fromWarehouseId;
    private Long toWarehouseId;
    private Long fromMappingId;
    private Long toMappingId;
    private OwhTransferStatus status;
    private String productCode;
    private String owhOutNo;
    private String owhStatus;
    private String carrier;
    private String trackingNo;
    private Long transferDocId;
    private String transferDocNo;
    private Long inboundId;
    private BigDecimal totalQty;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime pushTime;
    /** 调拨出库的账号、服务商仓码和查单起点。重试与接管不得以当前映射或本次占用时间覆盖。 */
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Long pushAccountId;
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String pushOwhCode;
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime firstPushTime;
    /** 草稿占用使用 pushTime。调出仓处理中的同步、撤单占用使用 updateTime，截单待核实时保留标识。 */
    @JsonIgnore
    private String pushToken;

    /** 前端只需知道此时不可重复撤单，不返回内部占用标识。 */
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    public boolean isCancelPending() {
        return status == OwhTransferStatus.OUT_PUSHED && pushToken != null;
    }

    /** 本次创建可能已经发出。结果未核实前只能查单，人工确认须匹配这一次请求。 */
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String pendingPushId;
    /** 占用被接手后才返回的服务商受理单号，核实前不允许再投 */
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String lateOrderNo;
    /** 不同轮次的迟到单可能属于不同账号，不能从当前调拨的仓库或推送信息推断。 */
    @TableField(exist = false)
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private List<LateOrigin> lateOrigins;

    public record LateOrigin(Long id, Long transferId, Long accountId, Long mappingId, String owhCode,
                             @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime firstPushTime, String owhOutNo) {
    }

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime shipTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime receiveTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime syncTime;
    private String errorMsg;
    private String remark;
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Long createBy;

    @TableField(exist = false)
    private String fromWarehouseName;
    @TableField(exist = false)
    private String toWarehouseName;
    @TableField(exist = false)
    private String fromOwhCode;
    @TableField(exist = false)
    private String toOwhCode;
    @TableField(exist = false)
    private String inboundNo;
    @TableField(exist = false)
    private OwhInboundStatus inboundStatus;
    @TableField(exist = false)
    private List<EcomOwhTransferItem> items;
}
