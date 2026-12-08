package com.rigsemble.storage;

import com.rigsemble.catalog.AirCooler;
import com.rigsemble.catalog.Case;
import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.Cooler;
import com.rigsemble.catalog.Cpu;
import com.rigsemble.catalog.Gpu;
import com.rigsemble.catalog.LiquidCooler;
import com.rigsemble.catalog.Memory;
import com.rigsemble.catalog.MemoryType;
import com.rigsemble.catalog.Motherboard;
import com.rigsemble.catalog.Part;
import com.rigsemble.catalog.PowerSupply;
import com.rigsemble.catalog.Socket;
import com.rigsemble.catalog.Storage;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Turns parts into rows of the parts table and back. */
final class PartRows {

    /** The columns for details that only some types of part have. Each part fills in its own. */
    private static final Set<String> DETAIL_COLUMNS = Set.of("socket", "tdp_w", "score", "capacity_gb", "watts", "length_px",
            "width_px", "height_px", "fans", "glass", "length_mm", "memory_type", "cooling_w", "sockets", "height_mm",
            "radiator_mm", "max_gpu_mm", "max_cooler_mm", "max_radiator_mm");

    private PartRows() {
    }

    /** Adds the part after the others. */
    static void insert(Connection c, Part part, int quantity) throws SQLException {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("id", part.id());
        values.put("category", part.category().name());
        values.put("name", part.name());
        values.put("short_name", part.shortName());
        values.put("spec", part.spec());
        values.put("price_pkr", part.pricePkr());
        values.put("stock", quantity);
        values.putAll(details(part));
        String sql = "INSERT INTO parts (position, " + String.join(", ", values.keySet())
                + ") VALUES ((SELECT COALESCE(MAX(position), -1) + 1 FROM parts), "
                + String.join(", ", Collections.nCopies(values.size(), "?")) + ")";
        run(c, sql, new ArrayList<>(values.values()));
    }

    /** Writes the part's details into the row with its id, and leaves its price and stock alone. */
    static void updateDetails(Connection c, Part part) throws SQLException {
        updateDetails(c, part, DETAIL_COLUMNS);
    }

    /** Writes only the details in these columns. */
    static void updateDetails(Connection c, Part part, Set<String> columns) throws SQLException {
        Map<String, Object> values = new LinkedHashMap<>(details(part));
        values.keySet().retainAll(columns);
        if (values.isEmpty()) {
            return;
        }
        String set = values.keySet().stream().map(column -> column + " = ?").collect(Collectors.joining(", "));
        List<Object> arguments = new ArrayList<>(values.values());
        arguments.add(part.id());
        run(c, "UPDATE parts SET " + set + " WHERE id = ?", arguments);
    }

    private static Map<String, Object> details(Part part) {
        Map<String, Object> details = part.details();
        // The names become part of the SQL, so only known ones are allowed.
        if (!DETAIL_COLUMNS.containsAll(details.keySet())) {
            throw new IllegalArgumentException("Unknown detail of " + part.id());
        }
        return details;
    }

    static void run(Connection c, String sql, List<Object> arguments) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < arguments.size(); i++) {
                ps.setObject(i + 1, arguments.get(i));
            }
            ps.executeUpdate();
        }
    }

    /** Unreadable stored data surfaces as an SQLException, which the database layer turns into StorageException. */
    static Part read(ResultSet rs) throws SQLException {
        try {
            String id = rs.getString("id");
            String name = rs.getString("name");
            String shortName = rs.getString("short_name");
            String spec = rs.getString("spec");
            long price = price(rs);
            return switch (Category.valueOf(rs.getString("category"))) {
                case CPU -> new Cpu(id, name, shortName, spec, price, socket(rs), num(rs, "tdp_w"), num(rs, "score"));
                case COOLER -> cooler(rs, id, name, shortName, spec, price);
                case GPU -> new Gpu(id, name, shortName, spec, price, num(rs, "tdp_w"), num(rs, "score"),
                        num(rs, "length_mm"), num(rs, "length_px"), num(rs, "height_px"), num(rs, "fans"));
                case MOTHERBOARD -> new Motherboard(id, name, shortName, spec, price, socket(rs), memoryType(rs));
                case MEMORY -> new Memory(id, name, shortName, spec, price, memoryType(rs), num(rs, "capacity_gb"),
                        num(rs, "score"));
                case STORAGE -> new Storage(id, name, shortName, spec, price);
                case PSU -> new PowerSupply(id, name, shortName, spec, price, num(rs, "watts"), num(rs, "width_px"));
                case CASE -> new Case(id, name, shortName, spec, price, num(rs, "width_px"), num(rs, "height_px"),
                        num(rs, "glass") != 0, num(rs, "max_gpu_mm"), num(rs, "max_cooler_mm"), num(rs, "max_radiator_mm"));
            };
        } catch (RuntimeException e) {
            throw new SQLException("Unreadable part row", e);
        }
    }

    private static Cooler cooler(ResultSet rs, String id, String name, String shortName, String spec, long price)
            throws SQLException {
        int coolingW = num(rs, "cooling_w");
        Set<Socket> sockets = Arrays.stream(text(rs, "sockets").split(",")).map(Socket::valueOf).collect(Collectors.toSet());
        return rs.getObject("radiator_mm") != null
                ? new LiquidCooler(id, name, shortName, spec, price, coolingW, sockets, num(rs, "radiator_mm"))
                : new AirCooler(id, name, shortName, spec, price, coolingW, sockets, num(rs, "height_mm"));
    }

    /** The price must be a whole number above 0: a hand-typed "235,000" or 2.5 would otherwise be read as a wrong price. */
    static long price(ResultSet rs) throws SQLException {
        Object value = rs.getObject("price_pkr");
        if ((value instanceof Integer || value instanceof Long) && ((Number) value).longValue() > 0) {
            return ((Number) value).longValue();
        }
        throw new SQLException("Invalid value in column price_pkr");
    }

    private static Socket socket(ResultSet rs) throws SQLException {
        return Socket.valueOf(text(rs, "socket"));
    }

    private static MemoryType memoryType(ResultSet rs) throws SQLException {
        return MemoryType.valueOf(text(rs, "memory_type"));
    }

    /** Text a part type needs; NULL is an error. */
    private static String text(ResultSet rs, String column) throws SQLException {
        String value = rs.getString(column);
        if (value == null) {
            throw new SQLException("Missing value in column " + column);
        }
        return value;
    }

    /** A number a part type needs; NULL is an error, not 0. */
    static int num(ResultSet rs, String column) throws SQLException {
        int v = rs.getInt(column);
        if (rs.wasNull()) {
            throw new SQLException("Missing value in column " + column);
        }
        return v;
    }
}
