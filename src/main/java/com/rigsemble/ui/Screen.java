package com.rigsemble.ui;

/** The full-window screens the {@link Navigator} can show. */
public enum Screen {
    BUILDER, FINAL_BUILD, CHECKOUT, PAYMENT, CONFIRMATION, FIND_ORDER, OWNER_SIGN_IN, OWNER_ORDERS(true), OWNER_PARTS(true);

    private final boolean ownerOnly;

    Screen() {
        this(false);
    }

    Screen(boolean ownerOnly) {
        this.ownerOnly = ownerOnly;
    }

    /** Whether only the signed-in owner may see it. */
    public boolean ownerOnly() {
        return ownerOnly;
    }
}
