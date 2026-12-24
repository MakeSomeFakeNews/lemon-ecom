package com.lemon.erp.modules.ecom.wb.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Wildberries 供货单、结算报告拉取的返回与请求
 */
public final class WbViews {

    private WbViews() {
    }

    /**
     * 供货单
     *
     * @param done         已交付
     * @param cargoType    货物尺寸类型：1 小件、2 超大件、3 大件，没有订单时为 null
     * @param crossBorder  跨境供货单
     * @param rejectReason 仓库拒收原因，没有为 null
     */
    public record Supply(String id, String name, boolean done, Integer cargoType, boolean crossBorder,
                         @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdTime,
                         @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime closedTime,
                         @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime scanTime, String rejectReason) {
    }

    /**
     * 供货单中的一个装配任务
     *
     * @param orderNo 本地订单的平台订单号，本地没有这张订单时为 null
     * @param problem 标识码问题（缺少、校验没有通过），没有为 null
     */
    public record SupplyOrder(Long taskId, Long orderId, String orderNo, String sellerSku, String title, String problem) {
    }

    /** 交付供货单 */
    public record DeliverRequest(@NotNull(message = "{ecom.valid.selectStore}") Long storeId,
                                 @NotBlank(message = "{ecom.valid.wb.supplyRequired}") @Pattern(regexp = "[A-Za-z0-9-]{1,64}",
                                         message = "{ecom.valid.wb.supplyRequired}") String supplyId) {
    }

    /**
     * 拉取结算报告的结果
     *
     * @param processed  本次导入的报告数
     * @param failed     失败的报告数
     * @param remaining  还没有导入的报告数（平台每分钟只能取一份，手工拉取时分批）
     * @param firstError 第一个失败原因，没有为 null
     * @param notes      需要核对的问题（合计不一致、费用没有识别）
     */
    public record PullResult(int processed, int failed, int remaining, String firstError, List<String> notes) {
    }
}
