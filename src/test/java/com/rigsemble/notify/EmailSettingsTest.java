package com.rigsemble.notify;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EmailSettingsTest {

    @TempDir
    Path dir;

    private Path write(String text) throws IOException {
        Path p = dir.resolve("email.properties");
        Files.writeString(p, text, StandardCharsets.UTF_8);
        return p;
    }

    private static final String GOOD = "host=smtp.example.com\nport=587\nusername=me@example.com\n"
            + "password=hunter2-secret\nfrom=Rigsemble <me@example.com>\nsecurity=starttls\n";

    @Test
    void missingFileIsEmpty() throws IOException {
        assertTrue(EmailSettings.load(dir.resolve("nope.properties")).isEmpty());
    }

    @Test
    void loadsAGoodFile() throws IOException {
        EmailSettings s = EmailSettings.load(write(GOOD)).orElseThrow();
        assertEquals("smtp.example.com", s.host());
        assertEquals(587, s.port());
        assertEquals(EmailSettings.Security.STARTTLS, s.security());
        assertEquals("me@example.com", s.username());
    }

    @Test
    void toStringHidesPassword() throws IOException {
        EmailSettings s = EmailSettings.load(write(GOOD)).orElseThrow();
        assertFalse(s.toString().contains("hunter2"));
    }

    @Test
    void incompleteFileNamesTheSettingButNotItsValue() throws IOException {
        Path p = write(GOOD.replace("host=smtp.example.com\n", ""));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> EmailSettings.load(p));
        assertTrue(e.getMessage().contains("host"));
        Path q = write(GOOD.replace("port=587", "port=banana-value"));
        e = assertThrows(IllegalArgumentException.class, () -> EmailSettings.load(q));
        assertTrue(e.getMessage().contains("port"));
        assertFalse(e.getMessage().contains("banana-value"));
        Path r = write(GOOD.replace("starttls", "plain-secret-word"));
        e = assertThrows(IllegalArgumentException.class, () -> EmailSettings.load(r));
        assertTrue(e.getMessage().contains("security"));
        assertFalse(e.getMessage().contains("plain-secret-word"));
    }

    @Test
    void noneOnlyForLocalhost() throws IOException {
        Path remote = write(GOOD.replace("starttls", "none"));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> EmailSettings.load(remote));
        assertTrue(e.getMessage().contains("security"));
        for (String host : new String[]{"localhost", "127.0.0.1", "::1"}) {
            Path local = write("host=" + host + "\nport=2525\nfrom=a@example.com\nsecurity=none\n");
            assertTrue(EmailSettings.load(local).isPresent(), host);
        }
    }

    @Test
    void blankCredentialsOnlyForLocalhost() throws IOException {
        Path p = write(GOOD.replace("username=me@example.com", "username=").replace("password=hunter2-secret", "password="));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> EmailSettings.load(p));
        assertTrue(e.getMessage().contains("username"));
        Path half = write("host=localhost\nport=2525\nusername=me\nfrom=a@example.com\nsecurity=starttls\n");
        e = assertThrows(IllegalArgumentException.class, () -> EmailSettings.load(half));
        assertTrue(e.getMessage().contains("password"));
    }

    @Test
    void badFromIsRejected() throws IOException {
        Path p = write(GOOD.replace("from=Rigsemble <me@example.com>", "from=not-an-address"));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> EmailSettings.load(p));
        assertTrue(e.getMessage().contains("from"));
        Optional<EmailSettings> ok = EmailSettings.load(write(GOOD));
        assertTrue(ok.isPresent());
    }
}
