package com.rigsemble.ui;

import com.rigsemble.Money;
import com.rigsemble.build.Build;
import com.rigsemble.build.Compatibility;
import com.rigsemble.catalog.Part;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.Optional;

/** One part to choose from, as a radio button that looks like a card. */
final class OptionCard extends RadioButton {

    private final Part part;
    private final Label badge = BuilderUi.label("", "badge");
    private final Label delta = BuilderUi.label("", "delta");
    private final HBox top = new HBox(badge);
    private final VBox content;

    OptionCard(Part part) {
        this.part = part;
        getStyleClass().addAll("radio-card", "option-card");
        // The radio dot sits in the empty left end of this row.
        top.setAlignment(Pos.CENTER_RIGHT);
        Label price = BuilderUi.label(Money.format(part.pricePkr()), "option-price");
        HBox prices = new HBox(4, price, BuilderUi.spacer(), delta);
        VBox names = new VBox(1,
                BuilderUi.wrappingLabel(part.name(), "option-name"),
                BuilderUi.wrappingLabel(part.spec(), "muted", "small"));
        VBox.setVgrow(names, Priority.ALWAYS);
        content = new VBox(8, top, names, prices);
        content.setMouseTransparent(true);
        setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        setGraphic(content);
        setMinWidth(0);
        setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
    }

    Part part() {
        return part;
    }

    /** Updates the badge, whether it can be chosen, and the price difference for the current build. */
    void showBuild(Build build, Compatibility compatibility, boolean inStock) {
        OptionBadge state = inStock ? OptionBadge.of(build, part, compatibility) : OptionBadge.SOLD_OUT;
        setDisable(!inStock);
        badge.setText(state.text());
        badge.setGraphic(state.needsIcon() ? Icons.WARNING.node(12) : null);
        BuilderUi.toggle(badge, "conflict", state.hasProblem());

        Optional<Part> current = build.find(part.category());
        long difference = part.pricePkr() - current.map(Part::pricePkr).orElse(0L);
        boolean chosen = current.equals(Optional.of(part));
        delta.setText(chosen ? "Selected"
                : current.isEmpty() ? ""
                : difference == 0 ? "Same price"
                : (difference > 0 ? "+ " : "− ") + Money.format(Math.abs(difference)));
        BuilderUi.toggle(delta, "chosen", chosen);
        BuilderUi.toggle(delta, "success", !chosen && difference < 0);

        setAccessibleText(String.join(", ", part.name(), part.spec(), Money.format(part.pricePkr()), state.text())
                + (state.hasProblem() ? ". Warning: " + state.problem() : ""));
    }

    /** The names may wrap, so the height depends on the width. */
    @Override
    public Orientation getContentBias() {
        return Orientation.HORIZONTAL;
    }

    @Override
    protected double computePrefHeight(double width) {
        Insets in = getInsets();
        double contentWidth = width < 0 ? -1 : width - in.getLeft() - in.getRight();
        return in.getTop() + content.prefHeight(contentWidth) + in.getBottom();
    }

    @Override
    protected double computeMinHeight(double width) {
        return computePrefHeight(width);
    }

    /** The default skin puts the content beside the dot; here it fills the card and the dot goes in its top row. */
    @Override
    protected void layoutChildren() {
        super.layoutChildren();
        Insets in = getInsets();
        content.resizeRelocate(in.getLeft(), in.getTop(),
                getWidth() - in.getLeft() - in.getRight(), getHeight() - in.getTop() - in.getBottom());
        Node dot = lookup(".radio");
        if (dot != null) {
            double size = dot.getLayoutBounds().getHeight();
            dot.relocate(in.getLeft(), snapPositionY(in.getTop() + (top.prefHeight(-1) - size) / 2));
        }
    }
}
