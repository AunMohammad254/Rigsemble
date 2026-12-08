package com.rigsemble.checkout;

import com.rigsemble.notify.EmailSendException;
import com.rigsemble.notify.EmailSender;
import com.rigsemble.order.Cart;
import com.rigsemble.order.CheckoutDetails;
import com.rigsemble.order.CheckoutValidator;
import com.rigsemble.order.EmailStatus;
import com.rigsemble.order.Order;
import com.rigsemble.order.OrderLine;
import com.rigsemble.order.OrderStatus;
import com.rigsemble.payment.PaymentGateway;
import com.rigsemble.payment.PaymentResult;
import com.rigsemble.storage.OrderRepository;

import java.io.IOException;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.OptionalLong;

/**
 * Takes an order from checkout through payment to the confirmation email. Blocking, so never call it on the
 * JavaFX thread.
 *
 * <p>Within one running app, an order is charged once and is marked paid only when the gateway approved the
 * amount stored on it. That relies on the gateway following the {@link PaymentGateway} contract (the order number
 * and amount act as an idempotency key). Email is sent once per order, except that an email whose SENT status
 * could not be saved may be sent again later.
 */
public final class OrderService {

    private static final System.Logger LOG = System.getLogger(OrderService.class.getName());

    /** Guards submit and pay. Held while the gateway answers, never while an email is sent. */
    private final Object payLock = new Object();
    /** Guards sendEmail. Separate, so a slow mail server can't block a payment. */
    private final Object emailLock = new Object();

    private final OrderRepository orders;
    private final PaymentGateway gateway;
    private final EmailSender sender;

    public OrderService(OrderRepository orders, PaymentGateway gateway, EmailSender sender) {
        this.orders = Objects.requireNonNull(orders, "orders");
        this.gateway = Objects.requireNonNull(gateway, "gateway");
        this.sender = Objects.requireNonNull(sender, "sender");
    }

    /**
     * Saves the cart and details as an order awaiting payment: updates the existing order, or creates one.
     *
     * @throws IllegalArgumentException if the cart is empty or the details are not valid (nothing is stored)
     * @throws IllegalStateException    if the existing order is already paid
     * @throws NoSuchElementException   if the existing id is unknown
     */
    public Order submit(OptionalLong existingId, Cart cart, CheckoutDetails details) {
        Objects.requireNonNull(existingId, "existingId");
        Objects.requireNonNull(cart, "cart");
        Objects.requireNonNull(details, "details");
        List<OrderLine> lines = cart.lines().stream().map(OrderLine::from).toList();
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("The cart is empty");
        }
        if (!CheckoutValidator.validate(details).isEmpty()) {
            throw new IllegalArgumentException("The checkout details are not valid");
        }
        synchronized (payLock) {
            if (existingId.isEmpty()) {
                return orders.create(details, lines);
            }
            Order existing = require(existingId.getAsLong());
            if (existing.status() == OrderStatus.PAID) {
                throw new IllegalStateException("Order " + existing.number() + " is already paid");
            }
            Order updated = existing.updated(details, lines);
            orders.save(updated);
            return updated;
        }
    }

    /**
     * Charges the stored order. A paid order is returned as is, without calling the gateway. A decline saves
     * PAYMENT_FAILED. No answer (UNAVAILABLE, null or an exception from the gateway) leaves the order awaiting
     * payment. If the gateway approves but saving fails, the StorageException reaches the caller; a retry is
     * safe because the gateway treats the order number together with the amount as an idempotency key.
     *
     * @throws NoSuchElementException if the id is unknown
     */
    public Order pay(long orderId) {
        synchronized (payLock) {
            Order order = require(orderId);
            if (order.status() == OrderStatus.PAID) {
                return order;
            }
            PaymentResult result;
            try {
                result = gateway.pay(order.number(), order.totalPkr());
            } catch (RuntimeException e) {
                LOG.log(System.Logger.Level.WARNING, "Payment gateway failed for order {0}: {1}",
                        order.number(), e.getClass().getName());
                result = null;
            }
            OrderStatus next = switch (result == null ? PaymentResult.UNAVAILABLE : result) {
                case APPROVED -> OrderStatus.PAID;
                case DECLINED -> OrderStatus.PAYMENT_FAILED;
                case UNAVAILABLE -> OrderStatus.AWAITING_PAYMENT;
            };
            if (next == order.status()) {
                return order;
            }
            Order saved = order.withStatus(next);
            orders.save(saved);
            return saved;
        }
    }

    /**
     * Sends the confirmation email of a paid order. Returns the order unchanged if it was already sent or saved
     * to the outbox. If sending fails, FAILED is saved and returned, so the customer can resend.
     *
     * @throws IllegalStateException  if the order is not paid
     * @throws NoSuchElementException if the id is unknown
     */
    public Order sendEmail(long orderId) {
        synchronized (emailLock) {
            Order order = require(orderId);
            if (order.status() != OrderStatus.PAID) {
                throw new IllegalStateException("Order " + order.number() + " is not paid");
            }
            if (order.emailStatus() == EmailStatus.SENT || order.emailStatus() == EmailStatus.SAVED_TO_OUTBOX) {
                return order;
            }
            EmailStatus result;
            try {
                result = sender.send(order);
            } catch (EmailSendException e) {
                // Its text is written by the sender and holds no customer details, a password or a path.
                LOG.log(System.Logger.Level.WARNING, "Email sender failed for order {0}: {1}: {2}",
                        order.number(), e.getClass().getName(), e.getMessage());
                result = EmailStatus.FAILED;
            } catch (IOException | RuntimeException e) {
                LOG.log(System.Logger.Level.WARNING, "Email sender failed for order {0}: {1}",
                        order.number(), e.getClass().getName());
                result = EmailStatus.FAILED;
            }
            if (result != EmailStatus.SENT && result != EmailStatus.SAVED_TO_OUTBOX) {
                result = EmailStatus.FAILED;
            }
            Order saved = order.withEmailStatus(result);
            orders.save(saved);
            return saved;
        }
    }

    /**
     * Sends the email of every paid order that has none yet, for example after a restart. One order's failure
     * doesn't stop the rest. FAILED orders are tried again too, because the email settings are only read at startup and may have been fixed since.
     */
    public void sendWaitingEmails() {
        for (Order waiting : orders.awaitingEmail()) {
            try {
                sendEmail(waiting.id());
            } catch (RuntimeException e) {
                // This order stays as it is; the rest still go out.
                LOG.log(System.Logger.Level.WARNING, "Sending the waiting email failed for order {0}: {1}",
                        waiting.number(), e.getClass().getName());
            }
        }
    }

    private Order require(long id) {
        return orders.find(id).orElseThrow(() -> new NoSuchElementException("No order with id " + id));
    }
}
