package com.lemon.erp.modules.ecom.owh.connector;

import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.modules.ecom.owh.model.OwhFeeType;

import java.util.Locale;

/**
 * 各服务商返回值归一的公共规则
 */
public final class OwhMaps {

    /** 分页拉取的最大页数（防止服务商返回异常时无限循环） */
    public static final int MAX_PAGES = 200;
    public static final int PAGE_SIZE = 100;
    /** 库存快照的最大页数：快照会删除服务商已没有的 SKU，必须读到最后一页 */
    public static final int INVENTORY_MAX_PAGES = 2000;

    private OwhMaps() {
    }

    /** 创建回执可以只含服务商单号，但显式返回的参考号和仓码必须与请求一致。 */
    static void verifyReceipt(OwhData.OutboundDraft draft, String refNo, String code) {
        if (refNo != null && !refNo.equals(draft.refNo()) || code != null && !code.equals(draft.warehouseCode())) {
            throw new BizException("ecom.error.owh.transferOriginMismatch", draft.refNo());
        }
    }

    /** 一个参考号只能命中一张有效的服务商单。 */
    static String uniqueOrder(String refNo, String previous, String orderNo) {
        if (previous != null && !previous.equals(orderNo)) {
            throw new BizException("ecom.error.owh.transferOriginMismatch", refNo);
        }
        return orderNo;
    }

    /** 按费用名称 / 代码识别费用类型：仓租、运费、操作、入库，其余为其他 */
    public static OwhFeeType feeType(String raw) {
        if (raw == null) {
            return OwhFeeType.OTHER;
        }
        String s = raw.toLowerCase(Locale.ROOT);
        if (s.contains("仓租") || s.contains("仓储") || s.contains("storage") || s.contains("rent")) { // i18n-ignore 服务商返回的中文状态 / 费用名称关键字
            return OwhFeeType.STORAGE;
        }
        if (s.contains("运费") || s.contains("尾程") || s.contains("freight") || s.contains("shipping") || s.contains("delivery") || s.contains("postage")) { // i18n-ignore 服务商返回的中文状态 / 费用名称关键字
            return OwhFeeType.FREIGHT;
        }
        if (s.contains("入库") || s.contains("上架") || s.contains("卸") || s.contains("inbound") || s.contains("receiving") || s.contains("putaway")) { // i18n-ignore 服务商返回的中文状态 / 费用名称关键字
            return OwhFeeType.INBOUND;
        }
        if (s.contains("操作") || s.contains("出库") || s.contains("拣") || s.contains("打包") || s.contains("handling") || s.contains("operat") // i18n-ignore 服务商返回的中文状态 / 费用名称关键字
                || s.contains("pick") || s.contains("outbound") || s.contains("fulfil")) {
            return OwhFeeType.OPERATION;
        }
        return OwhFeeType.OTHER;
    }

    /** 名：姓名按最后一个空格拆分，没有空格时整体作为名 */
    public static String firstName(String name) {
        String n = name == null ? "" : name.trim();
        int i = n.lastIndexOf(' ');
        return i > 0 ? n.substring(0, i) : n;
    }

    /** 姓 */
    public static String lastName(String name) {
        String n = name == null ? "" : name.trim();
        int i = n.lastIndexOf(' ');
        return i > 0 ? n.substring(i + 1) : "";
    }

    /** 地址按长度拆成两行：第一行不超过 max（尽量在空格处断开），其余全部放第二行，没有时为 null */
    public static String[] split(String address, int max) {
        String a = address == null ? "" : address.trim();
        if (a.length() <= max) {
            return new String[]{a.isEmpty() ? null : a, null};
        }
        int i = a.lastIndexOf(' ', max);
        int cut = i > max / 2 ? i : max;
        return new String[]{a.substring(0, cut).trim(), a.substring(cut).trim()};
    }

    /** 原始状态 + 原因，不超过表字段长度 */
    public static String raw(String status, String reason) {
        String s = reason == null ? status : status + " " + reason;
        return s.length() <= 64 ? s : s.substring(0, 64);
    }
}
