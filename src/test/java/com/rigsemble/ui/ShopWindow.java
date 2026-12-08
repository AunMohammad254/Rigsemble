package com.rigsemble.ui;

import com.rigsemble.checkout.OrderService;
import com.rigsemble.order.Cart;
import com.rigsemble.order.CheckoutDetails;
import com.rigsemble.order.DeliveryMethod;
import com.rigsemble.order.EmailStatus;
import com.rigsemble.order.Order;
import com.rigsemble.owner.OwnerSession;
import com.rigsemble.payment.MockPaymentGateway;
import com.rigsemble.storage.Database;
import com.rigsemble.storage.OrderRepository;
import com.rigsemble.storage.OwnerRepository;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.OptionalLong;

/** Test helper: the whole app in a temporary data folder, with a clock the test controls for the owner's session. */
final class ShopWindow implements AutoCloseable {

    static final String PASSWORD = "open sesame";

    final OrderService orders;
    final OwnerSession owner;
    volatile Instant now = Instant.parse("2026-12-08T10:00:00Z");
    AppState state;
    Scene scene;

    private final Path dir;
    private final InstanceLock lock;

    ShopWindow(Path dir) throws Exception {
        this.dir = dir;
        lock = InstanceLock.tryAcquire(dir).orElseThrow();
        Database database = Database.open(dir.resolve("rigsemble.db"));
        MockPaymentGateway gateway = new MockPaymentGateway(Duration.ZERO);
        orders = new OrderService(new OrderRepository(database), gateway, order -> EmailStatus.SENT);
        owner = new OwnerSession(new OwnerRepository(database), () -> now);
        FxTest.onFx(() -> {
            state = new AppState(orders.inventory());
            scene = RigsembleApp.emptyScene();
            RigsembleApp.fill(scene, state, new AppServices(orders, gateway, lock, dir, Optional.empty(), owner));
            return null;
        });
    }

    @Override
    public void close() throws Exception {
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

    /** A paid order for the suggested PC. */
    Order order(DeliveryMethod delivery) {
        return orders.pay(unpaid("Test Customer", "+92 300 1234567", delivery).id());
    }

    void advance(long id) {
        orders.advance(id, orders.allOrders().stream().filter(order -> order.id() == id).findFirst().orElseThrow().status());
    }

    Order unpaid(String name, String phone, DeliveryMethod delivery) {
        Cart cart = new Cart();
        cart.add("Vanguard Pro", Builds.with());
        return orders.submit(OptionalLong.empty(), cart,
                new CheckoutDetails(name, "name@example.com", phone, delivery, "12 Test Street", "Lahore"));
    }

    /** Creates the owner's account if needed and opens the owner's side with the top bar. */
    void signIn() throws Exception {
        if (owner.hasAccount()) {
            owner.signIn(PASSWORD.toCharArray());
        } else {
            owner.create(PASSWORD.toCharArray());
        }
        click("#nav-owner-orders");
    }

    void click(String selector) throws Exception {
        FxTest.onFx(() -> {
            button(selector).fire();
            return null;
        });
    }

    void type(String selector, String text) throws Exception {
        FxTest.onFx(() -> {
            field(selector).setText(text);
            return null;
        });
    }

    void waitForText(String text) throws Exception {
        try {
            FxWait.untilTrue(() -> text().contains(text));
        } catch (AssertionError e) {
            throw new AssertionError("\"" + text + "\" is missing from:\n" + FxTest.onFx(this::text), e);
        }
    }

    void waitFor(String selector) throws Exception {
        FxWait.untilTrue(() -> find(selector) != null && shown(find(selector)));
    }

    // On the JavaFX thread only.

    Node find(String selector) {
        scene.getRoot().applyCss();
        scene.getRoot().layout();
        return scene.lookup(selector);
    }

    Button button(String selector) {
        return (Button) find(selector);
    }

    TextField field(String selector) {
        return (TextField) find(selector);
    }

    String text() {
        scene.getRoot().applyCss();
        scene.getRoot().layout();
        return FxWait.text(scene.getRoot());
    }

    static boolean shown(Node node) {
        return node == null || node.isVisible() && shown(node.getParent());
    }
}
