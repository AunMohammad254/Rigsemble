package com.rigsemble.ui;

import com.rigsemble.order.DeliveryMethod;
import com.rigsemble.order.Order;
import com.rigsemble.order.OrderStatus;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ListView;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(90)
class OwnerOrdersTest {

    @TempDir
    Path dir;

    private ShopWindow shop;

    @BeforeEach
    void open() throws Exception {
        shop = new ShopWindow(dir);
    }

    @AfterEach
    void close() throws Exception {
        shop.close();
    }

    @SuppressWarnings("unchecked")
    private ListView<Order> list() {
        return (ListView<Order>) shop.find("#owner-orders");
    }

    private List<Long> ids() {
        return list().getItems().stream().map(Order::id).toList();
    }

    private void waitForIds(Long... ids) throws Exception {
        FxWait.untilTrue(() -> list() != null && ids().equals(List.of(ids)));
    }

    private void select(long id) throws Exception {
        FxTest.onFx(() -> {
            list().getSelectionModel().select(list().getItems().stream().filter(o -> o.id() == id).findFirst().orElseThrow());
            return null;
        });
    }

    private void filter(String name) throws Exception {
        FxTest.onFx(() -> {
            ((ToggleButton) shop.find("#filter-" + name)).fire();
            return null;
        });
    }

    private int stock(String partId) {
        return shop.orders.inventory().item(partId).quantity();
    }

    @Test
    void anEmptyListExplainsItself() throws Exception {
        shop.signIn();
        shop.waitForText("No orders yet. Paid orders appear here.");
    }

    @Test
    void showsTheNewestFirstAndHidesUnpaidOrders() throws Exception {
        shop.order(DeliveryMethod.STANDARD);
        shop.unpaid("Still Thinking", "03001234567", DeliveryMethod.STANDARD);
        shop.order(DeliveryMethod.PICKUP);
        shop.signIn();
        waitForIds(3L, 1L);
        filter("AWAITING_PAYMENT");
        waitForIds(2L);
        select(2);
        FxTest.onFx(() -> {
            assertNull(shop.find("#next-step"), "it can only be viewed");
            assertNull(shop.find("#cancel-order"));
            assertTrue(shop.text().contains("Still Thinking"));
            return null;
        });
        filter("DELIVERED");
        shop.waitForText("No orders match.");
        filter("CURRENT");
        waitForIds(3L, 1L);
    }

    @Test
    void searchesByNumberNameAndPhone() throws Exception {
        shop.orders.pay(shop.unpaid("Ayesha Example", "0300 1234567", DeliveryMethod.STANDARD).id());
        shop.orders.pay(shop.unpaid("Bilal Example", "+92 321 7654321", DeliveryMethod.STANDARD).id());
        shop.signIn();
        waitForIds(2L, 1L);
        for (String text : List.of("rs-000001", "RS-1", "ayesha", "  AYESHA ", "+92 300 1234567", "03001234567", "1234567")) {
            shop.type("#order-search", text);
            FxTest.onFx(() -> {
                assertEquals(List.of(1L), ids(), text);
                return null;
            });
        }
        shop.type("#order-search", "2");
        waitForIds(2L);
        shop.type("#order-search", "example");
        waitForIds(2L, 1L);
        shop.type("#order-search", "nobody");
        shop.waitForText("No orders match.");
    }

    @Test
    void movesAnOrderOneStepAtATimeAndTheCustomerSeesIt() throws Exception {
        shop.order(DeliveryMethod.STANDARD);
        for (String step : List.of("Packed", "Sent", "Delivered")) {
            shop.signIn();
            waitForIds(1L);
            select(1);
            FxTest.onFx(() -> {
                assertEquals("Mark as " + step.toLowerCase(), shop.button("#next-step").getText());
                assertEquals(step.equals("Packed") || step.equals("Sent"), shop.find("#cancel-order") != null, step);
                String text = shop.text();
                for (String detail : List.of("Test Customer", "name@example.com", "+92 300 1234567", "12 Test Street", "Lahore",
                        "Vanguard Pro", "PKR 529,000")) {
                    assertTrue(text.contains(detail), detail);
                }
                shop.button("#next-step").fire();
                return null;
            });
            FxWait.untilTrue(() -> list().getItems().getFirst().statusLabel().equals(step));
            FxTest.onFx(() -> {
                assertEquals(1, list().getSelectionModel().getSelectedItem().id(), "it stays open");
                shop.button("#nav-find-order").fire();
                shop.field("#field-ORDER_NUMBER").setText("1");
                shop.field("#field-ORDER_PHONE").setText("03001234567");
                shop.button("#find-order").fire();
                return null;
            });
            FxWait.untilTrue(() -> shop.find("#order-status") instanceof javafx.scene.control.Label status
                    && status.getText().equals(step));
        }
        shop.signIn();
        waitForIds(1L);
        select(1);
        FxTest.onFx(() -> {
            assertNull(shop.find("#next-step"));
            assertNull(shop.find("#cancel-order"));
            return null;
        });
    }

    @Test
    void aDoubleClickTakesOneStep() throws Exception {
        shop.order(DeliveryMethod.STANDARD);
        shop.signIn();
        waitForIds(1L);
        select(1);
        FxTest.onFx(() -> {
            Button next = shop.button("#next-step");
            next.fire();
            assertTrue(next.isDisabled(), "until the list is loaded again");
            next.fire();
            return null;
        });
        FxWait.untilTrue(() -> list().getItems().getFirst().status() == OrderStatus.PACKED && shop.button("#next-step") != null
                && !shop.button("#next-step").isDisabled());
        FxTest.onFx(() -> {
            // The second click of a double click can land on the new button.
            Button next = shop.button("#next-step");
            assertEquals("Mark as sent", next.getText());
            click(next, 2);
            assertFalse(next.isDisabled(), "ignored");
            click(next, 1);
            assertTrue(next.isDisabled(), "a click of its own counts");
            return null;
        });
        FxWait.untilTrue(() -> list().getItems().getFirst().status() == OrderStatus.SENT);
    }

    private static void click(Node node, int count) {
        for (var type : List.of(MouseEvent.MOUSE_ENTERED, MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED)) {
            Event.fireEvent(node, new MouseEvent(type, 5, 5, 5, 5, MouseButton.PRIMARY, count, false, false, false, false,
                    type == MouseEvent.MOUSE_PRESSED, false, false, true, false, true, null));
        }
    }

    @Test
    void pickupStepsHaveTheirOwnWords() throws Exception {
        shop.order(DeliveryMethod.PICKUP);
        shop.advance(1);
        shop.signIn();
        waitForIds(1L);
        select(1);
        FxTest.onFx(() -> {
            assertEquals("Mark as ready to collect", shop.button("#next-step").getText());
            return null;
        });
    }

    @Test
    void cancelAsksFirstAndPutsThePartsBack() throws Exception {
        shop.order(DeliveryMethod.STANDARD);
        assertEquals(9, stock("gpu-rtx-4070s"));
        shop.signIn();
        waitForIds(1L);
        select(1);
        shop.click("#cancel-order");
        shop.waitForText("Cancel order RS-000001? This can't be undone.");
        shop.click("#keep-order");
        FxTest.onFx(() -> {
            assertFalse(shop.text().contains("This can't be undone."));
            return null;
        });
        assertEquals(OrderStatus.PAID, shop.orders.allOrders().getFirst().status());

        shop.click("#cancel-order");
        shop.click("#confirm-cancel");
        shop.waitForText("Order RS-000001 is cancelled. Its parts are back in stock.");
        assertEquals(10, stock("gpu-rtx-4070s"));
        FxTest.onFx(() -> {
            assertEquals(10, shop.state.inventory().item("gpu-rtx-4070s").quantity(), "customers can buy them at once");
            assertNull(shop.find("#next-step"));
            return null;
        });
    }

    @Test
    void cancellingAnOrderFromVersion1SaysToCorrectTheStock() throws Exception {
        shop.order(DeliveryMethod.STANDARD);
        try (var c = DriverManager.getConnection("jdbc:sqlite:" + dir.resolve("rigsemble.db")); var s = c.createStatement()) {
            s.execute("UPDATE order_line_parts SET part_id = NULL");
        }
        shop.signIn();
        waitForIds(1L);
        select(1);
        shop.click("#cancel-order");
        shop.click("#confirm-cancel");
        shop.waitForText("Correct the stock of its parts by hand");
        assertEquals(9, stock("gpu-rtx-4070s"));
    }

    @Test
    void aBrokenDatabaseCanBeRetried() throws Exception {
        shop.order(DeliveryMethod.STANDARD);
        shop.owner.create(ShopWindow.PASSWORD.toCharArray());
        try (var c = DriverManager.getConnection("jdbc:sqlite:" + dir.resolve("rigsemble.db")); var s = c.createStatement()) {
            s.execute("ALTER TABLE orders RENAME TO away");
            shop.click("#nav-owner-orders");
            shop.waitForText("The list couldn't be loaded.");
            s.execute("ALTER TABLE away RENAME TO orders");
        }
        shop.click("#reload");
        waitForIds(1L);
    }

    @Test
    void nothingIsCutOffAtTheSmallestSize() throws Exception {
        shop.orders.pay(shop.unpaid("A Customer With Quite A Long Name Indeed", "+92 300 1234567", DeliveryMethod.PICKUP).id());
        shop.advance(1);
        shop.advance(1);
        shop.signIn();
        waitForIds(1L);
        select(1);
        FxTest.onFx(() -> {
            ((javafx.scene.layout.Region) shop.scene.getRoot()).resize(1264, 681);
            shop.text();
            for (javafx.scene.Node node : shop.scene.getRoot().lookupAll(".label")) {
                if (node instanceof javafx.scene.control.Label label && ShopWindow.shown(label) && !label.isWrapText()) {
                    assertTrue(label.getWidth() >= label.prefWidth(-1) - 0.5, label.getText());
                }
            }
            return null;
        });
    }
}
