package com.lemon.erp.modules.ecom.transparency.dto;

import com.lemon.erp.common.enums.EnableStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 透明计划的请求与返回
 */
public final class TransparencyRequests {

    private TransparencyRequests() {
    }

    /** 登记 / 修改 SKU；修改时不能换在线商品 */
    public record SkuSave(@NotNull(message = "{ecom.valid.transparency.listingRequired}") Long listingId,
                          @Pattern(regexp = "^$|^\\d{8,14}$", message = "{ecom.valid.transparency.gtinInvalid}") String gtin,
                          @Min(value = 0, message = "{ecom.valid.countCannotNegative}") Integer warnQty, EnableStatus status,
                          @Size(max = 255, message = "{ecom.valid.remarkCannotExceedCharacters}") String remark) {
    }

    /** 导入透明码 */
    public record Import(@NotNull Long skuId, @Size(max = 128) String fileName,
                         @NotEmpty(message = "{ecom.valid.transparency.codesRequired}")
                         @Size(max = 20000, message = "{ecom.valid.transparency.tooManyCodes}") List<String> codes) {
    }

    /**
     * 导入结果
     *
     * @param duplicated 已存在或文件中重复的数量（跳过）
     * @param invalid    格式不正确、GTIN 不一致的数量（跳过）
     * @param samples    不正确的示例
     */
    public record ImportResult(int imported, int duplicated, int invalid, List<String> samples) {
    }

    /** 分配并打印 */
    public record Allocate(@NotNull Long skuId,
                           @NotNull(message = "{ecom.valid.transparency.qtyRequired}") @Min(value = 1, message = "{ecom.valid.transparency.qtyRequired}")
                           @Max(value = 2000, message = "{ecom.valid.transparency.qtyMax}") Integer qty,
                           @Size(max = 255, message = "{ecom.valid.remarkCannotExceedCharacters}") String remark) {
    }

    /** 作废 */
    public record VoidCodes(@NotEmpty(message = "{ecom.valid.transparency.codesRequired}") @Size(max = 500) List<String> codes) {
    }

    /** 一批标签：SKU 信息与透明码 */
    public record Labels(Long batchId, String sellerSku, String asin, String title, Integer printCount, List<String> codes) {
    }
}
