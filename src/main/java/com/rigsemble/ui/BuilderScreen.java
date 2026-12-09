package com.rigsemble.ui;

import com.rigsemble.build.AutoBuilder;
import com.rigsemble.build.Build;
import com.rigsemble.build.PerformanceEstimator;
import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.Part;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.WeakChangeListener;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.OptionalInt;

/** The main screen: setup on the left, the PC and part options in the middle, the summary on the right. */
public final class BuilderScreen extends HBox {

    private static final double SETUP_WIDTH = 280;
    private static final double SUMMARY_WIDTH = 320;

    private final AppState state;
    private final PerformanceEstimator estimator = new PerformanceEstimator();
    private final Label buildName = BuilderUi.label("", "title");
    private final Label caseName = BuilderUi.label("", "badge");
    private final Button suggested = new Button("Start from a suggested PC", Icons.DESKTOP_TOWER.node(14));
    private final Label fps = BuilderUi.label("", "badge", "accent");

    // Kept in a field because AppState outlives this screen and only holds it weakly.
    private final ChangeListener<Object> headerListener = (o, old, value) -> showHeader();

    public BuilderScreen(AppState state, Navigator navigator) {
        this.state = state;
        getStyleClass().add("builder-screen");
        BuilderUi.addStylesheet(this);

        ScrollPane setup = BuilderUi.column(new SetupPanel(state));
        fixWidth(setup, SETUP_WIDTH);
        ScrollPane center = new ScrollPane(center());
        center.setFitToWidth(true);
        // Only if the column is too narrow for its content; at 1280 wide that never happens.
        center.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        // The PC takes the height that is left, so the column only scrolls in a very low window.
        center.setFitToHeight(true);
        center.setMinWidth(0);
        HBox.setHgrow(center, Priority.ALWAYS);
        SummaryPanel summary = new SummaryPanel(state, () -> navigator.show(Screen.FINAL_BUILD));
        fixWidth(summary, SUMMARY_WIDTH);
        getChildren().addAll(setup, center, summary);

        showHeader();
        WeakChangeListener<Object> weakListener = new WeakChangeListener<>(headerListener);
        state.buildProperty().addListener(weakListener);
        state.purposeProperty().addListener(weakListener);
    }

    private StackPane center() {
        buildName.setId("build-name");
        fps.setId("fps");
        VBox names = new VBox(BuilderUi.label("VISUAL BUILDER · CLICK A PART", "kicker"), buildName);
        suggested.setId("suggested-pc");
        suggested.getStyleClass().add("secondary");
        suggested.setOnAction(e -> suggest());
        HBox header = new HBox(6, names, BuilderUi.spacer(), caseName, fps, suggested);
        header.setAlignment(Pos.CENTER_LEFT);

        header.setMinHeight(Region.USE_PREF_SIZE);
        FitPc pc = new FitPc(new CaseView2D(state, true));
        VBox.setVgrow(pc, Priority.ALWAYS);
        OptionsPanel options = new OptionsPanel(state);
        options.setMinHeight(Region.USE_PREF_SIZE);
        VBox content = new VBox(16, header, pc, options);
        content.getStyleClass().add("center-content");

        Region glow = new Region();
        glow.getStyleClass().add("center-glow");
        glow.setMouseTransparent(true);
        StackPane center = new StackPane(glow, content);
        center.setAlignment(Pos.TOP_CENTER);
        return center;
    }

    private void showHeader() {
        Build build = state.getBuild();
        boolean empty = build.parts().isEmpty();
        buildName.setText(empty ? "Choose your first part" : estimator.buildName(build, state.getPurpose()));
        BuilderUi.show(suggested, empty);
        caseName.setText(build.find(Category.CASE).map(Part::name).orElse(""));
        BuilderUi.show(caseName, build.has(Category.CASE));
        OptionalInt estimate = estimator.fps(build);
        estimate.ifPresent(value -> fps.setText(value + " fps, rough estimate"));
        BuilderUi.show(fps, estimate.isPresent());
    }

    private void suggest() {
        new AutoBuilder().suggest(state.available()).ifPresentOrElse(state::setBuild,
                () -> Toast.show("There aren't enough parts in stock for a whole PC."));
    }

    private static void fixWidth(Region column, double width) {
        column.setMinWidth(width);
        column.setPrefWidth(width);
        column.setMaxWidth(width);
    }
}
