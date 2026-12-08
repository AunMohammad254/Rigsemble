package com.rigsemble.storage;

import com.rigsemble.catalog.Part;
import com.rigsemble.catalog.SampleCatalog;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Objects;

/**
 * The SQLite file. It holds only a path: each operation opens its own short-lived connection, so the
 * file can be moved or deleted once the calls return.
 */
public final class Database {

    static final int SCHEMA_VERSION = 2;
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
        db.upgradeIfOld();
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

    static void exec(Connection c, String sql) throws SQLException {
        try (Statement s = c.createStatement()) {
            s.execute(sql);
        }
    }

    private Void initialise(Connection c) throws SQLException {
        int version = version(c);
        if (version > SCHEMA_VERSION) {
            throw new StorageException("The database at " + file
                    + " was made by a newer version of Rigsemble. Update Rigsemble to open it.");
        }
        for (String table : Schema.all()) {
            exec(c, table);
        }

        boolean empty;
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM parts")) {
            empty = rs.next() && rs.getLong(1) == 0;
        }
        if (empty) {
            Runnable hook = afterEmptyCheck;
            if (hook != null) {
                hook.run();
            }
            for (Part part : SampleCatalog.create().all()) {
                PartRows.insert(c, part, Schema.FIRST_STOCK);
            }
        }
        exec(c, "PRAGMA user_version = " + SCHEMA_VERSION);
        return null;
    }

    /** Updates a version 1 file, after saving a copy of it beside the original. */
    private void upgradeIfOld() {
        if (!Files.exists(file)) {
            return;
        }
        try (Connection c = connect()) {
            if (version(c) != 1) {
                return;
            }
            // Has no effect inside a transaction, so it comes first.
            exec(c, "PRAGMA foreign_keys = OFF");
            exec(c, "BEGIN IMMEDIATE");
            boolean committed = false;
            try {
                if (version(c) == 1) {
                    // Nobody can change the file while this connection holds the write lock.
                    Files.copy(file, file.resolveSibling(backupName()), StandardCopyOption.REPLACE_EXISTING);
                    UpgradeToV2.run(c);
                    exec(c, "PRAGMA user_version = " + SCHEMA_VERSION);
                }
                exec(c, "COMMIT");
                committed = true;
            } finally {
                if (!committed) {
                    try {
                        exec(c, "ROLLBACK");
                    } catch (SQLException ignored) {
                        // closing the connection rolls back anyway
                    }
                }
            }
        } catch (SQLException | IOException e) {
            throw new StorageException("update the database", file, e);
        }
    }

    private String backupName() {
        return file.getFileName().toString().replaceFirst("\\.db$", "") + "-v1-backup.db";
    }

    private static int version(Connection c) throws SQLException {
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("PRAGMA user_version")) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }
}
