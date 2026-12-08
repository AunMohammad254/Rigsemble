package com.rigsemble.ui;

import com.rigsemble.Money;
import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.IncompletePart;
import com.rigsemble.catalog.Inventory;
import com.rigsemble.catalog.Part;
import com.rigsemble.catalog.StockItem;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** The owner's parts: prices, stock, what customers can see, and new parts. */
final class OwnerPartsScreen extends OwnerScreen {

    private final ListView<PartRow> list = new ListView<>();
    private List<PartRow> rows = List.of();
    private Predicate<PartRow> filter = row -> true;

    OwnerPartsScreen(AppState state, Navigator navigator, AppServices services) {
        super(state, navigator, services, Screen.OWNER_PARTS);
        FilterBar<Predicate<PartRow>> filters = new FilterBar<>("filter-", chosen -> {
            filter = chosen;
            showList(selectedId());
        });
        filters.add("ALL", "All", filter);
        for (Category category : Category.values()) {
            filters.add(category.name(), category.label(), row -> row.category() == category);
        }
        Button add = button("add-part", "Add a part", "primary", this::showNewPart);
        add.setGraphic(Icons.PLUS.node(14));

        list.setId("owner-parts");
        list.setAccessibleText("Parts");
        list.setPlaceholder(BuilderUi.wrappingLabel("There are no parts of this type.", "muted"));
        list.setCellFactory(view -> new Cell());
        list.getSelectionModel().selectedItemProperty().addListener((o, was, now) -> {
            if (now != null) {
                show(now);
            }
        });
        arrangeList(add, filters, list);
        load();
    }

    @Override
    protected void load() {
        loadInBackground(orders()::inventory, inventory -> show(inventory, selectedId()));
    }

    /** Shows new data here and to customers. */
    private void show(Inventory inventory, String openId) {
        state().refresh(inventory);
        rows = PartRow.of(inventory);
        showList(openId);
    }

    private void showList(String openId) {
        list.getSelectionModel().clearSelection();
        list.getItems().setAll(rows.stream().filter(filter).toList());
        list.getItems().stream().filter(row -> row.id().equals(openId)).findFirst().ifPresentOrElse(row -> {
            list.getSelectionModel().select(row);
            list.scrollTo(row);
        }, () -> {
            // Without one to open, a new part that is being filled in stays.
            if (openId != null) {
                showDetails();
            }
        });
    }

    private String selectedId() {
        PartRow selected = list.getSelectionModel().getSelectedItem();
        return selected == null ? null : selected.id();
    }

    private void show(PartRow row) {
        row.item().ifPresent(this::showItem);
        row.incomplete().ifPresent(this::showIncomplete);
    }

    private void showItem(StockItem item) {
        Part part = item.part();
        NumberField price = NumberField.price();
        price.setValue(part.pricePkr());
        NumberField stock = NumberField.stock();
        stock.setValue(item.quantity());
        Runnable save = () -> {
            // Both are checked, so that both mistakes show.
            boolean right = price.check() & stock.check();
            if (right) {
                // Read here, because the change runs in the background.
                int newPrice = price.value();
                int newStock = stock.value();
                changeItem(part, now -> {
                    now.item(part.id()).setPrice(newPrice);
                    now.item(part.id()).setQuantity(newStock);
                }, part.name() + " is saved.");
            } else {
                (price.hasError() ? price : stock).focusInput();
            }
        };
        price.input().setOnAction(e -> save.run());
        stock.input().setOnAction(e -> save.run());
        Button visibility = item.hidden()
                ? button("show-part", "Show to customers", "secondary", () -> changeItem(part,
                        now -> now.show(part.id()), "Customers can see " + part.name() + " now."))
                : button("hide-part", "Hide from customers", "secondary", () -> changeItem(part,
                        now -> now.hide(part.id()), part.name() + " is hidden from customers."));
        showDetails(panel(title(part.name(), part.category().label() + " · " + part.spec()), columns(14, price, stock),
                new HBox(10, button("save-part", "Save", "primary", save), visibility),
                BuilderUi.wrappingLabel("PCs already in a cart and old orders keep their price.", "small", "muted")));
    }

    private void changeItem(Part part, Consumer<Inventory> change, String message) {
        change(() -> orders().changePart(part.id(), change), now -> {
            show(now, part.id());
            showSuccess(message);
        });
    }

    private void showNewPart() {
        list.getSelectionModel().clearSelection();
        StackPane place = new StackPane();
        Consumer<PartKind> showForm = kind -> {
            PartForm form = kind.newForm();
            place.getChildren().setAll(new VBox(16, form, button("save-new-part", "Add part", "primary", () -> {
                if (form.check()) {
                    Part part = form.createPart("own-" + UUID.randomUUID());
                    int stock = form.stock();
                    savePart(part, () -> orders().addPart(part, stock), " is added. Customers can see it now.");
                }
            })));
        };
        FilterBar<PartKind> kinds = new FilterBar<>("kind-", showForm);
        for (PartKind kind : PartKind.values()) {
            kinds.add(kind.name(), kind.label(), kind);
        }
        showForm.accept(PartKind.values()[0]);
        showDetails(panel(title("Add a part", "Choose what kind of part it is."), kinds, place));
    }

    private void showIncomplete(IncompletePart known) {
        PartForm form = PartKind.of(known.category()).newForm();
        form.show(known);
        showDetails(panel(title(known.name(), "This part needs its measurements before customers can see it."), form,
                button("save-new-part", "Save", "primary", () -> {
                    if (form.check()) {
                        Part part = form.createPart(known.id());
                        int stock = form.stock();
                        savePart(part, () -> orders().completePart(part, stock),
                                " is complete. Show it when customers may see it.");
                    }
                })));
    }

    private void savePart(Part part, Runnable save, String message) {
        change(() -> {
            save.run();
            return orders().inventory();
        }, now -> {
            show(now, part.id());
            showSuccess(part.name() + message);
        });
    }

    /** A refusal, such as hiding the last part of a type, explains itself. */
    @Override
    protected String problemText(Throwable error) {
        return error instanceof IllegalStateException ? error.getMessage() + "." : super.problemText(error);
    }

    private static VBox title(String name, String text) {
        return new VBox(4, BuilderUi.wrappingLabel(name, "section-title"), BuilderUi.wrappingLabel(text, "muted"));
    }

    private static VBox panel(Node... nodes) {
        VBox panel = new VBox(16, nodes);
        panel.getStyleClass().add("panel");
        return panel;
    }

    private static Button button(String id, String text, String styleClass, Runnable action) {
        Button button = new Button(text);
        button.setId(id);
        button.getStyleClass().add(styleClass);
        button.setOnAction(e -> action.run());
        return button;
    }

    /** A part in the list. */
    private static final class Cell extends ListCell<PartRow> {

        private final Label name = new Label();
        private final Label price = new Label();
        private final Label category = BuilderUi.label("", "small", "muted");
        private final Label stock = BuilderUi.label("", "small");
        private final VBox content;

        Cell() {
            price.setMinWidth(USE_PREF_SIZE);
            stock.setMinWidth(USE_PREF_SIZE);
            HBox top = new HBox(10, name, BuilderUi.spacer(), price);
            top.setAlignment(Pos.CENTER_LEFT);
            content = new VBox(4, top, new HBox(10, category, BuilderUi.spacer(), stock));
            setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            // Narrower than the list, so that it never needs to scroll sideways.
            setPrefWidth(0);
        }

        @Override
        protected void updateItem(PartRow row, boolean empty) {
            super.updateItem(row, empty);
            if (empty || row == null) {
                setGraphic(null);
                setAccessibleText(null);
                return;
            }
            name.setText(row.name());
            price.setText(Money.format(row.pricePkr()));
            category.setText(row.category().label());
            stock.setText(row.state());
            BuilderUi.toggle(stock, "conflict", row.needsAttention());
            BuilderUi.toggle(stock, "muted", !row.needsAttention());
            setGraphic(content);
            setAccessibleText(String.join(", ", row.name(), row.category().label(), price.getText(), row.state()));
        }
    }
}
