package com.rigsemble.ui;

import javafx.scene.Scene;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RigsembleAppTest {

    @Test
    void sceneOpensAtDesignSize() throws Exception {
        Scene scene = FxTest.onFx(RigsembleApp::createScene);
        assertEquals(1360, scene.getWidth());
        assertEquals(900, scene.getHeight());
    }
}
