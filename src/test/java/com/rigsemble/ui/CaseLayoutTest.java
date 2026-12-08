package com.rigsemble.ui;

import com.rigsemble.build.Build;
import com.rigsemble.catalog.Category;
import com.rigsemble.ui.CaseLayout.Box;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CaseLayoutTest {

    private static final double EPS = 1e-9;

    private static void assertBox(double x, double y, double w, double h, Box actual) {
        assertEquals(x, actual.x(), EPS, "x");
        assertEquals(y, actual.y(), EPS, "y");
        assertEquals(w, actual.w(), EPS, "w");
        assertEquals(h, actual.h(), EPS, "h");
    }

    private static boolean overlap(Box a, Box b) {
        return a.x() < b.x() + b.w() && b.x() < a.x() + a.w()
                && a.y() < b.y() + b.h() && b.y() < a.y() + a.h();
    }

    @Test
    void starterUsesTheHandoffPositions() {
        CaseLayout layout = CaseLayout.of(Builds.with());
        assertBox(30, 27.6, 372, 285.2, layout.box(Category.MOTHERBOARD));
        assertBox(120, 59.8, 82, 82, layout.box(Category.COOLER));
        assertBox(342, 156.4, 46, 46, layout.box(Category.CPU));
        assertBox(264, 46, 59, 116, layout.box(Category.MEMORY));
        assertBox(72, 202.4, 84, 14, layout.box(Category.STORAGE));
        assertBox(42, 234.6, 300, 40, layout.box(Category.GPU));
        assertBox(30, 354.2, 150, 82.8, layout.box(Category.PSU));
        assertBox(444, 27.6, 132, 285.2, layout.intake());
        Box chip = layout.box(Category.CASE);
        assertEquals(576, chip.x() + chip.w(), EPS);
        assertEquals(437, chip.y() + chip.h(), EPS);
    }

    @Test
    void caseSizeFollowsTheCase() {
        CaseLayout big = CaseLayout.of(Builds.with("case-o11"));
        assertEquals(600, big.width());
        assertEquals(460, big.height());
        CaseLayout small = CaseLayout.of(Builds.with("case-h5"));
        assertEquals(500, small.width());
        assertEquals(430, small.height());
    }

    @Test
    void gpuSizeAndFansFollowTheModel() {
        CaseLayout rx = CaseLayout.of(Builds.with("gpu-rx-7800xt"));
        assertEquals(322, rx.box(Category.GPU).w());
        assertEquals(46, rx.box(Category.GPU).h());
        assertEquals(2, rx.gpuFans());
        CaseLayout rtx = CaseLayout.of(Builds.with("gpu-rtx-4090"));
        assertEquals(372, rtx.box(Category.GPU).w());
        assertEquals(60, rtx.box(Category.GPU).h());
        assertEquals(3, rtx.gpuFans());
    }

    @Test
    void psuWidthFollowsTheWattage() {
        assertEquals(150, CaseLayout.of(Builds.with("psu-750")).box(Category.PSU).w());
        assertEquals(190, CaseLayout.of(Builds.with("psu-1000")).box(Category.PSU).w());
    }

    @Test
    void frontFansMakeRoomForALongCardInTheSmallCase() {
        Box normal = CaseLayout.of(Builds.with("case-h5")).intake();
        assertEquals(370, normal.x(), EPS);
        assertEquals(480, normal.x() + normal.w(), EPS);
        Box squeezed = CaseLayout.of(Builds.with("case-h5", "gpu-rtx-4090")).intake();
        assertEquals(415, squeezed.x(), EPS);
        assertEquals(480, squeezed.x() + squeezed.w(), EPS);
    }

    @Test
    void everyBuildFitsItsCase() {
        List<Build> builds = Builds.all();
        assertEquals(18 * 16, builds.size());
        for (Build build : builds) {
            CaseLayout layout = CaseLayout.of(build);
            for (Category category : Category.values()) {
                assertInside(layout, layout.box(category), category + " in " + build);
            }
            for (Category onBoard : List.of(Category.CPU, Category.COOLER, Category.MEMORY, Category.STORAGE, Category.GPU)) {
                for (Category other : List.of(Category.CPU, Category.COOLER, Category.MEMORY, Category.STORAGE, Category.GPU)) {
                    assertFalse(onBoard != other && overlap(layout.box(onBoard), layout.box(other)),
                            onBoard + " over " + other + " in " + build);
                }
            }
            assertInside(layout, layout.intake(), "intake in " + build);
            Box gpu = layout.box(Category.GPU);
            assertFalse(overlap(gpu, layout.box(Category.PSU)), "GPU over PSU in " + build);
            assertFalse(overlap(gpu, layout.intake()), "GPU over front fans in " + build);
        }
    }

    private static void assertInside(CaseLayout layout, Box box, String what) {
        assertTrue(box.w() > 0 && box.h() > 0, what);
        assertTrue(box.x() >= 0 && box.y() >= 0
                && box.x() + box.w() <= layout.width() && box.y() + box.h() <= layout.height(), what);
    }
}
