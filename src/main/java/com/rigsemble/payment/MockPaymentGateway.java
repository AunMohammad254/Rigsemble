package com.rigsemble.payment;

import java.time.Duration;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A test gateway: no money moves. It answers with the result the tester chose, after a short delay, and keeps
 * that result until it is changed. Once it approves an order number it approves it again on every later call.
 * Thread-safe.
 */
public final class MockPaymentGateway implements PaymentGateway {

    private final Duration delay;
    private final Set<String> approved = ConcurrentHashMap.newKeySet();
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
        if (approved.contains(orderNumber)) {
            return PaymentResult.APPROVED;
        }
        PaymentResult result = nextResult;
        if (result == PaymentResult.APPROVED) {
            approved.add(orderNumber);
        }
        return result;
    }
}
