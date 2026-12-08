package com.rigsemble.ui;

import com.rigsemble.Money;
import com.rigsemble.build.Build;
import com.rigsemble.build.CheckResult;
import com.rigsemble.build.Compatibility;
import com.rigsemble.build.PerformanceEstimator;
import com.rigsemble.build.PurposeProfile;
import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.Inventory;
import com.rigsemble.catalog.Part;
import javafx.animation.PauseTransition;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.WeakChangeListener;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * The finished PC in 2D or 3D, with its parts, compatibility, estimated frame rate and total, and the button that
 * adds it to the cart. It shows the build the customer had when it opened. It keeps nothing of {@link AppState}
 * beyond that, so it can be dropped when the customer leaves.
 */
public final class FinalBuildScreen extends BorderPane {

    private static final Duration ADDED_TIME = Duration.millis(1400);
    private static final String ADD_TEXT = "Add to cart";

    private final AppState state;
    private final Navigator navigator;
    private final PerformanceEstimator estimator = new PerformanceEstimator();
    private final Compatibility rules = new Compatibility();
    // What the screen shows now. Replaced together by refresh().
    private Build build;
    private List<CheckResult> issues;
    /** Everything that keeps the build out of the cart: failed checks and parts that are sold out. */
    private List<String> problems;
    private String buildName;
    private boolean showing3D;
    private final Label nameLabel = new Label();

    private final StackPane stage = new StackPane();
    private final Node view2D;
    private CaseView3D view3D;
    private final HBox footer = new HBox(14);
    private Button add;
    private final PauseTransition addedPause = new PauseTransition(ADDED_TIME);

    public FinalBuildScreen(AppState state, Navigator navigator, boolean supports3D) {
        this.state = Objects.requireNonNull(state, "state");
        this.navigator = Objects.requireNonNull(navigator, "navigator");
        read();
        getStylesheets().add(Objects.requireNonNull(getClass().getResource("/final-build.css")).toExternalForm());
        getStyleClass().add("final-build");

        view2D = createView2D();
        stage.getStyleClass().add("stage");
        stage.getChildren().add(view2D);
        createFooter();

        setCenter(new BorderPane(stage, createHeader(navigator, supports3D), null, footer, null));
        setRight(createSummary());

        // Weak, because AppState outlives this screen. The fields keep them alive as long as the screen is.
        state.buildProperty().addListener(new WeakChangeListener<>(buildListener));
        state.purposeProperty().addListener(new WeakChangeListener<>(purposeListener));
        state.inventoryProperty().addListener(new WeakChangeListener<>(inventoryListener));
        addedPause.setOnFinished(e -> finishAddedPause());
        sceneProperty().addListener((o, old, scene) -> {
            if (scene == null) {
                addedPause.stop();
            }
        });
    }

    private final ChangeListener<Build> buildListener = (o, old, now) -> refresh();
    private final ChangeListener<Inventory> inventoryListener = (o, old, now) -> {
        if (now != null) {
            refresh();
        }
    };
    private final ChangeListener<PurposeProfile> purposeListener = (o, old, now) -> refresh();

    /** The 3D view, or null until the customer first chooses 3D. */
    CaseView3D view3D() {
        return view3D;
    }

    boolean isShowing2D() {
        return view2D.isVisible();
    }

    /** Ends the short "Added" wait now. */
    void finishAddedPause() {
        addedPause.stop();
        boolean hadFocus = add.isFocused();
        read();
        if (!problems.isEmpty()) {
            // This one took the last of a part.
            setRight(createSummary());
            return;
        }
        add.setText(ADD_TEXT);
        add.setDisable(false);
        if (hadFocus && !add.isDisabled()) {
            add.requestFocus();
        }
    }

    private Node createView2D() {
        StackPane holder = new StackPane(new CaseView2D(state, false));
        holder.setAlignment(Pos.CENTER);
        return holder;
    }

    private Node createHeader(Navigator navigator, boolean supports3D) {
        Button back = new Button("Edit build", Icons.ARROW_LEFT.node(14));
        back.setId("edit-build");
        back.getStyleClass().add("ghost");
        back.setOnAction(e -> navigator.show(Screen.BUILDER));

        nameLabel.setText(buildName);
        nameLabel.getStyleClass().add("build-name");

        ToggleGroup group = new ToggleGroup();
        ToggleButton two = segment("2D", "view-2d", group);
        ToggleButton three = segment("3D", "view-3d", group);
        two.setAccessibleText("Show the PC in 2D");
        three.setAccessibleText(supports3D ? "Show the PC in 3D" : "3D is not available on this computer");
        three.setDisable(!supports3D);
        two.setSelected(true);
        // One of the two is always selected: clicking the chosen one again keeps it.
        group.selectedToggleProperty().addListener((o, old, now) -> {
            if (now == null) {
                old.setSelected(true);
            } else {
                showView(now == three);
            }
        });

        HBox segments = new HBox(8, two, three);
        HBox header = new HBox(16, back, nameLabel, spacer(), segments);
        header.getStyleClass().add("header");
        return header;
    }

    private static ToggleButton segment(String text, String id, ToggleGroup group) {
        ToggleButton button = new ToggleButton(text);
        button.setId(id);
        button.getStyleClass().add("segment");
        button.setToggleGroup(group);
        return button;
    }

    private void createFooter() {
        Label hint = new Label("Drag to rotate, scroll to zoom. Arrow keys rotate, + and - zoom, 0 resets.");
        hint.getStyleClass().add("hint");
        Button reset = new Button("Reset");
        reset.setId("reset-view");
        reset.getStyleClass().add("secondary");
        reset.setAccessibleText("Reset the 3D view");
        reset.setOnAction(e -> {
            if (view3D != null) {
                view3D.resetView();
                view3D.requestFocus();
            }
        });
        footer.getStyleClass().add("footer");
        footer.getChildren().addAll(hint, reset);
        footer.setVisible(false);
        footer.setManaged(false);
    }

    private void showView(boolean threeD) {
        showing3D = threeD;
        if (threeD && view3D == null) {
            view3D = new CaseView3D(build);
            stage.getChildren().add(view3D);
        }
        view2D.setVisible(!threeD);
        if (view3D != null) {
            view3D.setVisible(threeD);
            view3D.setManaged(threeD);
        }
        footer.setVisible(threeD);
        footer.setManaged(threeD);
        view2D.setManaged(!threeD);
    }

    private Node createSummary() {
        VBox content = new VBox();
        content.getStyleClass().add("summary-content");

        Label kicker = new Label("PARTS AND PRICES");
        kicker.getStyleClass().add("kicker");
        content.getChildren().add(kicker);
        VBox rows = new VBox(11);
        for (Category category : Category.values()) {
            rows.getChildren().add(partRow(category));
        }
        content.getChildren().add(rows);
        content.getChildren().add(hairline());

        content.getChildren().add(compatibility());

        Label fpsKicker = new Label("ESTIMATED FPS");
        fpsKicker.getStyleClass().add("kicker");
        Label fps = new Label(estimator.fps(build).orElse(0) + " fps");
        fps.getStyleClass().add("fps");
        Label fpsNote = new Label("rough estimate, 1440p ultra");
        fpsNote.getStyleClass().addAll("muted", "part-category");
        content.getChildren().add(new VBox(3, fpsKicker, baselineRow(fps, fpsNote)));
        content.getChildren().add(hairline());

        Label totalKicker = new Label("TOTAL");
        totalKicker.getStyleClass().add("kicker");
        Label sample = new Label("Sample prices");
        sample.getStyleClass().addAll("muted", "part-category");
        Label total = new Label(Money.format(build.totalPkr()));
        total.getStyleClass().add("total");
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        // Below the scrolling part, so that the total and the button can always be seen.
        VBox bottom = new VBox(10, new VBox(3, baselineRow(totalKicker, sample), total), addToCart());
        bottom.getStyleClass().add("summary-action");
        bottom.setMinHeight(Region.USE_PREF_SIZE);
        VBox summary = new VBox(scroll, bottom);
        summary.getStyleClass().add("summary");
        summary.setMinWidth(400);
        summary.setPrefWidth(400);
        summary.setMaxWidth(400);
        return summary;
    }

    private Node partRow(Category category) {
        Part part = build.part(category);
        Label label = new Label(category.label());
        label.getStyleClass().add("part-category");
        Label name = new Label(part.name());
        name.getStyleClass().add("part-name");
        name.setWrapText(false);
        VBox text = new VBox(1, label, name);
        HBox.setHgrow(text, Priority.ALWAYS);
        Label price = new Label(Money.format(part.pricePkr()));
        price.getStyleClass().add("part-price");
        Node icon = Icons.of(category).node(16);
        icon.getStyleClass().add("muted");
        HBox row = new HBox(12, icon, text, price);
        row.getStyleClass().add("part-row");
        boolean problem = issues.stream().anyMatch(issue -> issue.parts().contains(category));
        if (problem) {
            row.getStyleClass().add("conflict");
            row.setAccessibleText(category.label() + ": " + part.name() + ", has a compatibility problem");
        }
        return row;
    }

    private Node compatibility() {
        boolean fine = issues.isEmpty();
        Node icon = (fine ? Icons.CHECK_CIRCLE : Icons.WARNING).node(18);
        icon.getStyleClass().add(fine ? "success" : "conflict");
        String message = fine ? "All parts compatible"
                : issues.size() == 1 ? "1 compatibility issue" : issues.size() + " compatibility issues";
        Label text = new Label(message);
        text.getStyleClass().add("status-text");
        HBox row = new HBox(10, icon, text);
        row.getStyleClass().add("status-row");
        Label kicker = new Label("COMPATIBILITY");
        kicker.getStyleClass().add("kicker");
        return new VBox(6, kicker, row);
    }

    private Node addToCart() {
        add = new Button(ADD_TEXT);
        add.setId("add-to-cart");
        add.getStyleClass().addAll("primary", "add-to-cart");
        add.setDisable(!problems.isEmpty());
        add.setMaxWidth(Double.MAX_VALUE);
        add.setOnAction(e -> addBuildToCart());
        VBox box = new VBox(10, add);
        if (!problems.isEmpty()) {
            VBox list = new VBox();
            list.getStyleClass().add("problems");
            for (String message : problems) {
                Label problem = new Label(message);
                problem.getStyleClass().addAll("problem", "conflict");
                problem.setWrapText(true);
                problem.setGraphic(Icons.WARNING.node(13));
                problem.getGraphic().getStyleClass().add("conflict");
                list.getChildren().add(problem);
            }
            box.getChildren().add(list);
        }
        return box;
    }

    private void addBuildToCart() {
        if (add.isDisabled()) {
            return;
        }
        // One snapshot of what the customer has now, used for the name, the check, the cart and the toast.
        Build snapshot = state.getBuild();
        String name = estimator.buildName(snapshot, state.getPurpose());
        if (!rules.isCompatible(snapshot) || !shortages(snapshot).isEmpty()) {
            refresh();
            return;
        }
        state.cart().add(name, snapshot);
        state.cartChanged();
        Toast.show(name + " added to cart");
        // Disabled for a moment, so a double click doesn't add the build twice.
        add.setText("Added");
        add.setDisable(true);
        addedPause.playFromStart();
    }

    /** Reads the build, its check and its name from the state. */
    private void read() {
        build = state.getBuild();
        issues = rules.issues(build);
        buildName = estimator.buildName(build, state.getPurpose());
        problems = new ArrayList<>(issues.stream().map(CheckResult::message).toList());
        List<Part> missing = shortages(build);
        if (!missing.isEmpty()) {
            problems.add("Not enough in stock, counting what is in your cart: "
                    + missing.stream().map(Part::name).collect(Collectors.joining(", ")));
        }
    }

    /** The parts there aren't enough of for this build and everything in the cart together. */
    private List<Part> shortages(Build wanted) {
        return state.inventory().shortages(state.cart().partCountsWith(wanted));
    }

    /** Shows the state's build and purpose everywhere, keeping the chosen view and the 3D angle and zoom. */
    private void refresh() {
        addedPause.stop();
        if (!state.getBuild().isComplete()) {
            // This screen is only for finished PCs. A screen that was left can still hear about changes.
            if (getScene() != null) {
                navigator.show(Screen.BUILDER);
            }
            return;
        }
        read();
        nameLabel.setText(buildName);
        setRight(createSummary());
        if (view3D != null) {
            CaseView3D old = view3D;
            view3D = new CaseView3D(build);
            view3D.restoreView(old.yaw(), old.pitch(), old.zoom());
            stage.getChildren().set(stage.getChildren().indexOf(old), view3D);
            showView(showing3D);
        }
    }

    private static HBox baselineRow(Node... nodes) {
        HBox row = new HBox(10, nodes);
        row.setAlignment(Pos.BASELINE_LEFT);
        return row;
    }

    private static Region spacer() {
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        return spacer;
    }

    /** A line that fades out at each end, like the top bar's. */
    private static Node hairline() {
        Region start = new Region();
        start.getStyleClass().add("hairline-start");
        Region middle = new Region();
        middle.getStyleClass().add("hairline");
        HBox.setHgrow(middle, Priority.ALWAYS);
        Region end = new Region();
        end.getStyleClass().add("hairline-end");
        return new HBox(start, middle, end);
    }
}
