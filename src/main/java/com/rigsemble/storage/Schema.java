package com.rigsemble.storage;

import java.util.List;

/** The tables of the current database version. */
final class Schema {

    /** Stock given to sample parts, and to parts from version 1, which had no stock. */
    static final int FIRST_STOCK = 10;

    static final List<String> PART_COLUMNS_ADDED_IN_V2 = List.of("length_mm INTEGER", "memory_type TEXT", "cooling_w INTEGER",
            "sockets TEXT", "height_mm INTEGER", "radiator_mm INTEGER", "max_gpu_mm INTEGER", "max_cooler_mm INTEGER",
            "max_radiator_mm INTEGER", "stock INTEGER NOT NULL DEFAULT " + FIRST_STOCK + " CHECK (stock >= 0)",
            "hidden INTEGER NOT NULL DEFAULT 0", "incomplete INTEGER NOT NULL DEFAULT 0");

    static final String OWNER = """
        CREATE TABLE IF NOT EXISTS owner (
            id INTEGER PRIMARY KEY CHECK (id = 1),
            salt BLOB NOT NULL,
            hash BLOB NOT NULL,
            rounds INTEGER NOT NULL,
            wrong_tries INTEGER NOT NULL,
            wait_started TEXT
        )""";

    private static final String PARTS = """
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
            %s
        )""".formatted(String.join(",\n            ", PART_COLUMNS_ADDED_IN_V2));

    private static final String ORDER_LINES = """
        CREATE TABLE IF NOT EXISTS order_lines (
            order_id INTEGER NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
            line_no INTEGER NOT NULL,
            name TEXT NOT NULL,
            unit_price_pkr INTEGER NOT NULL,
            quantity INTEGER NOT NULL,
            PRIMARY KEY (order_id, line_no)
        )""";

    private static final String ORDER_LINE_PARTS = """
        CREATE TABLE IF NOT EXISTS order_line_parts (
            order_id INTEGER NOT NULL,
            line_no INTEGER NOT NULL,
            part_no INTEGER NOT NULL,
            name TEXT NOT NULL,
            part_id TEXT,
            PRIMARY KEY (order_id, line_no, part_no),
            FOREIGN KEY (order_id, line_no) REFERENCES order_lines(order_id, line_no) ON DELETE CASCADE
        )""";

    private Schema() {
    }

    static List<String> all() {
        return List.of(PARTS, orders("orders"), ORDER_LINES, ORDER_LINE_PARTS, OWNER);
    }

    static String orders(String tableName) {
        return """
            CREATE TABLE IF NOT EXISTS %s (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                full_name TEXT NOT NULL,
                email TEXT NOT NULL,
                phone TEXT NOT NULL,
                delivery TEXT NOT NULL,
                address TEXT NOT NULL,
                city TEXT NOT NULL,
                delivery_fee_pkr INTEGER NOT NULL,
                status TEXT NOT NULL CHECK (status IN ('AWAITING_PAYMENT', 'PAID', 'PAYMENT_FAILED', 'PACKED', 'SENT',
                    'DELIVERED', 'CANCELLED')),
                email_status TEXT NOT NULL CHECK (email_status IN ('NOT_SENT', 'SENT', 'SAVED_TO_OUTBOX', 'FAILED')),
                created_at TEXT NOT NULL
            )""".formatted(tableName);
    }
}
