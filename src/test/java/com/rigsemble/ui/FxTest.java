package com.rigsemble.ui;

import javafx.application.Platform;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.logging.ConsoleHandler;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

/**
 * Test helper: starts the JavaFX toolkit once and runs code on its thread.
 * A javafx.* WARNING or SEVERE (or any javafx.css message, where a missing stylesheet is logged at INFO) logged while a task runs (for example a bad stylesheet)
 * makes {@link #onFx} fail.
 */
public final class FxTest {

    private static final String EXPECTED_STARTUP_WARNING = "Unsupported JavaFX configuration";

    // Held strongly so the logger and its handler are not garbage collected.
    private static final Logger JAVAFX_LOG = Logger.getLogger("javafx");
    private static final WarningCollector COLLECTOR = new WarningCollector();

    static {
        JAVAFX_LOG.setUseParentHandlers(false);
        JAVAFX_LOG.addHandler(COLLECTOR);
    }

    private static boolean started;

    private FxTest() {
    }

    /**
     * Runs the callable on the JavaFX thread and returns its result. Rethrows the task's own failure,
     * or throws an AssertionError if JavaFX logged a warning or error while it ran.
     */
    public static <T> T onFx(Callable<T> task) throws Exception {
        start();
        CompletableFuture<T> result = new CompletableFuture<>();
        COLLECTOR.reset();
        Platform.runLater(() -> {
            try {
                result.complete(task.call());
            } catch (Throwable t) {
                result.completeExceptionally(t);
            }
        });
        T value;
        try {
            value = result.get(30, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            COLLECTOR.drain();
            Throwable cause = e.getCause();
            if (cause instanceof Exception ex) {
                throw ex;
            }
            if (cause instanceof Error err) {
                throw err;
            }
            throw e;
        } catch (TimeoutException e) {
            COLLECTOR.drain();
            throw new IllegalStateException("JavaFX task did not finish in 30 seconds", e);
        }
        List<String> problems = COLLECTOR.drain();
        if (!problems.isEmpty()) {
            throw new AssertionError("JavaFX logged problems: " + String.join("; ", problems));
        }
        return value;
    }

    private static synchronized void start() throws InterruptedException {
        if (started) {
            return;
        }
        CountDownLatch ready = new CountDownLatch(1);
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

    /** Hides the expected startup warning, records WARNING and above, and still prints everything else. */
    private static final class WarningCollector extends Handler {

        private final Handler console = new ConsoleHandler();
        private final List<String> problems = new ArrayList<>();
        private final SimpleFormatter formatter = new SimpleFormatter();
        private boolean capturing;

        @Override
        public void publish(LogRecord record) {
            String message = record.getMessage();
            if (message != null && message.startsWith(EXPECTED_STARTUP_WARNING)) {
                return;
            }
            // JavaFX reports a missing stylesheet on the javafx.css logger at INFO, so that logger counts from INFO up.
            String logger = record.getLoggerName();
            Level threshold = logger != null && logger.startsWith("javafx.css") ? Level.INFO : Level.WARNING;
            boolean problem = record.getLevel().intValue() >= threshold.intValue();
            synchronized (problems) {
                if (problem && capturing) {
                    problems.add(record.getLevel() + ": " + formatter.formatMessage(record));
                    return;
                }
            }
            console.publish(record);
        }

        void reset() {
            synchronized (problems) {
                problems.clear();
                capturing = true;
            }
        }

        List<String> drain() {
            synchronized (problems) {
                List<String> copy = new ArrayList<>(problems);
                problems.clear();
                capturing = false;
                return copy;
            }
        }

        @Override
        public void flush() {
            console.flush();
        }

        @Override
        public void close() {
            console.close();
        }
    }
}
