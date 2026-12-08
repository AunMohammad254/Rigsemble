package com.rigsemble.storage;

import com.rigsemble.build.Parts;
import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.Cpu;
import com.rigsemble.catalog.Gpu;
import com.rigsemble.catalog.Inventory;
import com.rigsemble.catalog.Part;
import com.rigsemble.catalog.PowerSupply;
import com.rigsemble.catalog.SampleCatalog;
import com.rigsemble.order.EmailStatus;
import com.rigsemble.order.Order;
import com.rigsemble.order.OrderStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Opens a database made by version 1 itself. It has three orders, a changed price and a part added by hand. */
class UpgradeTest {

    @TempDir
    Path folder;
    private Path file;

    @BeforeEach
    void copyVersion1() throws Exception {
        file = folder.resolve("rigsemble.db");
        try (InputStream in = UpgradeTest.class.getResourceAsStream("/version1.db")) {
            Files.copy(in, file);
        }
    }

    @AfterEach
    void removeHook() {
        UpgradeToV2.beforeFinish = null;
    }

    private Object query(Path db, String sql) throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + db); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery(sql)) {
            return rs.next() ? rs.getObject(1) : null;
        }
    }

    @Test
    void ordersSurvive() {
        OrderRepository orders = new OrderRepository(Database.open(file));
        Order paid = orders.find(1).orElseThrow();
        assertEquals(OrderStatus.PAID, paid.status());
        assertEquals(EmailStatus.SENT, paid.emailStatus());
        assertEquals("Test Customer", paid.details().fullName());
        assertEquals("Express", paid.details().delivery().label());
        assertEquals(519_500 + 1500, paid.totalPkr());
        assertEquals(7, paid.lines().getFirst().partNames().size());
        assertEquals(OrderStatus.AWAITING_PAYMENT, orders.find(2).orElseThrow().status());
        assertEquals(OrderStatus.PAYMENT_FAILED, orders.find(3).orElseThrow().status());
    }

    @Test
    void newOrdersContinueTheNumbers() throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + file); Statement s = c.createStatement()) {
            s.execute("PRAGMA foreign_keys = ON");
            s.execute("DELETE FROM orders WHERE id = 3");
        }
        OrderRepository orders = new OrderRepository(Database.open(file));
        Order first = orders.find(1).orElseThrow();
        assertEquals(4, orders.create(first.details(), first.lines()).id(), "a deleted order's number is never used again");
    }

    @Test
    void partsKeepTheirPricesAndGainMeasurementsAndStock() {
        Inventory inventory = new InventoryRepository(Database.open(file)).load();
        Gpu gpu = (Gpu) inventory.item("gpu-rtx-4070s").part();
        assertEquals(199_000, gpu.pricePkr());
        assertEquals(244, gpu.lengthMm());
        assertEquals(10, inventory.item("gpu-rtx-4070s").quantity());
        assertEquals(5, inventory.visibleCatalog().parts(Category.COOLER).size());
        assertEquals(SampleCatalog.create().all().stream().map(Part::id).sorted().toList(),
                inventory.visibleCatalog().all().stream().map(Part::id).sorted().toList());
    }

    private void change(String... statements) throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + file); Statement s = c.createStatement()) {
            for (String statement : statements) {
                s.execute(statement);
            }
        }
    }

    @Test
    void partsChangedByHandKeepTheirValues() throws Exception {
        change("UPDATE parts SET name = 'Corsair RM850e', watts = 850, price_pkr = 35000 WHERE id = 'psu-750'",
                "UPDATE parts SET score = 70, tdp_w = 130 WHERE id = 'cpu-7600'",
                "UPDATE parts SET name = 'Another card' WHERE id = 'gpu-rtx-4090'");
        Inventory inventory = new InventoryRepository(Database.open(file)).load();
        assertEquals(850, ((PowerSupply) inventory.item("psu-750").part()).watts());
        assertEquals(70, ((Cpu) inventory.item("cpu-7600").part()).score());
        assertEquals(130, ((Cpu) inventory.item("cpu-7600").part()).tdpW());
        // Its length is not that of the card it replaced.
        assertTrue(inventory.incomplete().stream().anyMatch(part -> part.name().equals("Another card")));
    }

    @Test
    void aLineLeftFromADeletedOrderDoesNotStopTheUpdate() throws Exception {
        change("DELETE FROM orders WHERE id = 3");
        OrderRepository orders = new OrderRepository(Database.open(file));
        assertEquals(List.of(2L, 1L), orders.all().stream().map(Order::id).toList());
    }

    @Test
    void anEmptiedPartsTableGetsTheWholeSampleCatalog() throws Exception {
        change("DELETE FROM parts");
        assertEquals(SampleCatalog.create().all(), new InventoryRepository(Database.open(file)).load().visibleCatalog().all());
    }

    @Test
    void aPartAddedByHandIsKeptForTheOwnerToComplete() {
        Inventory inventory = new InventoryRepository(Database.open(file)).load();
        assertEquals(List.of("gpu-own"), inventory.incomplete().stream().map(p -> p.id()).toList());
        assertEquals(99_000, inventory.incomplete().getFirst().pricePkr());
        assertTrue(inventory.visibleCatalog().all().stream().noneMatch(p -> p.id().equals("gpu-own")));
    }

    @Test
    void aCopyOfTheOldFileIsSaved() throws Exception {
        byte[] before = Files.readAllBytes(file);
        Database.open(file);
        assertArrayEquals(before, Files.readAllBytes(folder.resolve("rigsemble-v1-backup.db")));
        assertEquals(1, query(folder.resolve("rigsemble-v1-backup.db"), "PRAGMA user_version"));
        assertEquals(2, query(file, "PRAGMA user_version"));
    }

    @Test
    void aFailedUpdateChangesNothingAndCanBeTriedAgain() throws Exception {
        UpgradeToV2.beforeFinish = () -> {
            throw new IllegalStateException("power cut");
        };
        assertThrows(RuntimeException.class, () -> Database.open(file));
        assertEquals(1, query(file, "PRAGMA user_version"));
        assertEquals(3, query(file, "SELECT COUNT(*) FROM orders"));
        assertEquals(3, query(file, "SELECT COUNT(*) FROM order_lines"));
        UpgradeToV2.beforeFinish = null;
        assertEquals(OrderStatus.PAID, new OrderRepository(Database.open(file)).find(1).orElseThrow().status());
    }

    @Test
    void openingAgainUpdatesNothingMore() throws Exception {
        Database first = Database.open(file);
        InventoryRepository inventory = new InventoryRepository(first);
        var item = inventory.load().item("cpu-7600");
        item.setQuantity(3);
        inventory.save(item);
        Files.delete(folder.resolve("rigsemble-v1-backup.db"));
        Database.open(file);
        assertEquals(3, inventory.load().item("cpu-7600").quantity());
        assertFalse(Files.exists(folder.resolve("rigsemble-v1-backup.db")));
    }

    @Test
    void nothingIsLeftPointingAtMissingRows() throws Exception {
        Database.open(file);
        assertEquals(null, query(file, "PRAGMA foreign_key_check"));
        assertEquals("ok", query(file, "PRAGMA integrity_check"));
    }

    @Test
    void newPartsAndChangesAreSaved() {
        InventoryRepository repository = new InventoryRepository(Database.open(file));
        for (Part part : SampleCatalog.create().all()) {
            Part own = Parts.copy(part, "own-" + part.id(), part.pricePkr());
            repository.add(own, 4);
            assertEquals(own.details(), repository.load().item(own.id()).part().details());
            assertEquals(4, repository.load().item(own.id()).quantity());
        }
        var item = repository.load().item("psu-750");
        item.setPrice(30_500);
        item.setHidden(true);
        repository.save(item);
        assertEquals(30_500, repository.load().item("psu-750").part().pricePkr());
        assertTrue(repository.load().item("psu-750").hidden());
    }
}
