package com.lemon.erp.modules.ecom.notify.dto;

import com.lemon.erp.common.enums.EnableStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 亚马逊消息通知的请求
 */
public final class NotifyRequests {

    private NotifyRequests() {
    }

    /** 保存店铺的通知队列；访问密钥留空表示不修改 */
    public record ChannelSave(@NotNull(message = "{ecom.valid.selectStore}") Long storeId,
                              @NotBlank(message = "{ecom.valid.notify.arnRequired}") @Size(max = 255) String queueArn,
                              @Pattern(regexp = "^$|^[a-z0-9-]{1,32}$", message = "{ecom.valid.notify.regionInvalid}") String region,
                              @Pattern(regexp = "^$|^(?i)https?://.{1,240}$", message = "{ecom.valid.notify.endpointInvalid}") String endpointUrl,
                              @Size(max = 128) String accessKeyId, @Size(max = 128) String secretAccessKey, EnableStatus status,
                              @Size(max = 255, message = "{ecom.valid.remarkCannotExceedCharacters}") String remark) {

        /** 不输出密钥（操作日志、异常信息） */
        @Override
        public String toString() {
            return "ChannelSave[storeId=" + storeId + ", queueArn=" + queueArn + "]";
        }
    }
}
