package com.rigsemble.ui;

import javafx.application.Platform;

import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Test helper: starts the JavaFX toolkit once and runs code on its thread. */
public final class FxTest {

    private static boolean started;
    // Held strongly so the level survives GC. Hides JavaFX's "classes loaded from unnamed module" warning, expected when running from the classpath.
    private static final java.util.logging.Logger JAVAFX_LOG = java.util.logging.Logger.getLogger("javafx");

    static {
        JAVAFX_LOG.setLevel(java.util.logging.Level.OFF);
    }

    private FxTest() {
    }

    /** Runs the callable on the JavaFX thread and returns its result, rethrowing any failure. */
    public static <T> T onFx(Callable<T> task) throws Exception {
        start();
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(task.call());
            } catch (Throwable t) {
                result.completeExceptionally(t);
            }
        });
        try {
            return result.get(30, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof Exception ex) {
                throw ex;
            }
            if (cause instanceof Error err) {
                throw err;
            }
            throw e;
        } catch (TimeoutException e) {
            throw new IllegalStateException("JavaFX task did not finish in 30 seconds", e);
        }
    }

    private static synchronized void start() throws InterruptedException {
        if (started) {
            return;
        }
        java.util.concurrent.CountDownLatch ready = new java.util.concurrent.CountDownLatch(1);
        try {
            Platform.startup(ready::countDown);
        } catch (IllegalStateException alreadyRunning) {
            ready.countDown();
        }
        if (!ready.await(30, TimeUnit.SECONDS)) {
            throw new IllegalStateException("JavaFX toolkit did not start in 30 seconds");
        }
        started = true;
    }
}
