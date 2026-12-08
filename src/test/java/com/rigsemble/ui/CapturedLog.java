package com.rigsemble.ui;

import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;
import java.util.stream.Stream;

/** Test helper: keeps what some classes log during each test, instead of printing it. */
final class CapturedLog extends Handler implements BeforeEachCallback, AfterEachCallback {

    private final List<Logger> loggers;
    private final List<String> lines = new CopyOnWriteArrayList<>();
    private final SimpleFormatter formatter = new SimpleFormatter();

    CapturedLog(Class<?>... sources) {
        loggers = Stream.of(sources).map(source -> Logger.getLogger(source.getName())).toList();
    }

    String text() {
        return String.join("\n", lines);
    }

    @Override
    public void beforeEach(ExtensionContext context) {
        loggers.forEach(logger -> {
            logger.setUseParentHandlers(false);
            logger.addHandler(this);
        });
    }

    @Override
    public void afterEach(ExtensionContext context) {
        loggers.forEach(logger -> {
            logger.removeHandler(this);
            logger.setUseParentHandlers(true);
        });
    }

    @Override
    public void publish(LogRecord record) {
        lines.add(formatter.formatMessage(record) + (record.getThrown() == null ? "" : " " + record.getThrown()));
    }

    @Override
    public void flush() {
    }

    @Override
    public void close() {
    }
}
