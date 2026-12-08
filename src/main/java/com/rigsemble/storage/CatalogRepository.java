package com.rigsemble.storage;

import com.rigsemble.catalog.Case;
import com.rigsemble.catalog.Catalog;
import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.Cpu;
import com.rigsemble.catalog.Gpu;
import com.rigsemble.catalog.Memory;
import com.rigsemble.catalog.Motherboard;
import com.rigsemble.catalog.Part;
import com.rigsemble.catalog.PowerSupply;
import com.rigsemble.catalog.Socket;
import com.rigsemble.catalog.Storage;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Reads the parts catalog, in catalog order. */
public final class CatalogRepository {

    private final Database db;

    public CatalogRepository(Database db) {
        this.db = Objects.requireNonNull(db, "db");
    }

    public Catalog load() {
        return db.read("load the parts catalog", c -> {
            List<Part> parts = new ArrayList<>();
            try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("SELECT * FROM parts ORDER BY position")) {
                while (rs.next()) {
                    parts.add(read(rs));
                }
            }
            return new Catalog(parts);
        });
    }

    /** Unreadable stored data surfaces as an SQLException, which the database layer turns into StorageException. */
    private static Part read(ResultSet rs) throws SQLException {
        try {
            String id = rs.getString("id");
            String name = rs.getString("name");
            String shortName = rs.getString("short_name");
            String spec = rs.getString("spec");
            long price = price(rs);
            Category category = Category.valueOf(rs.getString("category"));
            return switch (category) {
                case CPU -> new Cpu(id, name, shortName, spec, price, socket(rs), num(rs, "tdp_w"), num(rs, "score"));
                case GPU -> new Gpu(id, name, shortName, spec, price, num(rs, "tdp_w"), num(rs, "score"),
                        num(rs, "length_px"), num(rs, "height_px"), num(rs, "fans"));
                case MOTHERBOARD -> new Motherboard(id, name, shortName, spec, price, socket(rs));
                case MEMORY -> new Memory(id, name, shortName, spec, price, num(rs, "capacity_gb"), num(rs, "score"));
                case STORAGE -> new Storage(id, name, shortName, spec, price);
                case PSU -> new PowerSupply(id, name, shortName, spec, price, num(rs, "watts"), num(rs, "width_px"));
                case CASE -> new Case(id, name, shortName, spec, price, num(rs, "width_px"), num(rs, "height_px"),
                        num(rs, "glass") != 0);
            };
        } catch (RuntimeException e) {
            throw new SQLException("Unreadable part row", e);
        }
    }

    /** The price must be a whole number above 0: a hand-typed "235,000" or 2.5 would otherwise be read as a wrong price. */
    private static long price(ResultSet rs) throws SQLException {
        Object value = rs.getObject("price_pkr");
        if ((value instanceof Integer || value instanceof Long) && ((Number) value).longValue() > 0) {
            return ((Number) value).longValue();
        }
        throw new SQLException("Invalid value in column price_pkr");
    }

    private static Socket socket(ResultSet rs) throws SQLException {
        String value = rs.getString("socket");
        if (value == null) {
            throw new SQLException("Missing value in column socket");
        }
        return Socket.valueOf(value);
    }

    /** A number a part type needs; NULL is an error, not 0. */
    private static int num(ResultSet rs, String column) throws SQLException {
        int v = rs.getInt(column);
        if (rs.wasNull()) {
            throw new SQLException("Missing value in column " + column);
        }
        return v;
    }
}
