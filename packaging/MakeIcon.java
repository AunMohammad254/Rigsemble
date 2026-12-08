import javafx.application.Platform;
import javafx.scene.Group;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.transform.Scale;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Draws Rigsemble's logo (the Phosphor "cube" icon from src/main/resources/icons/cube.svg, in the accent colour on
 * the dark logo tile that the top bar uses) at several sizes. It writes them as a Windows .ico file (the first
 * argument) and also writes the 32 and 256 pixel images as icon-32.png and icon-256.png in the folder given as the
 * second argument. Those two are the window's icons.
 *
 * <p>Run it from the project folder. It needs the JavaFX jars that Maven downloaded into your user folder, so run
 * {@code mvnw -q package} once first. The file names below are for JavaFX 25.0.5.1 on Windows, so match the version
 * in pom.xml. In PowerShell:
 * <pre>
 * $fx = "$env:USERPROFILE\.m2\repository\org\openjfx"
 * java --module-path "$fx\javafx-base\25.0.5.1\javafx-base-25.0.5.1-win.jar;$fx\javafx-graphics\25.0.5.1\javafx-graphics-25.0.5.1-win.jar" `
 *      --add-modules javafx.graphics packaging\MakeIcon.java packaging\rigsemble.ico src\main\resources
 * </pre>
 */
public final class MakeIcon {

    private static final int[] SIZES = {16, 24, 32, 48, 64, 128, 256};
    private static final Color GROUND = Color.web("#010102");
    private static final Color ACCENT = Color.web("#9184d9");

    public static void main(String[] args) throws Exception {
        Path cube = Path.of("src/main/resources/icons/cube.svg");
        String svg = Files.readString(cube);
        int start = svg.indexOf(" d=\"") + 4;
        String pathData = svg.substring(start, svg.indexOf('"', start));

        CompletableFuture<List<byte[]>> pngs = new CompletableFuture<>();
        Platform.startup(() -> {
            try {
                List<byte[]> list = new ArrayList<>();
                for (int size : SIZES) {
                    list.add(png(pathData, size));
                }
                pngs.complete(list);
            } catch (Throwable e) {
                pngs.completeExceptionally(e);
            }
        });
        List<byte[]> images = pngs.get();
        Platform.exit();
        Files.write(Path.of(args[0]), ico(images));
        Path resources = Path.of(args[1]);
        for (int i = 0; i < SIZES.length; i++) {
            if (SIZES[i] == 32 || SIZES[i] == 256) {
                Files.write(resources.resolve("icon-" + SIZES[i] + ".png"), images.get(i));
            }
        }
        System.out.println("Wrote " + args[0] + " with sizes " + java.util.Arrays.toString(SIZES)
                + ", and icon-32.png and icon-256.png in " + args[1]);
    }

    private static byte[] png(String pathData, int size) throws Exception {
        double unit = size / 256.0;
        Rectangle tile = new Rectangle(size, size);
        tile.setArcWidth(size * 0.27);
        tile.setArcHeight(size * 0.27);
        tile.setFill(GROUND);
        tile.setStroke(ACCENT);
        tile.setStrokeWidth(Math.max(1, size * 0.04));
        tile.setWidth(size - tile.getStrokeWidth());
        tile.setHeight(size - tile.getStrokeWidth());
        tile.setX(tile.getStrokeWidth() / 2);
        tile.setY(tile.getStrokeWidth() / 2);

        // The cube takes 62% of the tile, centred.
        double cubeSize = size * 0.62;
        SVGPath cube = new SVGPath();
        cube.setContent(pathData);
        cube.setFill(ACCENT);
        cube.getTransforms().add(new Scale(cubeSize / 256.0, cubeSize / 256.0, 0, 0));
        cube.setTranslateX((size - cubeSize) / 2);
        cube.setTranslateY((size - cubeSize) / 2);

        Group group = new Group(tile, cube);
        SnapshotParameters parameters = new SnapshotParameters();
        parameters.setFill(Color.TRANSPARENT);
        parameters.setViewport(new javafx.geometry.Rectangle2D(0, 0, size, size));
        WritableImage image = group.snapshot(parameters, new WritableImage(size, size));

        BufferedImage buffered = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        PixelReader reader = image.getPixelReader();
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                buffered.setRGB(x, y, reader.getArgb(x, y));
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(buffered, "png", out);
        return out.toByteArray();
    }

    /** An .ico file whose images are PNGs, which Windows Vista and later read. */
    private static byte[] ico(List<byte[]> pngs) {
        int header = 6 + 16 * pngs.size();
        int total = header + pngs.stream().mapToInt(p -> p.length).sum();
        ByteBuffer out = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN);
        out.putShort((short) 0).putShort((short) 1).putShort((short) pngs.size());
        int offset = header;
        for (int i = 0; i < pngs.size(); i++) {
            int size = SIZES[i];
            out.put((byte) (size == 256 ? 0 : size)).put((byte) (size == 256 ? 0 : size));
            out.put((byte) 0).put((byte) 0);
            out.putShort((short) 1).putShort((short) 32);
            out.putInt(pngs.get(i).length).putInt(offset);
            offset += pngs.get(i).length;
        }
        pngs.forEach(out::put);
        return out.array();
    }
}
