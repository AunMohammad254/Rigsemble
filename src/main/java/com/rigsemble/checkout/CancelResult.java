package com.rigsemble.checkout;

/** What happened to the stock of a cancelled order. */
public enum CancelResult {
    RESTOCKED,
    /** The order doesn't say exactly which parts it used, as in version 1, so the owner corrects the stock. */
    RESTOCK_BY_HAND
}
