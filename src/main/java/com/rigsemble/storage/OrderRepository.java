package com.rigsemble.storage;

import com.rigsemble.catalog.Inventory;
import com.rigsemble.catalog.StockItem;
import com.rigsemble.order.CheckoutDetails;
import com.rigsemble.order.DeliveryMethod;
import com.rigsemble.order.EmailStatus;
import com.rigsemble.order.Order;
import com.rigsemble.order.OrderLine;
import com.rigsemble.order.OrderStatus;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.stream.Collectors;
import java.util.Objects;
import java.util.Optional;

/** Saves and loads orders. Each call is one transaction on its own short-lived connection. */
public final class OrderRepository {

    /** Test hook: runs between the order row query and the lines query. Always null in normal use. */
    static volatile Runnable afterOrderRow;

    private final Database db;

    public OrderRepository(Database db) {
        this.db = Objects.requireNonNull(db, "db");
    }

    /** Stores a new order as AWAITING_PAYMENT / NOT_SENT with the delivery fee and the current time. */
    public Order create(CheckoutDetails details, List<OrderLine> lines) {
        Objects.requireNonNull(details, "details");
        Objects.requireNonNull(lines, "lines");
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("An order needs at least one line");
        }
        List<OrderLine> copy = List.copyOf(lines);
        Instant now = Instant.now();
        long fee = details.delivery().feePkr();
        return db.write("save the new order", c -> {
            long id;
            String sql = "INSERT INTO orders (full_name, email, phone, delivery, address, city, delivery_fee_pkr,"
                    + " status, email_status, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setString(1, details.fullName());
                ps.setString(2, details.email());
                ps.setString(3, details.phone());
                ps.setString(4, details.delivery().code());
                ps.setString(5, details.address());
                ps.setString(6, details.city());
                ps.setLong(7, fee);
                ps.setString(8, OrderStatus.AWAITING_PAYMENT.name());
                ps.setString(9, EmailStatus.NOT_SENT.name());
                ps.setString(10, now.toString());
                ps.executeUpdate();
            }
            try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("SELECT last_insert_rowid()")) {
                rs.next();
                id = rs.getLong(1);
            }
            insertLines(c, id, copy);
            return new Order(id, details, copy, fee, OrderStatus.AWAITING_PAYMENT, EmailStatus.NOT_SENT, now);
        });
    }

    /**
     * Updates an existing order. An order that is no longer open accepts only a new email status here; any other
     * difference throws {@link IllegalStateException} and changes nothing.
     */
    public void save(Order order) {
        Objects.requireNonNull(order, "order");
        db.write("save the order", c -> {
            Order stored = load(c, order.id()).orElseThrow(
                    () -> new StorageException("Order " + order.number() + " does not exist in the Rigsemble database at " + db.file()));
            if (!stored.status().isOpen() && !sameExceptEmail(stored, order)) {
                throw new IllegalStateException("A paid order can't be changed");
            }
            write(c, order);
            return null;
        });
    }

    /** A change to an order that may also change the stock. */
    @FunctionalInterface
    public interface Change {
        Order apply(Order order, Inventory inventory);
    }

    /** Changes an order and the stock together: either both are saved or neither is. */
    public Order update(long id, Change change) {
        return db.write("save the order", c -> {
            Order stored = load(c, id).orElseThrow(() -> new NoSuchElementException("No order with id " + id));
            Inventory inventory = InventoryRepository.load(c);
            Map<String, Integer> before = quantities(inventory);
            Order changed = change.apply(stored, inventory);
            for (StockItem item : inventory.items()) {
                if (item.quantity() != before.get(item.part().id())) {
                    InventoryRepository.save(c, item);
                }
            }
            write(c, changed);
            return changed;
        });
    }

    private static Map<String, Integer> quantities(Inventory inventory) {
        return inventory.items().stream().collect(Collectors.toMap(item -> item.part().id(), StockItem::quantity));
    }

    public InventoryRepository inventory() {
        return new InventoryRepository(db);
    }

    /** Every order, newest first. */
    public List<Order> all() {
        return db.read("load the orders", c -> loadAll(c, "SELECT id FROM orders ORDER BY id DESC"));
    }

    private static void write(Connection c, Order order) throws SQLException {
        CheckoutDetails d = order.details();
        String sql = "UPDATE orders SET full_name = ?, email = ?, phone = ?, delivery = ?, address = ?, city = ?,"
                + " delivery_fee_pkr = ?, status = ?, email_status = ? WHERE id = ?";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, d.fullName());
            ps.setString(2, d.email());
            ps.setString(3, d.phone());
            ps.setString(4, d.delivery().code());
            ps.setString(5, d.address());
            ps.setString(6, d.city());
            ps.setLong(7, order.deliveryFeePkr());
            ps.setString(8, order.status().name());
            ps.setString(9, order.emailStatus().name());
            ps.setLong(10, order.id());
            ps.executeUpdate();
        }
        try (PreparedStatement ps = c.prepareStatement("DELETE FROM order_lines WHERE order_id = ?")) {
            ps.setLong(1, order.id());
            ps.executeUpdate();
        }
        insertLines(c, order.id(), order.lines());
    }

    public Optional<Order> find(long id) {
        return db.read("load the order", c -> load(c, id));
    }

    /**
     * Paid orders whose email has not been sent (NOT_SENT) or whose last try failed (FAILED), lowest id first. FAILED
     * orders are included because the email settings are only read at startup: after a wrong password is fixed and
     * the app restarted, the customer's email must still go out.
     */
    public List<Order> awaitingEmail() {
        return db.read("load orders waiting for email", c -> {
            // One read transaction: the id list and every order come from the same snapshot.
            return loadAll(c, "SELECT id FROM orders WHERE status IN ('PAID', 'PACKED', 'SENT', 'DELIVERED')"
                    + " AND email_status IN ('NOT_SENT', 'FAILED') ORDER BY id");
        });
    }

    private static List<Order> loadAll(Connection c, String idQuery) throws SQLException {
        List<Long> ids = new ArrayList<>();
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery(idQuery)) {
            while (rs.next()) {
                ids.add(rs.getLong(1));
            }
        }
        List<Order> out = new ArrayList<>();
        for (long id : ids) {
            load(c, id).ifPresent(out::add);
        }
        return out;
    }

    private static boolean sameExceptEmail(Order stored, Order next) {
        return stored.id() == next.id()
                && stored.details().equals(next.details())
                && stored.lines().equals(next.lines())
                && stored.deliveryFeePkr() == next.deliveryFeePkr()
                && stored.status() == next.status()
                && stored.createdAt().equals(next.createdAt());
    }

    private static void insertLines(Connection c, long orderId, List<OrderLine> lines) throws SQLException {
        try (PreparedStatement line = c.prepareStatement(
                "INSERT INTO order_lines (order_id, line_no, name, unit_price_pkr, quantity) VALUES (?, ?, ?, ?, ?)");
             PreparedStatement part = c.prepareStatement(
                     "INSERT INTO order_line_parts (order_id, line_no, part_no, name, part_id) VALUES (?, ?, ?, ?, ?)")) {
            for (int i = 0; i < lines.size(); i++) {
                OrderLine l = lines.get(i);
                line.setLong(1, orderId);
                line.setInt(2, i);
                line.setString(3, l.name());
                line.setLong(4, l.unitPricePkr());
                line.setInt(5, l.quantity());
                line.executeUpdate();
                for (int j = 0; j < l.partNames().size(); j++) {
                    part.setLong(1, orderId);
                    part.setInt(2, i);
                    part.setInt(3, j);
                    part.setString(4, l.partNames().get(j));
                    part.setString(5, j < l.partIds().size() ? l.partIds().get(j) : null);
                    part.executeUpdate();
                }
            }
        }
    }

    /** Unreadable stored data surfaces as an SQLException, which the database layer turns into StorageException. */
    private static Optional<Order> load(Connection c, long id) throws SQLException {
        try {
            return loadRows(c, id);
        } catch (RuntimeException e) {
            throw new SQLException("Unreadable order row", e);
        }
    }

    private static Optional<Order> loadRows(Connection c, long id) throws SQLException {
        CheckoutDetails details;
        long fee;
        OrderStatus status;
        EmailStatus emailStatus;
        Instant createdAt;
        try (PreparedStatement ps = c.prepareStatement("SELECT * FROM orders WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                details = new CheckoutDetails(rs.getString("full_name"), rs.getString("email"), rs.getString("phone"),
                        DeliveryMethod.fromCode(rs.getString("delivery")), rs.getString("address"), rs.getString("city"));
                fee = rs.getLong("delivery_fee_pkr");
                status = OrderStatus.valueOf(rs.getString("status"));
                emailStatus = EmailStatus.valueOf(rs.getString("email_status"));
                createdAt = Instant.parse(rs.getString("created_at"));
            }
        }
        Runnable hook = afterOrderRow;
        if (hook != null) {
            hook.run();
        }
        List<OrderLine> lines = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT line_no, name, unit_price_pkr, quantity FROM order_lines WHERE order_id = ? ORDER BY line_no");
             PreparedStatement names = c.prepareStatement(
                     "SELECT name, part_id FROM order_line_parts WHERE order_id = ? AND line_no = ? ORDER BY part_no")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    List<String> partNames = new ArrayList<>();
                    List<String> partIds = new ArrayList<>();
                    names.setLong(1, id);
                    names.setInt(2, rs.getInt("line_no"));
                    try (ResultSet nrs = names.executeQuery()) {
                        while (nrs.next()) {
                            partNames.add(nrs.getString(1));
                            if (nrs.getString(2) != null) {
                                partIds.add(nrs.getString(2));
                            }
                        }
                    }
                    lines.add(new OrderLine(rs.getString("name"), partNames, partIds, rs.getLong("unit_price_pkr"), rs.getInt("quantity")));
                }
            }
        }
        return Optional.of(new Order(id, details, lines, fee, status, emailStatus, createdAt));
    }
}
