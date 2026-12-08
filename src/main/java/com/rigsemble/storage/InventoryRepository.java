package com.rigsemble.storage;

import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.IncompletePart;
import com.rigsemble.catalog.Inventory;
import com.rigsemble.catalog.Part;
import com.rigsemble.catalog.StockItem;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Loads and saves the shop's parts and their stock. */
public final class InventoryRepository {

    private final Database db;

    public InventoryRepository(Database db) {
        this.db = Objects.requireNonNull(db, "db");
    }

    public Inventory load() {
        return db.read("load the parts", InventoryRepository::load);
    }

    static Inventory load(Connection c) throws SQLException {
        List<StockItem> items = new ArrayList<>();
        List<IncompletePart> incomplete = new ArrayList<>();
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("SELECT * FROM parts ORDER BY position")) {
            while (rs.next()) {
                if (PartRows.num(rs, "incomplete") != 0) {
                    incomplete.add(new IncompletePart(rs.getString("id"), Category.valueOf(rs.getString("category")),
                            rs.getString("name"), PartRows.price(rs), PartRows.num(rs, "stock")));
                } else {
                    items.add(new StockItem(PartRows.read(rs), PartRows.num(rs, "stock"), PartRows.num(rs, "hidden") != 0));
                }
            }
        } catch (IllegalArgumentException e) {
            throw new SQLException("Unreadable part row", e);
        }
        return new Inventory(items, incomplete);
    }

    /** Saves the price, stock and visibility of a part that is already there. */
    public void save(StockItem item) {
        db.write("save the part", c -> {
            save(c, item);
            return null;
        });
    }

    static void save(Connection c, StockItem item) throws SQLException {
        PartRows.run(c, "UPDATE parts SET price_pkr = ?, stock = ?, hidden = ? WHERE id = ?",
                List.of(item.part().pricePkr(), item.quantity(), item.hidden() ? 1 : 0, item.part().id()));
    }

    public void add(Part part, int quantity) {
        db.write("add the part", c -> {
            PartRows.insert(c, part, quantity);
            return null;
        });
    }

    /** Fills in an incomplete part. It stays hidden until the owner shows it. */
    public void complete(Part part, int quantity) {
        db.write("save the part", c -> {
            PartRows.updateDetails(c, part);
            PartRows.run(c, "UPDATE parts SET name = ?, short_name = ?, spec = ?, price_pkr = ?, stock = ?, incomplete = 0,"
                            + " hidden = 1 WHERE id = ?",
                    List.of(part.name(), part.shortName(), part.spec(), part.pricePkr(), quantity, part.id()));
            return null;
        });
    }
}
