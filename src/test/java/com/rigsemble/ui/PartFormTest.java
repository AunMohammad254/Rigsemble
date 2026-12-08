package com.rigsemble.ui;

import com.rigsemble.catalog.AirCooler;
import com.rigsemble.catalog.Case;
import com.rigsemble.catalog.Cpu;
import com.rigsemble.catalog.Gpu;
import com.rigsemble.catalog.LiquidCooler;
import com.rigsemble.catalog.Memory;
import com.rigsemble.catalog.MemoryType;
import com.rigsemble.catalog.Motherboard;
import com.rigsemble.catalog.Part;
import com.rigsemble.catalog.PowerSupply;
import com.rigsemble.catalog.Socket;
import com.rigsemble.catalog.Storage;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The form for adding a part, for every kind of part. */
class PartFormTest {

    /** A real value for every field and choice, by id. Each form uses only its own. */
    static final Map<String, String> FIELDS = Map.ofEntries(Map.entry("NAME", "New part"), Map.entry("PRICE", "12000"),
            Map.entry("STOCK", "4"), Map.entry("WATTS", "200"), Map.entry("SCORE", "80"), Map.entry("LENGTH", "300"),
            Map.entry("COOLING", "220"), Map.entry("HEIGHT", "150"), Map.entry("RADIATOR", "240"), Map.entry("CAPACITY", "48"),
            Map.entry("SUPPLY", "850"), Map.entry("DESCRIPTION", "NVMe Gen5"), Map.entry("MAX_CARD", "400"),
            Map.entry("MAX_COOLER", "165"), Map.entry("MAX_RADIATOR", "360"));
    static final Set<String> CHOICES = Set.of("SOCKET-AM5", "SOCKETS-AM5", "MEMORY_TYPE-DDR5", "FANS-3", "SIDE-GLASS");

    private static PartForm show(PartKind kind) {
        PartForm form = kind.newForm();
        StackPane root = new StackPane(form);
        Scene scene = new Scene(root, 640, 800);
        Theme.apply(scene);
        PurchaseScreen.addStylesheet(root);
        root.applyCss();
        root.layout();
        return form;
    }

    static void fill(PartForm form) {
        FIELDS.forEach((id, value) -> {
            if (form.lookup("#field-" + id) instanceof TextField field) {
                field.setText(value);
            }
        });
        CHOICES.forEach(id -> {
            if (form.lookup("#choice-" + id) instanceof ToggleButton choice && !choice.isSelected()) {
                choice.fire();
            }
        });
    }

    private static Part part(PartKind kind) {
        PartForm form = show(kind);
        fill(form);
        assertTrue(form.check(), kind.name());
        assertEquals(4, form.stock());
        return form.createPart("own-1");
    }

    private static void type(PartForm form, String id, String text) {
        ((TextField) form.lookup("#field-" + id)).setText(text);
    }

    private static String error(PartForm form, String id) {
        Label error = (Label) form.lookup("#error-" + id);
        return error.isVisible() ? error.getText() : "";
    }

    @Test
    void everyKindMakesItsOwnPart() throws Exception {
        FxTest.onFx(() -> {
            assertEquals(Map.of("socket", "AM5", "tdp_w", 200, "score", 80), ((Cpu) part(PartKind.CPU)).details());
            AirCooler air = (AirCooler) part(PartKind.AIR_COOLER);
            assertEquals(Set.of(Socket.AM5), air.sockets());
            assertEquals(150, air.heightMm());
            assertEquals(240, ((LiquidCooler) part(PartKind.LIQUID_COOLER)).radiatorMm());
            assertEquals(MemoryType.DDR5, ((Motherboard) part(PartKind.MOTHERBOARD)).memoryType());
            assertEquals(48, ((Memory) part(PartKind.MEMORY)).capacityGb());
            assertEquals("NVMe Gen5", ((Storage) part(PartKind.STORAGE)).spec());
            assertEquals(850, ((PowerSupply) part(PartKind.POWER_SUPPLY)).watts());
            Case pcCase = (Case) part(PartKind.CASE);
            assertTrue(pcCase.glass());
            assertEquals(400, pcCase.maxGpuMm());
            return null;
        });
    }

    @Test
    void aGraphicsCardIsDrawnFromItsLength() throws Exception {
        FxTest.onFx(() -> {
            for (Map.Entry<String, Integer> drawn : Map.of("120", 240, "250", 305, "300", 366, "400", 380).entrySet()) {
                PartForm form = show(PartKind.GPU);
                fill(form);
                type(form, "LENGTH", drawn.getKey());
                assertTrue(form.check());
                Gpu gpu = (Gpu) form.createPart("own-1");
                assertEquals(drawn.getValue(), gpu.lengthPx(), drawn.getKey());
                assertEquals(3, gpu.fans());
            }
            return null;
        });
    }

    @ParameterizedTest
    @EnumSource(PartKind.class)
    void anEmptyFormExplainsEveryField(PartKind kind) throws Exception {
        FxTest.onFx(() -> {
            PartForm form = show(kind);
            assertFalse(form.check());
            long fields = form.lookupAll(".form-input").size();
            long errors = form.lookupAll(".form-error").stream().filter(error -> error.isVisible()).count();
            assertEquals(fields, errors);
            assertSame(form.lookup("#field-NAME"), form.getScene().getFocusOwner(), "the first mistake gets the focus");
            return null;
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"235,000", "0", "-5", "2.5", "", "abc", "99999999999999999999", "١٢٣"})
    void refusesWrongPrices(String price) throws Exception {
        FxTest.onFx(() -> {
            PartForm form = show(PartKind.STORAGE);
            fill(form);
            type(form, "PRICE", price);
            assertFalse(form.check());
            assertEquals("Enter a whole number above 0, with digits only", error(form, "PRICE"));
            type(form, "PRICE", " 235000 ");
            assertTrue(form.check());
            assertEquals("", error(form, "PRICE"));
            assertEquals(235_000, form.createPart("own-1").pricePkr());
            return null;
        });
    }

    @Test
    void stockMayBeZeroButNotLess() throws Exception {
        FxTest.onFx(() -> {
            PartForm form = show(PartKind.STORAGE);
            fill(form);
            type(form, "STOCK", "0");
            assertTrue(form.check());
            assertEquals(0, form.stock());
            type(form, "STOCK", "-1");
            assertFalse(form.check());
            assertEquals("Enter a whole number, 0 or more", error(form, "STOCK"));
            return null;
        });
    }

    @Test
    void measurementsMustMakeSense() throws Exception {
        FxTest.onFx(() -> {
            PartForm form = show(PartKind.GPU);
            fill(form);
            type(form, "LENGTH", "5");
            type(form, "SCORE", "101");
            assertFalse(form.check());
            assertEquals("Enter a whole number from 100 to 500", error(form, "LENGTH"));
            assertEquals("Enter a whole number from 1 to 100", error(form, "SCORE"));
            return null;
        });
    }

    @Test
    void aLongNameIsShortenedInThePicture() throws Exception {
        FxTest.onFx(() -> {
            PartForm form = show(PartKind.CPU);
            fill(form);
            type(form, "NAME", "A Processor With A Remarkably Long Name");
            assertTrue(form.check());
            Part part = form.createPart("own-1");
            assertEquals("A Processor With A Remarkably Long Name", part.name());
            assertTrue(part.shortName().length() <= 20, part.shortName());
            type(form, "NAME", "x".repeat(41));
            assertFalse(form.check());
            assertEquals("Shorten it to 40 characters or fewer", error(form, "NAME"));
            return null;
        });
    }
}
