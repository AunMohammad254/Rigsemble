package com.rigsemble.ui;

import com.rigsemble.build.Build;
import com.rigsemble.build.CheckResult;
import com.rigsemble.build.Compatibility;
import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.Part;
import com.rigsemble.ui.CaseLayout.Box;
import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.animation.Transition;
import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.WeakInvalidationListener;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableBooleanValue;
import javafx.beans.value.WeakChangeListener;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The picture of the PC. It follows the build in {@link AppState}. When interactive, clicking a part makes its
 * category active; otherwise it only shows the build and its conflicts.
 */
public final class CaseView2D extends Region {

    private static final Duration RESIZE_TIME = Duration.millis(600);
    private static final Duration PULSE_TIME = Duration.millis(2400);
    private static final int MEMORY_STICKS = 2;
    private static final int MEMORY_SLOTS = 4;
    private static final int MAX_GPU_FANS = 3;
    private static final int INTAKE_FANS = 3;

    private final AppState state;
    private final boolean interactive;
    private final ObservableBooleanValue reducedMotion;
    private final Compatibility compatibility = new Compatibility();

    private final GlowBox caseGlow = new GlowBox("case-glow", 14);
    private final Region casing = region("pc-case");
    private final Region glass = region("glass-streak");
    private final Region intake = region("intake");
    private final GlowBox gpuGlow = new GlowBox("gpu-glow", 6);

    private final Label boardName = partLabel();
    private final Label cpuName = partLabel();
    private final Label coolerName = partLabel();
    private final Label memorySize = partLabel();
    private final Label gpuName = partLabel();
    private final Label psuWatts = partLabel();
    private final Label psuDraw = partLabel();
    private final Label caseLabel = partLabel();
    private final Region caseIcon = Icons.of(Category.CASE).node(10);

    private final Region cpuChip = region("cpu-chip");
    private final Region coolerFins = region("cooler-fins");
    private final Region pump = region("pump");
    private final Region radiator = region("radiator");
    private final Fan coolerFan = new Fan("cooler-fan", Duration.millis(2400), 12, 0, 25, 50, 75);
    private final List<Fan> gpuFans = new ArrayList<>();
    private final List<Fan> intakeFans = new ArrayList<>();
    private final List<Region> memorySlots = new ArrayList<>();

    private final Map<Category, PartButton> parts = new EnumMap<>(Category.class);
    /** Fan spin and memory pulse. */
    private final List<Animation> loops = new ArrayList<>();
    private final Resize resize = new Resize();
    private CaseLayout shown;

    // Kept in fields because AppState and the platform preferences outlive this view and only hold them weakly.
    private final ChangeListener<Build> buildListener = (o, old, build) -> showBuild(build);
    private final ChangeListener<Category> activeListener = (o, old, category) -> showActive(category);
    private final InvalidationListener motionListener = o -> updateLoops();
    /** Whether the window that shows this view is minimised: nobody sees the animations then. */
    private final SimpleBooleanProperty minimised = new SimpleBooleanProperty();
    private final ChangeListener<Window> windowListener = (o, old, window) -> followWindow(window);

    public CaseView2D(AppState state, boolean interactive) {
        this(state, interactive, Platform.getPreferences().reducedMotionProperty());
    }

    CaseView2D(AppState state, boolean interactive, ObservableBooleanValue reducedMotion) {
        this.state = state;
        this.interactive = interactive;
        this.reducedMotion = reducedMotion;
        setMinSize(USE_PREF_SIZE, USE_PREF_SIZE);
        setMaxSize(USE_PREF_SIZE, USE_PREF_SIZE);

        createDrawing();
        getChildren().addAll(caseGlow, casing, glass);
        // Added in the prototype's order, which is also the Tab order.
        addPart(Category.MOTHERBOARD, 8, this::arrangeBoard, boardName);
        addPart(Category.CPU, 5, this::arrangeCpu, cpuChip, cpuName);
        addPart(Category.COOLER, 41, this::arrangeCooler, coolerFins, coolerFan, pump, coolerName);
        addPart(Category.MEMORY, 6, this::arrangeMemory, join(memorySlots, memorySize));
        addPart(Category.STORAGE, 3, (w, h) -> { });
        addPart(Category.GPU, 6, this::arrangeGpu, join(gpuFans, gpuGlow, gpuName));
        getChildren().addAll(intake, radiator);
        getChildren().addAll(intakeFans);
        addPart(Category.PSU, 8, this::arrangePsu, psuWatts, psuDraw);
        addPart(Category.CASE, 6, this::arrangeCaseChip, caseIcon, caseLabel);
        for (Node child : getChildren()) {
            child.setManaged(false);
        }

        showBuild(state.getBuild());
        showActive(state.getActiveCategory());
        state.buildProperty().addListener(new WeakChangeListener<>(buildListener));
        state.activeCategoryProperty().addListener(new WeakChangeListener<>(activeListener));
        reducedMotion.addListener(new WeakInvalidationListener(motionListener));
        minimised.addListener(motionListener);
        sceneProperty().addListener((o, old, scene) -> {
            followScene(old, scene);
            if (scene == null) {
                resize.finish();
                parts.values().forEach(PartButton::finishFade);
            }
            updateLoops();
        });
    }

    Button partButton(Category category) {
        return parts.get(category);
    }

    /** The endless animations (fan spins and memory pulses). */
    List<Animation> loopAnimations() {
        return List.copyOf(loops);
    }

    /** Whether the fans are spinning and the memory is pulsing. */
    boolean isAnimating() {
        return loops.stream().anyMatch(loop -> loop.getStatus() == Animation.Status.RUNNING);
    }

    boolean isResizing() {
        return resize.getStatus() == Animation.Status.RUNNING;
    }

    private void createDrawing() {
        caseLabel.setText("Case");
        for (int i = 0; i < MEMORY_SLOTS; i++) {
            boolean filled = i < MEMORY_STICKS;
            Region slot = region(filled ? "memory-stick" : "memory-slot");
            memorySlots.add(slot);
            if (filled) {
                loops.add(pulse(slot, Duration.millis(300 * i)));
            }
        }
        for (int i = 0; i < MAX_GPU_FANS; i++) {
            gpuFans.add(new Fan("gpu-fan", Duration.millis(1400), 20, 0, 33, 66));
        }
        for (int i = 0; i < INTAKE_FANS; i++) {
            intakeFans.add(new Fan("intake-fan", Duration.millis(3000), 15, 0, 33, 66));
        }
        loops.add(coolerFan.spin());
        gpuFans.forEach(fan -> loops.add(fan.spin()));
        intakeFans.forEach(fan -> loops.add(fan.spin()));
    }

    private void addPart(Category category, double cornerRadius, PartButton.Arranger arranger, Node... drawing) {
        PartButton button = new PartButton(category, cornerRadius, arranger, drawing);
        if (interactive) {
            button.setOnAction(e -> state.setActiveCategory(category));
        } else {
            button.setFocusTraversable(false);
            button.setMouseTransparent(true);
        }
        parts.put(category, button);
        getChildren().add(button);
    }

    private void showBuild(Build build) {
        // A part that isn't chosen shows what belongs there.
        boardName.setText(text(build, Category.MOTHERBOARD, Part::shortName));
        cpuName.setText(text(build, Category.CPU, Part::shortName));
        coolerName.setText(text(build, Category.COOLER, Part::shortName));
        memorySize.setText(text(build, Category.MEMORY, part -> build.memory().capacityGb() + "GB"));
        gpuName.setText(text(build, Category.GPU, Part::shortName));
        psuWatts.setText(text(build, Category.PSU, part -> build.psu().watts() + "W PSU"));
        psuDraw.setText(build.has(Category.PSU) ? build.drawW() + "W draw" : "");
        boolean liquid = build.has(Category.COOLER) && build.cooler().radiatorMm() > 0;
        pump.setVisible(liquid);
        radiator.setVisible(liquid);
        coolerFan.setVisible(!liquid);
        coolerFins.setVisible(!liquid);
        BuilderUi.toggle(casing, "empty", !build.has(Category.CASE));
        caseGlow.setVisible(build.has(Category.CASE));
        // The front fans come with the case.
        intake.setVisible(build.has(Category.CASE));
        intakeFans.forEach(fan -> fan.setVisible(build.has(Category.CASE)));

        List<CheckResult> issues = compatibility.issues(build);
        parts.forEach((category, button) -> {
            button.setChosen(build.has(category), !reducedMotion.get());
            button.setAccessibleText(build.find(category)
                    .map(part -> category.label() + ": " + part.name() + (interactive ? ", change" : ""))
                    .orElse(category.label() + ": not chosen" + (interactive ? ", choose one" : "")));
            String problems = issues.stream()
                    .filter(issue -> issue.parts().contains(category))
                    .map(CheckResult::message)
                    .collect(Collectors.joining(". "));
            button.setAccessibleHelp(problems.isEmpty() ? null : problems);
            button.setConflict(!problems.isEmpty());
            // Its labels are unmanaged, so new text doesn't ask for a new layout by itself.
            button.requestLayout();
        });

        CaseLayout target = CaseLayout.of(build);
        double glassOpacity = build.has(Category.CASE) && build.pcCase().glass() ? 1 : 0;
        for (int i = 0; i < MAX_GPU_FANS; i++) {
            gpuFans.get(i).setVisible(i < target.gpuFans());
        }
        if (getScene() == null) {
            showLayout(target);
            glass.setOpacity(glassOpacity);
        } else {
            resize.start(target, glassOpacity);
        }
    }

    private static String text(Build build, Category category, Function<Part, String> chosen) {
        return build.find(category).map(chosen).orElse(category.label());
    }

    private void showActive(Category active) {
        parts.forEach((category, button) ->
                button.setActive(interactive && category == active));
    }

    private void showLayout(CaseLayout layout) {
        shown = layout;
        requestLayout();
    }

    private void followScene(Scene old, Scene scene) {
        if (old != null) {
            old.windowProperty().removeListener(windowListener);
        }
        if (scene != null) {
            scene.windowProperty().addListener(windowListener);
        }
        followWindow(scene == null ? null : scene.getWindow());
    }

    private void followWindow(Window window) {
        minimised.unbind();
        if (window instanceof Stage stage) {
            minimised.bind(stage.iconifiedProperty());
        } else {
            minimised.set(false);
        }
    }

    private void updateLoops() {
        if (getScene() != null && !reducedMotion.get() && !minimised.get()) {
            loops.forEach(Animation::play);
        } else {
            loops.forEach(Animation::stop);
            memorySlots.forEach(slot -> slot.setOpacity(1));
        }
    }

    @Override
    protected double computePrefWidth(double height) {
        return shown.width();
    }

    @Override
    protected double computePrefHeight(double width) {
        return shown.height();
    }

    @Override
    protected void layoutChildren() {
        Box whole = new Box(0, 0, shown.width(), shown.height());
        place(caseGlow, whole);
        place(casing, whole);
        place(glass, whole);
        parts.forEach((category, button) -> place(button, shown.box(category)));

        Box front = shown.intake();
        place(intake, front);
        // Each fan is 58% as wide as the area, with equal space around it.
        place(radiator, shown.radiator());
        double radius = CaseLayout.FRONT_FAN_RADIUS * front.w();
        for (int i = 0; i < INTAKE_FANS; i++) {
            double centerY = front.y() + front.h() * (2 * i + 1) / (2.0 * INTAKE_FANS);
            intakeFans.get(i).place(front.x() + front.w() / 2, centerY, radius);
        }
    }

    /** Places a node on whole pixels, so that thin borders stay sharp. */
    private void place(Node node, Box box) {
        double x = snapPositionX(box.x());
        double y = snapPositionY(box.y());
        node.resizeRelocate(x, y, snapPositionX(box.x() + box.w()) - x, snapPositionY(box.y() + box.h()) - y);
    }

    private void arrangeBoard(double w, double h) {
        // Top left, not the prototype's bottom left, where an RTX 4090 in the small case would cover it.
        placeLabel(boardName, 9, 7);
    }

    private void arrangeCpu(double w, double h) {
        cpuChip.resizeRelocate(10, 10, w - 20, h - 20);
        // To the left, where the space under the memory is free in every case.
        placeLabel(cpuName, -cpuName.prefWidth(-1) - 5, (h - cpuName.prefHeight(-1)) / 2);
    }

    private void arrangeCooler(double w, double h) {
        coolerFins.resizeRelocate(w / 2 - 22, 6, 44, h - 12);
        pump.resizeRelocate(w / 2 - 22, h / 2 - 22, 44, 44);
        coolerFan.place(w / 2, h / 2, 26);
        placeLabel(coolerName, (w - coolerName.prefWidth(-1)) / 2, h + 5);
    }

    private void arrangeMemory(double w, double h) {
        for (int i = 0; i < MEMORY_SLOTS; i++) {
            memorySlots.get(i).resizeRelocate(6 + i * 13, 6, 8, h - 12);
        }
        placeLabel(memorySize, 1, -16);
    }

    private void arrangeGpu(double w, double h) {
        gpuGlow.resizeRelocate(0, 0, w, h);
        placeLabel(gpuName, 11, (h - gpuName.prefHeight(-1)) / 2);
        int count = (int) gpuFans.stream().filter(Node::isVisible).count();
        for (int i = 0; i < MAX_GPU_FANS; i++) {
            gpuFans.get(i).place(w - 25 - (count - 1 - i) * 32, h / 2, 14);
        }
    }

    private void arrangePsu(double w, double h) {
        placeLabel(psuWatts, 13, h / 2 - 14);
        placeLabel(psuDraw, 13, h / 2 + 1);
    }

    private void arrangeCaseChip(double w, double h) {
        double left = (w - 14 - caseLabel.prefWidth(-1)) / 2;
        caseIcon.resizeRelocate(snapPositionX(left), snapPositionY((h - 10) / 2), 10, 10);
        placeLabel(caseLabel, left + 14, (h - caseLabel.prefHeight(-1)) / 2);
    }

    private void placeLabel(Label label, double x, double y) {
        label.autosize();
        label.relocate(snapPositionX(x), snapPositionY(y));
    }

    private static Animation pulse(Node node, Duration delay) {
        Timeline pulse = new Timeline(30,
                new KeyFrame(Duration.ZERO, new KeyValue(node.opacityProperty(), 0.55, Interpolator.EASE_BOTH)),
                new KeyFrame(PULSE_TIME.divide(2), new KeyValue(node.opacityProperty(), 1, Interpolator.EASE_BOTH)),
                new KeyFrame(PULSE_TIME, new KeyValue(node.opacityProperty(), 0.55, Interpolator.EASE_BOTH)));
        pulse.setDelay(delay);
        pulse.setCycleCount(Animation.INDEFINITE);
        return pulse;
    }

    private static Region region(String styleClass) {
        Region region = new Region();
        region.getStyleClass().add(styleClass);
        region.setMouseTransparent(true);
        return region;
    }

    private static Label partLabel() {
        Label label = new Label();
        label.getStyleClass().add("part-label");
        return label;
    }

    private static Node[] join(List<? extends Node> last, Node... first) {
        List<Node> all = new ArrayList<>(List.of(first));
        all.addAll(last);
        return all.toArray(Node[]::new);
    }

    /** Moves every box from where it is now to where the new build needs it, and fades the glass in or out. */
    private final class Resize extends Transition {

        private CaseLayout from;
        private CaseLayout to;
        private double glassFrom;
        private double glassTo;

        Resize() {
            setCycleDuration(RESIZE_TIME);
            setInterpolator(Interpolator.SPLINE(0.2, 0.8, 0.2, 1));
        }

        void start(CaseLayout target, double glassOpacity) {
            stop();
            from = shown;
            to = target;
            glassFrom = glass.getOpacity();
            glassTo = glassOpacity;
            playFromStart();
        }

        /** Jumps to the end if running. */
        void finish() {
            if (getStatus() == Status.RUNNING) {
                stop();
                interpolate(1);
            }
        }

        @Override
        protected void interpolate(double fraction) {
            showLayout(from.towards(to, fraction));
            glass.setOpacity(glassFrom + (glassTo - glassFrom) * fraction);
        }
    }
}
