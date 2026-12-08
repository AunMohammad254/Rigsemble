package com.rigsemble.ui;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Optional;
import java.util.concurrent.Callable;

/**
 * Lets one running app use a data folder. The operating system holds the lock and frees it if the app crashes, so
 * the file itself means nothing and is left in place. Thread-safe.
 */
final class InstanceLock implements AutoCloseable {

    private static final String FILE_NAME = "rigsemble.lock";

    private final FileChannel channel;
    private int running;
    private boolean closed;

    private InstanceLock(FileChannel channel) {
        this.channel = channel;
    }

    /** Creates the folder if needed. Empty if another app has the lock. */
    static Optional<InstanceLock> tryAcquire(Path folder) throws IOException {
        Files.createDirectories(folder);
        FileChannel channel = FileChannel.open(folder.resolve(FILE_NAME),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        boolean locked = false;
        try {
            locked = channel.tryLock() != null;
        } catch (OverlappingFileLockException e) {
            // Held by this same process.
        } finally {
            if (!locked) {
                channel.close();
            }
        }
        return locked ? Optional.of(new InstanceLock(channel)) : Optional.empty();
    }

    /**
     * Runs work that uses the folder. The lock stays held until it ends, even if {@link #close()} is called meanwhile.
     *
     * @throws IllegalStateException if the lock is already closed
     */
    <T> T run(Callable<T> work) throws Exception {
        synchronized (this) {
            if (closed) {
                throw new IllegalStateException("The app is closing");
            }
            running++;
        }
        try {
            return work.call();
        } finally {
            synchronized (this) {
                running--;
                releaseIfUnused();
            }
        }
    }

    /** Refuses new work, and frees the lock as soon as no work is running. Doesn't wait. */
    @Override
    public synchronized void close() {
        closed = true;
        releaseIfUnused();
    }

    private void releaseIfUnused() {
        if (closed && running == 0) {
            try {
                channel.close();
            } catch (IOException e) {
                // The operating system frees the lock when the app exits.
            }
        }
    }
}
