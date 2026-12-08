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
import javafx.scene.shape.Cylinder;
import javafx.scene.transform.Rotate;
import javafx.scene.transform.Scale;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
    private static final double MEMORY_DEPTH = 30;
    private static final double SSD_DEPTH = 4;
    private static final double PSU_DEPTH = 140;
    private static final double FRONT_FAN_DEPTH = 25;
    private static final double BACK_PANEL = 3;
    private static final double WALL = 2;

    /** The front of the back panel, where the motherboard and the power supply stand. */
    private static final double BACK_Z = CASE_DEPTH - BACK_PANEL;
    /** The front of the motherboard, where the other parts stand. */
    private static final double BOARD_Z = BACK_Z - BOARD_DEPTH;

    static final double START_YAW = -34;
    static final double START_PITCH = -16;
    static final double MAX_PITCH = 60;
    static final double MIN_ZOOM = 0.6;
    static final double MAX_ZOOM = 2;
    private static final double KEY_STEP = 6;
    private static final double KEY_ZOOM = 1.12;
    private static final double DRAG_DEGREES_PER_PIXEL = 0.4;
    private static final double SCROLL_ZOOM_PER_PIXEL = 0.002;

    private static final double CAMERA_DISTANCE = 2600;
    private static final double FIELD_OF_VIEW = 22;
    /** How much of the area the case's bounding sphere fills at zoom 1. */
    private static final double FILL = 0.9;

    // Colours of the theme, which CSS can't reach in a 3D scene.
    private static final Color CONFLICT = Color.web("#f98b6f");
    private static final Color NEUTRAL_100 = Color.web("#f3f5fe");
    private static final Color NEUTRAL_300 = Color.web("#cfd3e5");
    private static final Color NEUTRAL_500 = Color.web("#9397ab");
    private static final Color NEUTRAL_700 = Color.web("#595d6c");
    private static final Color NEUTRAL_800 = Color.web("#3f424d");
    private static final Color NEUTRAL_900 = Color.web("#292b31");
    private static final Color ACCENT = Color.web("#9184d9");
    private static final Color ACCENT_300 = Color.web("#d2cefd");
    private static final Color ACCENT_400 = Color.web("#b5abfc");
    private static final Color ACCENT_500 = Color.web("#968ae0");
    private static final Color ACCENT_700 = Color.web("#5d5294");
    private static final Color ACCENT_800 = Color.web("#423a6a");
    private static final Color BACK_PLATE = Color.web("#1d2030");

    private static final int MEMORY_SLOTS = 4;
    private static final int MEMORY_STICKS = 2;
    private static final int INTAKE_FANS = 3;

    private final Build build;
    private final CaseLayout layout;
    private final Set<Category> conflicts = new HashSet<>();
    private final Map<Category, Group> nodes = new EnumMap<>(Category.class);
    private Group frontFans;
    private final List<Node> solids = new ArrayList<>();
    private final List<Node> walls = new ArrayList<>();
    private Group caseNode;
    private javafx.scene.shape.Box backPlate;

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

        AmbientLight ambient = new AmbientLight(Color.gray(0.30));
        PointLight key = new PointLight(Color.gray(0.62));
        key.setTranslateX(-700);
        key.setTranslateY(-1100);
        key.setTranslateZ(-1500);
        PointLight rim = new PointLight(Color.gray(0.28));
        rim.setTranslateX(900);
        rim.setTranslateY(300);
        rim.setTranslateZ(-900);
        // The lights only touch the solid parts. Lit, the see-through walls would turn white.
        for (javafx.scene.LightBase light : List.of(ambient, key, rim)) {
            light.getScope().addAll(solids);
            light.getScope().add(backPlate);
        }
        AmbientLight flat = new AmbientLight(Color.WHITE);
        flat.getScope().addAll(walls);
        Group root = new Group(world, ambient, key, rim, flat);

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

    /** The node of a part. For {@link Category#CASE} it is the whole case, with its see-through walls. */
    public Node partNode(Category category) {
        return nodes.get(category);
    }

    /** The front fans: decoration, not a part the customer chooses. */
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
        rotateBy((event.getX() - dragX) * DRAG_DEGREES_PER_PIXEL, (dragY - event.getY()) * DRAG_DEGREES_PER_PIXEL);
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
        double half = 2 * CAMERA_DISTANCE * Math.tan(Math.toRadians(FIELD_OF_VIEW / 2));
        double visibleHeight = half;
        double visibleWidth = half * Math.max(1, subScene.getWidth()) / Math.max(1, subScene.getHeight());
        double radius = Math.sqrt(sq(layout.width()) + sq(layout.height()) + sq(CASE_DEPTH)) / 2;
        double fit = FILL * Math.min(visibleHeight, visibleWidth) / (2 * radius);
        double s = fit * zoom;
        scale.setX(s);
        scale.setY(s);
        scale.setZ(s);
        sortWalls();
    }

    private static double sq(double v) {
        return v * v;
    }

    /** Draws the walls from the farthest to the nearest, or one drawn first would hide the one behind it. */
    private void sortWalls() {
        List<Node> sorted = new ArrayList<>(walls);
        sorted.sort(Comparator.comparingDouble((Node wall) -> wall.getLocalToSceneTransform().transform(0, 0, 0).getZ())
                .reversed());
        // Rotation and scale are only in the transforms of the groups above, so their depth is already current.
        List<Node> children = new ArrayList<>(caseNode.getChildren());
        List<Node> wanted = new ArrayList<>(children.stream().filter(n -> !walls.contains(n)).toList());
        wanted.addAll(sorted);
        if (!wanted.equals(children)) {
            caseNode.getChildren().setAll(wanted);
        }
    }

    // The parts

    private void createParts() {
        nodes.put(Category.MOTHERBOARD, createBoard());
        nodes.put(Category.CPU, createCooler());
        nodes.put(Category.MEMORY, createMemory());
        nodes.put(Category.STORAGE, createStorage());
        nodes.put(Category.GPU, createGpu());
        nodes.put(Category.PSU, createPsu());
        frontFans = createFrontFans();
        solids.addAll(List.of(nodes.get(Category.MOTHERBOARD), nodes.get(Category.CPU), nodes.get(Category.MEMORY),
                nodes.get(Category.STORAGE), nodes.get(Category.GPU), nodes.get(Category.PSU), frontFans));
        caseNode = createCase();
        nodes.put(Category.CASE, caseNode);
    }

    private Group createBoard() {
        Box box = layout.box(Category.MOTHERBOARD);
        return new Group(block(box.x(), box.y(), BOARD_Z, box.w(), box.h(), BOARD_DEPTH,
                material(Category.MOTHERBOARD, NEUTRAL_700)));
    }

    /** A round cooler: a cylinder with a fan of blades on its front. */
    private Group createCooler() {
        Box box = layout.box(Category.CPU);
        double radius = box.w() / 2;
        double cx = box.x() + radius;
        double cy = box.y() + box.h() / 2;
        double bodyDepth = COOLER_DEPTH - 8;
        Group cooler = new Group();
        cooler.getChildren().add(cylinder(cx, cy, BOARD_Z - bodyDepth, radius, bodyDepth,
                material(Category.CPU, ACCENT_700)));
        cooler.getChildren().add(fan(cx, cy, BOARD_Z - COOLER_DEPTH, radius * 0.94, 8, 0.55,
                material(Category.CPU, ACCENT_800), material(Category.CPU, ACCENT_300),
                material(Category.CPU, ACCENT_500), 7));
        return cooler;
    }

    /** Four slots, two filled with sticks and two empty. */
    private Group createMemory() {
        Box box = layout.box(Category.MEMORY);
        double plate = 3;
        Group memory = new Group();
        memory.getChildren().add(block(box.x(), box.y(), BOARD_Z - plate, box.w(), box.h(), plate,
                material(Category.MEMORY, NEUTRAL_800)));
        double slotWidth = 8;
        double step = (box.w() - 12 - slotWidth) / (MEMORY_SLOTS - 1);
        for (int i = 0; i < MEMORY_SLOTS; i++) {
            double x = box.x() + 6 + i * step;
            if (i < MEMORY_STICKS) {
                double depth = MEMORY_DEPTH - plate;
                memory.getChildren().add(block(x, box.y() + 6, BOARD_Z - plate - depth, slotWidth, box.h() - 12, depth,
                        material(Category.MEMORY, ACCENT)));
            } else {
                memory.getChildren().add(block(x, box.y() + 6, BOARD_Z - plate - 3, slotWidth, box.h() - 12, 3,
                        material(Category.MEMORY, NEUTRAL_900)));
            }
        }
        return memory;
    }

    private Group createStorage() {
        Box box = layout.box(Category.STORAGE);
        return new Group(block(box.x(), box.y(), BOARD_Z - SSD_DEPTH, box.w(), box.h(), SSD_DEPTH,
                material(Category.STORAGE, NEUTRAL_300)));
    }

    /** A long card with its 2 or 3 fans on the side that faces the glass. */
    private Group createGpu() {
        Box box = layout.box(Category.GPU);
        double fanDepth = 6;
        double bodyDepth = GPU_DEPTH - fanDepth;
        Group gpu = new Group();
        gpu.getChildren().add(block(box.x(), box.y(), BOARD_Z - bodyDepth, box.w(), box.h(), bodyDepth,
                material(Category.GPU, NEUTRAL_800)));
        int count = layout.gpuFans();
        double slot = box.w() / count;
        double radius = Math.min(box.h() * 0.4, slot * 0.46);
        for (int i = 0; i < count; i++) {
            gpu.getChildren().add(fan(box.x() + slot * (i + 0.5), box.y() + box.h() / 2, BOARD_Z - GPU_DEPTH,
                    radius, fanDepth, 0.5, material(Category.GPU, NEUTRAL_900), material(Category.GPU, ACCENT_400),
                    material(Category.GPU, NEUTRAL_100), 9));
        }
        return gpu;
    }

    /** The power supply lies along the bottom, against the back panel, with slats on its face. */
    private Group createPsu() {
        Box box = layout.box(Category.PSU);
        double slats = 2;
        Group psu = new Group();
        psu.getChildren().add(block(box.x(), box.y(), BACK_Z - PSU_DEPTH + slats, box.w(), box.h(), PSU_DEPTH - slats,
                material(Category.PSU, NEUTRAL_800)));
        for (int i = 0; i < 4; i++) {
            double h = box.h() * 0.1;
            double y = box.y() + box.h() * (0.14 + 0.22 * i);
            psu.getChildren().add(block(box.x() + box.w() * 0.08, y, BACK_Z - PSU_DEPTH, box.w() * 0.84, h, slats,
                    material(Category.PSU, NEUTRAL_500)));
        }
        return psu;
    }

    private Group createFrontFans() {
        Box front = layout.intake();
        double radius = 0.29 * front.w();
        Group fans = new Group();
        for (int i = 0; i < INTAKE_FANS; i++) {
            double cy = front.y() + front.h() * (2 * i + 1) / (2.0 * INTAKE_FANS);
            fans.getChildren().add(fan(front.x() + front.w() / 2, cy, BACK_Z - FRONT_FAN_DEPTH, radius, FRONT_FAN_DEPTH,
                    0.4, solid(ACCENT_800), solid(ACCENT_500), solid(ACCENT_300), 7));
        }
        return fans;
    }

    /** The back panel, then the see-through top, bottom, left side and glass. The front is open. */
    private Group createCase() {
        double w = layout.width();
        double h = layout.height();
        boolean glass = build.pcCase().glass();
        boolean problem = conflicts.contains(Category.CASE);
        Color tint = problem ? CONFLICT : NEUTRAL_300;
        Color metal = problem ? CONFLICT : ACCENT_400;
        Group group = new Group();
        backPlate = block(0, 0, BACK_Z, w, h, BACK_PANEL, solid(problem ? mix(BACK_PLATE, CONFLICT, 0.4) : BACK_PLATE));
        group.getChildren().add(backPlate);
        // The glass shows the parts clearly. A case without glass has a darker, smoky side.
        PhongMaterial side = new PhongMaterial(withOpacity(tint, glass ? 0.10 : 0.30));
        side.setSpecularColor(null);
        PhongMaterial edges = new PhongMaterial(withOpacity(metal, 0.22));
        walls.add(block(0, 0, 0, w, h, WALL, side));
        walls.add(block(0, 0, WALL, WALL, h, BACK_Z - WALL, edges));
        walls.add(block(WALL, 0, WALL, w - WALL, WALL, BACK_Z - WALL, edges));
        walls.add(block(WALL, h - WALL, WALL, w - WALL, WALL, BACK_Z - WALL, edges));
        group.getChildren().addAll(walls);
        return group;
    }

    // Shapes

    private static javafx.scene.shape.Box block(double x, double y, double z, double w, double h, double d,
                                                PhongMaterial material) {
        javafx.scene.shape.Box box = new javafx.scene.shape.Box(w, h, d);
        box.setMaterial(material);
        box.setTranslateX(x + w / 2);
        box.setTranslateY(y + h / 2);
        box.setTranslateZ(z + d / 2);
        return box;
    }

    /** A cylinder whose axis runs from the glass to the back panel. */
    private static Cylinder cylinder(double cx, double cy, double z, double radius, double depth, PhongMaterial material) {
        Cylinder cylinder = new Cylinder(radius, depth, 40);
        cylinder.setMaterial(material);
        cylinder.setRotationAxis(Rotate.X_AXIS);
        cylinder.setRotate(90);
        cylinder.setTranslateX(cx);
        cylinder.setTranslateY(cy);
        cylinder.setTranslateZ(z + depth / 2);
        return cylinder;
    }

    /**
     * A fan facing the glass: a round housing with a hub and blades on its front. {@code frontZ} is the face
     * towards the glass, and the whole fan is {@code depth} deep.
     */
    private static Group fan(double cx, double cy, double frontZ, double radius, double depth, double housingShare,
                             PhongMaterial housing, PhongMaterial blades, PhongMaterial hub, int bladeCount) {
        double housingDepth = depth * housingShare;
        double bladeDepth = depth - housingDepth;
        Group fan = new Group();
        fan.getChildren().add(cylinder(cx, cy, frontZ + bladeDepth, radius, housingDepth, housing));
        double bladeLength = radius * 0.62;
        double bladeWidth = radius * 0.34;
        for (int i = 0; i < bladeCount; i++) {
            javafx.scene.shape.Box blade = new javafx.scene.shape.Box(bladeLength, bladeWidth, bladeDepth);
            blade.setMaterial(blades);
            blade.setTranslateX(radius * 0.22 + bladeLength / 2);
            Group arm = new Group(blade);
            arm.getTransforms().add(new Rotate(360.0 * i / bladeCount, Rotate.Z_AXIS));
            arm.setTranslateX(cx);
            arm.setTranslateY(cy);
            arm.setTranslateZ(frontZ + bladeDepth / 2);
            fan.getChildren().add(arm);
        }
        fan.getChildren().add(cylinder(cx, cy, frontZ, radius * 0.24, bladeDepth, hub));
        return fan;
    }

    // Materials

    /** The part's colour, or the conflict colour mixed in when the part is in a conflict. */
    private PhongMaterial material(Category category, Color color) {
        return solid(conflicts.contains(category) ? mix(color, CONFLICT, 0.7) : color);
    }

    private static PhongMaterial solid(Color color) {
        PhongMaterial material = new PhongMaterial(color);
        material.setSpecularColor(Color.gray(0.35));
        material.setSpecularPower(24);
        return material;
    }

    private static Color mix(Color a, Color b, double toB) {
        return a.interpolate(b, toB);
    }

    /** JavaFX adds the colour of a see-through surface without scaling it by its opacity, so it is scaled here. */
    private static Color withOpacity(Color color, double opacity) {
        return new Color(color.getRed() * opacity, color.getGreen() * opacity, color.getBlue() * opacity, opacity);
    }

}
