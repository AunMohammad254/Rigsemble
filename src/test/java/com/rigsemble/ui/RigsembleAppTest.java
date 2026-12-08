package com.rigsemble.ui;

import javafx.scene.Scene;
import javafx.scene.image.Image;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class RigsembleAppTest {

    @Test
    void sceneOpensAtDesignSize() throws Exception {
        Scene scene = FxTest.onFx(RigsembleApp::createScene);
        assertEquals(1360, scene.getWidth());
        assertEquals(900, scene.getHeight());
    }

    @Test
    void windowHasA32AndA256PixelIcon() throws Exception {
        List<Image> icons = FxTest.onFx(RigsembleApp::windowIcons);
        assertEquals(List.of(32.0, 256.0), icons.stream().map(Image::getWidth).toList());
        for (Image icon : icons) {
            assertFalse(icon.isError());
            assertEquals(icon.getWidth(), icon.getHeight());
        }
    }

    /** The window icons are the same pictures as the ones inside the .exe's icon file. */
    @Test
    void windowIconsAreTheImagesInTheIcoFile() throws Exception {
        byte[] ico = Files.readAllBytes(Path.of("packaging", "rigsemble.ico"));
        ByteBuffer in = ByteBuffer.wrap(ico).order(ByteOrder.LITTLE_ENDIAN);
        int count = in.getShort(4);
        for (int size : new int[] {32, 256}) {
            byte[] expected = null;
            for (int i = 0; i < count; i++) {
                int entry = 6 + 16 * i;
                int width = (ico[entry] & 0xff) == 0 ? 256 : ico[entry] & 0xff;
                if (width == size) {
                    expected = Arrays.copyOfRange(ico, in.getInt(entry + 12), in.getInt(entry + 12) + in.getInt(entry + 8));
                }
            }
            byte[] actual = Files.readAllBytes(Path.of("src", "main", "resources", "icon-" + size + ".png"));
            assertArrayEquals(expected, actual, "icon-" + size + ".png");
        }
    }
}
