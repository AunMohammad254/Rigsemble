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

    /** Nothing is sent: the customer comes to the shop. */
    @Override
    public String statusLabel(OrderStatus status) {
        return switch (status) {
            case SENT -> "Ready to collect";
            case DELIVERED -> "Collected";
            default -> super.statusLabel(status);
        };
    }
}
