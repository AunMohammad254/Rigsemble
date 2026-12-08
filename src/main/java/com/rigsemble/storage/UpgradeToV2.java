package com.rigsemble.storage;

import com.rigsemble.catalog.Part;
import com.rigsemble.catalog.SampleCatalog;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Changes a version 1 database into version 2 without losing orders or changed prices. It runs in one transaction, so it
 * either finishes or changes nothing.
 */
final class UpgradeToV2 {

    /** Test hook: runs just before the update finishes. Always null in normal use. */
    static volatile Runnable beforeFinish;

    /** Sample parts that version 1 didn't have. */
    private static final Set<String> NEW_PARTS = Set.of("cool-ak400", "cool-ak620", "cool-le520", "cool-le720", "cool-basic",
            "mb-z790-d4", "ram-32-d4", "case-compact");

    private static final Set<String> NEW_COLUMNS = Schema.PART_COLUMNS_ADDED_IN_V2.stream()
            .map(column -> column.substring(0, column.indexOf(' '))).collect(Collectors.toUnmodifiableSet());

    private UpgradeToV2() {
    }

    /** The connection must have foreign keys turned off, or replacing the orders table would delete every order line. */
    static void run(Connection c) throws SQLException {
        int orphansBefore = rowsWithoutTheirOrder(c);
        for (String column : Schema.PART_COLUMNS_ADDED_IN_V2) {
            Database.exec(c, "ALTER TABLE parts ADD COLUMN " + column);
        }
        Map<String, String> existing = partNames(c);
        // An empty table gets the whole sample catalog when the database is opened, as in version 1.
        if (!existing.isEmpty()) {
            for (Part part : SampleCatalog.create().all()) {
                if (part.name().equals(existing.get(part.id()))) {
                    // Only what is new: the owner may have changed the rest.
                    PartRows.updateDetails(c, part, NEW_COLUMNS);
                } else if (!existing.containsKey(part.id()) && NEW_PARTS.contains(part.id())) {
                    PartRows.insert(c, part, Schema.FIRST_STOCK);
                }
            }
        }
        // Parts added by hand, or changed into another part, have no measurements, so the new checks can't use them.
        Database.exec(c, """
            UPDATE parts SET incomplete = 1, hidden = 1 WHERE (category = 'GPU' AND length_mm IS NULL)
                OR (category IN ('MOTHERBOARD', 'MEMORY') AND memory_type IS NULL)
                OR (category = 'CASE' AND max_gpu_mm IS NULL)""");

        Database.exec(c, "ALTER TABLE order_line_parts ADD COLUMN part_id TEXT");
        replaceOrders(c);
        Database.exec(c, Schema.OWNER);
        // Some may have been there before, if an order was deleted by hand. They do no harm.
        if (rowsWithoutTheirOrder(c) > orphansBefore) {
            throw new SQLException("The update left a row without its order");
        }
        Runnable hook = beforeFinish;
        if (hook != null) {
            hook.run();
        }
    }

    /** SQLite can't change the list of allowed statuses, so the table is copied into a new one. */
    private static void replaceOrders(Connection c) throws SQLException {
        Database.exec(c, Schema.orders("orders_v2"));
        Database.exec(c, "INSERT INTO orders_v2 SELECT id, full_name, email, phone, delivery, address, city,"
                + " delivery_fee_pkr, status, email_status, created_at FROM orders");
        // Keeps the highest number ever used, so that a deleted order's number isn't given to someone else.
        Database.exec(c, "INSERT INTO sqlite_sequence (name, seq) SELECT 'orders_v2', 0"
                + " WHERE NOT EXISTS (SELECT 1 FROM sqlite_sequence WHERE name = 'orders_v2')");
        Database.exec(c, "UPDATE sqlite_sequence SET seq = COALESCE((SELECT seq FROM sqlite_sequence WHERE name = 'orders'), 0)"
                + " WHERE name = 'orders_v2'");
        Database.exec(c, "DROP TABLE orders");
        Database.exec(c, "ALTER TABLE orders_v2 RENAME TO orders");
    }

    private static int rowsWithoutTheirOrder(Connection c) throws SQLException {
        int count = 0;
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("PRAGMA foreign_key_check")) {
            while (rs.next()) {
                count++;
            }
        }
        return count;
    }

    /** The name of every part, by id. */
    private static Map<String, String> partNames(Connection c) throws SQLException {
        Map<String, String> names = new HashMap<>();
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("SELECT id, name FROM parts")) {
            while (rs.next()) {
                names.put(rs.getString(1), rs.getString(2));
            }
        }
        return names;
    }
}
