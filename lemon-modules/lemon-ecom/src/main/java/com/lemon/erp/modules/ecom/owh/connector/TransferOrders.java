package com.lemon.erp.modules.ecom.owh.connector;

import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.modules.ecom.owh.model.OwhOutboundStatus;
import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Supplier;

/** 一次调拨参考号查询。相邻窗口或草稿、正式列表可能重复返回同一单，不能让后到的结果覆盖冲突。 */
final class TransferOrders {

    private final String provider;
    private final String refNo;
    private final String warehouseCode;
    private final Map<String, ListedOrder> listed = new LinkedHashMap<>();
    private final Set<String> otherReferences = new HashSet<>();

    private record ListedOrder(String code, OwhOutboundStatus status) {
    }

    TransferOrders(String provider, String refNo, String warehouseCode) {
        this.provider = provider;
        this.refNo = refNo;
        this.warehouseCode = warehouseCode;
    }

    /** 普通包裹和按单号同步沿用处理中兜底。核对调拨时未知状态不能作为关联或撤单依据。 */
    static OwhOutboundStatus unverifiedStatus(String provider, String lookupRefNo) {
        if (lookupRefNo != null) {
            throw new BizException("ecom.error.owh.findIncomplete", provider, lookupRefNo);
        }
        return OwhOutboundStatus.PUSHED;
    }

    /** 谷仓按时间取全量列表，其他参考号的单号也可能在本次直查、草稿或正式单里出现。 */
    void recordOtherReference(String no) {
        otherReferences.add(no);
    }

    /** 谷仓按参考号直接命中可能只返回单号，此时仍需查完列表并核实详情。 */
    void add(String no, String code, OwhOutboundStatus status) {
        if (!StringUtils.hasText(no) || status == OwhOutboundStatus.INTERCEPTING) {
            throw incomplete();
        }
        ListedOrder previous = listed.get(no);
        if (previous != null) {
            if (code != null && previous.code() != null && !code.equals(previous.code())) {
                throw new BizException("ecom.error.owh.transferOriginMismatch", refNo);
            }
            // 直查和正式列表可能在查详情前就已冲突。两次均返回本仓码，才保留同号单的出库信号。
            if (status != null) {
                checkStatus(no, previous.status(), status, warehouseCode.equals(code)
                        && warehouseCode.equals(previous.code()) && !otherReferences.contains(no));
            }
            code = code == null ? previous.code() : code;
            status = status == null ? previous.status() : status;
        }
        listed.put(no, new ListedOrder(code, status));
    }

    /** 递四方按号复核还可能带回其他单。只接受完整列表中已有且一致的同参考号记录。 */
    void checkCompanion(String no, String reference, String code, Supplier<OwhOutboundStatus> status) {
        ListedOrder order = listed.get(no);
        if (order == null && !refNo.equals(reference)) {
            return;
        }
        if (order == null || !refNo.equals(reference) || code != null && !code.equals(expectedCode(order))) {
            throw new BizException("ecom.error.owh.transferOriginMismatch", refNo);
        }
        // 核对历史单时同页也可能返回本次有效单，已核实的出库信号同样要使迟到的撤单失效。
        checkStatus(no, order.status(), status.get(), warehouseCode.equals(code) && warehouseCode.equals(order.code()));
    }

    /** 换仓重提仍使用调拨号。历史作废单以列表中的原仓码复核，缺少仓码时不能推断为其他仓。 */
    private String expectedCode(ListedOrder order) {
        return order.status() == OwhOutboundStatus.CANCELLED && order.code() != null ? order.code() : warehouseCode;
    }

    OwhData.TransferOrder verify(BiFunction<String, String, OwhData.OutboundState> query) {
        if (!Collections.disjoint(listed.keySet(), otherReferences)) {
            throw new BizException("ecom.error.owh.transferOriginMismatch", refNo);
        }
        String active = null;
        for (var entry : listed.entrySet()) {
            String no = entry.getKey();
            ListedOrder order = entry.getValue();
            if (order.status() == OwhOutboundStatus.CANCELLED) {
                String code = expectedCode(order);
                checkStatus(no, order.status(), query.apply(no, code).status(), warehouseCode.equals(code));
            } else {
                if (order.code() != null && !order.code().equals(warehouseCode)) {
                    throw new BizException("ecom.error.owh.transferOriginMismatch", refNo);
                }
                active = OwhMaps.uniqueOrder(refNo, active, no);
            }
        }
        if (active == null) {
            return null;
        }
        // 最后再核实有效单，避免用查询历史单之前的旧状态撤单。
        OwhData.OutboundState state = query.apply(active, warehouseCode);
        checkStatus(active, listed.get(active).status(), state.status(), true);
        if (state.status() != OwhOutboundStatus.PUSHED && state.status() != OwhOutboundStatus.OUTBOUND) {
            throw incomplete();
        }
        return new OwhData.TransferOrder(active, state);
    }

    /** 只登记已核实本仓、单号和参考号的出库信号。异仓历史单或缺少身份的冲突仍按查单不完整处理。 */
    private void checkStatus(String no, OwhOutboundStatus first, OwhOutboundStatus next, boolean verified) {
        if (first == null || first == next) {
            return;
        }
        if (verified && (first == OwhOutboundStatus.OUTBOUND || next == OwhOutboundStatus.OUTBOUND)) {
            throw new TransferShipmentConflict(provider, refNo, no);
        }
        throw incomplete();
    }

    private BizException incomplete() {
        return new BizException("ecom.error.owh.findIncomplete", provider, refNo);
    }
}
