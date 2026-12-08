package com.rigsemble.ui;

import com.rigsemble.Money;
import com.rigsemble.checkout.CancelResult;
import com.rigsemble.order.Order;
import com.rigsemble.order.OrderStatus;
import javafx.geometry.Pos;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.function.Function;
import java.util.function.Predicate;

/** The owner's orders. */
final class OwnerOrdersScreen extends OwnerScreen {

    private final TextField search = new TextField();
    private final FilterBar<Predicate<Order>> filters;
    private final ListView<Order> list = new ListView<>();
    private final Label empty = BuilderUi.wrappingLabel("", "muted");

    private List<Order> orders = List.of();
    /** Unpaid orders are left out unless the owner asks for them, because the customer may still change them. */
    private Predicate<Order> filter = order -> !order.status().isOpen();

    OwnerOrdersScreen(AppState state, Navigator navigator, AppServices services) {
        super(state, navigator, services, Screen.OWNER_ORDERS);
        search.setId("order-search");
        search.setPromptText("Order number, name or phone");
        search.setAccessibleText("Search orders by number, name or phone");
        search.textProperty().addListener((o, was, now) -> showList());
        filters = new FilterBar<>("filter-", chosen -> {
            filter = chosen;
            showList();
        });
        filters.add("CURRENT", "All paid", filter);
        for (OrderStatus status : OrderStatus.values()) {
            filters.add(status.name(), status.label(), order -> order.status() == status);
        }
        list.setId("owner-orders");
        list.setPlaceholder(empty);
        list.setCellFactory(view -> new Row());
        list.setAccessibleText("Orders");
        list.getSelectionModel().selectedItemProperty().addListener((o, was, now) -> show(now));
        arrangeList(search, filters, list);
        load();
    }

    @Override
    protected void load() {
        Order chosen = list.getSelectionModel().getSelectedItem();
        load(chosen == null ? 0 : chosen.id());
    }

    /** @param openId the order to show afterwards, or 0 */
    private void load(long openId) {
        loadInBackground(orders()::allOrders, loaded -> {
            orders = loaded;
            showList();
            list.getItems().stream().filter(order -> order.id() == openId).findFirst().ifPresentOrElse(
                    list.getSelectionModel()::select,
                    // It may not match the filter any more, but the owner is still working on it.
                    () -> orders.stream().filter(order -> order.id() == openId).findFirst().ifPresent(this::show));
        });
    }

    private void showList() {
        Order chosen = list.getSelectionModel().getSelectedItem();
        list.getItems().setAll(orders.stream().filter(filter).filter(order -> order.matches(search.getText())).toList());
        boolean nothingYet = filters.isFirstOn() && search.getText().isBlank();
        empty.setText(nothingYet ? "No orders yet. Paid orders appear here." : "No orders match.");
        if (chosen != null && list.getItems().contains(chosen)) {
            list.getSelectionModel().select(chosen);
        }
    }

    private void show(Order order) {
        if (order == null) {
            showDetails();
            return;
        }
        showDetails(new OwnerOrderDetails(order,
                () -> changeOrder(order, () -> orders().advance(order.id(), order.status()), changed -> "Order " + order.number()
                        + " is now " + changed.statusLabel().toLowerCase(Locale.ROOT) + "."),
                () -> changeOrder(order, () -> orders().cancel(order.id()),
                        result -> "Order " + order.number() + " is cancelled. " + (result == CancelResult.RESTOCKED
                                ? "Its parts are back in stock."
                                : "Correct the stock of its parts by hand, because this order doesn't list them all."))));
    }

    private <T> void changeOrder(Order order, Callable<T> work, Function<T, String> message) {
        change(work, result -> {
            showSuccess(message.apply(result));
            load(order.id());
            // Cancelling changes the stock that customers see.
            loadInBackground(orders()::inventory, state()::refresh);
        });
    }

    /** An order in the list. */
    private static final class Row extends ListCell<Order> {

        private final Label number = BuilderUi.label("", "choice-title");
        private final Label status = BuilderUi.label("", "badge");
        private final Label total = new Label();
        private final Label who = BuilderUi.label("", "small", "muted");
        private final Label date = BuilderUi.label("", "small", "muted");
        private final VBox content;

        Row() {
            HBox top = new HBox(10, number, status, BuilderUi.spacer(), total);
            top.setAlignment(Pos.CENTER_LEFT);
            HBox.setHgrow(who, Priority.ALWAYS);
            content = new VBox(4, top, new HBox(10, who, BuilderUi.spacer(), date));
            date.setMinWidth(USE_PREF_SIZE);
            setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            // Narrower than the list, so that it never needs to scroll sideways.
            setPrefWidth(0);
        }

        @Override
        protected void updateItem(Order order, boolean isEmpty) {
            super.updateItem(order, isEmpty);
            if (isEmpty || order == null) {
                setGraphic(null);
                setAccessibleText(null);
                return;
            }
            number.setText(order.number());
            status.setText(order.statusLabel());
            BuilderUi.toggle(status, "accent", order.status().isPaid());
            BuilderUi.toggle(status, "conflict", !order.status().isPaid());
            total.setText(Money.format(order.totalPkr()));
            who.setText(order.details().fullName());
            date.setText(OrderProgress.date(order));
            setGraphic(content);
            setAccessibleText(String.join(", ", number.getText(), status.getText(), who.getText(), total.getText(), date.getText()));
        }
    }
}
