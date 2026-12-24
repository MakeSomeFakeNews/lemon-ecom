package com.lemon.erp.modules.ecom.fba.inbound.model;

/**
 * 备货要求对负责方的限制（接口 OwnerConstraint），没有限制时卖家、亚马逊都可以
 */
public enum FbaOwnerConstraint {
    AMAZON_ONLY(FbaOwner.AMAZON),
    NONE_ONLY(FbaOwner.NONE),
    SELLER_ONLY(FbaOwner.SELLER);

    private final FbaOwner owner;

    FbaOwnerConstraint(FbaOwner owner) {
        this.owner = owner;
    }

    public FbaOwner owner() {
        return owner;
    }

    /** 接口取值转枚举，为空或未知的返回 null */
    public static FbaOwnerConstraint of(String value) {
        for (FbaOwnerConstraint c : values()) {
            if (c.name().equals(value)) {
                return c;
            }
        }
        return null;
    }
}
