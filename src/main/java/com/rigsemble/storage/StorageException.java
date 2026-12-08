package com.rigsemble.storage;

import java.nio.file.Path;

/** A database problem. The message names the file and the action, never customer details. */
public final class StorageException extends RuntimeException {

    public StorageException(String message) {
        super(message);
    }

    public StorageException(String action, Path file, Throwable cause) {
        super("Could not " + action + " in the Rigsemble database at " + file, cause);
    }
}
