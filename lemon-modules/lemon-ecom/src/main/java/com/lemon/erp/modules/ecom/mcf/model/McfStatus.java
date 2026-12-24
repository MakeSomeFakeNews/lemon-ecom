package com.lemon.erp.modules.ecom.mcf.model;

import java.util.EnumSet;
import java.util.Set;

/**
 * 多渠道配送单状态（字典 ecom_mcf_status）
 */
public enum McfStatus {
    /** 提交中：已登记、还不确定亚马逊是否收到（超时、网络中断时停在这里，由同步确认） */
    SUBMITTING,
    /** 已提交：亚马逊已接收，等待发货 */
    SUBMITTED,
    /** 亚马逊已发货，本地包裹还没有发货成功 */
    OUTBOUND,
    /** 已发货：包裹已出库并回传平台 */
    SHIPPED,
    /** 需人工处理：亚马逊只配送了一部分 */
    EXCEPTION,
    /** 已取消 */
    CANCELLED,
    /** 失败：亚马逊拒绝或无法配送 */
    FAILED;

    /** 定时同步的状态 */
    public static final Set<McfStatus> SYNCING = EnumSet.of(SUBMITTING, SUBMITTED, OUTBOUND);
    /** 占用包裹的状态：不能再打单、取消、拆分或重复提交 */
    public static final Set<McfStatus> ACTIVE = EnumSet.of(SUBMITTING, SUBMITTED, OUTBOUND, EXCEPTION, SHIPPED);
}
