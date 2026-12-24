package com.lemon.erp.modules.ecom.fba.inbound.model;

/**
 * 备货方式（字典 ecom_fba_prep_type，取值与接口 PrepType 一致）
 */
public enum FbaPrepType {
    ITEM_NO_PREP,
    ITEM_LABELING,
    ITEM_POLYBAGGING,
    ITEM_BUBBLEWRAP,
    ITEM_TAPING,
    ITEM_BLACK_SHRINKWRAP,
    ITEM_BOXING,
    ITEM_HANG_GARMENT,
    ITEM_RMOVHANG,
    ITEM_CAP_SEALING,
    ITEM_DEBUNDLE,
    ITEM_SETCREAT,
    ITEM_SETSTK,
    ITEM_SUFFOSTK,
    ITEM_SIOC,
    ITEM_BLANKSTK
}
