package com.lemon.erp.modules.ecom.fba.service;

import com.lemon.erp.modules.ecom.fba.connector.AmzSettlementFile;
import com.lemon.erp.modules.ecom.model.EcomPlatform;
import com.lemon.erp.modules.ecom.model.SettlementItemType;
import com.lemon.erp.modules.ecom.service.EcomFeeMappingService;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 结算报告 V2 明细的类型识别，按「费用映射」从具体到一般依次匹配：
 * <ol>
 *   <li>transaction-type/amount-type/amount-description、transaction-type/amount-description、amount-type/amount-description（需要细分时维护这样的映射）</li>
 *   <li>amount-description（如 Commission），再是 amount-type（如 Promotion、FBA Inventory Reimbursement）</li>
 *   <li>transaction-type（如 CouponRedemptionFee）；订单、退款类交易不用它判断，避免把没有识别的费用当成收入</li>
 * </ol>
 * 按 2、3 识别时：Principal、Shipping 等同名描述只有 amount-type 为 ItemPrice 时才是订单收入（促销、多渠道配送费中也有 Shipping），
 * 退款类交易中的订单收入记为退款。都没有匹配时为其他费用（OTHER），原始类型名保存为可以直接用来新增映射的写法
 */
final class AmzSettlementTypes {

    private static final int RAW_MAX = 128;
    private static final String ITEM_PRICE = "ItemPrice";
    private static final String GENERAL = "other-transaction";

    private AmzSettlementTypes() {
    }

    /** @param rawType 匹配到的（没有匹配时为建议用来新增映射的）原始类型名 */
    record Result(SettlementItemType type, String rawType, boolean known) {
    }

    static Result classify(EcomFeeMappingService.Resolver resolver, AmzSettlementFile.Line l) {
        String tx = l.transactionType();
        String type = l.amountType();
        String desc = l.description();
        for (String key : specificKeys(tx, type, desc)) {
            SettlementItemType t = resolver.resolve(EcomPlatform.AMAZON, key);
            if (t != null) {
                return new Result(t, key, true);
            }
        }
        List<String> keys = new ArrayList<>();
        keys.add(desc);
        keys.add(type);
        if (!orderTransaction(tx)) {
            keys.add(tx);
        }
        for (String key : keys) {
            SettlementItemType t = usable(key) ? resolver.resolve(EcomPlatform.AMAZON, key) : null;
            if (t == null || t == SettlementItemType.ORDER && !ITEM_PRICE.equalsIgnoreCase(type)) {
                continue;
            }
            return new Result(t == SettlementItemType.ORDER && refund(tx) ? SettlementItemType.REFUND : t, key, true);
        }
        String raw = desc == null ? type == null ? tx : type
                : type == null || GENERAL.equalsIgnoreCase(type) || !usable(type + "/" + desc) ? desc : type + "/" + desc;
        return new Result(SettlementItemType.OTHER, raw == null || raw.length() <= RAW_MAX ? raw : raw.substring(0, RAW_MAX), false);
    }

    private static List<String> specificKeys(String tx, String type, String desc) {
        List<String> keys = new ArrayList<>();
        if (desc != null) {
            if (tx != null && type != null) {
                keys.add(tx + "/" + type + "/" + desc);
            }
            if (tx != null) {
                keys.add(tx + "/" + desc);
            }
            if (type != null) {
                keys.add(type + "/" + desc);
            }
        }
        keys.removeIf(k -> !usable(k));
        return keys;
    }

    private static boolean usable(String key) {
        return key != null && !key.isBlank() && key.length() <= RAW_MAX;
    }

    private static boolean refund(String tx) {
        String s = tx == null ? "" : tx.toLowerCase(Locale.ROOT);
        return s.contains("refund") || s.contains("chargeback") || s.contains("guarantee");
    }

    private static boolean orderTransaction(String tx) {
        return tx != null && (refund(tx) || tx.toLowerCase(Locale.ROOT).contains("order"));
    }
}
