package com.rigsemble.ui;

import com.rigsemble.build.Build;
import com.rigsemble.order.Cart;
import com.rigsemble.order.CheckoutDetails;
import com.rigsemble.order.DeliveryMethod;
import com.rigsemble.order.EmailStatus;
import com.rigsemble.order.Order;
import com.rigsemble.order.OrderLine;
import com.rigsemble.order.OrderStatus;
import com.rigsemble.payment.MockPaymentGateway;
import com.rigsemble.storage.Database;
import com.rigsemble.storage.OrderRepository;
import com.rigsemble.storage.StorageException;
import com.rigsemble.ui.AppStartup.Phase;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.NativeLibraryNotFoundException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Starting the app in a temporary data folder. No test has valid email settings, so nothing is really sent. */
@Timeout(90)
class AppStartupTest {

    /** The app without a real window. */
    private static final class Window {
        Scene scene;
        AppStartup startup;
        AppState state;

        /** Lays out first, because scroll panes add their content to the scene only then. */
        String text() {
            layout();
            return FxWait.text(scene.getRoot());
        }

        Button button(String id) {
            layout();
            return (Button) scene.lookup(id);
        }

        void type(String fieldId, String text) {
            ((TextField) scene.lookup(fieldId)).setText(text);
        }

        void layout() {
            scene.getRoot().applyCss();
            scene.getRoot().layout();
        }
    }

    /** Collects the log of the failures these tests cause on purpose, instead of printing it. */
    @RegisterExtension
    final CapturedLog log = new CapturedLog(AppStartup.class);

    @TempDir
    Path temp;

    private final List<Window> windows = new ArrayList<>();

    private Window launch(Path dir) throws Exception {
        return launch(dir, Database::open, () -> { });
    }

    /** @param beforeShow runs just before the app is shown */
    private Window launch(Path dir, Function<Path, Database> openDatabase, Runnable beforeShow) throws Exception {
        return FxTest.onFx(() -> {
            Window w = new Window();
            w.scene = RigsembleApp.emptyScene();
            w.startup = new AppStartup(dir, new MockPaymentGateway(Duration.ZERO), (StackPane) w.scene.getRoot(),
                    openDatabase, (state, services) -> {
                        beforeShow.run();
                        w.state = state;
                        RigsembleApp.fill(w.scene, state, services);
                    });
            windows.add(w);
            w.startup.open();
            w.layout();
            return w;
        });
    }

    @AfterEach
    void closeWindows() throws Exception {
        FxTest.onFx(() -> {
            windows.forEach(w -> w.startup.close());
            return null;
        });
        // Background work may still be using the folder that JUnit is about to delete.
        FxWait.untilTrue(() -> lockIsFree(temp));
    }

    private static boolean lockIsFree(Path dir) throws Exception {
        Optional<InstanceLock> lock = InstanceLock.tryAcquire(dir);
        lock.ifPresent(InstanceLock::close);
        return lock.isPresent();
    }

    private Path data() {
        return temp.resolve("rigsemble.db");
    }

    @Test
    void opensTheDataFileAndShowsTheBuilder() throws Exception {
        Window w = launch(temp);
        FxWait.until(w.startup.phaseProperty(), Phase.READY);
        FxTest.onFx(() -> {
            w.layout();
            assertNotNull(w.button("#open-cart"));
            assertNull(w.button("#try-again"));
            assertNotNull(w.scene.lookup(".part.gpu"), "the builder is showing");
            return null;
        });
        assertTrue(Files.size(data()) > 0);
    }

    @Test
    void partsComeFromTheDataFile() throws Exception {
        Database.open(data());
        try (var c = java.sql.DriverManager.getConnection("jdbc:sqlite:" + data()); var s = c.createStatement()) {
            s.execute("UPDATE parts SET price_pkr = price_pkr + 1000 WHERE id = 'gpu-rtx-4090'");
        }
        Window w = launch(temp);
        FxWait.until(w.startup.phaseProperty(), Phase.READY);
        long sample = Builds.CATALOG.byId("gpu-rtx-4090").pricePkr();
        assertEquals(sample + 1000, w.state.catalog().byId("gpu-rtx-4090").pricePkr());
    }

    @Test
    void sendsWaitingEmailsAfterOpening() throws Exception {
        OrderRepository orders = new OrderRepository(Database.open(data()));
        Cart cart = new Cart();
        cart.add("Vanguard Pro", Build.starter(Builds.CATALOG));
        Order order = orders.create(new CheckoutDetails("Test Customer", "name@example.com", "0300 1234567",
                DeliveryMethod.PICKUP, "", ""), cart.lines().stream().map(OrderLine::from).toList());
        orders.save(order.withStatus(OrderStatus.PAID));

        launch(temp);
        FxWait.untilTrue(() -> orders.find(order.id()).orElseThrow().emailStatus() == EmailStatus.SAVED_TO_OUTBOX);
        assertTrue(Files.exists(temp.resolve("outbox").resolve("RS-000001.eml")));
    }

    @Test
    void damagedDataFileCanBeRetriedAfterRepair() throws Exception {
        Files.writeString(data(), "this is not a database ".repeat(200));
        Window w = launch(temp);
        FxWait.until(w.startup.phaseProperty(), Phase.CANT_OPEN);
        FxTest.onFx(() -> {
            w.layout();
            assertTrue(w.text().contains("Rigsemble can't open its data file"), w.text());
            assertTrue(w.text().contains(data().toString()), w.text());
            assertSame(w.button("#try-again"), w.scene.getFocusOwner());
            w.button("#try-again").fire();
            assertEquals(Phase.OPENING, w.startup.phaseProperty().get());
            return null;
        });
        FxWait.until(w.startup.phaseProperty(), Phase.CANT_OPEN);
        Files.delete(data());
        FxTest.onFx(() -> {
            w.button("#try-again").fire();
            return null;
        });
        FxWait.until(w.startup.phaseProperty(), Phase.READY);
        FxTest.onFx(() -> {
            assertNotNull(w.button("#open-cart"));
            Toast.show("Added to cart");
            assertTrue(w.text().contains("Added to cart"), "a toast shows after Try again");
            return null;
        });
    }

    @Test
    void dataFolderThatCannotBeMadeIsReported() throws Exception {
        Path dir = Files.writeString(temp.resolve("file"), "x").resolve("inside a file");
        Window w = launch(dir);
        FxWait.until(w.startup.phaseProperty(), Phase.CANT_OPEN);
        FxTest.onFx(() -> {
            assertTrue(w.text().contains(dir.resolve("rigsemble.db").toString()), w.text());
            return null;
        });
    }

    @Test
    void errorWhileOpeningCanBeRetried() throws Exception {
        AtomicInteger tries = new AtomicInteger();
        Window w = launch(temp, file -> {
            if (tries.getAndIncrement() == 0) {
                throw new UnsatisfiedLinkError("no sqlite");
            }
            return Database.open(file);
        }, () -> { });
        assertCouldNotStartThenRetry(w);
        assertTrue(log.text().contains("java.lang.UnsatisfiedLinkError"), log.text());
        assertFalse(log.text().contains("no sqlite"), "only the class is logged");
    }

    /** How the storage layer reports it: the database driver wraps the missing library. */
    @Test
    void wrappedLibraryProblemIsNotBlamedOnTheDataFile() throws Exception {
        AtomicInteger tries = new AtomicInteger();
        Window w = launch(temp, file -> {
            if (tries.getAndIncrement() == 0) {
                throw new StorageException("open the database", file,
                        new SQLException("Error opening connection", new NativeLibraryNotFoundException("none")));
            }
            return Database.open(file);
        }, () -> { });
        assertCouldNotStartThenRetry(w);
    }

    @Test
    void failureWhileShowingTheAppCanBeRetried() throws Exception {
        for (Throwable failure : List.of(new IllegalStateException("broken screen"), new NoClassDefFoundError("x"))) {
            AtomicInteger tries = new AtomicInteger();
            Window w = launch(temp, Database::open, () -> {
                if (tries.getAndIncrement() == 0) {
                    switch (failure) {
                        case Error e -> throw e;
                        case RuntimeException e -> throw e;
                        default -> throw new AssertionError(failure);
                    }
                }
            });
            assertCouldNotStartThenRetry(w);
            assertTrue(log.text().contains(failure.getClass().getName()), log.text());
            FxTest.onFx(() -> {
                w.startup.close();
                return null;
            });
            FxWait.untilTrue(() -> lockIsFree(temp));
        }
    }

    /** The state is made inside the guarded step, so a failure there also frees the folder and offers Try again. */
    @Test
    void failureWhileCreatingTheStateCanBeRetried() throws Exception {
        AtomicInteger tries = new AtomicInteger();
        Window w = FxTest.onFx(() -> {
            Window created = new Window();
            created.scene = RigsembleApp.emptyScene();
            created.startup = new AppStartup(temp, new MockPaymentGateway(Duration.ZERO),
                    (StackPane) created.scene.getRoot(), Database::open,
                    (state, services) -> {
                        created.state = state;
                        RigsembleApp.fill(created.scene, state, services);
                    }, inventory -> {
                        if (tries.getAndIncrement() == 0) {
                            throw new IllegalStateException("no state");
                        }
                        return new AppState(inventory);
                    });
            windows.add(created);
            created.startup.open();
            return created;
        });
        assertCouldNotStartThenRetry(w);
        assertTrue(log.text().contains("java.lang.IllegalStateException"), log.text());
    }

    private void assertCouldNotStartThenRetry(Window w) throws Exception {
        FxWait.until(w.startup.phaseProperty(), Phase.COULDNT_START);
        assertTrue(lockIsFree(temp));
        FxTest.onFx(() -> {
            assertTrue(w.text().contains("Rigsemble couldn't start"), w.text());
            assertFalse(w.text().contains("data file"), w.text());
            w.button("#try-again").fire();
            return null;
        });
        FxWait.until(w.startup.phaseProperty(), Phase.READY);
        FxTest.onFx(() -> {
            assertNotNull(w.button("#open-cart"));
            return null;
        });
    }

    @Test
    void aMissingKindOfPartDoesNotStopTheApp() throws Exception {
        Database.open(data());
        try (var c = java.sql.DriverManager.getConnection("jdbc:sqlite:" + data()); var s = c.createStatement()) {
            s.execute("DELETE FROM parts WHERE category = 'GPU'");
        }
        Window w = launch(temp);
        // The owner has to be able to sign in and add one.
        FxWait.until(w.startup.phaseProperty(), Phase.READY);
    }

    @Test
    void closingWhileOpeningFreesTheFolder() throws Exception {
        CountDownLatch opening = new CountDownLatch(1);
        CountDownLatch mayOpen = new CountDownLatch(1);
        Window w = launch(temp, file -> {
            opening.countDown();
            try {
                mayOpen.await();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            return Database.open(file);
        }, () -> { });
        assertTrue(opening.await(20, TimeUnit.SECONDS));
        FxTest.onFx(() -> {
            w.startup.close();
            return null;
        });
        assertFalse(lockIsFree(temp), "the database is still being opened");
        mayOpen.countDown();
        FxWait.untilTrue(() -> lockIsFree(temp));
        assertNull(w.state, "a closed app isn't shown");

        Window next = launch(temp);
        FxWait.until(next.startup.phaseProperty(), Phase.READY);
    }

    @Test
    void secondWindowIsRefusedUntilTheFirstCloses() throws Exception {
        Window first = launch(temp);
        FxWait.until(first.startup.phaseProperty(), Phase.READY);
        Window second = launch(temp);
        FxWait.until(second.startup.phaseProperty(), Phase.ALREADY_OPEN);
        FxTest.onFx(() -> {
            assertTrue(second.text().contains("Rigsemble is already open"), second.text());
            first.startup.close();
            return null;
        });
        FxWait.untilTrue(() -> lockIsFree(temp));
        FxTest.onFx(() -> {
            second.button("#try-again").fire();
            return null;
        });
        FxWait.until(second.startup.phaseProperty(), Phase.READY);
    }

    @Test
    void invalidEmailSettingsUseTheOutboxAndNameTheSetting() throws Exception {
        Files.writeString(temp.resolve("email.properties"), """
                host=mail.example.com
                port=bad-port-value
                username=secret-user
                password=secret-pass
                from=shop@example.com
                security=starttls
                """);
        Window w = launch(temp);
        FxWait.until(w.startup.phaseProperty(), Phase.READY);
        FxTest.onFx(() -> {
            w.state.cart().add("Vanguard Pro", Build.starter(w.state.catalog()));
            w.state.cartChanged();
            w.button("#open-cart").fire();
            w.layout();
            w.button("#cart-checkout").fire();
            w.layout();
            w.type("#field-FULL_NAME", "Test Customer");
            w.type("#field-EMAIL", "name@example.com");
            w.type("#field-PHONE", "0300 1234567");
            w.type("#field-ADDRESS", "12 Test Street");
            w.type("#field-CITY", "Lahore");
            w.button("#continue").fire();
            return null;
        });
        FxWait.untilTrue(() -> w.button("#pay") != null);
        FxTest.onFx(() -> {
            w.button("#pay").fire();
            return null;
        });
        Path saved = temp.resolve("outbox").resolve("RS-000001.eml");
        FxWait.untilTrue(() -> w.text().contains("Email settings need fixing: port"));
        FxTest.onFx(() -> {
            String text = w.text();
            assertTrue(text.contains(saved.toString()), text);
            for (String value : List.of("bad-port-value", "secret", "mail.example.com", "shop@example.com")) {
                assertFalse(text.contains(value), text);
            }
            return null;
        });
        assertTrue(Files.exists(saved));
    }

    @Test
    void settingsProblemNamesOnlyTheSetting() throws Exception {
        Path file = temp.resolve("email.properties");
        assertEquals(Optional.empty(), AppStartup.readEmail(file).problem());
        Files.writeString(file, "host=mail.example.com\nport=25\nsecurity=none\nusername=u\npassword=p\n"
                + "from=a@example.com");
        assertEquals(Optional.of("security"), AppStartup.readEmail(file).problem());
        Files.writeString(file, "host=h\npassword=\\u00zz");
        assertEquals(Optional.of("email.properties"), AppStartup.readEmail(file).problem());
        assertTrue(AppStartup.readEmail(file).settings().isEmpty());
        Files.write(file, new byte[] {(byte) 0xff, (byte) 0xfe, (byte) 0xff});
        assertEquals(Optional.of("email.properties"), AppStartup.readEmail(file).problem());
    }
}
