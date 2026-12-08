package com.rigsemble.ui;

import com.rigsemble.storage.StorageException;

/** Logs failures without customer details. */
final class Failures {

    private Failures() {
    }

    /**
     * Logs what failed and the exception's class. Only a StorageException's message is included: it names the file and
     * the action. Other messages could contain customer details or settings.
     */
    static void log(System.Logger logger, String what, Throwable failure) {
        String reason = failure.getClass().getName();
        if (failure instanceof StorageException) {
            reason += ": " + failure.getMessage();
        }
        logger.log(System.Logger.Level.WARNING, what + " failed: " + reason);
    }
}
