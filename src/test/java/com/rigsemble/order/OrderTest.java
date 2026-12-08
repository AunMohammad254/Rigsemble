package com.rigsemble.order;

import com.rigsemble.build.Build;
import com.rigsemble.catalog.Catalog;
import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.SampleCatalog;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OrderTest {

    private final Catalog catalog = SampleCatalog.create();
    private final Build starter = Build.starter(catalog);
    private final Instant now = Instant.parse("2026-12-07T10:00:00Z");

    private CheckoutDetails details(DeliveryMethod d) {
        return new CheckoutDetails("Ali", "a@b.com", "03001234567", d, "1 Road", "Lahore");
    }

    private List<OrderLine> lines(int qty) {
        Cart cart = new Cart();
        CartLine line = cart.add("Vanguard", starter);
        cart.setQuantity(line.id(), qty);
        return List.of(OrderLine.from(cart.lines().getFirst()));
    }

    private Order order(long id, DeliveryMethod d, OrderStatus status) {
        return new Order(id, details(d), lines(1), d.feePkr(), status, EmailStatus.NOT_SENT, now);
    }

    @Test
    void numberIsPaddedAndLocaleIndependent() {
        assertEquals("RS-000001", order(1, DeliveryMethod.STANDARD, OrderStatus.AWAITING_PAYMENT).number());
        Locale old = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG-u-nu-arab"));
            assertEquals("RS-001234", order(1234, DeliveryMethod.STANDARD, OrderStatus.AWAITING_PAYMENT).number());
        } finally {
            Locale.setDefault(old);
        }
    }

    @Test
    void expressAdds1500() {
        Order o = order(1, DeliveryMethod.EXPRESS, OrderStatus.AWAITING_PAYMENT);
        assertEquals(519_500, o.subtotalPkr());
        assertEquals(1500, o.deliveryFeePkr());
        assertEquals(521_000, o.totalPkr());
        assertEquals(519_500, order(1, DeliveryMethod.PICKUP, OrderStatus.AWAITING_PAYMENT).totalPkr());
    }

    @Test
    void paidOrderCannotBeUpdatedOrChangeStatus() {
        Order paid = order(1, DeliveryMethod.STANDARD, OrderStatus.PAID);
        assertThrows(IllegalStateException.class, () -> paid.updated(details(DeliveryMethod.EXPRESS), lines(1)));
        assertThrows(IllegalStateException.class, () -> paid.withStatus(OrderStatus.PAYMENT_FAILED));
        assertEquals(EmailStatus.SENT, paid.withEmailStatus(EmailStatus.SENT).emailStatus());
        assertEquals(OrderStatus.PAID, paid.withEmailStatus(EmailStatus.SENT).status());
    }

    @Test
    void updatedTakesNewFeeAndResetsStatus() {
        Order failed = order(7, DeliveryMethod.STANDARD, OrderStatus.PAYMENT_FAILED).withEmailStatus(EmailStatus.FAILED);
        Order u = failed.updated(details(DeliveryMethod.EXPRESS), lines(2));
        assertEquals(7, u.id());
        assertEquals(now, u.createdAt());
        assertEquals(OrderStatus.AWAITING_PAYMENT, u.status());
        assertEquals(EmailStatus.FAILED, u.emailStatus());
        assertEquals(1500, u.deliveryFeePkr());
        assertEquals(2 * 519_500 + 1500, u.totalPkr());
        assertEquals(0, failed.deliveryFeePkr());
    }

    @Test
    void withStatusChangesOnlyStatus() {
        Order o = order(3, DeliveryMethod.EXPRESS, OrderStatus.AWAITING_PAYMENT);
        Order p = o.withStatus(OrderStatus.PAID);
        assertEquals(OrderStatus.PAID, p.status());
        assertEquals(OrderStatus.AWAITING_PAYMENT, o.status());
        assertEquals(o.totalPkr(), p.totalPkr());
    }

    @Test
    void keepsItsOwnFeeEvenIfDeliveryFeeDiffers() {
        Order o = new Order(1, details(DeliveryMethod.EXPRESS), lines(1), 999, OrderStatus.PAID, EmailStatus.SENT, now);
        assertEquals(999, o.deliveryFeePkr());
        assertEquals(519_500 + 999, o.totalPkr());
    }

    @Test
    void emptyLinesRejected() {
        assertThrows(IllegalArgumentException.class, () ->
                new Order(1, details(DeliveryMethod.STANDARD), List.of(), 0, OrderStatus.AWAITING_PAYMENT, EmailStatus.NOT_SENT, now));
        Order o = order(1, DeliveryMethod.STANDARD, OrderStatus.AWAITING_PAYMENT);
        assertThrows(IllegalArgumentException.class, () -> o.updated(details(DeliveryMethod.STANDARD), List.of()));
    }

    @Test
    void orderLineCopiesPartNamesInCategoryOrder() {
        Cart cart = new Cart();
        CartLine line = cart.add("Vanguard", starter);
        cart.setQuantity(line.id(), 3);
        OrderLine ol = OrderLine.from(cart.lines().getFirst());
        assertEquals("Vanguard", ol.name());
        assertEquals(3, ol.quantity());
        assertEquals(519_500, ol.unitPricePkr());
        assertEquals(1_558_500, ol.totalPkr());
        assertEquals(Category.values().length, ol.partNames().size());
        assertEquals(starter.cpu().name(), ol.partNames().getFirst());
        assertEquals(starter.pcCase().name(), ol.partNames().getLast());
        assertThrows(UnsupportedOperationException.class, () -> ol.partNames().add("x"));
    }

    @Test
    void orderLineAndOrderCopyTheirLists() {
        List<String> names = new ArrayList<>(List.of("a", "b"));
        OrderLine ol = new OrderLine("X", names, 100, 1);
        names.add("c");
        assertEquals(2, ol.partNames().size());
        List<OrderLine> src = new ArrayList<>(List.of(ol));
        Order o = new Order(1, details(DeliveryMethod.STANDARD), src, 0, OrderStatus.AWAITING_PAYMENT, EmailStatus.NOT_SENT, now);
        src.clear();
        assertEquals(1, o.lines().size());
        assertThrows(UnsupportedOperationException.class, () -> o.lines().clear());
    }

    @Test
    void updatedToPickupStoresNoAddressOrCity() {
        Order o = order(1, DeliveryMethod.STANDARD, OrderStatus.AWAITING_PAYMENT);
        assertEquals("1 Road", o.details().address());
        CheckoutDetails pickup = new CheckoutDetails("Ali", "a@b.com", "03001234567", DeliveryMethod.PICKUP, "1 Road\nx", "Lahore");
        Order u = o.updated(pickup, lines(1));
        assertEquals("", u.details().address());
        assertEquals("", u.details().city());
        assertEquals(0, u.deliveryFeePkr());
    }
}
