package com.rigsemble.ui;

import com.rigsemble.Money;
import com.rigsemble.checkout.CancelResult;
import com.rigsemble.order.Order;
import com.rigsemble.order.OrderStatus;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.function.Function;
import java.util.function.Predicate;

/** The owner's orders: the list on the left and the chosen one on the right. */
final class OwnerOrdersScreen extends PurchaseScreen {

    private static final System.Logger LOG = System.getLogger(OwnerOrdersScreen.class.getName());
    private static final double LIST_WIDTH = 500;

    private final AppState state;
    private final AppServices services;
    private final TextField search = new TextField();
    private final FlowPane filters = new FlowPane(6, 6);
    private final ToggleGroup filterGroup = new ToggleGroup();
    private final ListView<Order> list = new ListView<>();
    private final Label empty = BuilderUi.wrappingLabel("", "muted");
    private final Notice notice = new Notice();
    private final Button reload = new Button("Try again");
    private final VBox details = new VBox();

    private List<Order> orders = List.of();
    /** Unpaid orders are left out unless the owner asks for them, because the customer may still change them. */
    private Predicate<Order> filter = order -> !order.status().isOpen();
    private boolean busy;

    OwnerOrdersScreen(AppState state, Navigator navigator, AppServices services) {
        this.state = state;
        this.services = services;

        search.setId("order-search");
        search.setPromptText("Order number, name or phone");
        search.setAccessibleText("Search orders by number, name or phone");
        search.textProperty().addListener((o, was, now) -> showList());
        addFilter("CURRENT", "All paid", filter);
        for (OrderStatus status : OrderStatus.values()) {
            addFilter(status.name(), status.label(), order -> order.status() == status);
        }
        filterGroup.getToggles().getFirst().setSelected(true);
        BuilderUi.chooseWithArrowKeys(filters, filterGroup);

        list.setId("owner-orders");
        list.setPlaceholder(empty);
        list.setCellFactory(view -> new Row());
        list.setAccessibleText("Orders");
        list.getSelectionModel().selectedItemProperty().addListener((o, was, now) -> showDetails(now));
        VBox.setVgrow(list, Priority.ALWAYS);
        reload.setId("reload-orders");
        reload.getStyleClass().add("secondary");
        reload.setOnAction(e -> load(0));
        BuilderUi.show(reload, false);

        VBox left = new VBox(12, search, filters, list);
        left.setMinWidth(LIST_WIDTH);
        left.setMaxWidth(LIST_WIDTH);
        ScrollPane right = new ScrollPane(details);
        right.setFitToWidth(true);
        right.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        HBox.setHgrow(right, Priority.ALWAYS);
        HBox columns = new HBox(20, left, right);
        VBox.setVgrow(columns, Priority.ALWAYS);
        VBox page = new VBox(14, new OwnerTabs(navigator, services.owner(), Screen.OWNER_ORDERS),
                notice, reload, columns);
        page.getStyleClass().addAll("purchase-page", "owner-page");
        getChildren().setAll(page);
        load(0);
    }

    private void addFilter(String id, String text, Predicate<Order> test) {
        ToggleButton button = new ToggleButton(text) {
            /** One filter is always on. */
            @Override
            public void fire() {
                if (!isSelected()) {
                    super.fire();
                }
            }
        };
        button.setId("filter-" + id);
        button.getStyleClass().add("filter");
        button.setToggleGroup(filterGroup);
        button.setOnAction(e -> {
            filter = test;
            showList();
        });
        filters.getChildren().add(button);
    }

    /** @param openId the order to show afterwards, or 0 */
    private void load(long openId) {
        services.run(state, services.orders()::allOrders, loaded -> {
            orders = loaded;
            if (reload.isVisible()) {
                BuilderUi.show(reload, false);
                notice.clear();
            }
            showList();
            list.getItems().stream().filter(order -> order.id() == openId).findFirst().ifPresentOrElse(
                    list.getSelectionModel()::select,
                    // It may not match the filter any more, but the owner is still working on it.
                    () -> orders.stream().filter(order -> order.id() == openId).findFirst().ifPresent(this::showDetails));
        }, error -> {
            Failures.log(LOG, "Loading the orders", error);
            notice.show(Notice.Kind.PROBLEM, "The orders couldn't be loaded.");
            BuilderUi.show(reload, true);
        });
    }

    private void showList() {
        Order chosen = list.getSelectionModel().getSelectedItem();
        list.getItems().setAll(orders.stream().filter(filter).filter(order -> order.matches(search.getText())).toList());
        empty.setText(orders.stream().allMatch(order -> order.status().isOpen()) && search.getText().isBlank()
                && list.getItems().isEmpty() && filterGroup.getToggles().getFirst().isSelected()
                ? "No orders yet. Paid orders appear here." : "No orders match.");
        if (chosen != null && list.getItems().contains(chosen)) {
            list.getSelectionModel().select(chosen);
        }
    }

    private void showDetails(Order order) {
        if (order == null) {
            details.getChildren().clear();
            return;
        }
        details.getChildren().setAll(new OwnerOrderDetails(order,
                () -> change(order, () -> services.orders().advance(order.id()),
                        changed -> "Order " + order.number() + " is now " + changed.statusLabel().toLowerCase(Locale.ROOT) + "."),
                () -> change(order, () -> services.orders().cancel(order.id()),
                        result -> "Order " + order.number() + " is cancelled. " + (result == CancelResult.RESTOCKED
                                ? "Its parts are back in stock."
                                : "Correct the stock of its parts by hand, because this order doesn't list them all."))));
    }

    private <T> void change(Order order, Callable<T> work, Function<T, String> message) {
        if (busy) {
            return;
        }
        busy = true;
        services.run(state, work, result -> {
            busy = false;
            notice.show(Notice.Kind.SUCCESS, message.apply(result));
            notice.requestFocus();
            load(order.id());
            // Cancelling changes the stock that customers see.
            services.run(state, services.orders()::inventory, state::refresh,
                    error -> Failures.log(LOG, "Loading the stock", error));
        }, error -> {
            busy = false;
            Failures.log(LOG, "Changing an order", error);
            notice.show(Notice.Kind.PROBLEM, "That didn't work, so the order is unchanged. Please try again.");
            load(order.id());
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
