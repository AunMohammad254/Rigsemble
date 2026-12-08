package com.rigsemble.payment;

/**
 * Takes a payment. Blocking, so never call it on the JavaFX thread.
 *
 * <p><b>The order number is an idempotency key, together with the amount.</b> If the gateway approved a payment but
 * the app then failed to save the result, the app retries with the same order number.
 * <ul>
 * <li>Same order number and same amount, already charged: return {@link PaymentResult#APPROVED} without charging again.</li>
 * <li>Same order number already charged for a different amount: do not charge again and never return APPROVED;
 * throw an unchecked exception. The caller treats that as no answer.</li>
 * <li>A declined (or unanswered) order number may be tried again, including with a new amount.</li>
 * </ul>
 * Do not make a new key per attempt or per amount: that would allow a double charge.
 */
public interface PaymentGateway {

    /**
     * @param orderNumber the idempotency key, for example RS-000001
     * @param amountPkr   whole PKR, taken from the stored order
     */
    PaymentResult pay(String orderNumber, long amountPkr);
}
