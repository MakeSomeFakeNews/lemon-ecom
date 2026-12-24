package com.lemon.erp.modules.ecom.aplus.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

import java.util.List;

/**
 * A+ 页面的请求
 */
public final class AplusRequests {

    private AplusRequests() {
    }

    /**
     * 保存（本地）
     *
     * @param storeId  新建时必填，修改时忽略
     * @param document 亚马逊的 contentDocument（contentType、contentModuleList 等，name、locale 以本请求的为准）
     */
    public record Save(Long storeId, @NotBlank(message = "{ecom.valid.aplus.nameRequired}") @Size(max = 100, message = "{ecom.valid.aplus.nameTooLong}") String name,
                       @NotBlank(message = "{ecom.valid.aplus.localeInvalid}")
                       @Pattern(regexp = "^[a-z]{2,}-[A-Z0-9]{2,}$", message = "{ecom.valid.aplus.localeInvalid}") String locale,
                       @NotNull(message = "{ecom.valid.aplus.documentRequired}") JsonNode document,
                       @Size(max = 500, message = "{ecom.valid.aplus.asinTooMany}")
                       List<@Pattern(regexp = "^[A-Z0-9]{10}$", message = "{ecom.valid.aplus.asinInvalid}") String> asins,
                       @Size(max = 255, message = "{ecom.valid.remarkCannotExceedCharacters}") String remark) {
    }
}
