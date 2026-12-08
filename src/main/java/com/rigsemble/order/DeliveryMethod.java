package com.rigsemble.order;

import java.util.List;
import java.util.Optional;

/**
 * A way for an order to reach the customer. Each subclass knows its own fee and what it needs from the customer, so
 * checkout never has to ask which kind of delivery it is.
 */
public abstract class DeliveryMethod {

    public static final DeliveryMethod STANDARD = new StandardDelivery();
    public static final DeliveryMethod EXPRESS = new ExpressDelivery();
    public static final DeliveryMethod PICKUP = new StorePickup();

    private static final List<DeliveryMethod> ALL = List.of(STANDARD, EXPRESS, PICKUP);

    private final String code;
    private final String label;
    private final String note;

    DeliveryMethod(String code, String label, String note) {
        this.code = code;
        this.label = label;
        this.note = note;
    }

    /** Every method, in the order customers see them. */
    public static List<DeliveryMethod> all() {
        return ALL;
    }

    /** The method saved under this code. */
    public static DeliveryMethod fromCode(String code) {
        return ALL.stream().filter(method -> method.code.equals(code)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown delivery method"));
    }

    /** The name it is saved under. Never change one, or saved orders can't be read. */
    public final String code() {
        return code;
    }

    public final String label() {
        return label;
    }

    public final String note() {
        return note;
    }

    /** Free unless a method says otherwise. */
    public long feePkr() {
        return 0;
    }

    public boolean needsAddress() {
        return true;
    }

    /** Why this method can't deliver to the city, or empty if it can. */
    public Optional<String> cityProblem(String city) {
        return Optional.empty();
    }

    /** What to call a step of an order that uses this method. */
    public String statusLabel(OrderStatus status) {
        return status.label();
    }

    @Override
    public final String toString() {
        return code;
    }
}
