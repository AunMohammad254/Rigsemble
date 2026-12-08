package com.rigsemble.ui;

import com.rigsemble.build.Build;
import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.Inventory;
import com.rigsemble.checkout.OrderService;
import com.rigsemble.notify.EmailSender;
import com.rigsemble.order.CartLine;
import com.rigsemble.order.CheckoutValidator.Field;
import com.rigsemble.order.DeliveryMethod;
import com.rigsemble.order.EmailStatus;
import com.rigsemble.order.Order;
import com.rigsemble.order.OrderStatus;
import com.rigsemble.owner.OwnerSession;
import com.rigsemble.payment.MockPaymentGateway;
import com.rigsemble.payment.PaymentGateway;
import com.rigsemble.payment.PaymentResult;
import com.rigsemble.storage.Database;
import com.rigsemble.storage.OrderRepository;
import com.rigsemble.storage.OwnerRepository;
import com.rigsemble.ui.PurchaseSession.CheckoutProblem;
import com.rigsemble.ui.PurchaseSession.Payment;
import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.InstantSource;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Cart, checkout, payment and confirmation, with a real database in a temporary folder. */
@Timeout(90)
class PurchaseFlowTest {

    /** Collects the log of the failures these tests cause on purpose, instead of printing it. */
    @RegisterExtension
    final CapturedLog log = new CapturedLog(OrderService.class, PurchaseSession.class);

    @TempDir
    Path dir;

    private final MockPaymentGateway mock = new MockPaymentGateway(Duration.ZERO);
    private final List<String> gatewayCalls = new CopyOnWriteArrayList<>();
    private volatile CountDownLatch gatewayMayAnswer = new CountDownLatch(0);
    private volatile boolean gatewayDown;

    private final List<String> emails = new CopyOnWriteArrayList<>();
    private volatile CountDownLatch emailMayFinish = new CountDownLatch(0);
    private volatile boolean emailFails;
    private volatile EmailStatus emailAnswer = EmailStatus.SENT;

    private AppState state;
    private Navigator navigator;
    private PurchaseSession session;
    private CartPanel cart;
    private Scene scene;
    private InstanceLock lock;
    private OrderRepository orders;

    /** The purchase screens in a scene like the app's, with an empty builder screen. */
    @BeforeEach
    void open() throws Exception {
        lock = InstanceLock.tryAcquire(dir).orElseThrow();
        orders = new OrderRepository(Database.open(dir.resolve("rigsemble.db")));
        PaymentGateway gateway = (number, amount) -> {
            gatewayCalls.add(number + " " + amount);
            await(gatewayMayAnswer);
            return gatewayDown ? PaymentResult.UNAVAILABLE : mock.pay(number, amount);
        };
        EmailSender sender = order -> {
            await(emailMayFinish);
            if (emailFails) {
                throw new IOException("no mail server");
            }
            emails.add(order.number());
            return emailAnswer;
        };
        AppServices services = new AppServices(
                new OrderService(orders, gateway, sender), mock, lock, dir.resolve("outbox"), Optional.empty(),
                new OwnerSession(new OwnerRepository(Database.open(dir.resolve("rigsemble.db"))), InstantSource.system()));
        FxTest.onFx(() -> {
            state = Builds.state();
            navigator = new Navigator();
            navigator.register(Screen.BUILDER, Region::new);
            cart = new CartPanel(state, () -> navigator.show(Screen.CHECKOUT));
            TopBar topBar = new TopBar(state, () -> { }, cart::open);
            topBar.disableProperty().bind(navigator.lockedProperty());
            session = PurchaseSession.install(state, navigator, services);
            scene = new Scene(new StackPane(new BorderPane(navigator.view(), topBar, null, null, null), cart), 1280, 720);
            Theme.apply(scene);
            navigator.show(Screen.BUILDER);
            layout();
            return null;
        });
    }

    @AfterEach
    void close() throws Exception {
        gatewayMayAnswer.countDown();
        emailMayFinish.countDown();
        state.close();
        lock.close();
        FxWait.untilTrue(this::lockIsFree);
    }

    /** True once no background work uses the folder any more. */
    private boolean lockIsFree() throws IOException {
        Optional<InstanceLock> free = InstanceLock.tryAcquire(dir);
        free.ifPresent(InstanceLock::close);
        return free.isPresent();
    }

    // Cart

    @Test
    void emptyCartCannotCheckOut() throws Exception {
        FxTest.onFx(() -> {
            openCart();
            assertTrue(FxWait.text(cart).contains("Your cart is empty."));
            assertTrue(button("#cart-checkout").isDisabled());
            button("#cart-checkout").fire();
            assertEquals(Screen.BUILDER, navigator.currentProperty().get());
            return null;
        });
    }

    @Test
    void cartShowsBuildsAndChangesQuantity() throws Exception {
        FxTest.onFx(() -> {
            add("Vanguard Pro");
            add("Forge Pro");
            openCart();
            assertEquals(400, ((Region) cart.lookup("#cart-panel")).getWidth());
            assertCartSays("Vanguard Pro", "Forge Pro", state.getBuild().part(Category.GPU).name(), "PKR 1,058,000");

            Button more = (Button) cart.lookup(".quantity-more");
            Button fewer = (Button) cart.lookup(".quantity-fewer");
            assertTrue(fewer.isDisabled());
            more.requestFocus();
            for (int i = 0; i < 12; i++) {
                more.fire();
            }
            assertEquals(10, state.cart().lines().getFirst().quantity());
            assertTrue(more.isDisabled());
            assertSame(fewer, scene.getFocusOwner());
            assertEquals("Cart · 11", button("#open-cart").getText());
            fewer.fire();
            assertEquals(9, state.cart().lines().getFirst().quantity());
            assertCartSays("PKR 5,290,000");
            return null;
        });
    }

    @Test
    void theCartCountsStockForAllBuildsTogether() throws Exception {
        FxTest.onFx(() -> {
            Inventory few = Inventory.of(Builds.CATALOG, 3);
            state.refresh(few);
            add("Vanguard Pro");
            add("Forge Pro");
            openCart();
            List<Button> more = cart.lookupAll(".quantity-more").stream().map(Button.class::cast).toList();
            assertFalse(FxWait.text(cart).contains("No more in stock"));
            more.getFirst().fire();
            layout();
            assertEquals(3, state.cart().itemCount());
            assertTrue(more.stream().allMatch(Button::isDisabled), "the builds share their parts");
            assertCartSays("No more in stock");
            assertFalse(button("#cart-checkout").isDisabled());

            few.item("gpu-rtx-4070s").setQuantity(2);
            state.refresh(few);
            openCartAgain();
            assertCartSays("There aren't enough of these parts for your cart: " + state.getBuild().gpu().name());
            assertTrue(button("#cart-checkout").isDisabled());
            ((Button) cart.lookup(".quantity-fewer")).fire();
            layout();
            assertFalse(button("#cart-checkout").isDisabled());
            assertFalse(FxWait.text(cart).contains("aren't enough"));
            return null;
        });
    }

    private void openCartAgain() {
        button("#cart-close").fire();
        openCart();
    }

    @Test
    void removingBuildsKeepsFocusInTheCart() throws Exception {
        FxTest.onFx(() -> {
            add("Vanguard Pro");
            add("Forge Pro");
            openCart();
            Button remove = (Button) cart.lookup(".cart-remove");
            remove.requestFocus();
            remove.fire();
            layout();
            assertEquals(List.of("Forge Pro"), state.cart().lines().stream().map(CartLine::name).toList());
            assertSame(cart.lookup(".cart-remove"), scene.getFocusOwner());
            ((Button) cart.lookup(".cart-remove")).fire();
            layout();
            assertCartSays("Your cart is empty.");
            assertSame(button("#cart-close"), scene.getFocusOwner());
            assertTrue(button("#cart-checkout").isDisabled());
            press(KeyCode.TAB, false);
            assertSame(button("#cart-close"), scene.getFocusOwner());
            return null;
        });
    }

    @Test
    void cartKeepsFocusInsideAndReturnsItOnClose() throws Exception {
        FxTest.onFx(() -> {
            add("Vanguard Pro");
            openCart();
            assertSame(button("#cart-close"), scene.getFocusOwner());
            press(KeyCode.TAB, true);
            assertSame(button("#cart-checkout"), scene.getFocusOwner());
            assertTrue(BuilderUi.showsRing(button("#cart-checkout")));
            press(KeyCode.TAB, false);
            assertSame(button("#cart-close"), scene.getFocusOwner());
            for (KeyCode key : List.of(KeyCode.TAB, KeyCode.LEFT, KeyCode.UP, KeyCode.DOWN, KeyCode.RIGHT)) {
                for (int i = 0; i < 8; i++) {
                    press(key, false);
                    assertTrue(inCart(scene.getFocusOwner()), key + " left the cart");
                }
            }
            press(KeyCode.ESCAPE, false);
            assertFalse(cart.isOpen());
            assertSame(button("#open-cart"), scene.getFocusOwner());

            openCart();
            button("#cart-close").fire();
            assertFalse(cart.isOpen());
            assertSame(button("#open-cart"), scene.getFocusOwner());

            openCart();
            click(cart.lookup("#cart-panel"));
            assertTrue(cart.isOpen(), "a click inside must not close the cart");
            click(cart.lookup("#cart-scrim"));
            assertFalse(cart.isOpen());
            return null;
        });
    }

    // Checkout

    @Test
    void errorsShowBesideFields() throws Exception {
        FxTest.onFx(() -> {
            add("Vanguard Pro");
            openCart();
            button("#cart-checkout").fire();
            layout();
            assertFalse(cart.isOpen());
            assertSame(field(Field.FULL_NAME), scene.getFocusOwner());

            field(Field.FULL_NAME).setText("Test Customer");
            field(Field.EMAIL).setText("not an email");
            field(Field.CITY).setText("Multan");
            select(DeliveryMethod.EXPRESS);
            button("#continue").fire();
            layout();

            assertNull(error(Field.FULL_NAME));
            assertEquals("Enter an email like name@example.com", error(Field.EMAIL));
            assertEquals("Enter a mobile number like 0300 1234567", error(Field.PHONE));
            assertEquals("Enter your delivery address", error(Field.ADDRESS));
            assertEquals("Express is only available in Lahore, Karachi and Islamabad", error(Field.CITY));
            assertSame(field(Field.EMAIL), scene.getFocusOwner());
            assertEquals("Error: Enter an email like name@example.com", field(Field.EMAIL).getAccessibleHelp());
            assertEquals("not an email", field(Field.EMAIL).getText());
            assertEquals("Test Customer", field(Field.FULL_NAME).getText());
            assertEquals(Screen.CHECKOUT, navigator.currentProperty().get());

            field(Field.EMAIL).setText("name@example.com");
            assertNull(error(Field.EMAIL));
            assertNull(field(Field.EMAIL).getAccessibleHelp());
            assertEquals("Enter a mobile number like 0300 1234567", error(Field.PHONE));
            select(DeliveryMethod.STANDARD);
            assertNull(error(Field.CITY));
            field(Field.FULL_NAME).setText("");
            assertNull(error(Field.FULL_NAME), "new errors wait for the next submit");
            return null;
        });
        assertEquals(0, countOrders());
    }

    @Test
    void firstInvalidFieldIsScrolledIntoView() throws Exception {
        FxTest.onFx(() -> {
            add("Vanguard Pro");
            navigator.show(Screen.CHECKOUT);
            Node checkout = navigator.view().getChildren().getFirst();
            navigator.view().getChildren().clear();
            StackPane root = new StackPane(checkout);
            scene = new Scene(root, 1280, 320);
            Theme.apply(scene);
            layout();
            ScrollPane scroll = (ScrollPane) scene.lookup(".scroll-pane");

            scroll.setVvalue(1);
            button("#continue").fire();
            assertInside(scroll, scene.lookup("#error-FULL_NAME"));
            assertInside(scroll, field(Field.FULL_NAME));

            field(Field.FULL_NAME).setText("Test Customer");
            field(Field.EMAIL).setText("name@example.com");
            field(Field.PHONE).setText("0300 1234567");
            scroll.setVvalue(0);
            button("#continue").fire();
            assertSame(field(Field.ADDRESS), scene.getFocusOwner());
            assertInside(scroll, field(Field.ADDRESS));
            assertInside(scroll, scene.lookup("#error-ADDRESS"));
            return null;
        });
    }

    private void assertInside(ScrollPane scroll, Node node) {
        layout();
        Bounds view = scroll.localToScene(scroll.getLayoutBounds());
        Bounds bounds = node.localToScene(node.getLayoutBounds());
        assertTrue(bounds.getMinY() >= view.getMinY() && bounds.getMaxY() <= view.getMaxY(), bounds + " in " + view);
    }

    @Test
    void everyFieldHasALabel() throws Exception {
        FxTest.onFx(() -> {
            checkout();
            for (Field field : Field.values()) {
                assertTrue(scene.getRoot().lookupAll(".field-label").stream()
                        .anyMatch(label -> ((Label) label).getLabelFor() == field(field)), field.name());
            }
            return null;
        });
    }

    @Test
    void arrowKeysChooseDeliveryAndKeepTheFocusRing() throws Exception {
        FxTest.onFx(() -> {
            checkout();
            scene.lookup("#delivery-STANDARD").requestFocus();
            press(KeyCode.LEFT, false);
            RadioButton pickup = (RadioButton) scene.lookup("#delivery-PICKUP");
            assertTrue(pickup.isSelected());
            assertSame(pickup, scene.getFocusOwner());
            assertTrue(BuilderUi.showsRing(pickup));
            assertFalse(shown(field(Field.ADDRESS)));
            press(KeyCode.RIGHT, false);
            assertFalse(BuilderUi.showsRing(pickup));
            assertTrue(shown(field(Field.ADDRESS)));
            return null;
        });
    }

    @Test
    void pickupHidesAddress() throws Exception {
        FxTest.onFx(() -> {
            checkout();
            assertScreenSays("PKR 529,000");
            select(DeliveryMethod.EXPRESS);
            assertScreenSays("PKR 530,500");
            select(DeliveryMethod.PICKUP);
            assertFalse(shown(field(Field.ADDRESS)));
            assertFalse(shown(field(Field.CITY)));
            select(DeliveryMethod.STANDARD);
            assertTrue(shown(field(Field.ADDRESS)));
            assertEquals("12 Test Street", field(Field.ADDRESS).getText());
            assertEquals("Lahore", field(Field.CITY).getText());
            select(DeliveryMethod.PICKUP);
            button("#continue").fire();
            return null;
        });
        FxWait.until(navigator.currentProperty(), Screen.PAYMENT);
        assertEquals(DeliveryMethod.PICKUP, order().details().delivery());
        assertEquals("", order().details().address());
        FxTest.onFx(() -> {
            button("#back-to-checkout").fire();
            assertEquals("Test Customer", field(Field.FULL_NAME).getText());
            assertTrue(((RadioButton) scene.lookup("#delivery-PICKUP")).isSelected());
            select(DeliveryMethod.STANDARD);
            assertEquals("12 Test Street", field(Field.ADDRESS).getText());
            return null;
        });
    }

    @Test
    void changedCartUpdatesTheSameOrder() throws Exception {
        toPayment();
        FxTest.onFx(() -> {
            openCart();
            ((Button) cart.lookup(".quantity-more")).fire();
            layout();
            assertEquals(Screen.CHECKOUT, navigator.currentProperty().get(), "the order no longer matches the cart");
            assertTrue(cart.isOpen());
            assertTrue(inCart(scene.getFocusOwner()), "the screen behind took the focus");
            ((Button) cart.lookup(".quantity-more")).fire();
            assertScreenSays("PKR 1,587,000");
            press(KeyCode.ESCAPE, false);
            assertEquals("Test Customer", field(Field.FULL_NAME).getText());
            button("#continue").fire();
            return null;
        });
        FxWait.until(navigator.currentProperty(), Screen.PAYMENT);
        assertEquals(1, countOrders());
        assertEquals(3, order().lines().getFirst().quantity());
    }

    @Test
    void emptyingTheCartReturnsToTheBuilder() throws Exception {
        toPayment();
        FxTest.onFx(() -> {
            openCart();
            ((Button) cart.lookup(".cart-remove")).fire();
            assertEquals(Screen.BUILDER, navigator.currentProperty().get());
            button("#cart-close").fire();
            add("Forge Pro");
            navigator.show(Screen.CHECKOUT);
            openCart();
            ((Button) cart.lookup(".cart-remove")).fire();
            assertEquals(Screen.BUILDER, navigator.currentProperty().get());
            add("Prism Pro");
            navigator.show(Screen.CHECKOUT);
            button("#continue").fire();
            return null;
        });
        FxWait.until(navigator.currentProperty(), Screen.PAYMENT);
        assertEquals(1, countOrders());
        assertEquals("Prism Pro", order().lines().getFirst().name());
    }

    @Test
    void storageErrorAtCheckoutKeepsWhatWasTyped() throws Exception {
        sql("CREATE TRIGGER broken BEFORE INSERT ON orders BEGIN SELECT RAISE(ABORT, 'disk'); END");
        FxTest.onFx(() -> {
            checkout();
            button("#continue").fire();
            assertTrue(button("#continue").isDisabled());
            assertTrue(button("#open-cart").isDisabled());
            return null;
        });
        FxWait.until(session.checkoutProblemProperty(), CheckoutProblem.NOT_SAVED);
        FxTest.onFx(() -> {
            layout();
            assertEquals(Screen.CHECKOUT, navigator.currentProperty().get());
            assertScreenSays("We couldn't save your order. Your details are still here, so you can try again.");
            assertEquals("Test Customer", field(Field.FULL_NAME).getText());
            assertFalse(button("#open-cart").isDisabled());
            assertSame(button("#continue"), scene.getFocusOwner());
            return null;
        });
        sql("DROP TRIGGER broken");
        FxTest.onFx(() -> {
            button("#continue").fire();
            return null;
        });
        FxWait.until(navigator.currentProperty(), Screen.PAYMENT);
        assertEquals(1, countOrders());
    }

    // Payment

    @Test
    void declineThenApprove() throws Exception {
        toPayment();
        FxTest.onFx(() -> {
            assertScreenSays("Test payment: no money is taken");
            choose("Decline");
            button("#pay").fire();
            return null;
        });
        FxWait.until(session.paymentProperty(), Payment.DECLINED);
        FxTest.onFx(() -> {
            assertScreenSays("Payment was declined. No money was taken. You can try again.");
            assertEquals(1, state.cart().itemCount());
            assertFalse(button("#back-to-checkout").isDisabled());
            choose("Connection problem");
            button("#pay").fire();
            return null;
        });
        FxWait.until(session.paymentProperty(), Payment.UNAVAILABLE);
        FxTest.onFx(() -> {
            assertScreenSays("Couldn't reach the payment service. Your order is saved, so you can try again.");
            assertEquals(1, state.cart().itemCount());
            choose("Approve");
            button("#pay").fire();
            return null;
        });
        FxWait.until(session.emailProperty(), EmailStatus.SENT);
        FxTest.onFx(() -> {
            assertEquals(Screen.CONFIRMATION, navigator.currentProperty().get());
            assertEquals(0, state.cart().itemCount());
            assertEquals("Cart · 0", button("#open-cart").getText());
            assertTrue(state.currentOrderId().isEmpty());
            assertScreenSays("RS-000001", "Vanguard Pro", state.getBuild().part(Category.GPU).name(), "Standard",
                    "12 Test Street", "PKR 529,000", "Confirmation sent to name@example.com");
            state.setBuild(Builds.with("gpu-rtx-4090"));
            button("#build-another").fire();
            assertEquals(Screen.BUILDER, navigator.currentProperty().get());
            assertEquals(Build.empty(), state.getBuild());
            return null;
        });
        assertEquals(1, countOrders());
        assertEquals(OrderStatus.PAID, order().status());
        assertEquals(List.of("RS-000001"), emails);
    }

    @Test
    void doubleClickPaysOnce() throws Exception {
        toPayment();
        gatewayMayAnswer = new CountDownLatch(1);
        FxTest.onFx(() -> {
            button("#pay").fire();
            button("#pay").fire();
            session.pay();
            assertTrue(button("#pay").isDisabled());
            assertTrue(button("#back-to-checkout").isDisabled());
            assertTrue(navigator.lockedProperty().get());
            assertTrue(button("#open-cart").isDisabled());
            assertTrue(button("#open-search").isDisabled());
            assertTrue(navigator.view().lookup(".choice-card").isDisabled());
            assertScreenSays("Processing payment…");
            navigator.show(Screen.BUILDER);
            assertEquals(Screen.PAYMENT, navigator.currentProperty().get(), "leaving is blocked while processing");
            assertTrue(button("#pay").isDisabled());
            return null;
        });
        gatewayMayAnswer.countDown();
        FxWait.until(session.emailProperty(), EmailStatus.SENT);
        assertEquals(List.of("RS-000001 529000"), gatewayCalls);
        assertEquals(List.of("RS-000001"), emails);
        assertEquals(1, countOrders());
    }

    @Test
    void unsavedPaymentCannotBeLeftUntilItIsChecked() throws Exception {
        String message = "We couldn't save the payment result. Choose Try again to check it. You won't be charged twice.";
        toPayment();
        sql("CREATE TRIGGER broken BEFORE UPDATE ON orders BEGIN SELECT RAISE(ABORT, 'disk'); END");
        FxTest.onFx(() -> {
            button("#pay").fire();
            return null;
        });
        FxWait.until(session.paymentProperty(), Payment.UNSAVED);
        FxTest.onFx(() -> {
            assertScreenSays(message);
            assertFalse(shown(button("#back-to-checkout")));
            assertTrue(button("#open-cart").isDisabled());
            assertEquals("Try again", button("#pay").getText());
            assertEquals(1, state.cart().itemCount());
            navigator.show(Screen.CHECKOUT);
            assertEquals(Screen.PAYMENT, navigator.currentProperty().get());
            assertFalse(shown(button("#back-to-checkout")));
            return null;
        });
        assertEquals(OrderStatus.AWAITING_PAYMENT, order().status());
        String logged = log.text();
        assertTrue(logged.contains("StorageException: Could not save the order"), logged);
        for (String detail : List.of("Test Customer", "name@example.com", "0300", "12 Test Street")) {
            assertFalse(logged.contains(detail), logged);
        }

        // The order may already be charged, so "no answer" must not unlock it either.
        gatewayDown = true;
        FxTest.onFx(() -> {
            button("#pay").fire();
            return null;
        });
        FxWait.until(session.paymentProperty(), Payment.UNCONFIRMED);
        FxTest.onFx(() -> {
            assertScreenSays("We still can't confirm your payment. Try again in a moment. You won't be charged twice.");
            assertFalse(shown(button("#back-to-checkout")));
            assertTrue(navigator.lockedProperty().get());
            assertTrue(button("#open-cart").isDisabled());
            return null;
        });

        gatewayDown = false;
        sql("DROP TRIGGER broken");
        FxTest.onFx(() -> {
            button("#pay").fire();
            return null;
        });
        FxWait.until(navigator.currentProperty(), Screen.CONFIRMATION);
        FxTest.onFx(() -> {
            assertFalse(button("#open-cart").isDisabled());
            assertEquals(0, state.cart().itemCount());
            return null;
        });
        assertEquals(OrderStatus.PAID, order().status());
        assertEquals(1, countOrders());
    }

    @Test
    void missingOrderUnlocksAndGoesBackToCheckout() throws Exception {
        String message = "We couldn't find that order. Please submit it again.";
        toPayment();
        sql("DELETE FROM orders");
        FxTest.onFx(() -> {
            button("#pay").fire();
            return null;
        });
        FxWait.until(navigator.currentProperty(), Screen.CHECKOUT);
        FxTest.onFx(() -> {
            assertScreenSays(message);
            assertFalse(navigator.lockedProperty().get());
            assertTrue(state.currentOrderId().isEmpty());
            assertEquals(1, state.cart().itemCount());
            assertEquals("Test Customer", field(Field.FULL_NAME).getText());
            assertSame(button("#continue"), scene.getFocusOwner());
            button("#continue").fire();
            return null;
        });
        FxWait.until(navigator.currentProperty(), Screen.PAYMENT);
        assertEquals(List.of(), gatewayCalls);

        // The same when the order goes missing before it is submitted again.
        sql("DELETE FROM orders");
        FxTest.onFx(() -> {
            button("#back-to-checkout").fire();
            assertFalse(FxWait.text(navigator.view()).contains(message), "the old message is gone");
            button("#continue").fire();
            return null;
        });
        FxWait.until(session.checkoutProblemProperty(), CheckoutProblem.ORDER_MISSING);
        FxTest.onFx(() -> {
            assertScreenSays(message);
            button("#continue").fire();
            return null;
        });
        FxWait.until(navigator.currentProperty(), Screen.PAYMENT);
        assertEquals(1, countOrders());
    }

    @Test
    void aSoldOutPartIsNamedAtCheckoutAndNothingIsCharged() throws Exception {
        String message = "Corsair RM750e is sold out or there aren't enough. Change your cart to continue.";
        toPayment();
        sql("UPDATE parts SET stock = 0 WHERE id = 'psu-750'");
        FxTest.onFx(() -> {
            button("#pay").fire();
            return null;
        });
        FxWait.until(navigator.currentProperty(), Screen.CHECKOUT);
        FxTest.onFx(() -> {
            assertScreenSays(message);
            assertFalse(navigator.lockedProperty().get());
            assertEquals(1, state.cart().itemCount());
            button("#continue").fire();
            return null;
        });
        FxWait.until(session.savingProperty(), false);
        FxTest.onFx(() -> {
            assertScreenSays(message);
            assertEquals(Screen.CHECKOUT, navigator.currentProperty().get());
            return null;
        });
        assertEquals(List.of(), gatewayCalls);
        sql("UPDATE parts SET stock = 1 WHERE id = 'psu-750'");
        FxTest.onFx(() -> {
            button("#continue").fire();
            return null;
        });
        FxWait.until(navigator.currentProperty(), Screen.PAYMENT);
        assertEquals(1, countOrders());
    }

    @Test
    void missingOrderThatMayBeChargedStaysLocked() throws Exception {
        toPayment();
        sql("CREATE TRIGGER broken BEFORE UPDATE ON orders BEGIN SELECT RAISE(ABORT, 'disk'); END");
        FxTest.onFx(() -> {
            button("#pay").fire();
            return null;
        });
        FxWait.until(session.paymentProperty(), Payment.UNSAVED);
        sql("DELETE FROM orders");
        FxTest.onFx(() -> {
            button("#pay").fire();
            return null;
        });
        FxWait.until(session.paymentProperty(), Payment.UNSAVED);
        assertTrue(navigator.lockedProperty().get());
    }

    @Test
    void closingDuringAPaymentLeavesTheOrderSavedAndUnpaid() throws Exception {
        toPayment();
        Order before = order();
        gatewayDown = true;
        closeDuringPayment();
        assertEquals(OrderStatus.AWAITING_PAYMENT, order().status());
        assertEquals(before.lines(), order().lines());
        assertEquals(before.details(), order().details());
    }

    @Test
    void approvalThatArrivesWhileClosingIsSaved() throws Exception {
        toPayment();
        Order before = order();
        closeDuringPayment();
        assertEquals(OrderStatus.PAID, order().status());
        assertEquals(before.lines(), order().lines());
        assertEquals(List.of(1L), orders.awaitingEmail().stream().map(Order::id).toList(), "emailed on the next start");
    }

    /** Closes the app while the gateway is thinking. Closing interrupts it, and then it answers. */
    private void closeDuringPayment() throws Exception {
        gatewayMayAnswer = new CountDownLatch(1);
        FxTest.onFx(() -> {
            button("#pay").fire();
            return null;
        });
        FxWait.untilTrue(() -> !gatewayCalls.isEmpty());
        FxTest.onFx(() -> {
            state.close();
            lock.close();
            return null;
        });
        FxWait.untilTrue(this::lockIsFree);
        assertEquals(1, countOrders());
    }

    @Test
    void everyClearAnswerUnlocksNavigation() throws Exception {
        toPayment();
        for (String answer : List.of("Decline", "Connection problem", "Approve")) {
            gatewayMayAnswer = new CountDownLatch(1);
            FxTest.onFx(() -> {
                choose(answer);
                button("#pay").fire();
                assertTrue(navigator.lockedProperty().get(), answer);
                return null;
            });
            gatewayMayAnswer.countDown();
            FxWait.until(navigator.lockedProperty(), false);
            FxTest.onFx(() -> {
                assertFalse(button("#open-search").isDisabled(), answer);
                assertFalse(button("#open-cart").isDisabled(), answer);
                return null;
            });
        }
        FxTest.onFx(() -> {
            navigator.show(Screen.BUILDER);
            assertEquals(Screen.BUILDER, navigator.currentProperty().get());
            return null;
        });
    }

    @Test
    void decliningAfterAnUnsavedResultUnlocksNavigation() throws Exception {
        toPayment();
        sql("CREATE TRIGGER broken BEFORE UPDATE ON orders BEGIN SELECT RAISE(ABORT, 'disk'); END");
        FxTest.onFx(() -> {
            choose("Decline");
            button("#pay").fire();
            return null;
        });
        FxWait.until(session.paymentProperty(), Payment.UNSAVED);
        sql("DROP TRIGGER broken");
        FxTest.onFx(() -> {
            assertTrue(navigator.lockedProperty().get());
            button("#pay").fire();
            return null;
        });
        FxWait.until(session.paymentProperty(), Payment.DECLINED);
        FxTest.onFx(() -> {
            button("#back-to-checkout").fire();
            assertEquals(Screen.CHECKOUT, navigator.currentProperty().get());
            return null;
        });
    }

    // Confirmation

    @Test
    void failedEmailOffersResend() throws Exception {
        emailFails = true;
        emailMayFinish = new CountDownLatch(1);
        toConfirmation();
        FxTest.onFx(() -> {
            assertScreenSays("Sending confirmation…");
            assertFalse(shown(button("#resend")));
            return null;
        });
        emailMayFinish.countDown();
        FxWait.until(session.emailProperty(), EmailStatus.FAILED);
        assertEquals(OrderStatus.PAID, order().status());
        emailFails = false;
        FxTest.onFx(() -> {
            assertScreenSays("The email couldn't be sent. Your order is safe.");
            assertTrue(shown(button("#resend")));
            button("#resend").fire();
            button("#resend").fire();
            return null;
        });
        FxWait.until(session.emailProperty(), EmailStatus.SENT);
        FxTest.onFx(() -> {
            assertScreenSays("Confirmation sent to name@example.com");
            assertFalse(shown(button("#resend")));
            return null;
        });
        assertEquals(List.of("RS-000001"), emails);
    }

    @Test
    void paidOrderClearsTheCustomersDetails() throws Exception {
        FxTest.onFx(() -> {
            session.deliveryProperty().set(DeliveryMethod.EXPRESS);
            return null;
        });
        toConfirmation();
        FxWait.until(session.emailProperty(), EmailStatus.SENT);
        FxTest.onFx(() -> {
            assertScreenSays("Test Customer", "12 Test Street", "0300 1234567", "Express");
            button("#build-another").fire();
            assertNull(session.order());
            assertEmptyCheckout();
            return null;
        });
    }

    /** Search in the top bar leaves this way too. */
    @Test
    void detailsAreClearedHoweverTheConfirmationIsLeft() throws Exception {
        toConfirmation();
        FxWait.until(session.emailProperty(), EmailStatus.SENT);
        FxTest.onFx(() -> {
            navigator.show(Screen.BUILDER);
            assertNull(session.order());
            assertEmptyCheckout();
            return null;
        });
    }

    @Test
    void completedOrderIsKeptUntilItsEmailIsFinished() throws Exception {
        emailMayFinish = new CountDownLatch(1);
        toConfirmation();
        FxTest.onFx(() -> {
            button("#build-another").fire();
            assertEquals("RS-000001", session.order().number());
            assertEmptyCheckout();
            return null;
        });
        emailMayFinish.countDown();
        FxWait.untilTrue(() -> session.order() == null);
        assertEquals(EmailStatus.SENT, order().emailStatus());
    }

    @Test
    void lateEmailDoesNotDropTheNextOrder() throws Exception {
        emailMayFinish = new CountDownLatch(1);
        toConfirmation();
        FxTest.onFx(() -> {
            button("#build-another").fire();
            return null;
        });
        toPayment();
        emailMayFinish.countDown();
        FxWait.untilTrue(() -> order().emailStatus() == EmailStatus.SENT);
        FxTest.onFx(() -> {
            button("#pay").fire();
            return null;
        });
        FxWait.until(navigator.currentProperty(), Screen.CONFIRMATION);
        FxWait.until(session.emailProperty(), EmailStatus.SENT);
        FxTest.onFx(() -> {
            assertScreenSays("RS-000002");
            return null;
        });
        assertEquals(List.of("RS-000001", "RS-000002"), emails);
    }

    private void assertEmptyCheckout() {
        add("Forge Pro");
        navigator.show(Screen.CHECKOUT);
        for (Field field : Field.values()) {
            assertEquals("", field(field).getText(), field.name());
            assertNull(error(field), field.name());
        }
        assertTrue(((RadioButton) scene.lookup("#delivery-STANDARD")).isSelected());
    }

    @Test
    void outboxMessageNamesTheFile() throws Exception {
        emailAnswer = EmailStatus.SAVED_TO_OUTBOX;
        toConfirmation();
        FxWait.until(session.emailProperty(), EmailStatus.SAVED_TO_OUTBOX);
        FxTest.onFx(() -> {
            assertScreenSays("Email isn't set up, so the confirmation was saved to "
                    + dir.resolve("outbox").resolve("RS-000001.eml"));
            return null;
        });
    }

    @Test
    void oldScreensAreNotKeptInMemory() throws Exception {
        toPayment();
        List<WeakReference<Node>> old = FxTest.onFx(() -> {
            WeakReference<Node> payment = new WeakReference<>(navigator.view().getChildren().getFirst());
            navigator.show(Screen.CHECKOUT);
            layout();
            WeakReference<Node> checkout = new WeakReference<>(navigator.view().getChildren().getFirst());
            navigator.show(Screen.BUILDER);
            // The scene keeps its focused and changed nodes until the next frame. Without a window there are no
            // frames, so draw one.
            button("#open-cart").requestFocus();
            scene.snapshot(null);
            return List.of(payment, checkout);
        });
        FxWait.untilTrue(() -> {
            System.gc();
            return old.stream().allMatch(screen -> screen.get() == null);
        });
    }

    // Steps

    private void add(String name) {
        state.cart().add(name, Builds.with());
        state.cartChanged();
    }

    private void openCart() {
        button("#open-cart").fire();
        layout();
        assertTrue(cart.isOpen());
    }

    /** One build in the cart and valid details typed at checkout. */
    private void checkout() {
        add("Vanguard Pro");
        navigator.show(Screen.CHECKOUT);
        layout();
        field(Field.FULL_NAME).setText("Test Customer");
        field(Field.EMAIL).setText("name@example.com");
        field(Field.PHONE).setText("0300 1234567");
        field(Field.ADDRESS).setText("12 Test Street");
        field(Field.CITY).setText("Lahore");
    }

    private void toPayment() throws Exception {
        FxTest.onFx(() -> {
            checkout();
            button("#continue").fire();
            return null;
        });
        FxWait.until(navigator.currentProperty(), Screen.PAYMENT);
        FxTest.onFx(() -> {
            layout();
            return null;
        });
    }

    private void toConfirmation() throws Exception {
        toPayment();
        FxTest.onFx(() -> {
            button("#pay").fire();
            return null;
        });
        FxWait.until(navigator.currentProperty(), Screen.CONFIRMATION);
    }

    private void choose(String title) {
        navigator.view().lookupAll(".choice-card").stream().map(RadioButton.class::cast)
                .filter(card -> card.getAccessibleText().startsWith(title)).findFirst().orElseThrow().fire();
    }

    private void select(DeliveryMethod delivery) {
        ((RadioButton) scene.lookup("#delivery-" + delivery)).fire();
    }

    // What the screen shows

    /** Lays out first, because scroll panes add their content to the scene only then. */
    private Button button(String id) {
        layout();
        return (Button) scene.lookup(id);
    }

    private TextField field(Field field) {
        layout();
        return (TextField) scene.lookup("#field-" + field);
    }

    /** The error shown beside the field, or null. */
    private String error(Field field) {
        Label label = (Label) scene.lookup("#error-" + field);
        return label.isVisible() ? label.getText() : null;
    }

    private void assertScreenSays(String... parts) {
        layout();
        assertSays(navigator.view(), parts);
    }

    private void assertCartSays(String... parts) {
        assertSays(cart, parts);
    }

    private static void assertSays(Node node, String... parts) {
        String text = FxWait.text(node);
        for (String part : parts) {
            assertTrue(text.contains(part), "\"" + part + "\" is missing from:\n" + text);
        }
    }

    private static boolean shown(Node node) {
        for (Node n = node; n != null; n = n.getParent()) {
            if (!n.isVisible()) {
                return false;
            }
        }
        return true;
    }

    private boolean inCart(Node node) {
        for (Node n = node; n != null; n = n.getParent()) {
            if (n == cart) {
                return true;
            }
        }
        return false;
    }

    private void press(KeyCode code, boolean shift) {
        Event.fireEvent(scene.getFocusOwner(),
                new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, shift, false, false, false));
    }

    private static void click(Node node) {
        Event.fireEvent(node, new MouseEvent(MouseEvent.MOUSE_CLICKED, 5, 5, 5, 5, MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, true, null));
    }

    private void layout() {
        scene.getRoot().applyCss();
        scene.getRoot().layout();
    }

    // What is stored

    private Order order() {
        return orders.find(1).orElseThrow();
    }

    private void sql(String statement) throws SQLException {
        try (Connection c = connect(); Statement s = c.createStatement()) {
            s.execute(statement);
        }
    }

    private long countOrders() throws SQLException {
        try (Connection c = connect(); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM orders")) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private Connection connect() throws SQLException {
        return DriverManager.getConnection("jdbc:sqlite:" + dir.resolve("rigsemble.db"));
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(20, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
