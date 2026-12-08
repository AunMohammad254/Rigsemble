package com.rigsemble.ui;

import com.rigsemble.build.Build;
import com.rigsemble.build.CheckResult;
import com.rigsemble.build.Compatibility;
import com.rigsemble.catalog.Category;
import com.rigsemble.ui.CaseLayout.Box;
import javafx.application.ConditionalFeature;
import javafx.application.Platform;
import javafx.scene.AmbientLight;
import javafx.scene.Group;
import javafx.scene.LightBase;
import javafx.scene.Node;
import javafx.scene.PerspectiveCamera;
import javafx.scene.PointLight;
import javafx.scene.SceneAntialiasing;
import javafx.scene.SubScene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.paint.PhongMaterial;
import javafx.scene.transform.Rotate;
import javafx.scene.transform.Scale;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import static com.rigsemble.ui.PcShapes.ACCENT;
import static com.rigsemble.ui.PcShapes.ACCENT_300;
import static com.rigsemble.ui.PcShapes.ACCENT_400;
import static com.rigsemble.ui.PcShapes.ACCENT_500;
import static com.rigsemble.ui.PcShapes.ACCENT_600;
import static com.rigsemble.ui.PcShapes.ACCENT_700;
import static com.rigsemble.ui.PcShapes.ACCENT_800;
import static com.rigsemble.ui.PcShapes.NEUTRAL_100;
import static com.rigsemble.ui.PcShapes.NEUTRAL_300;
import static com.rigsemble.ui.PcShapes.block;
import static com.rigsemble.ui.PcShapes.cylinder;

/**
 * The PC in 3D, made of simple shapes. Every position and size comes from {@link CaseLayout}, the same layout the
 * 2D picture uses, so the two views can't disagree. The layout's x and y are the same here; z runs from the
 * glass towards the back panel, where the motherboard sits and the other parts stand in front of it.
 * <p>
 * Drag (or the arrow keys) rotates, scrolling (or + and -) zooms and 0 resets.
 */
public final class CaseView3D extends Region {

    // Depths, in the layout's pixels.
    private static final double CASE_DEPTH = 220;
    private static final double BOARD_DEPTH = 6;
    private static final double GPU_DEPTH = 50;
    private static final double COOLER_DEPTH = 70;
    private static final double RADIATOR_DEPTH = 45;
    private static final double MEMORY_DEPTH = 30;
    private static final double SSD_DEPTH = 4;
    private static final double PSU_DEPTH = 140;
    private static final double FRONT_FAN_DEPTH = 25;
    private static final double BACK_PANEL = 3;
    /** The thickness of the case's frame and walls. */
    static final double WALL = 2;

    /** The front of the back panel, where the motherboard and the power supply stand. */
    static final double BACK_Z = CASE_DEPTH - BACK_PANEL;
    /** The front of the motherboard, where the other parts stand. */
    private static final double BOARD_Z = BACK_Z - BOARD_DEPTH;

    // From above and from the front-right, so that the parts can be seen.
    static final double START_YAW = -34;
    static final double START_PITCH = 18;
    static final double MAX_PITCH = 60;
    static final double MIN_ZOOM = 0.6;
    static final double MAX_ZOOM = 2;
    private static final double KEY_STEP = 6;
    private static final double KEY_ZOOM = 1.12;
    private static final double DRAG_DEGREES_PER_PIXEL = 0.4;
    private static final double SCROLL_ZOOM_PER_PIXEL = 0.002;

    private static final double CAMERA_DISTANCE = 2600;
    private static final double FIELD_OF_VIEW = 22;
    /** How much of the area the case fills at the starting angle and zoom 1. */
    private static final double FILL = 0.8;

    static final int COOLER_BLADES = 7;
    static final int MEMORY_SLOTS = 4;
    static final int MEMORY_STICKS = 2;
    static final int FRONT_FANS = 3;

    private static final Color BACK_PLATE = Color.web("#0b0c14");
    private static final Color BOARD = Color.web("#231e44");
    private static final Color CARD = Color.web("#101119");
    private static final Color EDGE = ACCENT_400;

    private final Build build;
    private final CaseLayout layout;
    private final Set<Category> conflicts = new HashSet<>();
    private final PcShapes shapes;
    private final Map<Category, Group> nodes = new EnumMap<>(Category.class);
    private Group frontFans;
    private final List<Node> solids = new ArrayList<>();
    private final List<Node> walls = new ArrayList<>();
    private Group caseNode;

    private final SubScene subScene;
    private final Group world = new Group();
    private final Scale scale = new Scale();
    private final Rotate yawRotation = new Rotate(0, Rotate.Y_AXIS);
    private final Rotate pitchRotation = new Rotate(0, Rotate.X_AXIS);
    private final PerspectiveCamera camera = new PerspectiveCamera(true);

    private double yaw = START_YAW;
    private double pitch = START_PITCH;
    private double zoom = 1;
    private double dragX;
    private double dragY;

    /** Whether this computer can show 3D. */
    public static boolean isSupported() {
        return Platform.isSupported(ConditionalFeature.SCENE3D);
    }

    public CaseView3D(Build build) {
        this.build = build;
        this.layout = CaseLayout.of(build);
        for (CheckResult issue : new Compatibility().issues(build)) {
            conflicts.addAll(issue.parts());
        }
        shapes = new PcShapes(conflicts);
        getStyleClass().add("case-view-3d");
        setFocusTraversable(true);
        setAccessibleText("3D view of the PC. Arrow keys rotate, plus and minus zoom, 0 resets.");

        createParts();

        // Solid parts come first and the see-through walls last, because JavaFX draws in this order.
        Group parts = new Group();
        parts.getChildren().addAll(solids);
        parts.getChildren().add(caseNode);
        parts.setTranslateX(-layout.width() / 2);
        parts.setTranslateY(-layout.height() / 2);
        parts.setTranslateZ(-CASE_DEPTH / 2);

        // Turn about the vertical axis first, then tilt about the horizontal one: the list is applied child first.
        Group yawGroup = new Group(parts);
        yawGroup.getTransforms().add(yawRotation);
        world.getChildren().add(yawGroup);
        // The first transform of a list is the outermost: the tilt, then the scale.
        world.getTransforms().setAll(scale, pitchRotation);

        Group root = new Group(world);
        addLights(root);

        camera.setFieldOfView(FIELD_OF_VIEW);
        camera.setNearClip(10);
        camera.setFarClip(8000);
        camera.setTranslateZ(-CAMERA_DISTANCE);

        subScene = new SubScene(root, 100, 100, true, SceneAntialiasing.BALANCED);
        subScene.setCamera(camera);
        subScene.setFill(Color.TRANSPARENT);
        subScene.setMouseTransparent(true);
        getChildren().add(subScene);

        setOnMousePressed(this::pressed);
        setOnMouseDragged(this::dragged);
        setOnScroll(this::scrolled);
        setOnKeyPressed(this::keyPressed);
        applyView();
    }

    /** A soft key light and an accent light from the other side. They don't touch the see-through walls. */
    private void addLights(Group root) {
        AmbientLight ambient = new AmbientLight(Color.web("#7d78b0").deriveColor(0, 1, 0.5, 1));
        PointLight key = new PointLight(Color.gray(0.62));
        key.setTranslateX(-900);
        key.setTranslateY(-1300);
        key.setTranslateZ(-1700);
        PointLight accent = new PointLight(ACCENT.deriveColor(0, 1, 1.05, 1));
        accent.setTranslateX(1200);
        accent.setTranslateY(-200);
        accent.setTranslateZ(-1100);
        // Lit, the see-through walls would turn white, so they get a flat light of their own.
        AmbientLight flat = new AmbientLight(Color.WHITE);
        flat.getScope().addAll(walls);
        for (LightBase light : List.of(ambient, key, accent)) {
            light.getScope().addAll(solids);
            light.getScope().add(caseNode.getChildren().getFirst());
            root.getChildren().add(light);
        }
        root.getChildren().add(flat);
    }

    /** The node of a part. For {@link Category#CASE} it is the whole case, with its see-through walls. */
    public Node partNode(Category category) {
        return nodes.get(category);
    }

    /** The front fans, which come with the case, or null while no case is chosen. */
    Node frontFans() {
        return frontFans;
    }

    /** Goes back to the starting angle and zoom. */
    public void resetView() {
        yaw = START_YAW;
        pitch = START_PITCH;
        zoom = 1;
        applyView();
    }

    Build build() {
        return build;
    }

    /** Puts the view at the given angle and zoom, clamped to the limits. */
    void restoreView(double yawDegrees, double pitchDegrees, double zoomFactor) {
        yaw = yawDegrees;
        pitch = Math.clamp(pitchDegrees, -MAX_PITCH, MAX_PITCH);
        zoom = Math.clamp(zoomFactor, MIN_ZOOM, MAX_ZOOM);
        applyView();
    }

    double yaw() {
        return yaw;
    }

    double pitch() {
        return pitch;
    }

    double zoom() {
        return zoom;
    }

    void rotateBy(double yawDegrees, double pitchDegrees) {
        yaw = ((yaw + yawDegrees + 180) % 360 + 360) % 360 - 180;
        pitch = Math.clamp(pitch + pitchDegrees, -MAX_PITCH, MAX_PITCH);
        applyView();
    }

    void zoomBy(double factor) {
        zoom = Math.clamp(zoom * factor, MIN_ZOOM, MAX_ZOOM);
        applyView();
    }

    /** The see-through walls in the order they are drawn: the farthest from the camera first. */
    List<Node> wallsInDrawingOrder() {
        return caseNode.getChildren().stream().filter(walls::contains).toList();
    }

    // Input

    private void pressed(MouseEvent event) {
        requestFocus();
        dragX = event.getX();
        dragY = event.getY();
    }

    private void dragged(MouseEvent event) {
        // Dragging down tips the top of the PC towards the customer.
        rotateBy((event.getX() - dragX) * DRAG_DEGREES_PER_PIXEL, (event.getY() - dragY) * DRAG_DEGREES_PER_PIXEL);
        dragX = event.getX();
        dragY = event.getY();
    }

    private void scrolled(ScrollEvent event) {
        zoomBy(Math.exp(event.getDeltaY() * SCROLL_ZOOM_PER_PIXEL));
        event.consume();
    }

    private void keyPressed(KeyEvent event) {
        KeyCode code = event.getCode();
        switch (code) {
            case LEFT -> rotateBy(-KEY_STEP, 0);
            case RIGHT -> rotateBy(KEY_STEP, 0);
            case UP -> rotateBy(0, KEY_STEP);
            case DOWN -> rotateBy(0, -KEY_STEP);
            case PLUS, ADD, EQUALS -> zoomBy(KEY_ZOOM);
            case MINUS, SUBTRACT -> zoomBy(1 / KEY_ZOOM);
            case DIGIT0, NUMPAD0 -> resetView();
            // Everything else, Tab included, is left to the scene.
            default -> {
                return;
            }
        }
        event.consume();
    }

    // The view

    @Override
    protected void layoutChildren() {
        subScene.setWidth(Math.max(1, getWidth()));
        subScene.setHeight(Math.max(1, getHeight()));
        applyView();
    }

    @Override
    protected double computePrefWidth(double height) {
        return 480;
    }

    @Override
    protected double computePrefHeight(double width) {
        return 360;
    }

    private void applyView() {
        yawRotation.setAngle(yaw);
        pitchRotation.setAngle(pitch);
        fit();
        sortWalls();
    }

    /**
     * Sizes and centres the picture so that the case fills {@link #FILL} of the area at the starting angle. The
     * size is fixed from that angle, so it doesn't change while the customer turns the PC.
     */
    private void fit() {
        double tan = Math.tan(Math.toRadians(FIELD_OF_VIEW / 2));
        double aspect = Math.max(1, subScene.getWidth()) / Math.max(1, subScene.getHeight());
        // The covered share grows with the scale, so the scale that covers FILL is found by halving.
        double low = 0.01;
        double high = 10;
        for (int i = 0; i < 40; i++) {
            double middle = (low + high) / 2;
            double[] covered = projected(middle, tan, aspect);
            if (Math.max(covered[0], covered[1]) < FILL) {
                low = middle;
            } else {
                high = middle;
            }
        }
        double fitScale = low;
        double[] covered = projected(fitScale, tan, aspect);
        double s = fitScale * zoom;
        scale.setX(s);
        scale.setY(s);
        scale.setZ(s);
        // Move the camera so that the middle of what is covered is the middle of the area.
        camera.setTranslateX(covered[2] * tan * aspect * CAMERA_DISTANCE);
        camera.setTranslateY(covered[3] * tan * CAMERA_DISTANCE);
    }

    /**
     * Where the case's corners land on the screen at the starting angle: the share of the width and of the height
     * they cover, then the middle of them, in the area's -1 to 1 coordinates.
     */
    private double[] projected(double s, double tan, double aspect) {
        double yawRadians = Math.toRadians(START_YAW);
        double pitchRadians = Math.toRadians(START_PITCH);
        double minX = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        for (int i = 0; i < 8; i++) {
            double x = (i & 1) == 0 ? -layout.width() / 2 : layout.width() / 2;
            double y = (i & 2) == 0 ? -layout.height() / 2 : layout.height() / 2;
            double z = (i & 4) == 0 ? -CASE_DEPTH / 2 : CASE_DEPTH / 2;
            double turnedX = x * Math.cos(yawRadians) + z * Math.sin(yawRadians);
            double turnedZ = -x * Math.sin(yawRadians) + z * Math.cos(yawRadians);
            double tiltedY = y * Math.cos(pitchRadians) - turnedZ * Math.sin(pitchRadians);
            double tiltedZ = y * Math.sin(pitchRadians) + turnedZ * Math.cos(pitchRadians);
            double distance = CAMERA_DISTANCE + s * tiltedZ;
            double screenX = s * turnedX / (distance * tan * aspect);
            double screenY = s * tiltedY / (distance * tan);
            minX = Math.min(minX, screenX);
            maxX = Math.max(maxX, screenX);
            minY = Math.min(minY, screenY);
            maxY = Math.max(maxY, screenY);
        }
        return new double[] {(maxX - minX) / 2, (maxY - minY) / 2, (maxX + minX) / 2, (maxY + minY) / 2};
    }

    /** Draws the walls from the farthest to the nearest, or one drawn first would hide the one behind it. */
    private void sortWalls() {
        List<Node> sorted = new ArrayList<>(walls);
        sorted.sort(Comparator.comparingDouble((Node wall) -> wall.getLocalToSceneTransform().transform(0, 0, 0).getZ())
                .reversed());
        List<Node> children = new ArrayList<>(caseNode.getChildren());
        List<Node> wanted = new ArrayList<>(children.stream().filter(n -> !walls.contains(n)).toList());
        wanted.addAll(sorted);
        if (!wanted.equals(children)) {
            caseNode.getChildren().setAll(wanted);
        }
    }

    // The parts

    private void createParts() {
        add(Category.MOTHERBOARD, this::createBoard);
        add(Category.CPU, this::createCpu);
        add(Category.COOLER, this::createCooler);
        add(Category.MEMORY, this::createMemory);
        add(Category.STORAGE, this::createStorage);
        add(Category.GPU, this::createGpu);
        add(Category.PSU, this::createPsu);
        if (build.has(Category.CASE)) {
            frontFans = createFrontFans();
            solids.add(frontFans);
        }
        caseNode = createCase();
        nodes.put(Category.CASE, caseNode);
    }

    /** Adds a part that is chosen. There is nothing to show for one that isn't. */
    private void add(Category category, Supplier<Group> shape) {
        if (build.has(category)) {
            Group node = shape.get();
            nodes.put(category, node);
            solids.add(node);
        }
    }

    /** A named piece of a part, for tests. */
    Node lookupPart(Category category, String id) {
        return nodes.get(category).lookup("#" + id);
    }

    /** A dark indigo board with a heatsink, a chipset block and slot lines raised a little from it. */
    private Group createBoard() {
        Box box = layout.box(Category.MOTHERBOARD);
        Category c = Category.MOTHERBOARD;
        double base = 3;
        double raised = BOARD_DEPTH - base;
        double z = BOARD_Z + base - raised;
        Group board = new Group(block(box.x(), box.y(), BOARD_Z + base, box.w(), box.h(), base, shapes.dark(c, BOARD)));
        // Power heatsink along the top edge, above the cooler.
        board.getChildren().add(block(box.x() + box.w() * 0.06, box.y() + box.h() * 0.03, z, box.w() * 0.46,
                box.h() * 0.05, raised, shapes.dark(c, ACCENT_800)));
        // Chipset block to the right of the memory, above the processor.
        board.getChildren().add(block(box.x() + box.w() * 0.86, box.y() + box.h() * 0.08, z, box.w() * 0.11,
                box.h() * 0.17, raised, shapes.dark(c, ACCENT_700)));
        // Card slot lines under the graphics card.
        for (int i = 0; i < 2; i++) {
            board.getChildren().add(block(box.x() + box.w() * 0.06, box.y() + box.h() * (0.975 - 0.02 * i), z,
                    box.w() * 0.7, box.h() * 0.01, raised, shapes.glow(c, ACCENT_700)));
        }
        return board;
    }

    /** A flat square chip with a brighter lid. */
    private Group createCpu() {
        Box box = layout.box(Category.CPU);
        double plate = 4;
        return new Group(
                block(box.x(), box.y(), BOARD_Z - plate, box.w(), box.h(), plate, shapes.dark(Category.CPU, ACCENT_800)),
                block(box.x() + 8, box.y() + 8, BOARD_Z - 2 * plate, box.w() - 16, box.h() - 16, plate,
                        shapes.glow(Category.CPU, ACCENT_400)));
    }

    private Group createCooler() {
        return build.cooler().radiatorMm() > 0 ? createLiquidCooler() : createAirCooler();
    }

    /** A flat round pump with a glowing ring, and a radiator beside the front fans. */
    private Group createLiquidCooler() {
        Box box = layout.box(Category.COOLER);
        Category c = Category.COOLER;
        double radius = box.w() / 2;
        double cx = box.x() + radius;
        double cy = box.y() + box.h() / 2;
        Box place = layout.radiator();
        Node radiator = block(place.x(), place.y(), BACK_Z - RADIATOR_DEPTH, place.w(), place.h(), RADIATOR_DEPTH,
                shapes.dark(c, ACCENT_700));
        radiator.setId("radiator");
        return new Group(
                cylinder(cx, cy, BOARD_Z - 20, radius, 20, shapes.dark(c, ACCENT_800)),
                cylinder(cx, cy, BOARD_Z - 26, radius * 0.72, 6, shapes.glow(c, ACCENT_500)),
                cylinder(cx, cy, BOARD_Z - 30, radius * 0.56, 4, shapes.dark(c, CARD)),
                radiator);
    }

    /** A cylinder with a fan of blades on its front. */
    private Group createAirCooler() {
        Box box = layout.box(Category.COOLER);
        double radius = box.w() / 2;
        double cx = box.x() + radius;
        double cy = box.y() + box.h() / 2;
        double fanDepth = 8;
        double bodyDepth = COOLER_DEPTH - fanDepth;
        Group cooler = new Group();
        cooler.getChildren().add(cylinder(cx, cy, BOARD_Z - bodyDepth, radius, bodyDepth,
                shapes.dark(Category.COOLER, ACCENT_800)));
        cooler.getChildren().add(shapes.fan(Category.COOLER, cx, cy, BOARD_Z - COOLER_DEPTH, radius * 0.94, fanDepth,
                COOLER_BLADES, ACCENT_500, ACCENT_400));
        return cooler;
    }

    /** Four slots, two filled with sticks and two empty. */
    private Group createMemory() {
        Box box = layout.box(Category.MEMORY);
        Category c = Category.MEMORY;
        double plate = 3;
        Group memory = new Group();
        memory.getChildren().add(block(box.x(), box.y(), BOARD_Z - plate, box.w(), box.h(), plate,
                shapes.dark(c, Color.web("#1a1730"))));
        double slotWidth = 8;
        double step = (box.w() - 12 - slotWidth) / (MEMORY_SLOTS - 1);
        for (int i = 0; i < MEMORY_SLOTS; i++) {
            double x = box.x() + 6 + i * step;
            Node slot;
            if (i < MEMORY_STICKS) {
                double depth = MEMORY_DEPTH - plate;
                slot = block(x, box.y() + 6, BOARD_Z - plate - depth, slotWidth, box.h() - 12, depth, shapes.glow(c, ACCENT));
                slot.setId("stick");
            } else {
                slot = block(x, box.y() + 6, BOARD_Z - plate - 3, slotWidth, box.h() - 12, 3,
                        shapes.dark(c, Color.web("#2c2850")));
                slot.setId("empty-slot");
            }
            memory.getChildren().add(slot);
        }
        return memory;
    }

    private Group createStorage() {
        Box box = layout.box(Category.STORAGE);
        Category c = Category.STORAGE;
        double line = 1;
        Group storage = new Group(block(box.x(), box.y(), BOARD_Z - SSD_DEPTH + line, box.w(), box.h(), SSD_DEPTH - line,
                shapes.dark(c, Color.web("#2a2b3f"))));
        storage.getChildren().add(block(box.x(), box.y(), BOARD_Z - SSD_DEPTH, box.w(), box.h() * 0.22, line,
                shapes.glow(c, NEUTRAL_300)));
        return storage;
    }

    /** A dark card with an accent edge line and its 2 or 3 large fans on the side that faces the glass. */
    private Group createGpu() {
        Box box = layout.box(Category.GPU);
        Category c = Category.GPU;
        double fanDepth = 6;
        double bodyDepth = GPU_DEPTH - fanDepth;
        double frontZ = BOARD_Z - GPU_DEPTH;
        Group gpu = new Group(block(box.x(), box.y(), BOARD_Z - bodyDepth, box.w(), box.h(), bodyDepth,
                shapes.dark(c, CARD)));
        // Accent lines along the top and bottom of the card's front.
        PhongMaterial line = shapes.glow(c, ACCENT_500);
        double thickness = 1.6;
        gpu.getChildren().add(block(box.x(), box.y(), frontZ, box.w(), thickness, fanDepth, line));
        gpu.getChildren().add(block(box.x(), box.y() + box.h() - thickness, frontZ, box.w(), thickness, fanDepth, line));
        int count = layout.gpuFans();
        double slot = box.w() / count;
        double radius = Math.min(box.h() * 0.44, slot * 0.47);
        for (int i = 0; i < count; i++) {
            gpu.getChildren().add(shapes.fan(c, box.x() + slot * (i + 0.5), box.y() + box.h() / 2, frontZ, radius,
                    fanDepth, 9, ACCENT_600, ACCENT_400));
        }
        return gpu;
    }

    /** The power supply lies along the bottom, against the back panel, with slats and an accent line on its face. */
    private Group createPsu() {
        Box box = layout.box(Category.PSU);
        Category c = Category.PSU;
        double slats = 2;
        double frontZ = BACK_Z - PSU_DEPTH;
        Group psu = new Group(block(box.x(), box.y(), frontZ + slats, box.w(), box.h(), PSU_DEPTH - slats,
                shapes.dark(c, CARD)));
        psu.getChildren().add(block(box.x(), box.y(), frontZ, box.w(), 1.6, slats, shapes.glow(c, ACCENT_500)));
        for (int i = 0; i < 4; i++) {
            double y = box.y() + box.h() * (0.16 + 0.2 * i);
            psu.getChildren().add(block(box.x() + box.w() * 0.08, y, frontZ, box.w() * 0.84, box.h() * 0.08, slats,
                    shapes.dark(c, Color.web("#3a3d52"))));
        }
        return psu;
    }

    private Group createFrontFans() {
        Box front = layout.intake();
        double radius = CaseLayout.FRONT_FAN_RADIUS * front.w();
        Group fans = new Group();
        for (int i = 0; i < FRONT_FANS; i++) {
            double cy = front.y() + front.h() * (2 * i + 1) / (2.0 * FRONT_FANS);
            fans.getChildren().add(shapes.fan(Category.CASE, front.x() + front.w() / 2, cy, BACK_Z - FRONT_FAN_DEPTH,
                    radius, FRONT_FAN_DEPTH, 7, ACCENT_600, ACCENT_400));
        }
        return fans;
    }

    /**
     * The back panel and the thin bright frame, then the walls, which are see-through and drawn last. The front is
     * open. A case with glass is clear; one without has darker top, bottom and side panels.
     */
    private Group createCase() {
        double w = layout.width();
        double h = layout.height();
        boolean glass = !build.has(Category.CASE) || build.pcCase().glass();
        boolean problem = conflicts.contains(Category.CASE);
        Group group = new Group();
        group.getChildren().add(block(0, 0, BACK_Z, w, h, BACK_PANEL,
                shapes.dark(Category.CASE, glass ? BACK_PLATE : Color.web("#14152a"))));

        PhongMaterial edge = shapes.glow(Category.CASE, EDGE);
        double t = WALL;
        for (double z : new double[] {0, CASE_DEPTH - t}) {
            group.getChildren().add(block(0, 0, z, w, t, t, edge));
            group.getChildren().add(block(0, h - t, z, w, t, t, edge));
            group.getChildren().add(block(0, t, z, t, h - 2 * t, t, edge));
            group.getChildren().add(block(w - t, t, z, t, h - 2 * t, t, edge));
        }
        for (double x : new double[] {0, w - t}) {
            for (double y : new double[] {0, h - t}) {
                group.getChildren().add(block(x, y, t, t, t, CASE_DEPTH - 2 * t, edge));
            }
        }

        // The glass is nearly invisible. A case without glass has dark, partly solid top, bottom and left panels.
        PhongMaterial glassMaterial = PcShapes.seeThrough(problem ? PcShapes.CONFLICT : NEUTRAL_100, problem ? 0.10 : 0.035);
        PhongMaterial panel = glass ? glassMaterial
                : PcShapes.seeThrough(problem ? Color.web("#5a2a1e") : Color.web("#0b0c14"), 0.42);
        walls.add(block(t, t, 0, w - 2 * t, h - 2 * t, t, glassMaterial));
        walls.add(block(0, t, t, t, h - 2 * t, BACK_Z - t, panel));
        walls.add(block(t, 0, t, w - 2 * t, t, BACK_Z - t, panel));
        walls.add(block(t, h - t, t, w - 2 * t, t, BACK_Z - t, panel));
        group.getChildren().addAll(walls);
        return group;
    }
}
