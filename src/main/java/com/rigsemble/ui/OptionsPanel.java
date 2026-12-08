package com.rigsemble.ui;

import com.rigsemble.build.Build;
import com.rigsemble.build.Compatibility;
import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.Inventory;
import com.rigsemble.catalog.Part;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.WeakChangeListener;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** The parts to choose from in the active category. */
final class OptionsPanel extends VBox {

    private static final int COLUMNS = 3;
    /** Below this width the cards use slightly smaller text, so that both prices fit on one line. */
    private static final double FULL_TEXT_WIDTH = 680;

    private final AppState state;
    private final Compatibility compatibility = new Compatibility();
    private final Label categoryName = BuilderUi.label("", "section-title");
    private final Label currentName = BuilderUi.label("", "muted", "current-part");
    private final GridPane grid = new GridPane(10, 10);
    private final ToggleGroup group = new ToggleGroup();
    private final List<OptionCard> cards = new ArrayList<>();

    private final Button remove = new Button("Remove");
    private final Label nothing =
            BuilderUi.wrappingLabel("There is nothing to choose from right now.", "muted", "no-options");
    /** The card to keep in view, and whether the next layout has to scroll to it. */
    private OptionCard cardToShow;
    private boolean scrollToCard;
    /** Shows one row of cards and scrolls the rest, so that a long list never makes the PC smaller. */
    private final ScrollPane scroll = new ScrollPane(grid) {
        @Override
        protected double computeMinHeight(double width) {
            return rowHeight();
        }

        @Override
        protected double computePrefHeight(double width) {
            return rowHeight();
        }

        @Override
        protected double computeMaxHeight(double width) {
            return grid.prefHeight(getWidth());
        }
    };

    // Kept in fields because AppState outlives this panel and only holds them weakly.
    private final ChangeListener<Build> buildListener = (o, old, build) -> showBuild(build);
    private final ChangeListener<Inventory> inventoryListener = (o, old, inventory) -> {
        if (inventory != null) {
            showCategory(state().getActiveCategory());
        }
    };
    private final ChangeListener<Category> categoryListener = (o, old, category) -> showCategory(category);

    OptionsPanel(AppState state) {
        super(12);
        this.state = state;
        getStyleClass().addAll("panel", "options-panel");
        scroll.getStyleClass().add("options-scroll");
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        categoryName.setId("options-category");
        remove.setId("remove-part");
        remove.getStyleClass().addAll("ghost", "remove-part");
        remove.setOnAction(e -> {
            boolean ring = BuilderUi.showsRing(remove);
            state.setBuild(state.getBuild().without(state.getActiveCategory()));
            focusFirst(ring);
        });
        HBox header = new HBox(5, categoryName, currentName, remove, BuilderUi.spacer(),
                BuilderUi.label("Sample prices", "muted", "small"));
        header.setAlignment(Pos.BASELINE_LEFT);
        for (int i = 0; i < COLUMNS; i++) {
            ColumnConstraints column = new ColumnConstraints();
            column.setPercentWidth(100.0 / COLUMNS);
            grid.getColumnConstraints().add(column);
        }
        VBox.setVgrow(scroll, Priority.SOMETIMES);
        getChildren().addAll(header, nothing, scroll);
        widthProperty().addListener((o, old, width) ->
                BuilderUi.toggle(this, "narrow", width.doubleValue() < FULL_TEXT_WIDTH));
        // A scroll pane doesn't ask for a new height by itself when its content changes size.
        widthProperty().addListener(o -> scroll.requestLayout());
        grid.heightProperty().addListener(o -> scroll.requestLayout());
        grid.heightProperty().addListener(o -> showCard(cardToShow));
        scroll.viewportBoundsProperty().addListener((o, old, view) -> {
            if (old.getHeight() != view.getHeight()) {
                showCard(cardToShow);
            }
        });

        BuilderUi.chooseWithArrowKeys(grid, group);

        showCategory(state.getActiveCategory());
        state.buildProperty().addListener(new WeakChangeListener<>(buildListener));
        state.inventoryProperty().addListener(new WeakChangeListener<>(inventoryListener));
        state.activeCategoryProperty().addListener(new WeakChangeListener<>(categoryListener));
    }

    /** For the listeners, which are created before the constructor sets the field. */
    private AppState state() {
        return state;
    }

    private void showCategory(Category category) {
        categoryName.setText(category.label());
        group.getToggles().clear();
        cards.clear();
        grid.getChildren().clear();
        for (Part part : state.catalog().parts(category)) {
            OptionCard card = new OptionCard(part);
            card.setToggleGroup(group);
            // Not a listener to the selection: choosing can replace the cards, which the group must not be busy with then.
            card.setOnAction(e -> choose(card));
            card.focusedProperty().addListener((o, was, focused) -> {
                if (focused) {
                    showCard(card);
                }
            });
            grid.add(card, cards.size() % COLUMNS, cards.size() / COLUMNS);
            cards.add(card);
        }
        BuilderUi.show(nothing, cards.isEmpty());
        scroll.setVvalue(0);
        cardToShow = null;
        scrollToCard = false;
        showBuild(state.getBuild());
    }

    /** Updates the cards in place, so the one with the keyboard focus keeps it. */
    private void showBuild(Build build) {
        Part current = build.find(state.getActiveCategory()).orElse(null);
        currentName.setText(current == null ? "" : "· " + current.name());
        remove.setAccessibleText(current == null ? null : "Remove " + current.name());
        BuilderUi.show(remove, current != null);
        if (current == null) {
            group.selectToggle(null);
        }
        for (OptionCard card : cards) {
            card.showBuild(build, compatibility, state.inventory().isAvailable(card.part()));
            if (card.part().equals(current)) {
                card.setSelected(true);
                showCard(card);
            }
        }
    }

    private void showCard(OptionCard card) {
        cardToShow = card;
        scrollToCard = card != null;
        requestLayout();
    }

    private void focusFirst(boolean ring) {
        cards.stream().filter(card -> !card.isDisabled()).findFirst().ifPresent(card -> BuilderUi.focus(card, ring));
    }

    /** Scrolls to a card once its place is known. */
    @Override
    protected void layoutChildren() {
        super.layoutChildren();
        if (scrollToCard) {
            scrollToCard = false;
            scroll.layout();
            BuilderUi.scrollTo(scroll, cardToShow);
        }
    }

    private double rowHeight() {
        double width = Math.max(0, (getWidth() - getInsets().getLeft() - getInsets().getRight()
                - (COLUMNS - 1) * grid.getHgap()) / COLUMNS);
        return cards.stream().mapToDouble(card -> card.prefHeight(width)).max().orElse(0);
    }

    private void choose(OptionCard card) {
        if (!state.getBuild().find(card.part().category()).equals(Optional.of(card.part()))) {
            boolean focused = card.isFocused();
            boolean ring = BuilderUi.showsRing(card);
            state.choose(card.part());
            // The next kind of part may have replaced the cards.
            if (focused && !cards.contains(card)) {
                focusFirst(ring);
            }
        }
    }
}
