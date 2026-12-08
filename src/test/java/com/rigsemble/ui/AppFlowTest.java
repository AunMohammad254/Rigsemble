package com.rigsemble.ui;

import com.rigsemble.build.Build;
import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.StockItem;
import com.rigsemble.checkout.OrderService;
import com.rigsemble.order.EmailStatus;
import com.rigsemble.order.Order;
import com.rigsemble.order.OrderStatus;
import com.rigsemble.owner.OwnerSession;
import com.rigsemble.payment.MockPaymentGateway;
import com.rigsemble.payment.PaymentGateway;
import com.rigsemble.storage.Database;
import com.rigsemble.storage.InventoryRepository;
import com.rigsemble.storage.OrderRepository;
import com.rigsemble.storage.OwnerRepository;
import com.rigsemble.ui.AppStartup.Phase;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.Duration;
import java.time.InstantSource;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The whole app: the builder, search, cart and purchase screens together, in a temporary data folder. */
@Timeout(90)
class AppFlowTest {

    private static final List<String> FIELDS = List.of("FULL_NAME", "EMAIL", "PHONE", "ADDRESS", "CITY");

    @TempDir
    Path dir;

    private Scene scene;
    private AppState state;
    private Runnable close = () -> { };
    private final CountDownLatch gatewayMayAnswer = new CountDownLatch(1);

    @AfterEach
    void closeApp() throws Exception {
        gatewayMayAnswer.countDown();
        FxTest.onFx(() -> {
            close.run();
            // Stops the animations.
            ((StackPane) scene.getRoot()).getChildren().clear();
            return null;
        });
        FxWait.untilTrue(() -> {
            Optional<InstanceLock> free = InstanceLock.tryAcquire(dir);
            free.ifPresent(InstanceLock::close);
            return free.isPresent();
        });
    }

    /** Starts the app the way its window does. */
    private void launch() throws Exception {
        AppStartup startup = FxTest.onFx(() -> {
            scene = RigsembleApp.emptyScene();
            AppStartup s = new AppStartup(dir, new MockPaymentGateway(Duration.ZERO), (StackPane) scene.getRoot(),
                    Database::open, (newState, services) -> {
                        state = newState;
                        RigsembleApp.fill(scene, newState, services);
                    });
            s.open();
            return s;
        });
        close = startup::close;
        FxWait.until(startup.phaseProperty(), Phase.READY);
    }

    /** Shows the app with a gateway that waits for {@link #gatewayMayAnswer}. */
    private void launchWithSlowGateway() throws Exception {
        InstanceLock lock = InstanceLock.tryAcquire(dir).orElseThrow();
        OrderRepository orders = new OrderRepository(Database.open(dir.resolve("rigsemble.db")));
        MockPaymentGateway mock = new MockPaymentGateway(Duration.ZERO);
        PaymentGateway slow = (number, amount) -> {
            try {
                gatewayMayAnswer.await(20, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return mock.pay(number, amount);
        };
        AppServices services = new AppServices(
                new OrderService(orders, slow, order -> EmailStatus.SENT), mock, lock, dir, Optional.empty(),
                new OwnerSession(new OwnerRepository(Database.open(dir.resolve("rigsemble.db"))), InstantSource.system()));
        FxTest.onFx(() -> {
            scene = RigsembleApp.emptyScene();
            state = Builds.state();
            RigsembleApp.fill(scene, state, services);
            return null;
        });
        close = () -> {
            state.close();
            lock.close();
        };
    }

    @Test
    void buildsBuysAndStartsAgain() throws Exception {
        launch();
        FxTest.onFx(() -> {
            assertEquals(Build.empty(), state.getBuild());
            assertTrue(button("#review-build").isDisabled());
            button("#suggested-pc").fire();

            chooseInSearch("1000x");
            assertEquals("psu-1000", state.getBuild().psu().id());
            addToCart(true);
            assertEquals(1, state.cart().itemCount());
            assertEquals("psu-1000", state.cart().lines().getFirst().build().psu().id());
            button("#open-cart").fire();
            button("#cart-checkout").fire();
            typeDetails();
            button("#continue").fire();
            return null;
        });
        FxWait.untilTrue(() -> find("#pay") != null);
        FxTest.onFx(() -> {
            choosePayment("Decline");
            button("#pay").fire();
            return null;
        });
        FxWait.untilTrue(() -> text().contains("Payment was declined. No money was taken. You can try again."));
        FxTest.onFx(() -> {
            assertEquals(1, state.cart().itemCount());
            choosePayment("Approve");
            button("#pay").fire();
            return null;
        });
        Path email = dir.resolve("outbox").resolve("RS-000001.eml");
        FxWait.untilTrue(() -> text().contains("Email isn't set up, so the confirmation was saved to " + email));
        assertTrue(Files.exists(email));
        Order order = new OrderRepository(Database.open(dir.resolve("rigsemble.db"))).find(1).orElseThrow();
        assertEquals(OrderStatus.PAID, order.status());
        assertTrue(order.lines().getFirst().partNames().contains("Corsair RM1000x"));

        FxTest.onFx(() -> {
            assertTrue(text().contains("Order RS-000001 placed"));
            assertEquals(0, state.cart().itemCount());
            button("#build-another").fire();
            assertNotNull(find("#review-build"));
            assertEquals(Build.empty(), state.getBuild());
            assertEquals(Category.CPU, state.getActiveCategory());
            button("#suggested-pc").fire();
            assertEmptyCheckout();
            return null;
        });
    }

    @Test
    void theLastOneIsSoldOnce() throws Exception {
        InventoryRepository shelf = new InventoryRepository(Database.open(dir.resolve("rigsemble.db")));
        StockItem card = shelf.load().item("gpu-rtx-4070s");
        card.setQuantity(1);
        shelf.save(card);
        launch();
        FxTest.onFx(() -> {
            button("#suggested-pc").fire();
            return null;
        });
        toPayment();
        FxTest.onFx(() -> {
            button("#pay").fire();
            return null;
        });
        FxWait.untilTrue(() -> find("#build-another") != null);
        FxWait.untilTrue(() -> !state.inventory().isAvailable(card.part()));
        FxTest.onFx(() -> {
            button("#build-another").fire();
            state.setActiveCategory(Category.GPU);
            layout();
            OptionCard option = scene.getRoot().lookupAll(".option-card").stream().map(OptionCard.class::cast)
                    .filter(c -> c.part().id().equals("gpu-rtx-4070s")).findFirst().orElseThrow();
            assertTrue(option.isDisabled());
            assertTrue(text().contains("Out of stock"));
            return null;
        });
    }

    @Test
    void leavingTheConfirmationThroughSearchClearsTheDetails() throws Exception {
        launch();
        FxTest.onFx(() -> {
            button("#suggested-pc").fire();
            return null;
        });
        toPayment();
        FxTest.onFx(() -> {
            button("#pay").fire();
            return null;
        });
        FxWait.untilTrue(() -> find("#build-another") != null);
        FxTest.onFx(() -> {
            button("#open-search").fire();
            type("1000x");
            press(KeyCode.ENTER);
            assertNotNull(find("#review-build"), "search returns to the builder");
            assertEmptyCheckout();
            return null;
        });
    }

    @Test
    void searchStaysClosedWhilePaying() throws Exception {
        launchWithSlowGateway();
        toPayment();
        FxTest.onFx(() -> {
            Build before = state.getBuild();
            pressCtrlK();
            type("1000x");
            assertTrue(search().isVisible());
            button("#pay").fire();
            assertFalse(search().isVisible(), "the lock closes an open search");
            assertSame(before, state.getBuild());

            pressCtrlK();
            assertFalse(search().isVisible());
            assertTrue(button("#open-search").isDisabled());
            button("#open-search").fire();
            assertFalse(search().isVisible());
            return null;
        });
        gatewayMayAnswer.countDown();
        FxWait.untilTrue(() -> find("#build-another") != null);
        FxTest.onFx(() -> {
            pressCtrlK();
            assertTrue(search().isVisible());
            return null;
        });
    }

    @Test
    void searchStaysClosedWhileAnOrderIsSaved() throws Exception {
        launchWithSlowGateway();
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + dir.resolve("rigsemble.db"));
             Statement s = c.createStatement()) {
            // Saving has to wait for this connection.
            s.execute("BEGIN IMMEDIATE");
            FxTest.onFx(() -> {
                addToCart();
                button("#open-cart").fire();
                button("#cart-checkout").fire();
                typeDetails();
                pressCtrlK();
                assertTrue(search().isVisible());
                button("#continue").fire();
                assertFalse(search().isVisible());
                pressCtrlK();
                assertFalse(search().isVisible());
                assertTrue(button("#open-search").isDisabled());
                return null;
            });
            s.execute("ROLLBACK");
        }
        FxWait.untilTrue(() -> find("#pay") != null);
        FxTest.onFx(() -> {
            assertFalse(button("#open-search").isDisabled());
            return null;
        });
    }

    @Test
    void searchAndCartAreNeverOpenTogether() throws Exception {
        launchWithSlowGateway();
        FxTest.onFx(() -> {
            addToCart();
            button("#open-cart").fire();
            assertTrue(cart().isOpen());
            pressCtrlK();
            assertFalse(cart().isOpen());
            assertTrue(search().isVisible());
            assertSame(search().lookup(".text-field"), scene.getFocusOwner());
            press(KeyCode.ESCAPE);
            assertFalse(search().isVisible());
            assertSame(button("#open-cart"), scene.getFocusOwner());

            pressCtrlK();
            button("#open-cart").fire();
            assertFalse(search().isVisible());
            assertTrue(cart().isOpen());
            assertSame(button("#cart-close"), scene.getFocusOwner());
            press(KeyCode.ESCAPE);
            assertSame(button("#open-cart"), scene.getFocusOwner());

            List<Node> layers = ((StackPane) scene.getRoot()).getChildren();
            assertTrue(layers.indexOf(search()) > layers.indexOf(cart()));
            return null;
        });
    }

    @Test
    void reviewBuildOpensTheFinalBuildScreenAndEditBuildComesBackWithTheSameBuild() throws Exception {
        launchWithSlowGateway();
        FxTest.onFx(() -> {
            Build before = state.getBuild();
            button("#review-build").fire();
            assertNotNull(find("#add-to-cart"), "the final build screen is showing");
            assertNull(find("#review-build"));
            assertSame(before, state.getBuild());

            button("#edit-build").fire();
            assertNotNull(find("#review-build"), "the builder is showing");
            assertNull(find("#add-to-cart"));
            assertSame(before, state.getBuild());
            return null;
        });
    }

    @Test
    void changingAPartThroughSearchOnTheFinalBuildScreenReturnsToTheBuilderWithTheNewPart() throws Exception {
        launchWithSlowGateway();
        FxTest.onFx(() -> {
            assertEquals("psu-750", state.getBuild().psu().id());
            button("#review-build").fire();
            assertNotNull(find("#add-to-cart"));

            chooseInSearch("1000x");
            assertNotNull(find("#review-build"), "search returns to the builder");
            assertNull(find("#add-to-cart"));
            assertEquals("psu-1000", state.getBuild().psu().id());

            button("#review-build").fire();
            assertTrue(text().contains("Corsair RM1000x") || text().contains("RM1000x"), "the new part is shown");
            ((Button) find("#add-to-cart")).fire();
            assertEquals(1, state.cart().itemCount());
            assertEquals("psu-1000", state.cart().lines().getFirst().build().psu().id());
            assertSame(state.getBuild(), state.cart().lines().getFirst().build());
            return null;
        });
    }

    // Steps

    private void toPayment() throws Exception {
        FxTest.onFx(() -> {
            addToCart();
            button("#open-cart").fire();
            button("#cart-checkout").fire();
            typeDetails();
            button("#continue").fire();
            return null;
        });
        FxWait.untilTrue(() -> find("#pay") != null);
    }

    private void addToCart() {
        addToCart(false);
    }

    /** Reviews the build and adds it to the cart with the buttons, from the builder. */
    private void addToCart(boolean tryThreeD) {
        button("#review-build").fire();
        if (tryThreeD && CaseView3D.isSupported()) {
            ((ToggleButton) find("#view-3d")).fire();
            assertNotNull(scene.getRoot().lookup(".case-view-3d"));
        }
        button("#add-to-cart").fire();
        assertEquals("Added", button("#add-to-cart").getText());
        button("#edit-build").fire();
    }

    private void typeDetails() {
        List<String> values = List.of("Test Customer", "name@example.com", "0300 1234567", "12 Test Street", "Lahore");
        for (int i = 0; i < FIELDS.size(); i++) {
            ((TextField) find("#field-" + FIELDS.get(i))).setText(values.get(i));
        }
    }

    private void assertEmptyCheckout() {
        addToCart();
        button("#open-cart").fire();
        button("#cart-checkout").fire();
        for (String field : FIELDS) {
            assertEquals("", ((TextField) find("#field-" + field)).getText(), field);
            assertFalse(find("#error-" + field).isVisible(), field);
        }
        assertTrue(((RadioButton) find("#delivery-STANDARD")).isSelected());
        assertNull(find("#build-another"));
    }

    private void chooseInSearch(String text) {
        pressCtrlK();
        type(text);
        press(KeyCode.ENTER);
        assertFalse(search().isVisible());
    }

    private void choosePayment(String title) {
        layout();
        scene.getRoot().lookupAll(".choice-card").stream().map(RadioButton.class::cast)
                .filter(card -> card.getAccessibleText().startsWith(title)).findFirst().orElseThrow().fire();
    }

    private void type(String text) {
        layout();
        ((TextField) search().lookup(".text-field")).setText(text);
    }

    private void pressCtrlK() {
        Node target = scene.getFocusOwner() == null ? scene.getRoot() : scene.getFocusOwner();
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.K, false, true, false, false));
        layout();
    }

    private void press(KeyCode code) {
        Event.fireEvent(scene.getFocusOwner(),
                new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }

    // What the window shows

    private SearchPalette search() {
        return (SearchPalette) find(".search-palette");
    }

    private CartPanel cart() {
        return (CartPanel) find("#cart-panel").getParent();
    }

    private Button button(String id) {
        return (Button) find(id);
    }

    private Node find(String selector) {
        layout();
        return scene.getRoot().lookup(selector);
    }

    private String text() {
        layout();
        return FxWait.text(scene.getRoot());
    }

    private void layout() {
        scene.getRoot().applyCss();
        scene.getRoot().layout();
    }
}
