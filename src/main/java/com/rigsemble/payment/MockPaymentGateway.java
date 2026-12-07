package com.rigsemble.payment;

import java.time.Duration;
import java.util.Objects;
import java.util.HashMap;
import java.util.Map;

/**
 * A test gateway: no money moves. It answers with the result the tester chose, after a short delay, and keeps
 * that result until it is changed. It remembers the amount of every approval: the same order number and amount
 * is approved again without a new charge, and the same number with another amount throws. Thread-safe.
 */
public final class MockPaymentGateway implements PaymentGateway {

    private final Duration delay;
    /** Order number to the amount charged. All access holds {@code lock}, which is never held during the delay. */
    private final Map<String, Long> approved = new HashMap<>();
    private final Object lock = new Object();
    private volatile PaymentResult nextResult = PaymentResult.APPROVED;

    public MockPaymentGateway(Duration delay) {
        Objects.requireNonNull(delay, "delay");
        if (delay.isNegative()) {
            throw new IllegalArgumentException("The delay can't be negative");
        }
        this.delay = delay;
    }

    /** The answer for new order numbers from now on. */
    public void setNextResult(PaymentResult result) {
        this.nextResult = Objects.requireNonNull(result, "result");
    }

    @Override
    public PaymentResult pay(String orderNumber, long amountPkr) {
        Objects.requireNonNull(orderNumber, "orderNumber");
        if (!delay.isZero()) {
            try {
                Thread.sleep(delay);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return PaymentResult.UNAVAILABLE;
            }
        }
        synchronized (lock) {
            Long charged = approved.get(orderNumber);
            if (charged != null) {
                if (charged == amountPkr) {
                    return PaymentResult.APPROVED;
                }
                throw new IllegalStateException("Order " + orderNumber + " was already charged a different amount");
            }
            PaymentResult result = nextResult;
            if (result == PaymentResult.APPROVED) {
                approved.put(orderNumber, amountPkr);
            }
            return result;
        }
    }
}
