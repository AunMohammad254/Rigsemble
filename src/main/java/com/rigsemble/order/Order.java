package com.rigsemble.order;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * An order. Its fields are private and final, so the only way to change one is a method here that returns a checked copy.
 * A paid order only moves to its next step or is cancelled.
 */
public final class Order {

    private final long id;
    private final CheckoutDetails details;
    private final List<OrderLine> lines;
    private final long deliveryFeePkr;
    private final OrderStatus status;
    private final EmailStatus emailStatus;
    private final Instant createdAt;

    public Order(long id, CheckoutDetails details, List<OrderLine> lines, long deliveryFeePkr,
                 OrderStatus status, EmailStatus emailStatus, Instant createdAt) {
        Objects.requireNonNull(lines, "lines");
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("An order needs at least one line");
        }
        this.id = id;
        this.details = Objects.requireNonNull(details, "details");
        this.lines = List.copyOf(lines);
        this.deliveryFeePkr = deliveryFeePkr;
        this.status = Objects.requireNonNull(status, "status");
        this.emailStatus = Objects.requireNonNull(emailStatus, "emailStatus");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    public long id() {
        return id;
    }

    /** For example RS-000001. Digits are always ASCII, whatever the Windows region. */
    public String number() {
        return String.format(Locale.US, "RS-%06d", id);
    }

    public CheckoutDetails details() {
        return details;
    }

    public List<OrderLine> lines() {
        return lines;
    }

    public long deliveryFeePkr() {
        return deliveryFeePkr;
    }

    public long subtotalPkr() {
        return lines.stream().mapToLong(OrderLine::totalPkr).sum();
    }

    public long totalPkr() {
        return subtotalPkr() + deliveryFeePkr;
    }

    public OrderStatus status() {
        return status;
    }

    public EmailStatus emailStatus() {
        return emailStatus;
    }

    public Instant createdAt() {
        return createdAt;
    }

    /** The same order with new details and lines; the fee follows the new delivery and payment is awaited again. */
    public Order updated(CheckoutDetails newDetails, List<OrderLine> newLines) {
        requireUnpaid();
        return new Order(id, newDetails, newLines, newDetails.delivery().feePkr(),
                OrderStatus.AWAITING_PAYMENT, emailStatus, createdAt);
    }

    public Order withStatus(OrderStatus newStatus) {
        requireUnpaid();
        return new Order(id, details, lines, deliveryFeePkr, newStatus, emailStatus, createdAt);
    }

    /** The order at its next step: packed, sent, then delivered. */
    public Order advanced() {
        OrderStatus next = status.next()
                .orElseThrow(() -> new IllegalStateException("There is no next step after " + status.label()));
        return new Order(id, details, lines, deliveryFeePkr, next, emailStatus, createdAt);
    }

    public Order cancelled() {
        if (!status.canCancel()) {
            throw new IllegalStateException("An order can't be cancelled after " + status.label());
        }
        return new Order(id, details, lines, deliveryFeePkr, OrderStatus.CANCELLED, emailStatus, createdAt);
    }

    /** How many of each part the order needs, by part id. */
    public Map<String, Integer> partCounts() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (OrderLine line : lines) {
            line.partIds().forEach(id -> counts.merge(id, line.quantity(), Integer::sum));
        }
        return counts;
    }

    /** Whether the text is part of the order's number or the customer's name, or of their phone number in any style. */
    public boolean matches(String text) {
        String query = text.strip().toLowerCase(Locale.ROOT);
        if (number().toLowerCase(Locale.ROOT).contains(query) || query.equals("rs-" + id)
                || details.fullName().toLowerCase(Locale.ROOT).contains(query)) {
            return true;
        }
        Optional<PhoneNumber> phone = PhoneNumber.parse(query);
        if (phone.isPresent()) {
            return phone.equals(PhoneNumber.parse(details.phone()));
        }
        String digits = query.replaceAll("[ +-]", "");
        // Fewer digits are in nearly every phone number, and more likely an order number.
        return digits.matches("\\d{4,}") && details.phone().replaceAll("\\D", "").contains(digits);
    }

    /** Whether every line knows exactly which parts it used. */
    public boolean knowsItsParts() {
        return lines.stream().noneMatch(line -> line.partIds().isEmpty());
    }

    /** The status in the words of the order's delivery method. */
    public String statusLabel() {
        return details.delivery().statusLabel(status);
    }

    public Order withEmailStatus(EmailStatus newEmailStatus) {
        return new Order(id, details, lines, deliveryFeePkr, status, newEmailStatus, createdAt);
    }

    private void requireUnpaid() {
        if (!status.isOpen()) {
            throw new IllegalStateException("A paid order can't be changed");
        }
    }
}
