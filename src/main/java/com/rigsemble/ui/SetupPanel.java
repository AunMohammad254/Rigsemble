package com.rigsemble.ui;

import com.rigsemble.Money;
import com.rigsemble.build.AutoBuilder;
import com.rigsemble.build.Build;
import com.rigsemble.build.CheckResult;
import com.rigsemble.build.Compatibility;
import com.rigsemble.build.PurposeProfile;
import com.rigsemble.catalog.Catalog;
import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.Part;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.WeakChangeListener;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/** The builder's left column: purpose, budget with Auto-build, and the list of chosen parts. */
final class SetupPanel extends VBox {

    private static final long MIN_BUDGET_PKR = 150_000;
    private static final long MAX_BUDGET_PKR = 1_200_000;
    private static final long BUDGET_STEP_PKR = 10_000;

    private final AppState state;
    private final AutoBuilder autoBuilder = new AutoBuilder();
    private final Compatibility compatibility = new Compatibility();

    private final Map<PurposeProfile, PurposeButton> purposes = new LinkedHashMap<>();
    private final Label budgetValue = BuilderUi.label("", "small");
    private final Slider budget = new Slider(MIN_BUDGET_PKR, MAX_BUDGET_PKR, MIN_BUDGET_PKR);
    private final Button autoBuild = new Button("Auto-build", Icons.SPARKLE.node(13));
    private final Label autoBuildMessage = BuilderUi.wrappingLabel("", "small", "conflict");
    private final HBox autoBuildProblem;
    private final Map<Category, RailRow> rows = new EnumMap<>(Category.class);

    // Kept in fields because AppState outlives this panel and only holds them weakly.
    private final ChangeListener<PurposeProfile> purposeListener = (o, old, purpose) -> showPurpose(purpose);
    private final ChangeListener<Number> budgetListener = (o, old, pkr) -> showBudget(pkr.longValue());
    private final ChangeListener<Object> partsListener = (o, old, value) -> showParts();

    SetupPanel(AppState state) {
        super(14);
        this.state = state;
        getStyleClass().add("setup-panel");

        Node warning = Icons.WARNING.node(14);
        warning.getStyleClass().add("conflict");
        autoBuildProblem = new HBox(6, warning, autoBuildMessage);
        getChildren().addAll(purposeGrid(), budgetBox(), rail());

        showPurpose(state.getPurpose());
        showBudget(state.getBudgetPkr());
        showParts();
        state.purposeProperty().addListener(new WeakChangeListener<>(purposeListener));
        state.budgetPkrProperty().addListener(new WeakChangeListener<>(budgetListener));
        WeakChangeListener<Object> weakPartsListener = new WeakChangeListener<>(partsListener);
        state.buildProperty().addListener(weakPartsListener);
        state.inventoryProperty().addListener(weakPartsListener);
        state.activeCategoryProperty().addListener(weakPartsListener);
    }

    private GridPane purposeGrid() {
        GridPane grid = new GridPane(6, 6);
        for (int i = 0; i < 2; i++) {
            ColumnConstraints half = new ColumnConstraints();
            half.setPercentWidth(50);
            grid.getColumnConstraints().add(half);
        }
        ToggleGroup group = new ToggleGroup();
        for (PurposeProfile purpose : PurposeProfile.all()) {
            PurposeButton button = new PurposeButton(purpose);
            button.setToggleGroup(group);
            grid.add(button, purposes.size() % 2, purposes.size() / 2);
            purposes.put(purpose, button);
        }
        BuilderUi.chooseWithArrowKeys(grid, group);
        group.selectedToggleProperty().addListener((o, old, selected) -> {
            if (selected instanceof PurposeButton button) {
                state.setPurpose(button.purpose);
            }
        });
        return grid;
    }

    private VBox budgetBox() {
        Label title = BuilderUi.label("Budget", "muted", "small");
        title.setLabelFor(budget);
        budgetValue.setId("budget-value");
        budget.setId("budget");
        budget.setBlockIncrement(BUDGET_STEP_PKR);
        budget.setMajorTickUnit(BUDGET_STEP_PKR);
        budget.setMinorTickCount(0);
        budget.setSnapToTicks(true);
        budget.valueProperty().addListener((o, old, value) -> {
            state.setBudgetPkr(wholeSteps(value.doubleValue()));
            fillTrack();
        });
        fillTrack();

        autoBuild.setId("auto-build");
        autoBuild.getStyleClass().addAll("ghost", "auto-build");
        autoBuild.setOnAction(e -> autoBuild());
        autoBuildMessage.setId("auto-build-message");
        showAutoBuildMessage("");
        return new VBox(4, new HBox(title, BuilderUi.spacer(), budgetValue), budget, autoBuild, autoBuildProblem);
    }

    private VBox rail() {
        VBox rail = new VBox(3);
        for (Category category : Category.values()) {
            RailRow row = new RailRow(category);
            row.setOnAction(e -> state.setActiveCategory(category));
            rows.put(category, row);
            rail.getChildren().add(row);
        }
        return rail;
    }

    private void showPurpose(PurposeProfile purpose) {
        purposes.get(purpose).setSelected(true);
        showAutoBuildMessage("");
    }

    private void showBudget(long pkr) {
        budgetValue.setText(Money.format(pkr));
        budget.setAccessibleText("Budget, " + Money.format(pkr));
        showAutoBuildMessage("");
        // While the thumb is dragged it may be between steps. Leave it there.
        if (wholeSteps(budget.getValue()) != pkr) {
            budget.setValue(pkr);
        }
    }

    private static long wholeSteps(double pkr) {
        return Math.round(pkr / BUDGET_STEP_PKR) * BUDGET_STEP_PKR;
    }

    /** Colours the track up to the thumb, which JavaFX sliders can't do by themselves. */
    private void fillTrack() {
        double percent = 100 * (budget.getValue() - MIN_BUDGET_PKR) / (MAX_BUDGET_PKR - MIN_BUDGET_PKR);
        budget.setStyle(String.format(Locale.ROOT,
                "-track-fill: linear-gradient(to right, -accent %1$.2f%%, -neutral-800 %1$.2f%%);", percent));
    }

    /** The search skips builds that can't win, so it is fast enough for the JavaFX thread. */
    private void autoBuild() {
        long budgetPkr = state.getBudgetPkr();
        Catalog available = state.available();
        Optional<Build> found = autoBuilder.find(available, state.getPurpose(), budgetPkr);
        if (found.isPresent()) {
            state.setBuild(found.get());
            showAutoBuildMessage("");
            Toast.show("Auto-build ready: " + Money.format(found.get().totalPkr()) + " total");
            return;
        }
        showAutoBuildMessage(autoBuilder.cheapest(available)
                .map(build -> Math.ceilDiv(build.totalPkr(), BUDGET_STEP_PKR) * BUDGET_STEP_PKR)
                .map(pkr -> "No compatible build fits " + Money.format(budgetPkr) + ". Try " + Money.format(pkr) + " or more.")
                .orElse("There aren't enough parts in stock for a whole PC."));
    }

    private void showAutoBuildMessage(String message) {
        autoBuildMessage.setText(message);
        autoBuildMessage.setVisible(!message.isEmpty());
        BuilderUi.show(autoBuildProblem, !message.isEmpty());
        autoBuild.setAccessibleHelp(message.isEmpty() ? null : message);
    }

    private void showParts() {
        Build build = state.getBuild();
        List<CheckResult> issues = compatibility.issues(build);
        rows.forEach((category, row) -> {
            String problems = issues.stream()
                    .filter(issue -> issue.parts().contains(category))
                    .map(CheckResult::message)
                    .collect(Collectors.joining(". "));
            row.show(build.find(category), category == state.getActiveCategory(), problems);
        });
    }

    /** A toggle that stays on when it is clicked again, because one purpose is always chosen. */
    private static final class PurposeButton extends ToggleButton {

        private static final Map<PurposeProfile, Icons> ICONS = Map.of(
                PurposeProfile.GAMING, Icons.GAME_CONTROLLER,
                PurposeProfile.PROGRAMMING, Icons.CODE,
                PurposeProfile.EDITING, Icons.FILM_STRIP,
                PurposeProfile.AI_ML, Icons.BRAIN);

        private final PurposeProfile purpose;

        PurposeButton(PurposeProfile purpose) {
            super(purpose.label(), ICONS.get(purpose).node(13));
            this.purpose = purpose;
            setId("purpose-" + purpose.label().toLowerCase(Locale.ROOT).replaceAll("[^a-z]+", "_"));
            getStyleClass().add("purpose");
            setMaxWidth(Double.MAX_VALUE);
        }

        @Override
        public void fire() {
            if (!isSelected()) {
                super.fire();
            }
        }

    }

    /** One chosen part. Clicking it shows the options of its category. */
    private static final class RailRow extends FilledButton {

        private final Category category;
        private final Label price = BuilderUi.label("", "muted", "tiny");
        private final Label name = BuilderUi.label("", "rail-name");
        private final Node warning = Icons.WARNING.node(12);

        RailRow(Category category) {
            HBox content = new HBox(13);
            super(content);
            this.category = category;
            setId("rail-" + category.name().toLowerCase(Locale.ROOT));
            getStyleClass().add("rail-row");
            warning.getStyleClass().addAll("conflict", "rail-warning");
            HBox top = new HBox(5, BuilderUi.label(category.label(), "muted", "tiny"), warning,
                    BuilderUi.spacer(), price);
            top.setAlignment(Pos.CENTER_LEFT);
            VBox text = new VBox(1, top, name);
            text.setMinWidth(0);
            HBox.setHgrow(text, Priority.ALWAYS);
            content.setAlignment(Pos.CENTER_LEFT);
            content.getChildren().addAll(Icons.of(category).node(19), text);
        }

        void show(Optional<Part> part, boolean active, String problems) {
            price.setText(part.map(chosen -> Money.format(chosen.pricePkr())).orElse(""));
            name.setText(part.map(Part::name).orElse("Not chosen"));
            BuilderUi.toggle(this, "missing", part.isEmpty());
            warning.setVisible(!problems.isEmpty());
            BuilderUi.toggle(this, "conflict", !problems.isEmpty());
            BuilderUi.toggle(this, "active", active);
            setAccessibleText(category.label() + ": " + name.getText() + (part.isPresent() ? ", " + price.getText() : "")
                    + (active ? ", options shown" : part.isPresent() ? ", change" : ", choose one"));
            setAccessibleHelp(problems.isEmpty() ? null : problems);
        }
    }
}
