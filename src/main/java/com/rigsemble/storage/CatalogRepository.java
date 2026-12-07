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

    private static Part read(ResultSet rs) throws SQLException {
        String id = rs.getString("id");
        String name = rs.getString("name");
        String shortName = rs.getString("short_name");
        String spec = rs.getString("spec");
        long price = rs.getLong("price_pkr");
        Category category = Category.valueOf(rs.getString("category"));
        return switch (category) {
            case CPU -> new Cpu(id, name, shortName, spec, price, socket(rs), rs.getInt("tdp_w"), rs.getInt("score"));
            case GPU -> new Gpu(id, name, shortName, spec, price, rs.getInt("tdp_w"), rs.getInt("score"),
                    rs.getInt("length_px"), rs.getInt("height_px"), rs.getInt("fans"));
            case MOTHERBOARD -> new Motherboard(id, name, shortName, spec, price, socket(rs));
            case MEMORY -> new Memory(id, name, shortName, spec, price, rs.getInt("capacity_gb"), rs.getInt("score"));
            case STORAGE -> new Storage(id, name, shortName, spec, price);
            case PSU -> new PowerSupply(id, name, shortName, spec, price, rs.getInt("watts"), rs.getInt("width_px"));
            case CASE -> new Case(id, name, shortName, spec, price, rs.getInt("width_px"), rs.getInt("height_px"),
                    rs.getInt("glass") != 0);
        };
    }

    private static Socket socket(ResultSet rs) throws SQLException {
        return Socket.valueOf(rs.getString("socket"));
    }
}
