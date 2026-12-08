package com.rigsemble.ui;

import com.rigsemble.build.Build;
import com.rigsemble.build.Compatibility;
import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.Part;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.WeakChangeListener;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;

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

    private OptionCard chosenCard;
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
    private final ChangeListener<Category> categoryListener = (o, old, category) -> showCategory(category);

    OptionsPanel(AppState state) {
        super(12);
        this.state = state;
        getStyleClass().addAll("panel", "options-panel");
        scroll.getStyleClass().add("options-scroll");
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        categoryName.setId("options-category");
        HBox header = new HBox(5, categoryName, currentName, BuilderUi.spacer(),
                BuilderUi.label("Sample prices", "muted", "small"));
        header.setAlignment(Pos.BASELINE_LEFT);
        for (int i = 0; i < COLUMNS; i++) {
            ColumnConstraints column = new ColumnConstraints();
            column.setPercentWidth(100.0 / COLUMNS);
            grid.getColumnConstraints().add(column);
        }
        VBox.setVgrow(scroll, Priority.SOMETIMES);
        getChildren().addAll(header, scroll);
        widthProperty().addListener((o, old, width) ->
                BuilderUi.toggle(this, "narrow", width.doubleValue() < FULL_TEXT_WIDTH));
        // A scroll pane doesn't ask for a new height by itself when its content changes size.
        widthProperty().addListener(o -> scroll.requestLayout());
        grid.heightProperty().addListener(o -> scroll.requestLayout());

        // Arrow keys select without an action event, so this follows the selection instead.
        group.selectedToggleProperty().addListener((o, old, selected) -> choose(selected));
        BuilderUi.chooseWithArrowKeys(grid, group);

        showCategory(state.getActiveCategory());
        state.buildProperty().addListener(new WeakChangeListener<>(buildListener));
        state.activeCategoryProperty().addListener(new WeakChangeListener<>(categoryListener));
    }

    private void showCategory(Category category) {
        categoryName.setText(category.label());
        group.getToggles().clear();
        cards.clear();
        grid.getChildren().clear();
        for (Part part : state.catalog().parts(category)) {
            OptionCard card = new OptionCard(part);
            card.setToggleGroup(group);
            grid.add(card, cards.size() % COLUMNS, cards.size() / COLUMNS);
            cards.add(card);
        }
        showBuild(state.getBuild());
    }

    /** Updates the cards in place, so the one with the keyboard focus keeps it. */
    private void showBuild(Build build) {
        Part current = build.part(state.getActiveCategory());
        currentName.setText("· " + current.name());
        for (OptionCard card : cards) {
            card.showBuild(build, compatibility);
            if (card.part().equals(current)) {
                card.setSelected(true);
                chosenCard = card;
                requestLayout();
            }
        }
    }

    /** Shows the chosen card once its place is known. */
    @Override
    protected void layoutChildren() {
        super.layoutChildren();
        if (chosenCard != null) {
            scroll.layout();
            BuilderUi.scrollTo(scroll, chosenCard);
            chosenCard = null;
        }
    }

    private double rowHeight() {
        double width = Math.max(0, (getWidth() - getInsets().getLeft() - getInsets().getRight()
                - (COLUMNS - 1) * grid.getHgap()) / COLUMNS);
        return cards.stream().mapToDouble(card -> card.prefHeight(width)).max().orElse(0);
    }

    private void choose(Toggle selected) {
        if (selected instanceof OptionCard card) {
            Build build = state.getBuild();
            if (!card.part().equals(build.part(card.part().category()))) {
                state.setBuild(build.with(card.part()));
            }
        }
    }
}
