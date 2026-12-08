package com.rigsemble.storage;

import com.rigsemble.catalog.AirCooler;
import com.rigsemble.catalog.Case;
import com.rigsemble.catalog.Catalog;
import com.rigsemble.catalog.Cooler;
import com.rigsemble.catalog.Cpu;
import com.rigsemble.catalog.Gpu;
import com.rigsemble.catalog.LiquidCooler;
import com.rigsemble.catalog.Memory;
import com.rigsemble.catalog.Motherboard;
import com.rigsemble.catalog.Part;
import com.rigsemble.catalog.PowerSupply;
import com.rigsemble.catalog.SampleCatalog;
import com.rigsemble.catalog.Socket;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.List;
import java.util.stream.Collectors;
import java.util.Objects;

/**
 * The SQLite file. It holds only a path: each operation opens its own short-lived connection, so the
 * file can be moved or deleted once the calls return.
 */
public final class Database {

    static final int SCHEMA_VERSION = 1;
    static final int BUSY_TIMEOUT_MS = 3000;

    /** Test hook: runs after first-run setup finds no parts and before it adds them. Always null in normal use. */
    static volatile Runnable afterEmptyCheck;

    /** Work done on one connection. */
    @FunctionalInterface
    interface Work<T> {
        T run(Connection c) throws SQLException;
    }

    private final Path file;

    private Database(Path file) {
        this.file = file;
    }

    /** Opens the file, creating folders, tables and the sample catalog when missing. */
    public static Database open(Path file) {
        Objects.requireNonNull(file, "file");
        Path abs = file.toAbsolutePath();
        try {
            Path parent = abs.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
        } catch (IOException e) {
            throw new StorageException("create the folder", abs, e);
        }
        Database db = new Database(abs);
        db.write("open the database", db::initialise);
        return db;
    }

    public Path file() {
        return file;
    }

    Connection connect() throws SQLException {
        Connection c = DriverManager.getConnection("jdbc:sqlite:" + file);
        try (Statement s = c.createStatement()) {
            s.execute("PRAGMA foreign_keys = ON");
            s.execute("PRAGMA busy_timeout = " + BUSY_TIMEOUT_MS);
        } catch (SQLException | RuntimeException e) {
            c.close();
            throw e;
        }
        return c;
    }

    /** Runs the work in one deferred transaction, so every statement sees the same snapshot. */
    <T> T read(String action, Work<T> work) {
        try (Connection c = connect()) {
            exec(c, "BEGIN");
            try {
                return work.run(c);
            } finally {
                try {
                    exec(c, "ROLLBACK");
                } catch (SQLException ignored) {
                    // closing the connection ends the transaction anyway
                }
            }
        } catch (SQLException e) {
            throw new StorageException(action, file, e);
        }
    }

    /** Runs the work in one BEGIN IMMEDIATE transaction; any failure rolls everything back. */
    <T> T write(String action, Work<T> work) {
        try (Connection c = connect()) {
            exec(c, "BEGIN IMMEDIATE");
            boolean committed = false;
            try {
                T result = work.run(c);
                exec(c, "COMMIT");
                committed = true;
                return result;
            } finally {
                if (!committed) {
                    try {
                        exec(c, "ROLLBACK");
                    } catch (SQLException ignored) {
                        // closing the connection rolls back anyway
                    }
                }
            }
        } catch (SQLException e) {
            throw new StorageException(action, file, e);
        }
    }

    private static void exec(Connection c, String sql) throws SQLException {
        try (Statement s = c.createStatement()) {
            s.execute(sql);
        }
    }

    private Void initialise(Connection c) throws SQLException {
        int version;
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("PRAGMA user_version")) {
            version = rs.next() ? rs.getInt(1) : 0;
        }
        if (version > SCHEMA_VERSION) {
            throw new StorageException("The database at " + file
                    + " was made by a newer version of Rigsemble. Update Rigsemble to open it.");
        }
        exec(c, """
            CREATE TABLE IF NOT EXISTS parts (
                position INTEGER NOT NULL UNIQUE,
                id TEXT NOT NULL PRIMARY KEY,
                category TEXT NOT NULL,
                name TEXT NOT NULL,
                short_name TEXT NOT NULL,
                spec TEXT NOT NULL,
                price_pkr INTEGER NOT NULL,
                socket TEXT,
                tdp_w INTEGER,
                score INTEGER,
                capacity_gb INTEGER,
                watts INTEGER,
                length_px INTEGER,
                width_px INTEGER,
                height_px INTEGER,
                fans INTEGER,
                glass INTEGER,
                length_mm INTEGER,
                memory_type TEXT,
                cooling_w INTEGER,
                sockets TEXT,
                height_mm INTEGER,
                radiator_mm INTEGER,
                max_gpu_mm INTEGER,
                max_cooler_mm INTEGER,
                max_radiator_mm INTEGER
            )""");
        exec(c, """
            CREATE TABLE IF NOT EXISTS orders (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                full_name TEXT NOT NULL,
                email TEXT NOT NULL,
                phone TEXT NOT NULL,
                delivery TEXT NOT NULL,
                address TEXT NOT NULL,
                city TEXT NOT NULL,
                delivery_fee_pkr INTEGER NOT NULL,
                status TEXT NOT NULL CHECK (status IN ('AWAITING_PAYMENT', 'PAID', 'PAYMENT_FAILED')),
                email_status TEXT NOT NULL CHECK (email_status IN ('NOT_SENT', 'SENT', 'SAVED_TO_OUTBOX', 'FAILED')),
                created_at TEXT NOT NULL
            )""");
        exec(c, """
            CREATE TABLE IF NOT EXISTS order_lines (
                order_id INTEGER NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
                line_no INTEGER NOT NULL,
                name TEXT NOT NULL,
                unit_price_pkr INTEGER NOT NULL,
                quantity INTEGER NOT NULL,
                PRIMARY KEY (order_id, line_no)
            )""");
        exec(c, """
            CREATE TABLE IF NOT EXISTS order_line_parts (
                order_id INTEGER NOT NULL,
                line_no INTEGER NOT NULL,
                part_no INTEGER NOT NULL,
                name TEXT NOT NULL,
                PRIMARY KEY (order_id, line_no, part_no),
                FOREIGN KEY (order_id, line_no) REFERENCES order_lines(order_id, line_no) ON DELETE CASCADE
            )""");

        boolean empty;
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM parts")) {
            empty = rs.next() && rs.getLong(1) == 0;
        }
        if (empty) {
            Runnable hook = afterEmptyCheck;
            if (hook != null) {
                hook.run();
            }
            seed(c, SampleCatalog.create());
        }
        exec(c, "PRAGMA user_version = " + SCHEMA_VERSION);
        return null;
    }

    private static void seed(Connection c, Catalog catalog) throws SQLException {
        String sql = "INSERT INTO parts (position, id, category, name, short_name, spec, price_pkr, socket, tdp_w, score,"
                + " capacity_gb, watts, length_px, width_px, height_px, fans, glass, length_mm, memory_type, cooling_w, sockets,"
                + " height_mm, radiator_mm, max_gpu_mm, max_cooler_mm, max_radiator_mm)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        List<Part> parts = catalog.all();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < parts.size(); i++) {
                Part p = parts.get(i);
                ps.clearParameters();
                ps.setInt(1, i);
                ps.setString(2, p.id());
                ps.setString(3, p.category().name());
                ps.setString(4, p.name());
                ps.setString(5, p.shortName());
                ps.setString(6, p.spec());
                ps.setLong(7, p.pricePkr());
                for (int col = 8; col <= 26; col++) {
                    ps.setNull(col, Types.NULL);
                }
                switch (p) {
                    case Cpu x -> {
                        ps.setString(8, x.socket().name());
                        ps.setInt(9, x.tdpW());
                        ps.setInt(10, x.score());
                    }
                    case Gpu x -> {
                        ps.setInt(9, x.tdpW());
                        ps.setInt(10, x.score());
                        ps.setInt(13, x.lengthPx());
                        ps.setInt(15, x.heightPx());
                        ps.setInt(16, x.fans());
                        ps.setInt(18, x.lengthMm());
                    }
                    case Motherboard x -> {
                        ps.setString(8, x.socket().name());
                        ps.setString(19, x.memoryType().name());
                    }
                    case Cooler x -> {
                        ps.setInt(20, x.coolingW());
                        ps.setString(21, x.sockets().stream().map(Socket::name).sorted().collect(Collectors.joining(",")));
                        if (x instanceof AirCooler air) {
                            ps.setInt(22, air.heightMm());
                        } else if (x instanceof LiquidCooler liquid) {
                            ps.setInt(23, liquid.radiatorMm());
                        }
                    }
                    case Memory x -> {
                        ps.setInt(10, x.score());
                        ps.setInt(11, x.capacityGb());
                        ps.setString(19, x.memoryType().name());
                    }
                    case PowerSupply x -> {
                        ps.setInt(12, x.watts());
                        ps.setInt(14, x.widthPx());
                    }
                    case Case x -> {
                        ps.setInt(14, x.widthPx());
                        ps.setInt(15, x.heightPx());
                        ps.setInt(17, x.glass() ? 1 : 0);
                        ps.setInt(24, x.maxGpuMm());
                        ps.setInt(25, x.maxCoolerMm());
                        ps.setInt(26, x.maxRadiatorMm());
                    }
                    default -> {
                        // Storage has no extra fields
                    }
                }
                ps.executeUpdate();
            }
        }
    }
}
