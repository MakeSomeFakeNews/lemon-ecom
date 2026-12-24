package com.lemon.erp.modules.ecom.fba.inbound.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lemon.erp.common.base.BaseEntity;
import com.lemon.erp.common.enums.EnableStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * FBA 发货地址（可维护多个），字段长度按入库接口 AddressInput 的限制
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_fba_ship_from")
public class EcomFbaShipFrom extends BaseEntity {

    /** 地址名称（系统内区分用） */
    @NotBlank(message = "{ecom.valid.fbaIn.aliasRequired}")
    @Size(max = 64, message = "{ecom.valid.fbaIn.tooLong}")
    private String alias;
    /** 联系人 */
    @NotBlank(message = "{ecom.valid.fbaIn.contactRequired}")
    @Size(max = 50, message = "{ecom.valid.fbaIn.tooLong}")
    private String contactName;
    @Size(max = 50, message = "{ecom.valid.fbaIn.tooLong}")
    private String companyName;
    @NotBlank(message = "{ecom.valid.fbaIn.phoneRequired}")
    @Size(max = 20, message = "{ecom.valid.fbaIn.tooLong}")
    private String phone;
    @Size(max = 128, message = "{ecom.valid.fbaIn.tooLong}")
    private String email;
    /** 国家代码（两位大写） */
    @NotBlank(message = "{ecom.valid.fbaIn.countryRequired}")
    @Pattern(regexp = "^[A-Z]{2}$", message = "{ecom.valid.fbaIn.countryRequired}")
    private String countryCode;
    @Size(max = 64, message = "{ecom.valid.fbaIn.tooLong}")
    private String state;
    @NotBlank(message = "{ecom.valid.fbaIn.cityRequired}")
    @Size(max = 30, message = "{ecom.valid.fbaIn.tooLong}")
    private String city;
    @Size(max = 50, message = "{ecom.valid.fbaIn.tooLong}")
    private String district;
    @NotBlank(message = "{ecom.valid.fbaIn.addressRequired}")
    @Size(max = 180, message = "{ecom.valid.fbaIn.tooLong}")
    private String addressLine1;
    @Size(max = 60, message = "{ecom.valid.fbaIn.tooLong}")
    private String addressLine2;
    @NotBlank(message = "{ecom.valid.fbaIn.postcodeRequired}")
    @Size(max = 32, message = "{ecom.valid.fbaIn.tooLong}")
    private String postcode;
    /** 对应的发货仓：从该仓发货的计划默认使用这个地址 */
    private Long warehouseId;
    /** 默认地址 1是 */
    private Integer isDefault;
    private EnableStatus status;
}
