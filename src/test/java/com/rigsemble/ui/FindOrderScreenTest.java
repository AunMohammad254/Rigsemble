package com.rigsemble.ui;

import com.rigsemble.order.DeliveryMethod;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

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

    private ShopWindow shop;

    @BeforeEach
    void open() throws Exception {
        shop = new ShopWindow(dir);
    }

    @AfterEach
    void close() throws Exception {
        shop.close();
    }

    private void search(String number, String phone) throws Exception {
        FxTest.onFx(() -> {
            shop.button("#nav-find-order").fire();
            shop.field("#field-ORDER_NUMBER").setText(number);
            shop.field("#field-ORDER_PHONE").setText(phone);
            shop.button("#find-order").fire();
            return null;
        });
    }

    @Test
    void findsAnOrderByAnyStyleOfNumberAndPhone() throws Exception {
        shop.order(DeliveryMethod.STANDARD);
        for (String number : List.of("RS-000001", "rs-1", "1", " RS-000001 ")) {
            for (String phone : List.of("03001234567", "0300-1234567", "+923001234567")) {
                search(number, phone);
                FxWait.untilTrue(() -> shop.text().contains("Order RS-000001"));
                FxTest.onFx(() -> {
                    String shown = shop.text();
                    for (String part : List.of("Vanguard Pro", "GeForce RTX 4070 Super", "Paid", "Standard", "12 Test Street",
                            "PKR 529,000")) {
                        assertTrue(shown.contains(part), part + " in " + shown);
                    }
                    assertFalse(shown.contains(NOT_FOUND));
                    shop.button("#nav-builder").fire();
                    return null;
                });
            }
        }
    }

    @Test
    void anyWrongDetailGivesTheSameMessage() throws Exception {
        shop.order(DeliveryMethod.STANDARD);
        for (List<String> typed : List.of(List.of("2", "03001234567"), List.of("1", "03001234568"),
                List.of("abc", "03001234567"), List.of("1", "not a phone"), List.of("99999999999999999999", "03001234567"))) {
            search(typed.get(0), typed.get(1));
            FxWait.untilTrue(() -> shop.text().contains(NOT_FOUND));
            FxTest.onFx(() -> {
                assertFalse(shop.text().contains("Vanguard Pro"));
                shop.button("#nav-builder").fire();
                return null;
            });
        }
    }

    @Test
    void aFailedSearchHidesTheOrderFoundBefore() throws Exception {
        shop.order(DeliveryMethod.STANDARD);
        search("1", "03001234567");
        FxWait.untilTrue(() -> shop.text().contains("Order RS-000001"));
        FxTest.onFx(() -> {
            shop.field("#field-ORDER_NUMBER").setText("7");
            shop.button("#find-order").fire();
            return null;
        });
        FxWait.untilTrue(() -> shop.text().contains(NOT_FOUND));
        FxTest.onFx(() -> {
            assertFalse(shop.find("#found-order").isVisible());
            return null;
        });
    }

    @Test
    void emptyFieldsAreExplainedBesideThem() throws Exception {
        search("", " ");
        FxTest.onFx(() -> {
            assertTrue(shop.text().contains("Enter your order number"));
            assertTrue(shop.text().contains("Enter the mobile number you used"));
            return null;
        });
    }

    @Test
    void showsEachStepInTheWordsOfTheDelivery() throws Exception {
        shop.order(DeliveryMethod.PICKUP);
        for (String status : List.of("Paid", "Packed", "Ready to collect", "Collected")) {
            search("1", "03001234567");
            FxWait.untilTrue(() -> shop.text().contains("Order RS-000001"));
            FxTest.onFx(() -> {
                assertEquals(status, ((javafx.scene.control.Label) shop.find("#order-status")).getText());
                shop.button("#nav-builder").fire();
                return null;
            });
            if (!status.equals("Collected")) {
                shop.orders.advance(1);
            }
        }
    }

    @Test
    void leavingClearsTheScreen() throws Exception {
        shop.order(DeliveryMethod.STANDARD);
        search("1", "03001234567");
        FxWait.untilTrue(() -> shop.text().contains("Order RS-000001"));
        FxTest.onFx(() -> {
            shop.button("#nav-builder").fire();
            assertNotNull(shop.button("#review-build"));
            shop.button("#nav-find-order").fire();
            assertEquals("", shop.field("#field-ORDER_NUMBER").getText());
            assertEquals("", shop.field("#field-ORDER_PHONE").getText());
            assertFalse(shop.text().contains("Vanguard Pro"));
            return null;
        });
    }

    @Test
    void aBrokenDatabaseIsExplained() throws Exception {
        shop.order(DeliveryMethod.STANDARD);
        try (var c = java.sql.DriverManager.getConnection("jdbc:sqlite:" + dir.resolve("rigsemble.db"));
             var s = c.createStatement()) {
            s.execute("DROP TABLE order_line_parts");
        }
        search("1", "03001234567");
        FxWait.untilTrue(() -> shop.text().contains("We couldn't search right now. Please try again."));
    }
}
