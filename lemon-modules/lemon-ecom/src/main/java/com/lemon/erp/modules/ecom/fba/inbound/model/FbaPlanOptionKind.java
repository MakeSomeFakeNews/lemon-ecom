package com.lemon.erp.modules.ecom.fba.inbound.model;

/**
 * 从亚马逊取回并保存的方案快照种类
 */
public enum FbaPlanOptionKind {
    /** 商品备货要求 */
    PREP,
    /** 装箱方案 */
    PACKING,
    /** 分仓方案 */
    PLACEMENT,
    /** 运输方案 */
    TRANSPORT,
    /** 送仓时间窗（按货件各一份） */
    WINDOW
}
