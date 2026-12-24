package com.lemon.erp.modules.ecom.vat.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.lemon.erp.common.base.BaseEntity;
import com.lemon.erp.common.enums.EnableStatus;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 卖家 VAT 信息：按站点维护税号、开票名称地址与发票号规则；不同店铺主体不同时可单独为店铺维护。
 * 发票号 = 前缀 + 6 位流水，流水在开票事务中加行锁递增，保证连续不断号
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_vat_profile")
public class EcomVatProfile extends BaseEntity {

    /** 站点（业务字典 ecom_marketplace） */
    @NotBlank(message = "{ecom.valid.selectMarketplace}")
    @Size(max = 16)
    private String marketplace;

    /** 只用于该店铺，为空适用于站点的全部店铺 */
    private Long storeId;

    @NotBlank(message = "{ecom.valid.vat.legalNameRequired}")
    @Size(max = 128)
    private String legalName;

    @NotBlank(message = "{ecom.valid.vat.vatNoRequired}")
    @Pattern(regexp = "^[A-Za-z0-9]{4,20}$", message = "{ecom.valid.vat.vatNoInvalid}")
    private String vatNo;

    @NotBlank(message = "{ecom.valid.vat.addressRequired}")
    @Size(max = 255)
    private String address;

    /** 发票号只能用亚马逊接受的字符 */
    @NotBlank(message = "{ecom.valid.vat.prefixRequired}")
    @Pattern(regexp = "^[A-Za-z0-9/_-]{1,16}$", message = "{ecom.valid.vat.prefixInvalid}")
    private String invoicePrefix;

    @NotBlank(message = "{ecom.valid.vat.prefixRequired}")
    @Pattern(regexp = "^[A-Za-z0-9/_-]{1,16}$", message = "{ecom.valid.vat.prefixInvalid}")
    private String creditPrefix;

    /** 最近使用的发票流水号，新建时可填写起始值，之后只能往大改 */
    @Min(value = 0, message = "{ecom.valid.countCannotNegative}")
    private Integer invoiceSeq;

    @Min(value = 0, message = "{ecom.valid.countCannotNegative}")
    private Integer creditSeq;

    /** 发票底部的说明 */
    @Size(max = 500)
    private String note;

    private EnableStatus status;

    @TableField(exist = false)
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String storeName;
}
