package com.rigsemble.ui;

import com.rigsemble.checkout.OrderService;
import com.rigsemble.order.Cart;
import com.rigsemble.order.CheckoutDetails;
import com.rigsemble.order.DeliveryMethod;
import com.rigsemble.order.EmailStatus;
import com.rigsemble.order.Order;
import com.rigsemble.payment.MockPaymentGateway;
import com.rigsemble.storage.Database;
import com.rigsemble.storage.OrderRepository;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** "Find my order", opened from the top bar of the whole app. */
@Timeout(90)
class FindOrderScreenTest {

    private static final String NOT_FOUND = "We couldn't find an order with those details.";

    @TempDir
    Path dir;

    private InstanceLock lock;
    private OrderService orders;
    private AppState state;
    private Scene scene;

    @BeforeEach
    void open() throws Exception {
        lock = InstanceLock.tryAcquire(dir).orElseThrow();
        MockPaymentGateway gateway = new MockPaymentGateway(Duration.ZERO);
        orders = new OrderService(new OrderRepository(Database.open(dir.resolve("rigsemble.db"))), gateway,
                order -> EmailStatus.SENT);
        FxTest.onFx(() -> {
            state = Builds.state();
            scene = RigsembleApp.emptyScene();
            RigsembleApp.fill(scene, state, new AppServices(orders, gateway, lock, dir, Optional.empty()));
            return null;
        });
    }

    @AfterEach
    void close() throws Exception {
        FxTest.onFx(() -> {
            state.close();
            lock.close();
            ((StackPane) scene.getRoot()).getChildren().clear();
            return null;
        });
        FxWait.untilTrue(() -> {
            Optional<InstanceLock> free = InstanceLock.tryAcquire(dir);
            free.ifPresent(InstanceLock::close);
            return free.isPresent();
        });
    }

    private Order order(DeliveryMethod delivery) {
        Cart cart = new Cart();
        cart.add("Vanguard Pro", Builds.with());
        Order order = orders.submit(OptionalLong.empty(), cart, new CheckoutDetails("Test Customer", "name@example.com",
                "+92 300 1234567", delivery, "12 Test Street", "Lahore"));
        return orders.pay(order.id());
    }

    private void search(String number, String phone) throws Exception {
        FxTest.onFx(() -> {
            button("#nav-find-order").fire();
            field("#field-ORDER_NUMBER").setText(number);
            field("#field-ORDER_PHONE").setText(phone);
            button("#find-order").fire();
            return null;
        });
    }

    private void layout() {
        scene.getRoot().applyCss();
        scene.getRoot().layout();
    }

    private Button button(String id) {
        layout();
        return (Button) scene.lookup(id);
    }

    private TextField field(String id) {
        layout();
        return (TextField) scene.lookup(id);
    }

    private String text() {
        layout();
        return FxWait.text(scene.getRoot());
    }

    @Test
    void findsAnOrderByAnyStyleOfNumberAndPhone() throws Exception {
        order(DeliveryMethod.STANDARD);
        for (String number : List.of("RS-000001", "rs-1", "1", " RS-000001 ")) {
            for (String phone : List.of("03001234567", "0300-1234567", "+923001234567")) {
                search(number, phone);
                FxWait.untilTrue(() -> text().contains("Order RS-000001"));
                FxTest.onFx(() -> {
                    String shown = text();
                    for (String part : List.of("Vanguard Pro", "GeForce RTX 4070 Super", "Paid", "Standard", "12 Test Street",
                            "PKR 529,000")) {
                        assertTrue(shown.contains(part), part + " in " + shown);
                    }
                    assertFalse(shown.contains(NOT_FOUND));
                    button("#nav-builder").fire();
                    return null;
                });
            }
        }
    }

    @Test
    void anyWrongDetailGivesTheSameMessage() throws Exception {
        order(DeliveryMethod.STANDARD);
        for (List<String> typed : List.of(List.of("2", "03001234567"), List.of("1", "03001234568"),
                List.of("abc", "03001234567"), List.of("1", "not a phone"), List.of("99999999999999999999", "03001234567"))) {
            search(typed.get(0), typed.get(1));
            FxWait.untilTrue(() -> text().contains(NOT_FOUND));
            FxTest.onFx(() -> {
                assertFalse(text().contains("Vanguard Pro"));
                button("#nav-builder").fire();
                return null;
            });
        }
    }

    @Test
    void aFailedSearchHidesTheOrderFoundBefore() throws Exception {
        order(DeliveryMethod.STANDARD);
        search("1", "03001234567");
        FxWait.untilTrue(() -> text().contains("Order RS-000001"));
        FxTest.onFx(() -> {
            field("#field-ORDER_NUMBER").setText("7");
            button("#find-order").fire();
            return null;
        });
        FxWait.untilTrue(() -> text().contains(NOT_FOUND));
        FxTest.onFx(() -> {
            assertFalse(scene.lookup("#found-order").isVisible());
            return null;
        });
    }

    @Test
    void emptyFieldsAreExplainedBesideThem() throws Exception {
        search("", " ");
        FxTest.onFx(() -> {
            assertTrue(text().contains("Enter your order number"));
            assertTrue(text().contains("Enter the mobile number you used"));
            return null;
        });
    }

    @Test
    void showsEachStepInTheWordsOfTheDelivery() throws Exception {
        order(DeliveryMethod.PICKUP);
        for (String status : List.of("Paid", "Packed", "Ready to collect", "Collected")) {
            search("1", "03001234567");
            FxWait.untilTrue(() -> text().contains("Order RS-000001"));
            FxTest.onFx(() -> {
                assertEquals(status, ((javafx.scene.control.Label) scene.lookup("#order-status")).getText());
                button("#nav-builder").fire();
                return null;
            });
            if (!status.equals("Collected")) {
                orders.advance(1);
            }
        }
    }

    @Test
    void leavingClearsTheScreen() throws Exception {
        order(DeliveryMethod.STANDARD);
        search("1", "03001234567");
        FxWait.untilTrue(() -> text().contains("Order RS-000001"));
        FxTest.onFx(() -> {
            button("#nav-builder").fire();
            assertNotNull(button("#review-build"));
            button("#nav-find-order").fire();
            assertEquals("", field("#field-ORDER_NUMBER").getText());
            assertEquals("", field("#field-ORDER_PHONE").getText());
            assertFalse(text().contains("Vanguard Pro"));
            return null;
        });
    }

    @Test
    void aBrokenDatabaseIsExplained() throws Exception {
        order(DeliveryMethod.STANDARD);
        try (var c = java.sql.DriverManager.getConnection("jdbc:sqlite:" + dir.resolve("rigsemble.db"));
             var s = c.createStatement()) {
            s.execute("DROP TABLE order_line_parts");
        }
        search("1", "03001234567");
        FxWait.untilTrue(() -> text().contains("We couldn't search right now. Please try again."));
    }
}
