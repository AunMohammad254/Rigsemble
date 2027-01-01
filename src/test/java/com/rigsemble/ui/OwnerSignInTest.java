package com.rigsemble.ui;

import com.sun.javafx.scene.SceneHelper;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Point2D;
import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(90)
class OwnerSignInTest {

    @TempDir
    Path dir;

    private ShopWindow shop;

    @BeforeEach
    void open() throws Exception {
        shop = new ShopWindow(dir);
    }

    @AfterEach
    void close() throws Exception {
        shop.close();
    }

    private void signIn(String password) throws Exception {
        shop.waitFor("#field-OWNER_PASSWORD");
        FxWait.untilTrue(() -> !shop.button("#owner-sign-in").isDisabled());
        shop.type("#field-OWNER_PASSWORD", password);
        shop.click("#owner-sign-in");
    }

    private void assertFieldsAreEmpty() throws Exception {
        FxTest.onFx(() -> {
            assertEquals("", shop.field("#field-OWNER_PASSWORD").getText());
            if (shop.find("#field-OWNER_PASSWORD_AGAIN") != null) {
                assertEquals("", shop.field("#field-OWNER_PASSWORD_AGAIN").getText());
            }
            return null;
        });
    }

    @Test
    void theFirstTimeAsksForANewPasswordTwice() throws Exception {
        shop.click("#nav-owner-orders");
        shop.waitFor("#field-OWNER_PASSWORD_AGAIN");
        shop.type("#field-OWNER_PASSWORD", "short");
        shop.type("#field-OWNER_PASSWORD_AGAIN", "short");
        shop.click("#owner-sign-in");
        shop.waitForText("Use at least 8 characters");
        assertFieldsAreEmpty();

        shop.type("#field-OWNER_PASSWORD", "open sesame");
        shop.type("#field-OWNER_PASSWORD_AGAIN", "open sesamy");
        shop.click("#owner-sign-in");
        shop.waitForText("The two passwords are different");
        assertFieldsAreEmpty();
        assertFalse(shop.owner.hasAccount());

        shop.type("#field-OWNER_PASSWORD", "open sesame");
        shop.type("#field-OWNER_PASSWORD_AGAIN", "open sesame");
        shop.click("#owner-sign-in");
        shop.waitFor("#sign-out");
        assertTrue(shop.owner.isSignedIn());

        shop.click("#sign-out");
        assertFalse(shop.owner.isSignedIn());
        shop.click("#nav-owner-orders");
        shop.waitFor("#field-OWNER_PASSWORD");
        FxTest.onFx(() -> {
            assertNull(shop.find("#field-OWNER_PASSWORD_AGAIN"), "only the first time");
            assertNull(shop.find("#sign-out"), "no owner screen while signed out");
            return null;
        });
        signIn("open sesame");
        shop.waitFor("#sign-out");
    }

    @Test
    void fiveWrongTriesWaitEvenAfterARestart() throws Exception {
        shop.owner.create(ShopWindow.PASSWORD.toCharArray());
        shop.owner.signOut();
        shop.click("#nav-owner-orders");
        for (int i = 0; i < 4; i++) {
            signIn("wrong password");
            shop.waitForText("That password isn't right.");
            assertFieldsAreEmpty();
        }
        signIn("wrong password");
        shop.waitForText("Too many wrong tries. Try again in ");
        FxTest.onFx(() -> {
            assertTrue(shop.button("#owner-sign-in").isDisabled());
            assertTrue(shop.find("#field-OWNER_PASSWORD").isDisabled());
            return null;
        });

        shop.close();
        shop = new ShopWindow(dir);
        shop.now = shop.now.plusSeconds(20);
        shop.click("#nav-owner-orders");
        signIn(ShopWindow.PASSWORD);
        shop.waitForText("Too many wrong tries. Try again in ");
        assertFalse(shop.owner.isSignedIn());

        shop.now = shop.now.plusSeconds(10);
        shop.click("#nav-builder");
        shop.click("#nav-owner-orders");
        signIn(ShopWindow.PASSWORD);
        shop.waitFor("#sign-out");
    }

    @Test
    void tenMinutesWithoutUseCloseTheOwnersScreens() throws Exception {
        shop.signIn();
        shop.waitFor("#sign-out");
        shop.now = shop.now.plus(Duration.ofMinutes(9));
        FxTest.onFx(() -> {
            pressKey();
            return null;
        });
        shop.now = shop.now.plus(Duration.ofMinutes(9));
        FxTest.onFx(() -> {
            pressKey();
            assertTrue(shop.owner.isSignedIn());
            return null;
        });
        shop.now = shop.now.plus(Duration.ofMinutes(10));
        // Without any use, the check every few seconds closes them.
        shop.waitFor("#field-OWNER_PASSWORD");
        assertFalse(shop.owner.isSignedIn());
        shop.waitForText("Signed out after 10 minutes without use");
    }

    /** For example when the computer wakes up after a night. */
    @Test
    void aKeyPressAfterTenMinutesDoesNothingElse() throws Exception {
        shop.signIn();
        shop.waitFor("#sign-out");
        shop.now = shop.now.plus(Duration.ofMinutes(11));
        FxTest.onFx(() -> {
            Button signOut = shop.button("#sign-out");
            signOut.requestFocus();
            pressKey();
            assertNull(shop.find("#sign-out"));
            return null;
        });
        shop.waitFor("#field-OWNER_PASSWORD");
    }

    /** JavaFX says that the mouse left the button while the owner's screen is being replaced. */
    @Test
    void signingOutWithTheMouseShowsTheBuilder() throws Exception {
        shop.signIn();
        shop.waitFor("#sign-out");
        FxTest.onFx(() -> {
            Button signOut = shop.button("#sign-out");
            mouse(MouseEvent.MOUSE_MOVED, signOut);
            mouse(MouseEvent.MOUSE_PRESSED, signOut);
            mouse(MouseEvent.MOUSE_RELEASED, signOut);
            assertFalse(shop.owner.isSignedIn());
            assertNull(shop.find("#field-OWNER_PASSWORD"), "not the sign-in screen");
            assertFalse(shop.text().contains("Signed out after 10 minutes without use"));
            return null;
        });
    }

    @Test
    void movingTheMouseAfterTenMinutesShowsTheSignInScreen() throws Exception {
        shop.signIn();
        shop.waitFor("#sign-out");
        FxTest.onFx(() -> {
            Button signOut = shop.button("#sign-out");
            mouse(MouseEvent.MOUSE_MOVED, signOut);
            shop.now = shop.now.plus(Duration.ofMinutes(11));
            mouse(MouseEvent.MOUSE_MOVED, signOut);
            assertNull(shop.find("#sign-out"));
            return null;
        });
        shop.waitFor("#field-OWNER_PASSWORD");
        shop.waitForText("Signed out after 10 minutes without use");
    }

    /** Sent the way the window does it, so that JavaFX knows what the mouse is over. */
    private void mouse(EventType<MouseEvent> type, Button over) {
        Point2D at = over.localToScene(over.getWidth() / 2, over.getHeight() / 2);
        boolean moved = type == MouseEvent.MOUSE_MOVED;
        SceneHelper.processMouseEvent(shop.scene, new MouseEvent(type, at.getX(), at.getY(), at.getX(), at.getY(),
                moved ? MouseButton.NONE : MouseButton.PRIMARY, moved ? 0 : 1, false, false, false, false,
                type == MouseEvent.MOUSE_PRESSED, false, false, true, false, true, null));
    }

    @Test
    void customersDoNotKeepTheOwnerSignedIn() throws Exception {
        shop.signIn();
        shop.click("#nav-builder");
        for (int i = 0; i < 3; i++) {
            shop.now = shop.now.plus(Duration.ofMinutes(4));
            FxTest.onFx(() -> {
                pressKey();
                return null;
            });
        }
        shop.click("#nav-owner-orders");
        shop.waitFor("#field-OWNER_PASSWORD");
    }

    private void pressKey() {
        shop.find("#nav-builder").requestFocus();
        Event.fireEvent(shop.scene.getFocusOwner(),
                new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.SHIFT, true, false, false, false));
    }

    @Test
    void leavingWhileCheckingDoesNotSignIn() throws Exception {
        shop.owner.create(ShopWindow.PASSWORD.toCharArray());
        shop.owner.signOut();
        shop.click("#nav-owner-orders");
        shop.waitFor("#field-OWNER_PASSWORD");
        FxTest.onFx(() -> {
            shop.field("#field-OWNER_PASSWORD").setText(ShopWindow.PASSWORD);
            shop.button("#owner-sign-in").fire();
            shop.button("#nav-builder").fire();
            return null;
        });
        // Tries are checked one at a time, so this returns after the first one has been answered.
        Thread.sleep(50);
        shop.owner.signIn("wrong password".toCharArray());
        FxWait.untilTrue(() -> !shop.owner.isSignedIn());
        shop.click("#nav-owner-orders");
        shop.waitFor("#field-OWNER_PASSWORD");
    }

    @Test
    void thePasswordIsNowhereInTheDataFolder() throws Exception {
        shop.owner.create(ShopWindow.PASSWORD.toCharArray());
        try (var files = Files.walk(dir)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                if (file.getFileName().toString().endsWith(".lock")) {
                    continue;
                }
                String bytes = new String(Files.readAllBytes(file), StandardCharsets.ISO_8859_1);
                assertFalse(bytes.contains(ShopWindow.PASSWORD), file.toString());
            }
        }
    }
}
