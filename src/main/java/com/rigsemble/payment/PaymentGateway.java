package com.rigsemble.payment;

/**
 * Takes a payment. Blocking, so never call it on the JavaFX thread.
 *
 * <p><b>The order number is an idempotency key.</b> If the gateway approved a payment but the app then failed
 * to save the result, the app retries with the same order number. A repeated call for an order that was already
 * charged must return {@link PaymentResult#APPROVED} without charging again.
 */
public interface PaymentGateway {

    /**
     * @param orderNumber the idempotency key, for example RS-000001
     * @param amountPkr   whole PKR, taken from the stored order
     */
    PaymentResult pay(String orderNumber, long amountPkr);
}
