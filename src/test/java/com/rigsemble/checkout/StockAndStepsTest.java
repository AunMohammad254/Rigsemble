package com.rigsemble.checkout;

import com.rigsemble.build.Build;
import com.rigsemble.catalog.Catalog;
import com.rigsemble.catalog.Part;
import com.rigsemble.catalog.SampleCatalog;
import com.rigsemble.order.Cart;
import com.rigsemble.order.CheckoutDetails;
import com.rigsemble.order.DeliveryMethod;
import com.rigsemble.order.EmailStatus;
import com.rigsemble.order.Order;
import com.rigsemble.order.OrderLine;
import com.rigsemble.order.OrderStatus;
import com.rigsemble.order.OutOfStockException;
import com.rigsemble.payment.PaymentResult;
import com.rigsemble.storage.Database;
import com.rigsemble.storage.InventoryRepository;
import com.rigsemble.storage.OrderRepository;
import com.rigsemble.storage.StorageException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Stock and the steps of an order, with a real database. */
class StockAndStepsTest {

    private static final CheckoutDetails PICKUP =
            new CheckoutDetails("Test Customer", "name@example.com", "0300 1234567", DeliveryMethod.PICKUP, "", "");

    @TempDir
    Path folder;
    private final Catalog catalog = SampleCatalog.create();
    private final OrderServiceTest.FakeGateway gateway = new OrderServiceTest.FakeGateway();
    private final Cart cart = new Cart();
    private Path file;
    private OrderRepository orders;
    private InventoryRepository inventory;
    private OrderService service;

    @BeforeEach
    void open() {
        file = folder.resolve("rigsemble.db");
        Database db = Database.open(file);
        orders = new OrderRepository(db);
        inventory = new InventoryRepository(db);
        service = new OrderService(orders, gateway, order -> EmailStatus.SENT);
        cart.add("Vanguard Pro", Build.starter(catalog));
    }

    private int stock(String id) {
        return inventory.load().item(id).quantity();
    }

    private void setStock(String id, int quantity) {
        service.changePart(id, now -> now.item(id).setQuantity(quantity));
    }

    private Order advance(Order order) {
        return service.advance(order.id(), orders.find(order.id()).orElseThrow().status());
    }

    private Order submit() {
        return service.submit(OptionalLong.empty(), cart, PICKUP);
    }

    private void sql(String statement) throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + file); Statement s = c.createStatement()) {
            s.execute(statement);
        }
    }

    @Test
    void stockFallsOnceWhenPaymentIsApproved() {
        cart.setQuantity(cart.lines().getFirst().id(), 2);
        Order order = submit();
        assertEquals(10, stock("cpu-7800x3d"), "an unpaid order takes nothing");
        gateway.next = PaymentResult.DECLINED;
        service.pay(order.id());
        assertEquals(10, stock("cpu-7800x3d"));
        gateway.next = PaymentResult.APPROVED;
        service.pay(order.id());
        service.pay(order.id());
        for (Part part : Build.starter(catalog).parts()) {
            assertEquals(8, stock(part.id()), part.id());
        }
        assertEquals(10, stock("cpu-7600"));
    }

    @Test
    void twoPcsCantShareTheLastGraphicsCard() {
        setStock("gpu-rtx-4070s", 1);
        assertEquals(List.of(), service.shortages(cart));
        cart.add("Second PC", Build.starter(catalog).with(catalog.byId("cpu-7600")));
        assertEquals(List.of(catalog.byId("gpu-rtx-4070s")), service.shortages(cart));
        OutOfStockException refused = assertThrows(OutOfStockException.class, this::submit);
        assertEquals(List.of("GeForce RTX 4070 Super"), refused.partNames());
        assertEquals(List.of(), service.allOrders(), "nothing is saved");
    }

    @Test
    void aPartThatSoldOutStopsThePaymentBeforeTheGatewayIsAsked() {
        Order order = submit();
        setStock("psu-750", 0);
        OutOfStockException refused = assertThrows(OutOfStockException.class, () -> service.pay(order.id()));
        assertEquals(List.of("Corsair RM750e"), refused.partNames());
        assertEquals(List.of(), gateway.calls);
        assertEquals(OrderStatus.AWAITING_PAYMENT, orders.find(order.id()).orElseThrow().status());
    }

    @Test
    void theLastOneCanBeBoughtOnce() {
        setStock("gpu-rtx-4070s", 1);
        service.pay(submit().id());
        assertEquals(0, stock("gpu-rtx-4070s"));
        assertThrows(OutOfStockException.class, this::submit);
    }

    @Test
    void payingAndTakingStockHappenTogetherOrNotAtAll() throws Exception {
        Order order = submit();
        sql("CREATE TRIGGER broken BEFORE UPDATE ON parts WHEN NEW.id = 'case-o11' BEGIN SELECT RAISE(ABORT, 'disk full'); END");
        assertThrows(StorageException.class, () -> service.pay(order.id()));
        assertEquals(OrderStatus.AWAITING_PAYMENT, orders.find(order.id()).orElseThrow().status());
        assertEquals(10, stock("cpu-7800x3d"));
        sql("DROP TRIGGER broken");
        assertEquals(OrderStatus.PAID, service.pay(order.id()).status());
        assertEquals(9, stock("cpu-7800x3d"));
        assertEquals(1, gateway.charged.size(), "charged once");
    }

    @Test
    void anOrderGoesThroughItsStepsInOrder() {
        Order order = submit();
        assertThrows(IllegalStateException.class, () -> advance(order), "not paid");
        assertThrows(IllegalStateException.class, () -> service.cancel(order.id()), "not paid");
        service.pay(order.id());
        assertEquals(OrderStatus.PACKED, advance(order).status());
        assertEquals(OrderStatus.SENT, advance(order).status());
        assertThrows(IllegalStateException.class, () -> service.cancel(order.id()), "already sent");
        assertEquals(OrderStatus.DELIVERED, advance(order).status());
        assertThrows(IllegalStateException.class, () -> advance(order), "finished");
        Order saved = orders.find(order.id()).orElseThrow();
        assertEquals(OrderStatus.DELIVERED, saved.status());
        assertEquals(order.lines(), saved.lines());
        assertEquals(order.details(), saved.details());
    }

    @Test
    void askingForTheSameStepTwiceTakesItOnce() {
        Order order = submit();
        service.pay(order.id());
        service.advance(order.id(), OrderStatus.PAID);
        assertThrows(IllegalStateException.class, () -> service.advance(order.id(), OrderStatus.PAID));
        assertEquals(OrderStatus.PACKED, orders.find(order.id()).orElseThrow().status());
    }

    @Test
    void anOrderThatMovesOnWhileItsEmailIsSentGetsOneEmail() {
        List<String> sent = new ArrayList<>();
        OrderService[] shop = new OrderService[1];
        shop[0] = new OrderService(orders, gateway, order -> {
            sent.add(order.number());
            if (order.status() == OrderStatus.PAID) {
                shop[0].advance(order.id(), OrderStatus.PAID);
            }
            return EmailStatus.SENT;
        });
        Order order = submit();
        service.pay(order.id());
        Order answered = shop[0].sendEmail(order.id());
        assertEquals(EmailStatus.SENT, answered.emailStatus());
        assertEquals(OrderStatus.PACKED, answered.status());
        shop[0].sendWaitingEmails();
        assertEquals(List.of("RS-000001"), sent);
    }

    @Test
    void aPartThatIsGoneStopsThePaymentBeforeTheGatewayIsAsked() throws Exception {
        Order order = submit();
        sql("DELETE FROM parts WHERE id = 'psu-750'");
        assertThrows(OutOfStockException.class, () -> service.pay(order.id()));
        assertEquals(List.of(), gateway.calls);
    }

    @Test
    void cancellingPutsTheStockBackOnce() {
        setStock("gpu-rtx-4070s", 1);
        Order order = submit();
        service.pay(order.id());
        advance(order);
        assertEquals(CancelResult.RESTOCKED, service.cancel(order.id()));
        assertEquals(1, stock("gpu-rtx-4070s"));
        assertThrows(IllegalStateException.class, () -> service.cancel(order.id()));
        assertEquals(1, stock("gpu-rtx-4070s"));
        assertEquals(OrderStatus.PAID, service.pay(submit().id()).status(), "it can be bought again");
    }

    @Test
    void anOrderFromVersion1MustBeRestockedByHand() {
        OrderLine old = new OrderLine("Old PC", List.of("AMD Ryzen 7 7800X3D"), 519_500, 1);
        Order order = orders.create(PICKUP, List.of(old));
        service.pay(order.id());
        assertEquals(10, stock("cpu-7800x3d"));
        assertEquals(CancelResult.RESTOCK_BY_HAND, service.cancel(order.id()));
        assertEquals(OrderStatus.CANCELLED, orders.find(order.id()).orElseThrow().status());
    }

    @Test
    void ordersAreListedNewestFirst() {
        Order first = submit();
        Order second = submit();
        assertEquals(List.of(second.id(), first.id()), service.allOrders().stream().map(Order::id).toList());
    }

    @Test
    void aPackedOrderStillGetsItsWaitingEmail() {
        Order order = submit();
        service.pay(order.id());
        advance(order);
        service.sendWaitingEmails();
        assertEquals(EmailStatus.SENT, orders.find(order.id()).orElseThrow().emailStatus());
    }

    @Test
    void pickupHasItsOwnWordsForTheSteps() {
        assertEquals("Ready to collect", DeliveryMethod.PICKUP.statusLabel(OrderStatus.SENT));
        assertEquals("Collected", DeliveryMethod.PICKUP.statusLabel(OrderStatus.DELIVERED));
        assertEquals("Sent", DeliveryMethod.EXPRESS.statusLabel(OrderStatus.SENT));
        assertEquals("Delivered", DeliveryMethod.STANDARD.statusLabel(OrderStatus.DELIVERED));
        assertEquals("Awaiting payment", DeliveryMethod.PICKUP.statusLabel(OrderStatus.AWAITING_PAYMENT));
        assertTrue(OrderStatus.PAID.canCancel());
    }
}
