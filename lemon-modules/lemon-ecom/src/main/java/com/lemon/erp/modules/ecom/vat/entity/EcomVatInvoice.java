package com.lemon.erp.modules.ecom.vat.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.lemon.erp.common.base.BaseEntity;
import com.lemon.erp.modules.ecom.model.EcomPlatform;
import com.lemon.erp.modules.ecom.vat.dto.VatViews;
import com.lemon.erp.modules.ecom.vat.model.VatInvoiceType;
import com.lemon.erp.modules.ecom.vat.model.VatUploadStatus;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * VAT 发票 / 贷项发票：开票时保存买卖双方、金额和明细的快照，之后订单、税号修改不影响已开的发票；不能修改、删除，退款开贷项发票冲减
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_vat_invoice")
public class EcomVatInvoice extends BaseEntity {

    private String invoiceNo;
    private VatInvoiceType invoiceType;
    private Long storeId;
    private Long orderId;
    private String platformOrderNo;
    /** 贷项发票冲减的发票 */
    private Long originId;
    /** 贷项发票对应的退货退款单 */
    private Long returnId;
    /** 防重复标识：发票为 O:订单、按退货单开的贷项发票为 R:退货单，唯一；其他为空 */
    @JsonIgnore
    private String uniqKey;
    private String marketplace;
    private String sellerName;
    private String sellerVatNo;
    private String sellerAddress;
    private String buyerName;
    private String buyerAddress;
    private String buyerCountry;
    /** 买家税号（企业买家） */
    private String buyerVatNo;
    private String currency;
    private BigDecimal vatRate;
    private BigDecimal netAmount;
    private BigDecimal vatAmount;
    private BigDecimal grossAmount;
    private LocalDate invoiceDate;
    /** 贷项原因 / 说明 */
    private String reason;
    private String note;
    /** 明细快照（JSON） */
    @JsonIgnore
    private String linesJson;
    @JsonIgnore
    private String pdfFile;
    private VatUploadStatus uploadStatus;
    /** 贷项发票上传需要的亚马逊交易号 */
    private String transactionId;
    private String feedId;
    private String uploadMsg;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime uploadTime;
    @JsonIgnore
    private LocalDateTime nextTime;
    @JsonIgnore
    private Integer pollCount;
    private Long createBy;

    @TableField(exist = false)
    private String storeName;
    @TableField(exist = false)
    private EcomPlatform platform;
    /** 已开贷项的金额（发票） */
    @TableField(exist = false)
    private BigDecimal creditedAmount;
    @TableField(exist = false)
    private String originNo;
    @TableField(exist = false)
    private List<VatViews.Line> lines;
}
