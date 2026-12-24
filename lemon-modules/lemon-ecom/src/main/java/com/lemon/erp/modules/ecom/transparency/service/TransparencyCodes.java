package com.lemon.erp.modules.ecom.transparency.service;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 透明码的格式：
 * <ul>
 *   <li>亚马逊生成的码：AZ: 或 ZA: 加 26 位字母数字</li>
 *   <li>品牌自有序列号（SGTIN）：(01) + 14 位 GTIN + (21) + 7 到 20 位序列号，保存时去掉括号</li>
 * </ul>
 */
public final class TransparencyCodes {

    private static final Pattern AMAZON = Pattern.compile("^(?:AZ|ZA):[A-Z0-9]{26}$");
    private static final Pattern SGTIN = Pattern.compile("^(?:\\(01\\)|01)(\\d{14})(?:\\(21\\)|21)([A-Za-z0-9]{7,20})$");

    private TransparencyCodes() {
    }

    /** 规范化，格式不正确返回 null。亚马逊生成的码统一为大写，自有序列号保留原样 */
    public static String normalize(String raw) {
        if (raw == null) {
            return null;
        }
        String s = raw.trim();
        String upper = s.toUpperCase(Locale.ROOT);
        if (AMAZON.matcher(upper).matches()) {
            return upper;
        }
        Matcher m = SGTIN.matcher(s);
        return m.matches() ? "01" + m.group(1) + "21" + m.group(2) : null;
    }

    /** SGTIN 中的 GTIN 与登记的不一致（亚马逊生成的码不含 GTIN，无法核对） */
    public static boolean gtinMismatch(String code, String gtin) {
        if (gtin == null || gtin.isBlank() || !code.startsWith("01")) {
            return false;
        }
        String padded = "0".repeat(Math.max(0, 14 - gtin.length())) + gtin;
        return !code.substring(2, 16).equals(padded);
    }
}
