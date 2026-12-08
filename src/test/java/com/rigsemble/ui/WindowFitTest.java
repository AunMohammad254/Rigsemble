package com.rigsemble.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WindowFitTest {

    @Test
    void aBigScreenKeepsTheNormalWindow() {
        WindowFit fit = WindowFit.forArea(0, 0, 1920, 1032);
        assertFalse(fit.resize());
        assertEquals(1280, fit.minWidth());
        assertEquals(720, fit.minHeight());
    }

    @Test
    void theOwnersScreenGetsAWindowThatFillsTheUsableArea() {
        WindowFit fit = WindowFit.forArea(0, 0, 1536, 816);
        assertTrue(fit.resize());
        assertEquals(1380, fit.width());
        assertEquals(816, fit.height());
        assertEquals(78, fit.x());
        assertEquals(0, fit.y());
        assertEquals(1280, fit.minWidth());
        assertEquals(720, fit.minHeight());
    }

    @Test
    void aShortAreaShrinksTheMinimumHeight() {
        WindowFit fit = WindowFit.forArea(0, 0, 1280, 672);
        assertTrue(fit.resize());
        assertEquals(1280, fit.width());
        assertEquals(672, fit.height());
        assertEquals(0, fit.x());
        assertEquals(0, fit.y());
        assertEquals(1280, fit.minWidth());
        assertEquals(672, fit.minHeight());
    }

    @Test
    void aTinyAreaShrinksBothMinimums() {
        WindowFit fit = WindowFit.forArea(0, 0, 1097, 617);
        assertTrue(fit.resize());
        assertEquals(1097, fit.width());
        assertEquals(617, fit.height());
        assertEquals(1097, fit.minWidth());
        assertEquals(617, fit.minHeight());
    }

    @Test
    void anAreaThatDoesNotStartAtZeroCentresInsideItself() {
        WindowFit fit = WindowFit.forArea(-1920, 40, 1536, 816);
        assertEquals(-1920 + 78, fit.x());
        assertEquals(40, fit.y());
        WindowFit second = WindowFit.forArea(1920, 100, 1400, 900);
        assertTrue(second.resize());
        assertEquals(1380, second.width());
        assertEquals(900, second.height());
        assertEquals(1920 + 10, second.x());
        assertEquals(100, second.y());
    }

    @Test
    void exactlyEnoughRoomKeepsTheNormalWindow() {
        assertFalse(WindowFit.forArea(0, 0, 1380, 950).resize());
        assertTrue(WindowFit.forArea(0, 0, 1379, 950).resize());
        assertTrue(WindowFit.forArea(0, 0, 1380, 949).resize());
    }
}
