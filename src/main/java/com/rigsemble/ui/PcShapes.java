package com.rigsemble.ui;

import com.rigsemble.catalog.Category;
import javafx.scene.Group;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import javafx.scene.paint.PhongMaterial;
import javafx.scene.shape.Box;
import javafx.scene.shape.Cylinder;
import javafx.scene.transform.Rotate;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * The shapes and materials the 3D PC is made of. Boxes are placed by their corner and size, in the same pixels as
 * {@link CaseLayout}; z runs from the glass towards the back panel. The colours are the theme's: CSS can't reach a
 * 3D scene, so they are repeated here.
 */
final class PcShapes {

    static final Color CONFLICT = Color.web("#f98b6f");
    static final Color NEUTRAL_100 = Color.web("#f3f5fe");
    static final Color NEUTRAL_300 = Color.web("#cfd3e5");
    static final Color NEUTRAL_700 = Color.web("#595d6c");
    static final Color ACCENT = Color.web("#9184d9");
    static final Color ACCENT_300 = Color.web("#d2cefd");
    static final Color ACCENT_400 = Color.web("#b5abfc");
    static final Color ACCENT_500 = Color.web("#968ae0");
    static final Color ACCENT_600 = Color.web("#796cbf");
    static final Color ACCENT_700 = Color.web("#5d5294");
    static final Color ACCENT_800 = Color.web("#423a6a");

    /** Segments in the ring of a fan. */
    static final int RING_SEGMENTS = 24;

    private final Set<Category> conflicts;
    private final Map<Color, WritableImage> swatches = new HashMap<>();

    PcShapes(Set<Category> conflicts) {
        this.conflicts = conflicts;
    }

    // Materials

    /** A dark, lit surface. In a conflict the part is tinted with the conflict colour. */
    PhongMaterial dark(Category category, Color color) {
        PhongMaterial material = new PhongMaterial(tint(category, color));
        material.setSpecularColor(Color.gray(0.28));
        material.setSpecularPower(28);
        return material;
    }

    /** A surface that seems to glow: it is lit dimly and adds its own light. */
    PhongMaterial glow(Category category, Color color) {
        Color shown = tint(category, color);
        PhongMaterial material = new PhongMaterial(shown.deriveColor(0, 1, 0.25, 1));
        material.setSpecularColor(null);
        material.setSelfIlluminationMap(swatches.computeIfAbsent(shown, PcShapes::swatch));
        return material;
    }

    private Color tint(Category category, Color color) {
        return conflicts.contains(category) ? color.interpolate(CONFLICT, 0.75) : color;
    }

    private static WritableImage swatch(Color color) {
        WritableImage image = new WritableImage(1, 1);
        image.getPixelWriter().setColor(0, 0, color.deriveColor(0, 1, 0.72, 1));
        return image;
    }

    /**
     * A see-through surface. JavaFX adds the colour of such a surface without scaling it by its opacity, so the
     * colour is scaled here.
     */
    static PhongMaterial seeThrough(Color color, double opacity) {
        PhongMaterial material = new PhongMaterial(new Color(color.getRed() * opacity, color.getGreen() * opacity,
                color.getBlue() * opacity, opacity));
        material.setSpecularColor(null);
        return material;
    }

    // Shapes

    static Box block(double x, double y, double z, double w, double h, double d, PhongMaterial material) {
        Box box = new Box(w, h, d);
        box.setMaterial(material);
        box.setTranslateX(x + w / 2);
        box.setTranslateY(y + h / 2);
        box.setTranslateZ(z + d / 2);
        return box;
    }

    /** A cylinder whose axis runs from the glass to the back panel, starting at {@code z}. */
    static Cylinder cylinder(double cx, double cy, double z, double radius, double depth, PhongMaterial material) {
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
     * A fan facing the glass: a dark round housing, a glowing ring, a hub and blades. {@code frontZ} is the face
     * towards the glass and the whole fan is {@code depth} deep.
     */
    Group fan(Category category, double cx, double cy, double frontZ, double radius, double depth, int blades,
              Color ringColor, Color bladeColor) {
        double housingDepth = depth * 0.45;
        double frontDepth = depth - housingDepth;
        Group fan = new Group();
        fan.setId("fan");
        fan.getChildren().add(cylinder(cx, cy, frontZ + frontDepth, radius, housingDepth,
                dark(category, Color.web("#0d0e16"))));

        PhongMaterial ringMaterial = glow(category, ringColor);
        double ringRadius = radius - 1;
        double segment = 2 * Math.PI * ringRadius / RING_SEGMENTS * 1.08;
        for (int i = 0; i < RING_SEGMENTS; i++) {
            Box piece = new Box(2, segment, frontDepth);
            piece.setId("ring");
            piece.setMaterial(ringMaterial);
            piece.setTranslateX(ringRadius);
            fan.getChildren().add(arm(cx, cy, frontZ + frontDepth / 2, 360.0 * i / RING_SEGMENTS, piece));
        }

        PhongMaterial bladeMaterial = glow(category, bladeColor);
        double bladeLength = radius * 0.58;
        double bladeWidth = radius * 0.3;
        for (int i = 0; i < blades; i++) {
            Box blade = new Box(bladeLength, bladeWidth, frontDepth);
            blade.setId("blade");
            blade.setMaterial(bladeMaterial);
            blade.setTranslateX(radius * 0.22 + bladeLength / 2);
            fan.getChildren().add(arm(cx, cy, frontZ + frontDepth / 2, 360.0 * i / blades, blade));
        }
        fan.getChildren().add(cylinder(cx, cy, frontZ, radius * 0.22, frontDepth, glow(category, ringColor)));
        return fan;
    }

    /** A node turned about the fan's axis. */
    private static Group arm(double cx, double cy, double z, double degrees, Box piece) {
        Group arm = new Group(piece);
        arm.getTransforms().add(new Rotate(degrees, Rotate.Z_AXIS));
        arm.setTranslateX(cx);
        arm.setTranslateY(cy);
        arm.setTranslateZ(z);
        return arm;
    }
}
