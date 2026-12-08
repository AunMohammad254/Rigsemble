package com.rigsemble.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.rigsemble.catalog.Catalog;
import com.rigsemble.catalog.Part;
import com.rigsemble.catalog.SampleCatalog;
import com.rigsemble.order.CheckoutDetails;
import com.rigsemble.order.DeliveryMethod;
import com.rigsemble.order.EmailStatus;
import com.rigsemble.order.Order;
import com.rigsemble.order.OrderLine;
import com.rigsemble.order.OrderStatus;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StorageTest {

    @TempDir
    Path dir;

    private Path file() {
        return dir.resolve("data").resolve("rigsemble.db");
    }

    private static CheckoutDetails details(String name, DeliveryMethod delivery) {
        return new CheckoutDetails(name, "a@example.com", "0300 1234567", delivery, "12 Gulberg", "Lahore");
    }

    private static OrderLine line(String name, long price, int qty, String... parts) {
        return new OrderLine(name, List.of(parts), price, qty);
    }

    private static void assertSameParts(Catalog expected, Catalog actual) throws Exception {
        assertEquals(expected.all().size(), actual.all().size());
        for (int i = 0; i < expected.all().size(); i++) {
            Part e = expected.all().get(i);
            Part a = actual.all().get(i);
            assertEquals(e.getClass(), a.getClass());
            for (Class<?> k = e.getClass(); k != Object.class; k = k.getSuperclass()) {
                for (Field f : k.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers())) {
                        continue;
                    }
                    f.setAccessible(true);
                    assertEquals(f.get(e), f.get(a), e.id() + "." + f.getName());
                }
            }
        }
    }

    private static void sql(Path file, String... statements) throws SQLException {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + file); Statement s = c.createStatement()) {
            for (String st : statements) {
                s.execute(st);
            }
        }
    }

    private static long count(Path file, String table) throws SQLException {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + file);
             Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM " + table)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    @Test
    void openCreatesFoldersAndLoadsTheSampleCatalogExactly() throws Exception {
        Database db = Database.open(file());
        assertTrue(Files.exists(file()));
        assertSameParts(SampleCatalog.create(), new CatalogRepository(db).load());
    }

    @Test
    void reopeningDoesNotDuplicateParts() throws Exception {
        Database.open(file());
        Database again = Database.open(file());
        assertEquals(SampleCatalog.create().all().size(), new CatalogRepository(again).load().all().size());
        assertEquals(SampleCatalog.create().all().size(), count(file(), "parts"));
    }

    @Test
    void windowsStartingAtOnceDoNotDuplicateOrFail() throws Exception {
        int threads = 6;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            for (int round = 0; round < 5; round++) {
                Path f = dir.resolve("race" + round).resolve("rigsemble.db");
                CyclicBarrier start = new CyclicBarrier(threads);
                // Everyone who finds the catalog empty waits here for the others. With the write lock only
                // one thread gets this far, so the wait times out; without it all of them meet here and collide.
                CyclicBarrier meet = new CyclicBarrier(threads);
                Database.afterEmptyCheck = () -> {
                    try {
                        meet.await(300, TimeUnit.MILLISECONDS);
                    } catch (Exception ignored) {
                        // timed out or broken: nobody else is here
                    }
                };
                List<Callable<Database>> jobs = new ArrayList<>();
                for (int i = 0; i < threads; i++) {
                    jobs.add(() -> {
                        start.await();
                        return Database.open(f);
                    });
                }
                for (Future<Database> fut : pool.invokeAll(jobs)) {
                    assertNotNull(fut.get());
                }
                assertEquals(SampleCatalog.create().all().size(), count(f, "parts"));
            }
        } finally {
            Database.afterEmptyCheck = null;
            pool.shutdown();
        }
    }

    @Test
    void aReadSeesOneConsistentOrderEvenWhenAWriterTriesToChangeItMidway() throws Exception {
        Database db = Database.open(file());
        OrderRepository repo = new OrderRepository(db);
        Order o = repo.create(details("Ali", DeliveryMethod.STANDARD), List.of(line("Old", 10, 1, "a")));
        CountDownLatch paused = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            OrderRepository.afterOrderRow = () -> {
                paused.countDown();
                try {
                    release.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            };
            Future<Order> read = pool.submit(() -> repo.find(o.id()).orElseThrow());
            assertTrue(paused.await(10, TimeUnit.SECONDS));
            OrderRepository.afterOrderRow = null;

            // With the default journal mode the open read holds a shared lock, so the writer's commit
            // cannot finish: it waits out the busy timeout and fails, and nothing is written.
            Order changed = o.updated(details("Ali", DeliveryMethod.EXPRESS), List.of(line("New", 99, 2, "b")));
            assertThrows(StorageException.class, () -> repo.save(changed));

            release.countDown();
            Order seen = read.get(10, TimeUnit.SECONDS);
            assertEquals(0, seen.deliveryFeePkr());
            assertEquals(o.lines(), seen.lines());

            repo.save(changed);
            assertEquals(changed.lines(), repo.find(o.id()).orElseThrow().lines());
            assertEquals(1500, repo.find(o.id()).orElseThrow().deliveryFeePkr());
        } finally {
            OrderRepository.afterOrderRow = null;
            release.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void damagedStoredDataBecomesStorageExceptionWithoutCustomerDetails() throws Exception {
        Database db = Database.open(file());
        OrderRepository repo = new OrderRepository(db);
        CatalogRepository catalog = new CatalogRepository(db);
        Order o = repo.create(details("Secretive Customer", DeliveryMethod.STANDARD), List.of(line("B", 1, 1)));
        repo.save(o.withStatus(OrderStatus.PAID));

        sql(file(), "UPDATE orders SET created_at = 'not a date'");
        assertDamaged(assertThrows(StorageException.class, () -> repo.find(o.id())));
        assertDamaged(assertThrows(StorageException.class, repo::awaitingEmail));
        sql(file(), "UPDATE orders SET created_at = '" + o.createdAt() + "'");
        assertEquals(o.createdAt(), repo.find(o.id()).orElseThrow().createdAt());

        sql(file(), "PRAGMA ignore_check_constraints = ON", "UPDATE orders SET status = 'BOGUS'");
        assertDamaged(assertThrows(StorageException.class, () -> repo.find(o.id())));
        sql(file(), "UPDATE orders SET status = 'PAID'");

        sql(file(), "DELETE FROM order_lines");
        assertDamaged(assertThrows(StorageException.class, () -> repo.find(o.id())));

        sql(file(), "UPDATE parts SET category = 'TOASTER' WHERE id = 'cpu-7600'");
        assertDamaged(assertThrows(StorageException.class, catalog::load));
        sql(file(), "UPDATE parts SET category = 'CPU' WHERE id = 'cpu-7600'");
        assertEquals(SampleCatalog.create().all().size(), catalog.load().all().size());

        sql(file(), "UPDATE parts SET watts = NULL WHERE id = 'psu-750'");
        assertDamaged(assertThrows(StorageException.class, catalog::load));
    }

    @Test
    void aPriceThatIsNotAWholeNumberAboveZeroIsRejected() throws Exception {
        Database db = Database.open(file());
        CatalogRepository catalog = new CatalogRepository(db);
        sql(file(), "UPDATE parts SET price_pkr = 235000 WHERE id = 'cpu-7600'");
        assertEquals(235_000, catalog.load().all().stream().filter(p -> p.id().equals("cpu-7600")).findFirst().orElseThrow().pricePkr());
        for (String bad : List.of("'235,000'", "'abc'", "2.5", "0", "-5")) {
            sql(file(), "UPDATE parts SET price_pkr = " + bad + " WHERE id = 'cpu-7600'");
            StorageException e = assertThrows(StorageException.class, catalog::load, bad);
            assertDamaged(e);
            assertTrue(e.getCause().getMessage().contains("Invalid value in column price_pkr"), bad + ": " + e.getCause().getMessage());
        }
    }

    private void assertDamaged(StorageException e) {
        assertNotNull(e.getCause());
        assertTrue(e.getMessage().contains("rigsemble.db"));
        assertFalse(e.getMessage().contains("Secretive"));
        assertFalse(e.getMessage().contains("a@example.com"));
    }

    @Test
    void noConnectionStaysOpenSoTheFileCanBeMoved() throws Exception {
        Database db = Database.open(file());
        new OrderRepository(db).create(details("Ali", DeliveryMethod.STANDARD), List.of(line("Build", 1000, 1, "CPU")));
        new CatalogRepository(db).load();
        Path moved = dir.resolve("moved.db");
        Files.move(file(), moved);
        assertTrue(Files.exists(moved));
    }

    @Test
    void connectionMethodIsPackagePrivate() throws Exception {
        int mods = Database.class.getDeclaredMethod("connect").getModifiers();
        assertFalse(Modifier.isPublic(mods) || Modifier.isProtected(mods) || Modifier.isPrivate(mods));
    }

    @Test
    void orderSurvivesReopeningWithUrduTextAndApostrophe() {
        Database db = Database.open(file());
        CheckoutDetails d = new CheckoutDetails("Aun O'Brien عون اباس", "a@example.com",
                "0300 1234567", DeliveryMethod.EXPRESS, "مکان 12, Gulberg", "Lahore");
        Order created = new OrderRepository(db).create(d,
                List.of(line("میرا PC's", 519_500, 2, "AMD Ryzen 7", "Part, with; delimiters | and ' quote")));

        Order loaded = new OrderRepository(Database.open(file())).find(created.id()).orElseThrow();
        assertEquals(d, loaded.details());
        assertEquals(created.lines(), loaded.lines());
        assertEquals(1500, loaded.deliveryFeePkr());
        assertEquals(created.createdAt(), loaded.createdAt());
        assertEquals(OrderStatus.AWAITING_PAYMENT, loaded.status());
        assertEquals(EmailStatus.NOT_SENT, loaded.emailStatus());
    }

    @Test
    void createSetsStatusFeeAndTime() {
        Database db = Database.open(file());
        Instant before = Instant.now();
        Order o = new OrderRepository(db).create(details("Ali", DeliveryMethod.EXPRESS), List.of(line("B", 10, 1)));
        assertEquals(OrderStatus.AWAITING_PAYMENT, o.status());
        assertEquals(EmailStatus.NOT_SENT, o.emailStatus());
        assertEquals(DeliveryMethod.EXPRESS.feePkr(), o.deliveryFeePkr());
        assertFalse(o.createdAt().isBefore(before));
        assertEquals(o.createdAt(), new OrderRepository(db).find(o.id()).orElseThrow().createdAt());
    }

    @Test
    void orderNumbersAreNeverReused() throws Exception {
        Database db = Database.open(file());
        OrderRepository repo = new OrderRepository(db);
        Order a = repo.create(details("A", DeliveryMethod.STANDARD), List.of(line("B", 10, 1)));
        Order b = repo.create(details("B", DeliveryMethod.STANDARD), List.of(line("B", 10, 1)));
        sql(file(), "DELETE FROM orders WHERE id = " + b.id());
        Order c = repo.create(details("C", DeliveryMethod.STANDARD), List.of(line("B", 10, 1)));
        assertEquals(a.id() + 1, b.id());
        assertEquals(b.id() + 1, c.id());
    }

    @Test
    void findOfUnknownIdIsEmpty() {
        assertTrue(new OrderRepository(Database.open(file())).find(99).isEmpty());
    }

    @Test
    void changingACatalogPriceDoesNotChangeASavedOrder() throws Exception {
        Database db = Database.open(file());
        Order o = new OrderRepository(db).create(details("Ali", DeliveryMethod.STANDARD),
                List.of(line("Build", 519_500, 1, "AMD Ryzen 7 7800X3D")));
        sql(file(), "UPDATE parts SET price_pkr = 1");
        Order loaded = new OrderRepository(db).find(o.id()).orElseThrow();
        assertEquals(519_500, loaded.lines().get(0).unitPricePkr());
        assertEquals(1, new CatalogRepository(db).load().all().get(0).pricePkr());
    }

    @Test
    void savingAMultiLineOrderKeepsLineOrderAndReplacesOldLines() {
        Database db = Database.open(file());
        OrderRepository repo = new OrderRepository(db);
        Order o = repo.create(details("Ali", DeliveryMethod.STANDARD),
                List.of(line("Old1", 10, 1, "x", "y"), line("Old2", 20, 2, "z"), line("Old3", 30, 3)));
        List<OrderLine> fresh = List.of(line("Zed", 5, 1, "p3", "p1", "p2"), line("Alpha", 6, 4), line("Mid", 7, 2, "q"));
        repo.save(o.updated(details("Ali", DeliveryMethod.EXPRESS), fresh));

        Order loaded = repo.find(o.id()).orElseThrow();
        assertEquals(fresh, loaded.lines());
        assertEquals(1500, loaded.deliveryFeePkr());
        assertEquals(o.createdAt(), loaded.createdAt());
    }

    @Test
    void savingAMissingOrderThrowsStorageException() {
        Database db = Database.open(file());
        Order ghost = new Order(77, details("Ali", DeliveryMethod.STANDARD), List.of(line("B", 1, 1)), 0,
                OrderStatus.AWAITING_PAYMENT, EmailStatus.NOT_SENT, Instant.now());
        assertThrows(StorageException.class, () -> new OrderRepository(db).save(ghost));
    }

    @Test
    void paidOrderAcceptsOnlyAnEmailStatusChange() {
        Database db = Database.open(file());
        OrderRepository repo = new OrderRepository(db);
        Order paid = repo.create(details("Ali", DeliveryMethod.STANDARD), List.of(line("B", 10, 1, "a"))).withStatus(OrderStatus.PAID);
        repo.save(paid);

        repo.save(paid.withEmailStatus(EmailStatus.SENT));
        assertEquals(EmailStatus.SENT, repo.find(paid.id()).orElseThrow().emailStatus());

        Order stored = repo.find(paid.id()).orElseThrow();
        Order otherLines = new Order(stored.id(), stored.details(), List.of(line("Cheap", 1, 1)), stored.deliveryFeePkr(),
                OrderStatus.PAID, EmailStatus.FAILED, stored.createdAt());
        assertThrows(IllegalStateException.class, () -> repo.save(otherLines));
        Order otherStatus = new Order(stored.id(), stored.details(), stored.lines(), stored.deliveryFeePkr(),
                OrderStatus.PAYMENT_FAILED, stored.emailStatus(), stored.createdAt());
        assertThrows(IllegalStateException.class, () -> repo.save(otherStatus));
        Order otherDetails = new Order(stored.id(), details("Someone Else", DeliveryMethod.STANDARD), stored.lines(),
                stored.deliveryFeePkr(), OrderStatus.PAID, stored.emailStatus(), stored.createdAt());
        assertThrows(IllegalStateException.class, () -> repo.save(otherDetails));

        Order after = repo.find(paid.id()).orElseThrow();
        assertEquals(stored.lines(), after.lines());
        assertEquals(stored.details(), after.details());
        assertEquals(OrderStatus.PAID, after.status());
        assertEquals(EmailStatus.SENT, after.emailStatus());
    }

    @Test
    void aFailureMidwayThroughASaveRollsEverythingBack() throws Exception {
        Database db = Database.open(file());
        OrderRepository repo = new OrderRepository(db);
        Order o = repo.create(details("Ali", DeliveryMethod.STANDARD), List.of(line("Keep", 10, 1, "a", "b"), line("Keep2", 20, 2)));
        sql(file(), "CREATE TRIGGER boom BEFORE INSERT ON order_line_parts WHEN NEW.name = 'BOOM'"
                + " BEGIN SELECT RAISE(ABORT, 'boom'); END");

        Order bad = o.updated(details("Changed Name", DeliveryMethod.EXPRESS), List.of(line("New", 1, 1, "fine", "BOOM")));
        StorageException e = assertThrows(StorageException.class, () -> repo.save(bad));
        assertNotNull(e.getCause());

        Order after = repo.find(o.id()).orElseThrow();
        assertEquals(o.lines(), after.lines());
        assertEquals(o.details(), after.details());
        assertEquals(0, after.deliveryFeePkr());
    }

    @Test
    void awaitingEmailReturnsPaidNotSentAndFailedInIdOrder() {
        Database db = Database.open(file());
        OrderRepository repo = new OrderRepository(db);
        Order a = repo.create(details("A", DeliveryMethod.STANDARD), List.of(line("B", 1, 1)));
        Order b = repo.create(details("B", DeliveryMethod.STANDARD), List.of(line("B", 1, 1)));
        Order c = repo.create(details("C", DeliveryMethod.STANDARD), List.of(line("B", 1, 1)));
        Order d = repo.create(details("D", DeliveryMethod.STANDARD), List.of(line("B", 1, 1)));
        Order e = repo.create(details("E", DeliveryMethod.STANDARD), List.of(line("B", 1, 1)));
        Order f = repo.create(details("F", DeliveryMethod.STANDARD), List.of(line("B", 1, 1)));
        repo.save(e.withStatus(OrderStatus.PAID));
        repo.save(b.withStatus(OrderStatus.PAID));
        repo.save(c.withStatus(OrderStatus.PAID).withEmailStatus(EmailStatus.SENT));
        repo.save(d.withStatus(OrderStatus.PAYMENT_FAILED));
        repo.save(f.withStatus(OrderStatus.PAID).withEmailStatus(EmailStatus.FAILED));
        repo.save(a.withStatus(OrderStatus.PAID).withEmailStatus(EmailStatus.SAVED_TO_OUTBOX));
        // a is SAVED_TO_OUTBOX, c is SENT, d is unpaid: none of them is waiting

        assertEquals(List.of(b.id(), e.id(), f.id()), repo.awaitingEmail().stream().map(Order::id).toList());
        assertEquals(a.id() + 1, b.id());
    }

    @Test
    void randomBytesFileThrowsStorageExceptionNamingTheFile() throws Exception {
        Path bad = dir.resolve("junk.db");
        byte[] junk = new byte[4096];
        new java.util.Random(42).nextBytes(junk);
        Files.write(bad, junk);
        StorageException e = assertThrows(StorageException.class, () -> Database.open(bad));
        assertTrue(e.getMessage().contains("junk.db"));
        assertNotNull(e.getCause());
    }

    @Test
    void newerDatabaseVersionIsRefused() throws Exception {
        Database.open(file());
        sql(file(), "PRAGMA user_version = 3");
        StorageException e = assertThrows(StorageException.class, () -> Database.open(file()));
        assertTrue(e.getMessage().contains("newer version of Rigsemble"));
    }

    @Test
    void errorMessagesNameTheFileButNotCustomerDetails() throws Exception {
        Database db = Database.open(file());
        OrderRepository repo = new OrderRepository(db);
        Order o = repo.create(details("Secretive Customer", DeliveryMethod.STANDARD), List.of(line("B", 1, 1)));
        sql(file(), "CREATE TRIGGER boom BEFORE UPDATE ON orders BEGIN SELECT RAISE(ABORT, 'boom'); END");
        StorageException e = assertThrows(StorageException.class, () -> repo.save(o.withEmailStatus(EmailStatus.SENT)));
        assertTrue(e.getMessage().contains("rigsemble.db"));
        assertFalse(e.getMessage().contains("Secretive"));
        assertFalse(e.getMessage().contains("a@example.com"));
    }

    @Test
    void aFileLockedByAnotherConnectionFailsAfterTheTimeoutInsteadOfHanging() throws Exception {
        Database db = Database.open(file());
        OrderRepository repo = new OrderRepository(db);
        try (Connection locker = DriverManager.getConnection("jdbc:sqlite:" + file()); Statement s = locker.createStatement()) {
            s.execute("BEGIN EXCLUSIVE");
            long start = System.nanoTime();
            assertThrows(StorageException.class, () -> repo.create(details("Ali", DeliveryMethod.STANDARD), List.of(line("B", 1, 1))));
            long ms = (System.nanoTime() - start) / 1_000_000;
            assertTrue(ms >= 2_000, "waited " + ms + " ms");
            assertTrue(ms < 15_000, "waited " + ms + " ms");
            s.execute("ROLLBACK");
        }
    }
}
