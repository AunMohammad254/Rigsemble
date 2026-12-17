package com.rigsemble.checkout;

import com.rigsemble.catalog.Inventory;
import com.rigsemble.catalog.Part;
import com.rigsemble.notify.EmailSendException;
import com.rigsemble.notify.EmailSender;
import com.rigsemble.order.Cart;
import com.rigsemble.order.CheckoutDetails;
import com.rigsemble.order.CheckoutValidator;
import com.rigsemble.order.EmailStatus;
import com.rigsemble.order.Order;
import com.rigsemble.order.OrderLine;
import com.rigsemble.order.OrderStatus;
import com.rigsemble.order.OutOfStockException;
import com.rigsemble.order.PhoneNumber;
import com.rigsemble.payment.PaymentGateway;
import com.rigsemble.payment.PaymentResult;
import com.rigsemble.storage.InventoryRepository;
import com.rigsemble.storage.OrderRepository;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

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

    /** RS-000001, rs-1 or just 1. At most 18 digits, which always fit in a long. */
    private static final Pattern ORDER_NUMBER = Pattern.compile("(?:RS-?)?([0-9]{1,18})", Pattern.CASE_INSENSITIVE);

    /** Guards stock, submit, pay and the owner's steps. Held while the gateway answers, never while an email is sent. */
    private final Object payLock = new Object();
    /** One lock per order for sendEmail, so a mail server that is slow for one order blocks no payment or other email. */
    private final Map<Long, Object> emailLocks = new ConcurrentHashMap<>();

    private final OrderRepository orders;
    private final InventoryRepository inventory;
    private final PaymentGateway gateway;
    private final EmailSender sender;

    public OrderService(OrderRepository orders, PaymentGateway gateway, EmailSender sender) {
        this.orders = Objects.requireNonNull(orders, "orders");
        this.inventory = orders.inventory();
        this.gateway = Objects.requireNonNull(gateway, "gateway");
        this.sender = Objects.requireNonNull(sender, "sender");
    }

    /**
     * Saves the cart and details as an order awaiting payment: updates the existing order, or creates one.
     *
     * @throws IllegalArgumentException if the cart is empty or the details are not valid (nothing is stored)
     * @throws OutOfStockException      if there aren't enough parts for the whole cart (nothing is stored)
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
            requireStock(cart.partCounts());
            if (existingId.isEmpty()) {
                return orders.create(details, lines);
            }
            Order existing = require(existingId.getAsLong());
            if (!existing.status().isOpen()) {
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
     * <p>Stock is checked before the gateway is asked, and taken in the same step that marks the order as paid.
     *
     * @throws OutOfStockException    if a part sold out since the order was submitted (nothing is charged)
     * @throws NoSuchElementException if the id is unknown
     */
    public Order pay(long orderId) {
        synchronized (payLock) {
            Order order = require(orderId);
            if (!order.status().isOpen()) {
                return order;
            }
            requireStock(order.partCounts());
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
            return orders.update(orderId, (stored, stock) -> {
                if (next == OrderStatus.PAID) {
                    stored.partCounts().forEach((partId, count) -> stock.item(partId).take(count));
                }
                return stored.withStatus(next);
            });
        }
    }

    /**
     * The order with this number, if it was placed with this phone number. Empty without saying which was wrong, so
     * nobody can find out whose order a number is.
     */
    public Optional<Order> findForCustomer(String orderNumber, String phone) {
        Matcher number = ORDER_NUMBER.matcher(orderNumber.strip());
        Optional<PhoneNumber> typed = PhoneNumber.parse(phone);
        if (!number.matches() || typed.isEmpty()) {
            return Optional.empty();
        }
        return orders.find(Long.parseLong(number.group(1)))
                .filter(order -> PhoneNumber.parse(order.details().phone()).equals(typed));
    }

    // The owner's side

    /** Every order, newest first. */
    public List<Order> allOrders() {
        return orders.all();
    }

    /**
     * Moves a paid order to its next step.
     *
     * @param from the status the owner saw. If the order has moved on since, nothing happens, so a step can't be taken twice.
     * @throws IllegalStateException if the order has another status or no next step
     */
    public Order advance(long orderId, OrderStatus from) {
        synchronized (payLock) {
            return orders.update(orderId, (order, stock) -> {
                if (order.status() != from) {
                    throw new IllegalStateException("The order has moved on to " + order.status().label());
                }
                return order.advanced();
            });
        }
    }

    /** Cancels a paid order that hasn't left the shop, and puts its parts back on the shelf. */
    public CancelResult cancel(long orderId) {
        synchronized (payLock) {
            Set<String> known = inventory.load().items().stream().map(item -> item.part().id()).collect(Collectors.toSet());
            Order cancelled = orders.update(orderId, (order, stock) -> {
                Order result = order.cancelled();
                order.partCounts().forEach((partId, count) -> {
                    if (known.contains(partId)) {
                        stock.item(partId).putBack(count);
                    }
                });
                return result;
            });
            return cancelled.knowsItsParts() && known.containsAll(cancelled.partCounts().keySet())
                    ? CancelResult.RESTOCKED : CancelResult.RESTOCK_BY_HAND;
        }
    }

    public Inventory inventory() {
        return inventory.load();
    }

    /** The parts there aren't enough of for everything in the cart together. */
    public List<Part> shortages(Cart cart) {
        return inventory.load().shortages(cart.partCounts());
    }

    /**
     * Changes the price, stock or visibility of one part. The change gets the stock as it is now, so a sale in the
     * meantime isn't lost.
     *
     * @return everything as it is after the change
     */
    public Inventory changePart(String partId, Consumer<Inventory> change) {
        synchronized (payLock) {
            Inventory now = inventory.load();
            change.accept(now);
            inventory.save(now.item(partId));
            return now;
        }
    }

    public void addPart(Part part, int quantity) {
        synchronized (payLock) {
            inventory.add(part, quantity);
        }
    }

    public void completePart(Part part, int quantity) {
        synchronized (payLock) {
            inventory.complete(part, quantity);
        }
    }

    private void requireStock(Map<String, Integer> wanted) {
        Inventory now = inventory.load();
        List<Part> missing = now.shortages(wanted);
        if (!missing.isEmpty()) {
            throw new OutOfStockException(missing);
        }
        // Only possible if someone deleted a part from the database by hand.
        if (!now.items().stream().map(item -> item.part().id()).collect(Collectors.toSet()).containsAll(wanted.keySet())) {
            throw OutOfStockException.forUnknownPart();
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
        synchronized (emailLocks.computeIfAbsent(orderId, id -> new Object())) {
            Order order = require(orderId);
            if (!order.status().isPaid()) {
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
            // The owner may have moved the order on meanwhile, so only the email status is changed.
            EmailStatus answer = result;
            return orders.update(orderId, (stored, stock) -> stored.withEmailStatus(answer));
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
