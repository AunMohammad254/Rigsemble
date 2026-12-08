package com.rigsemble.ui;

import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Labeled;
import javafx.scene.control.TextInputControl;

import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

/** Test helper: waits for background work to show its result, and reads what a screen says. */
final class FxWait {

    private static final long TIMEOUT_S = 20;

    private FxWait() {
    }

    /** Waits until the JavaFX value equals the expected one. Call it off the JavaFX thread. */
    static <T> void until(ObservableValue<T> value, T expected) throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        ChangeListener<T> listener = (o, was, now) -> {
            if (expected.equals(now)) {
                done.complete(null);
            }
        };
        FxTest.onFx(() -> {
            value.addListener(listener);
            listener.changed(value, null, value.getValue());
            return null;
        });
        try {
            done.get(TIMEOUT_S, TimeUnit.SECONDS);
        } finally {
            FxTest.onFx(() -> {
                value.removeListener(listener);
                return null;
            });
        }
    }

    /** Waits until the condition, checked on the JavaFX thread, is true. For things that can't be listened to. */
    static void untilTrue(Callable<Boolean> condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(TIMEOUT_S);
        while (!FxTest.onFx(condition)) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("Not true after " + TIMEOUT_S + " seconds");
            }
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(10));
        }
    }

    /** Every visible piece of text under the node, one per line. */
    static String text(Node node) {
        StringBuilder out = new StringBuilder();
        collect(node, out);
        return out.toString();
    }

    private static void collect(Node node, StringBuilder out) {
        if (!node.isVisible()) {
            return;
        }
        if (node instanceof TextInputControl input) {
            out.append(input.getText()).append('\n');
            return;
        }
        if (node instanceof Labeled labeled && labeled.getText() != null && !labeled.getText().isEmpty()) {
            out.append(labeled.getText()).append('\n');
        }
        if (node instanceof Parent parent) {
            parent.getChildrenUnmodifiable().forEach(child -> collect(child, out));
        }
    }
}
