package com.rigsemble.ui;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.io.BufferedReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(60)
class InstanceLockTest {

    @TempDir
    Path dir;

    /** Runs in a second Java process: takes the lock, says so, and holds it until the process is ended. */
    static final class Holder {
        public static void main(String[] args) throws Exception {
            InstanceLock lock = InstanceLock.tryAcquire(Path.of(args[0])).orElseThrow();
            System.out.println("locked");
            System.in.read();
            lock.close();
        }
    }

    @Test
    void onlyOneHolderPerFolder() throws Exception {
        Path folder = dir.resolve("new folder");
        InstanceLock first = InstanceLock.tryAcquire(folder).orElseThrow();
        assertTrue(InstanceLock.tryAcquire(folder).isEmpty());
        InstanceLock.tryAcquire(dir.resolve("other")).orElseThrow().close();
        first.close();
        first.close();
        InstanceLock.tryAcquire(folder).orElseThrow().close();
    }

    @Test
    void anotherProcessIsRefusedAndACrashFreesTheLock() throws Exception {
        Process other = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-cp", System.getProperty("java.class.path"), Holder.class.getName(), dir.toString())
                .redirectError(ProcessBuilder.Redirect.INHERIT).start();
        try (BufferedReader out = other.inputReader()) {
            assertEquals("locked", out.readLine());
            assertTrue(InstanceLock.tryAcquire(dir).isEmpty());
        } finally {
            other.destroyForcibly().waitFor();
        }
        assertTrue(Files.exists(dir.resolve("rigsemble.lock")), "the leftover file is not a lock");
        InstanceLock.tryAcquire(dir).orElseThrow().close();
    }

    @Test
    void closeKeepsTheLockUntilRunningWorkEnds() throws Exception {
        InstanceLock lock = InstanceLock.tryAcquire(dir).orElseThrow();
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch mayFinish = new CountDownLatch(1);
        FutureTask<String> work = new FutureTask<>(() -> lock.run(() -> {
            started.countDown();
            mayFinish.await();
            return "done";
        }));
        Thread.ofPlatform().daemon().start(work);
        started.await();
        lock.close();
        assertTrue(InstanceLock.tryAcquire(dir).isEmpty(), "still in use by the running work");
        assertThrows(IllegalStateException.class, () -> lock.run(() -> "late"));
        mayFinish.countDown();
        assertEquals("done", work.get());
        InstanceLock.tryAcquire(dir).orElseThrow().close();
    }
}
