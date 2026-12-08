package com.rigsemble.order;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/** Where an order is. Each status knows which step may follow it, so an order can't skip one. */
public enum OrderStatus {
    AWAITING_PAYMENT("Awaiting payment", false),
    PAID("Paid", true),
    PAYMENT_FAILED("Payment failed", false),
    PACKED("Packed", true),
    SENT("Sent", true),
    DELIVERED("Delivered", true),
    CANCELLED("Cancelled", false);

    private final String label;
    private final boolean paid;

    OrderStatus(String label, boolean paid) {
        this.label = label;
        this.paid = paid;
    }

    public String label() {
        return label;
    }

    /** Whether the customer has paid and the order still stands. */
    public boolean isPaid() {
        return paid;
    }

    /** Whether the customer may still change or pay for the order. */
    public boolean isOpen() {
        return this == AWAITING_PAYMENT || this == PAYMENT_FAILED;
    }

    /** The owner's next step, or empty if there is none. */
    public Optional<OrderStatus> next() {
        return Optional.ofNullable(switch (this) {
            case PAID -> PACKED;
            case PACKED -> SENT;
            case SENT -> DELIVERED;
            case AWAITING_PAYMENT, PAYMENT_FAILED, DELIVERED, CANCELLED -> null;
        });
    }

    /** The steps of a paid order, in order. */
    public static List<OrderStatus> steps() {
        return Stream.iterate(Optional.of(PAID), Optional::isPresent, step -> step.get().next()).map(Optional::get).toList();
    }

    /** Only until the parcel leaves the shop. */
    public boolean canCancel() {
        return this == PAID || this == PACKED;
    }
}
