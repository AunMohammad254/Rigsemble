package com.rigsemble.ui;

import com.rigsemble.Money;
import com.rigsemble.build.Advice;
import com.rigsemble.build.Advisor;
import com.rigsemble.build.Build;
import com.rigsemble.build.CheckResult;
import com.rigsemble.build.Compatibility;
import com.rigsemble.build.PerformanceEstimator;
import com.rigsemble.build.PurposeProfile;
import com.rigsemble.catalog.Category;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.WeakChangeListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;

/** The builder's right column: price, compatibility, performance and upgrade advice, with "Review build" below. */
final class SummaryPanel extends VBox {

    private final AppState state;
    private final Compatibility compatibility = new Compatibility();
    private final PerformanceEstimator estimator = new PerformanceEstimator();
    private final Advisor advisor = new Advisor();

    private final Label total = BuilderUi.label("", "total");
    private final Meter budgetBar = new Meter("budget-meter");
    private final Label budgetNote = BuilderUi.label("", "note");
    private final Label compatibilityTitle = BuilderUi.label("", "compatibility-title");
    private final VBox checks = new VBox(6);
    private final VBox compatibilityBox = new VBox(9, compatibilityTitle, checks);
    private final Map<PurposeProfile, Score> scores = new LinkedHashMap<>();
    private final VBox adviceBox = new VBox();
    private final VBox advisorSection = new VBox(4);
    private int openAdvice;
    private final Label missing = BuilderUi.wrappingLabel("", "note");
    private final Button review = new Button("Review build", Icons.ARROW_RIGHT.node(16));
    private final List<AdviceItem> advice = new ArrayList<>();

    // Kept in a field because AppState outlives this panel and only holds it weakly.
    private final ChangeListener<Object> listener = (o, old, value) -> refresh();

    SummaryPanel(AppState state, Runnable onReview) {
        this.state = state;
        getStyleClass().addAll("side-panel", "summary-panel");

        total.setId("build-total");
        budgetNote.setId("budget-note");
        compatibilityTitle.setId("compatibility-title");
        compatibilityBox.getStyleClass().add("compatibility");
        VBox.setMargin(budgetBar, new Insets(6, 0, 6, 0));
        VBox price = new VBox(BuilderUi.label("BUILD TOTAL · SAMPLE PRICES", "kicker", "muted"),
                total, budgetBar, budgetNote);

        VBox performance = new VBox(10);
        for (PurposeProfile purpose : PurposeProfile.all()) {
            Score score = new Score(purpose);
            scores.put(purpose, score);
            performance.getChildren().add(score);
        }

        Label advisorTitle = BuilderUi.label("FUTURE-READY ADVISOR", "kicker", "advisor-title");
        advisorTitle.setGraphic(Icons.COMPASS.node(12));
        advisorSection.getChildren().addAll(advisorTitle, adviceBox);

        VBox content = new VBox(16, price, compatibilityBox, performance, advisorSection);
        content.getStyleClass().add("summary-content");
        ScrollPane scroll = BuilderUi.column(content);
        VBox.setVgrow(scroll, Priority.ALWAYS);

        review.setId("review-build");
        review.getStyleClass().addAll("primary", "review-build");
        review.setContentDisplay(ContentDisplay.RIGHT);
        review.setMaxWidth(Double.MAX_VALUE);
        review.setOnAction(e -> onReview.run());
        missing.setId("missing-parts");
        VBox actions = new VBox(8, missing, review);
        actions.getStyleClass().add("summary-actions");
        getChildren().addAll(scroll, actions);

        refresh();
        WeakChangeListener<Object> weakListener = new WeakChangeListener<>(listener);
        state.buildProperty().addListener(weakListener);
        state.inventoryProperty().addListener(weakListener);
        state.budgetPkrProperty().addListener(weakListener);
    }

    private void refresh() {
        Build build = state.getBuild();
        showPrice(build.totalPkr(), state.getBudgetPkr());
        showChecks(compatibility.check(build));
        scores.forEach((purpose, score) -> {
            OptionalInt value = estimator.score(build, purpose);
            value.ifPresentOrElse(points -> score.show(estimator.grade(points), points), score::showWaiting);
        });
        showAdvice(advisor.advise(build));
        showMissing(build);
    }

    private void showPrice(long totalPkr, long budgetPkr) {
        boolean over = totalPkr > budgetPkr;
        total.setText(Money.format(totalPkr));
        budgetBar.showValue(over ? 1 : (double) totalPkr / budgetPkr);
        budgetNote.setText(Money.format(Math.abs(budgetPkr - totalPkr)) + (over ? " over budget" : " under budget"));
        budgetBar.setAccessibleText(budgetNote.getText());
        BuilderUi.toggle(budgetBar, "conflict", over);
        BuilderUi.toggle(budgetNote, "conflict", over);
    }

    private void showChecks(List<CheckResult> results) {
        long issues = results.stream().filter(CheckResult::failed).count();
        boolean allPassed = results.stream().allMatch(CheckResult::ok);
        compatibilityTitle.setText(issues > 0 ? issues + (issues == 1 ? " compatibility issue" : " compatibility issues")
                : allPassed ? "All parts compatible"
                : results.stream().anyMatch(CheckResult::ok) ? "No problems so far" : "Nothing to check yet");
        compatibilityTitle.setGraphic(issues > 0 ? icon(Icons.WARNING, "conflict", 17)
                : allPassed ? icon(Icons.SHIELD_CHECK, "success", 17) : null);
        BuilderUi.toggle(compatibilityBox, "conflict", issues > 0);
        checks.getChildren().setAll(results.stream()
                // Two checks can wait for the same parts.
                .distinct().map(SummaryPanel::checkLine).toList());
    }

    private static Node checkLine(CheckResult result) {
        Node icon = switch (result.state()) {
            case PASSED -> icon(Icons.CHECK, "success", 12);
            case FAILED -> icon(Icons.WARNING, "conflict", 12);
            case WAITING -> icon(Icons.MINUS, "waiting", 12);
        };
        HBox.setMargin(icon, new Insets(2, 0, 0, 0));
        HBox line = new HBox(8, icon, BuilderUi.wrappingLabel(result.message(), "note"));
        line.getStyleClass().add("check-" + result.state().name().toLowerCase(Locale.ROOT));
        return line;
    }

    private static Region icon(Icons which, String styleClass, double size) {
        Region icon = which.node(size);
        icon.getStyleClass().add(styleClass);
        return icon;
    }

    /** A PC can be reviewed once it has every kind of part. */
    private void showMissing(Build build) {
        List<String> names = build.missing().stream().map(Category::inSentence).toList();
        int last = names.size() - 1;
        missing.setText(names.isEmpty() ? "" : "Still to choose: "
                + (last == 0 ? "" : String.join(", ", names.subList(0, last)) + " and ") + names.get(last) + ".");
        BuilderUi.show(missing, !names.isEmpty());
        review.setDisable(!names.isEmpty());
    }

    /** Reuses the items, so the open one stays open and the focus stays where it is. */
    private void showAdvice(List<Advice> items) {
        while (advice.size() < items.size()) {
            int index = advice.size();
            AdviceItem item = new AdviceItem(index);
            item.header.setOnAction(e -> open(item.isOpen() ? -1 : index));
            advice.add(item);
            adviceBox.getChildren().add(item);
        }
        for (int i = 0; i < advice.size(); i++) {
            BuilderUi.show(advice.get(i), i < items.size());
            if (i < items.size()) {
                advice.get(i).show(items.get(i));
            }
        }
        BuilderUi.show(advisorSection, !items.isEmpty());
        open(openAdvice);
    }

    /** Opens one item and closes the others. -1 closes them all. */
    private void open(int index) {
        openAdvice = index;
        for (int i = 0; i < advice.size(); i++) {
            advice.get(i).setOpen(i == index);
        }
    }

    /** The estimated score for one purpose. */
    private static final class Score extends VBox {

        private final PurposeProfile purpose;
        private final Label grade = BuilderUi.label("", "note");
        private final Meter meter = new Meter("score-meter");

        Score(PurposeProfile purpose) {
            super(5);
            this.purpose = purpose;
            getChildren().addAll(
                    new HBox(BuilderUi.label(purpose.label(), "score-name"), BuilderUi.spacer(), grade), meter);
        }

        void showWaiting() {
            grade.setText("—");
            meter.showValue(0);
            meter.setAccessibleText(purpose.label() + ": choose a processor, a graphics card and memory first");
        }

        void show(String gradeName, int value) {
            grade.setText(gradeName + " · " + value);
            meter.showValue(value / 100.0);
            meter.setAccessibleText(purpose.label() + ": " + gradeName + ", " + value + " out of 100");
        }
    }

    /** A title that shows or hides its text. */
    private static final class AdviceItem extends VBox {

        private final Label title = new Label();
        private final Label text = BuilderUi.wrappingLabel("", "note", "advice-text");
        private final Node down = Icons.CARET_DOWN.node(13);
        private final Node up = Icons.CARET_UP.node(13);
        private final FilledButton header;

        AdviceItem(int index) {
            HBox row = new HBox(title, BuilderUi.spacer(), down, up);
            row.setAlignment(Pos.CENTER_LEFT);
            header = new FilledButton(row);
            header.setId("advice-" + index);
            header.getStyleClass().add("advice-header");
            text.setId("advice-text-" + index);
            Region line = new Region();
            line.getStyleClass().add("advice-line");
            getChildren().addAll(header, text, line);
        }

        void show(Advice advice) {
            title.setText(advice.title());
            header.setText(advice.title());
            text.setText(advice.text());
            describe();
        }

        boolean isOpen() {
            return text.isVisible();
        }

        void setOpen(boolean open) {
            BuilderUi.show(text, open);
            BuilderUi.show(up, open);
            BuilderUi.show(down, !open);
            describe();
        }

        private void describe() {
            header.setAccessibleText(title.getText() + (isOpen() ? ", expanded" : ", collapsed"));
            header.setAccessibleHelp(isOpen() ? text.getText() : null);
        }
    }
}
