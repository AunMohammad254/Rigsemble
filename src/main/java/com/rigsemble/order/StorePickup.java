package com.rigsemble.order;

/** The customer collects the order from the shop, so no address is needed. */
final class StorePickup extends DeliveryMethod {

    StorePickup() {
        super("PICKUP", "Store pickup", "Hafeez Centre, Lahore");
    }

    @Override
    public boolean needsAddress() {
        return false;
    }
}
