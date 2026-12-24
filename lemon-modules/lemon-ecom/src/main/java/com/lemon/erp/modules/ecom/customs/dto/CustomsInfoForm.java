package com.lemon.erp.modules.ecom.customs.dto;

import com.lemon.erp.modules.ecom.customs.model.CustomsBrandType;
import com.lemon.erp.modules.ecom.customs.model.ExportPreference;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 物料报关信息的保存与 Excel 导入（一行一个物料）。页面按 materialId、目的国编码用 dests；
 * 导入按 materialCode、目的国编码用 destText（国家:HS 编码:关税率，多个用分号分隔）
 */
@Data
public class CustomsInfoForm {

    private Long materialId;
    /** 物料编码（导入） */
    @Size(max = 64, message = "{ecom.valid.customs.textTooLong}")
    private String materialCode;

    @Size(max = 128, message = "{ecom.valid.customs.nameTooLong}")
    private String nameCn;
    @Size(max = 128, message = "{ecom.valid.customs.nameTooLong}")
    private String nameEn;
    /** 出口国 HS 编码，可带点号、空格（保存时去掉） */
    @Pattern(regexp = "^\\s*(?:(?:\\d[.\\s]*){10}|(?:\\d[.\\s]*){13})?$", message = "{ecom.valid.customs.hsCodeFormat}")
    private String hsCode;
    @Size(max = 1000, message = "{ecom.valid.customs.elementsTooLong}")
    private String declareElements;
    @Size(max = 128, message = "{ecom.valid.customs.nameTooLong}")
    private String texture;
    @Size(max = 128, message = "{ecom.valid.customs.nameTooLong}")
    private String purpose;
    private CustomsBrandType brandType;
    private ExportPreference exportPreference;
    @Pattern(regexp = "^\\s*([A-Za-z]{2,3})?\\s*$", message = "{ecom.valid.customs.countryFormat}")
    private String originCountry;

    @DecimalMin(value = "0", inclusive = false, message = "{ecom.valid.customs.pricePositive}")
    @Digits(integer = 14, fraction = 4, message = "{ecom.valid.priceDecimals}")
    private BigDecimal declarePrice;
    @Size(max = 8, message = "{ecom.valid.customs.textTooLong}")
    private String currency;
    @Size(max = 16, message = "{ecom.valid.customs.unitTooLong}")
    private String customsUnit;
    @DecimalMin(value = "0", inclusive = false, message = "{ecom.valid.customs.ratioPositive}")
    @Digits(integer = 12, fraction = 6, message = "{ecom.valid.customs.ratioPositive}")
    private BigDecimal unitRatio;

    @DecimalMin(value = "0", inclusive = false, message = "{ecom.valid.customs.weightPositive}")
    @Digits(integer = 14, fraction = 4, message = "{ecom.valid.customs.weightPositive}")
    private BigDecimal netWeight;
    @DecimalMin(value = "0", inclusive = false, message = "{ecom.valid.customs.weightPositive}")
    @Digits(integer = 14, fraction = 4, message = "{ecom.valid.customs.weightPositive}")
    private BigDecimal grossWeight;
    @Min(value = 0, message = "{ecom.valid.customs.flagRange}")
    @Max(value = 1, message = "{ecom.valid.customs.flagRange}")
    private Integer hasBattery;
    @Min(value = 0, message = "{ecom.valid.customs.flagRange}")
    @Max(value = 1, message = "{ecom.valid.customs.flagRange}")
    private Integer hasMagnet;

    @DecimalMin(value = "0", message = "{ecom.valid.customs.rateRange}")
    @DecimalMax(value = "100", message = "{ecom.valid.customs.rateRange}")
    @Digits(integer = 3, fraction = 2, message = "{ecom.valid.customs.rateRange}")
    private BigDecimal refundRate;
    @Size(max = 255, message = "{ecom.valid.remarkCannotExceedCharacters}")
    private String remark;

    @Size(max = 50, message = "{ecom.valid.customs.tooManyDests}")
    private List<@Valid @NotNull Dest> dests;
    /** 目的国编码的文本形式（导入）：US:8504409550:25;DE:85044090:3.7 */
    @Size(max = 2000, message = "{ecom.valid.customs.textTooLong}")
    private String destText;

    /** 目的国 HS 编码与关税率 */
    public record Dest(
            @NotBlank(message = "{ecom.valid.customs.countryRequired}")
            @Pattern(regexp = "^\\s*[A-Za-z]{2,8}\\s*$", message = "{ecom.valid.customs.countryFormat}") String country,
            @NotBlank(message = "{ecom.valid.customs.destHsRequired}")
            @Pattern(regexp = "^\\s*(?:\\d[.\\s]*){6,12}$", message = "{ecom.valid.customs.destHsFormat}") String hsCode,
            @DecimalMin(value = "0", message = "{ecom.valid.customs.dutyRange}")
            @DecimalMax(value = "1000", message = "{ecom.valid.customs.dutyRange}")
            @Digits(integer = 4, fraction = 2, message = "{ecom.valid.customs.dutyRange}") BigDecimal dutyRate) {
    }
}
