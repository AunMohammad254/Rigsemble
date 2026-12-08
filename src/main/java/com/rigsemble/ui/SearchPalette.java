package com.rigsemble.ui;

import com.rigsemble.Money;
import com.rigsemble.catalog.Catalog;
import com.rigsemble.catalog.Part;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The part search, shown over the whole window. The focus stays in its text field; the arrow keys move a highlight
 * through the results. Lives as long as the window.
 */
public final class SearchPalette extends Pane {

    private static final int MAX_RESULTS = 8;
    private static final double WIDTH = 560;
    private static final double TOP = 0.14;

    private final AppState state;
    private final Navigator navigator;
    private final TextField field = new TextField();
    private final VBox results = new VBox();
    private final VBox dialog;
    private final List<Result> rows = new ArrayList<>();
    private int highlighted;
    private Node focusBefore;

    public SearchPalette(AppState state, Navigator navigator) {
        this.state = state;
        this.navigator = navigator;
        getStyleClass().add("search-palette");
        BuilderUi.addStylesheet(this);

        field.setPromptText("Search CPUs, GPUs, memory…");
        field.setAccessibleText("Search parts");
        field.textProperty().addListener((o, old, text) -> showResults());
        HBox.setHgrow(field, Priority.ALWAYS);
        HBox input = new HBox(10, Icons.MAGNIFYING_GLASS.node(14), field, BuilderUi.label("Esc", "key"));
        input.getStyleClass().add("search-input");
        input.setAlignment(Pos.CENTER_LEFT);

        results.getStyleClass().add("search-results");
        HBox hints = new HBox(14, new Label("↵ select"), new Label("↑↓ navigate"), BuilderUi.spacer(),
                new Label("Parts go into your build"));
        hints.getStyleClass().add("search-hints");
        dialog = new VBox(input, results, hints);
        dialog.getStyleClass().add("search-dialog");
        getChildren().add(dialog);

        addEventFilter(KeyEvent.KEY_PRESSED, this::onKey);
        setOnMousePressed(e -> {
            if (e.getTarget() == this) {
                close(false);
            }
        });
        setVisible(false);
        navigator.lockedProperty().addListener((o, was, locked) -> {
            if (locked) {
                close();
            }
        });
    }

    /** The parts whose name, category or spec contains the text, in catalog order. At most 8. */
    public static List<Part> search(Catalog catalog, String text) {
        String query = text.strip().toLowerCase(Locale.ROOT);
        return catalog.all().stream()
                .filter(part -> String.join(" ", part.name(), part.category().label(), part.spec())
                        .toLowerCase(Locale.ROOT).contains(query))
                .limit(MAX_RESULTS)
                .toList();
    }

    /** Does nothing while navigation is locked, because choosing a part leads to the builder. */
    public void open() {
        if (isVisible() || navigator.lockedProperty().get()) {
            return;
        }
        focusBefore = getScene().getFocusOwner();
        field.clear();
        showResults();
        setVisible(true);
        field.requestFocus();
    }

    /** Closes the search, if it is open, without changing the build. */
    void close() {
        if (isVisible()) {
            close(BuilderUi.showsRing(focusBefore));
        }
    }

    private void close(boolean byKey) {
        setVisible(false);
        Node target = focusBefore;
        focusBefore = null;
        // Choosing a part can replace the control that had the focus.
        if (target == null || target.getScene() != getScene()) {
            target = getScene().getRoot().lookup("#open-search");
        }
        if (target != null && byKey) {
            BuilderUi.focusWithRing(target);
        } else if (target != null) {
            target.requestFocus();
        }
    }

    private void choose(Part part, boolean byKey) {
        state.choose(part);
        if (navigator.currentProperty().get() != Screen.BUILDER) {
            navigator.show(Screen.BUILDER);
        }
        close(byKey);
        Toast.show(part.name() + " added to build");
    }

    private void onKey(KeyEvent event) {
        switch (event.getCode()) {
            case ESCAPE -> close(true);
            case DOWN -> moveHighlight(1);
            case UP -> moveHighlight(-1);
            case ENTER -> {
                if (!rows.isEmpty() && !rows.get(highlighted).isDisabled()) {
                    choose(rows.get(highlighted).part, true);
                }
            }
            // The text field is the only stop, so the focus can't reach the screen behind.
            case TAB -> { }
            default -> {
                return;
            }
        }
        event.consume();
    }

    private void moveHighlight(int step) {
        if (!rows.isEmpty()) {
            highlight(Math.floorMod(highlighted + step, rows.size()));
        }
    }

    private void highlight(int index) {
        highlighted = index;
        for (int i = 0; i < rows.size(); i++) {
            BuilderUi.toggle(rows.get(i), "highlighted", i == index);
        }
        field.setAccessibleHelp(rows.isEmpty() ? "No results found." : rows.get(index).getAccessibleText());
    }

    private void showResults() {
        rows.clear();
        for (Part part : search(state.catalog(), field.getText())) {
            int index = rows.size();
            Result row = new Result(part, state.getBuild().parts().contains(part), state.inventory().isAvailable(part));
            row.setOnAction(e -> choose(part, false));
            // Moved, not entered: a pointer that happens to rest here shouldn't take the highlight.
            row.setOnMouseMoved(e -> highlight(index));
            rows.add(row);
        }
        if (rows.isEmpty()) {
            results.getChildren().setAll(BuilderUi.label("No results found.", "muted", "search-empty"));
        } else {
            results.getChildren().setAll(rows);
        }
        highlight(0);
    }

    @Override
    protected void layoutChildren() {
        dialog.resizeRelocate(snapPositionX((getWidth() - WIDTH) / 2), snapPositionY(TOP * getHeight()),
                WIDTH, dialog.prefHeight(WIDTH));
    }

    private static final class Result extends FilledButton {

        private final Part part;

        Result(Part part, boolean inBuild, boolean inStock) {
            HBox content = new HBox(10);
            super(content);
            this.part = part;
            getStyleClass().add("search-result");
            setFocusTraversable(false);
            VBox text = new VBox(1, BuilderUi.label(part.name(), "result-name"),
                    BuilderUi.label(part.category().label() + " · " + part.spec(), "muted", "tiny"));
            VBox price = new VBox(1, BuilderUi.label(Money.format(part.pricePkr()), "small"));
            price.setAlignment(Pos.CENTER_RIGHT);
            setDisable(!inStock);
            if (!inStock) {
                price.getChildren().add(BuilderUi.label("Out of stock", "in-build"));
            } else if (inBuild) {
                price.getChildren().add(BuilderUi.label("In build", "in-build"));
            }
            content.setAlignment(Pos.CENTER_LEFT);
            content.getChildren().addAll(Icons.of(part.category()).node(16), text, BuilderUi.spacer(), price);
            setAccessibleText(String.join(", ", part.name(), part.category().label(), part.spec(),
                    Money.format(part.pricePkr())) + (!inStock ? ", Out of stock" : inBuild ? ", In build" : ""));
        }
    }
}
