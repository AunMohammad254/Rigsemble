package com.rigsemble.ui;

import com.rigsemble.owner.OwnerSession;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.scene.Node;
import javafx.scene.input.InputEvent;
import javafx.util.Duration;

/** Closes the owner's screens once the owner is signed out, for example because nobody used them for ten minutes. */
final class OwnerWatch {

    private final Navigator navigator;
    private final OwnerSession session;
    private final Timeline check = new Timeline(new KeyFrame(Duration.seconds(5), e -> closeIfSignedOut()));

    private OwnerWatch(Navigator navigator, OwnerSession session) {
        this.navigator = navigator;
        this.session = session;
        check.setCycleCount(Animation.INDEFINITE);
    }

    /** @param window everything in the window, so that all its mouse and keyboard use is seen */
    static OwnerWatch install(Node window, Navigator navigator, OwnerSession session) {
        OwnerWatch watch = new OwnerWatch(navigator, session);
        navigator.setOwnerCheck(session::isSignedIn);
        window.addEventFilter(InputEvent.ANY, event -> {
            // Only the owner's own screens count as use, or a customer could keep the owner signed in.
            if (watch.isOnOwnerScreen()) {
                if (watch.closeIfSignedOut()) {
                    event.consume();
                } else {
                    session.used();
                }
            }
        });
        navigator.currentProperty().subscribe(now -> {
            if (now != null && now.ownerOnly()) {
                watch.check.play();
            } else {
                watch.check.stop();
            }
        });
        return watch;
    }

    /** Returns whether an owner's screen had to be closed. */
    boolean closeIfSignedOut() {
        if (!isOnOwnerScreen() || session.isSignedIn()) {
            return false;
        }
        navigator.show(Screen.OWNER_SIGN_IN);
        Toast.show("Signed out after 10 minutes without use");
        return true;
    }

    private boolean isOnOwnerScreen() {
        Screen now = navigator.currentProperty().get();
        return now != null && now.ownerOnly();
    }
}
