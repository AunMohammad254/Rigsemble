package com.rigsemble.notify;

import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;
import java.util.Properties;

/**
 * Mail account settings read from a local {@code email.properties}. Invalid settings are reported by
 * name only, never by value, so a password can't end up in a message or log.
 */
public final class EmailSettings {

    /** {@code SSL} is implicit TLS; {@code STARTTLS} upgrades the connection and refuses to continue without it. */
    public enum Security { STARTTLS, SSL, NONE }

    private final String host;
    private final int port;
    private final String username;
    private final String password;
    private final String from;
    private final Security security;

    /** @throws IllegalArgumentException naming the bad setting, never its value */
    public EmailSettings(String host, int port, String username, String password, String from, Security security) {
        this.host = clean(host);
        this.username = clean(username);
        this.password = password == null ? "" : password;
        this.from = clean(from);
        this.security = security;
        this.port = port;
        if (this.host.isEmpty() || hasControlOrSpace(this.host)) {
            throw bad("host");
        }
        if (port < 1 || port > 65_535) {
            throw bad("port");
        }
        if (security == null) {
            throw bad("security");
        }
        boolean local = isLocalhost(this.host);
        if (security == Security.NONE && !local) {
            throw new IllegalArgumentException("Email setting 'security' can only be none for localhost");
        }
        boolean noUser = this.username.isEmpty();
        boolean noPass = this.password.isBlank();
        if (!(noUser && noPass && local)) {
            if (noUser) {
                throw bad("username");
            }
            if (noPass) {
                throw bad("password");
            }
        }
        if (hasControl(this.username)) {
            throw bad("username");
        }
        if (this.from.isEmpty() || hasControl(this.from) || !isSingleAddress(this.from)) {
            throw bad("from");
        }
    }

    /** Empty when the file doesn't exist. */
    public static Optional<EmailSettings> load(Path file) throws IOException {
        if (!Files.exists(file)) {
            return Optional.empty();
        }
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            p.load(r);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("The email settings file can't be read");
        }
        int port;
        try {
            port = Integer.parseInt(p.getProperty("port", "").strip());
        } catch (NumberFormatException e) {
            throw bad("port");
        }
        Security security = parseSecurity(p.getProperty("security", ""));
        return Optional.of(new EmailSettings(p.getProperty("host"), port, p.getProperty("username"),
                p.getProperty("password"), p.getProperty("from"), security));
    }

    public static boolean isLocalhost(String host) {
        String h = host.strip().toLowerCase(Locale.ROOT);
        return h.equals("localhost") || h.equals("127.0.0.1") || h.equals("::1") || h.equals("[::1]");
    }

    private static Security parseSecurity(String s) {
        return switch (s.strip().toLowerCase(Locale.ROOT)) {
            case "starttls" -> Security.STARTTLS;
            case "ssl" -> Security.SSL;
            case "none" -> Security.NONE;
            default -> throw bad("security");
        };
    }

    private static boolean isSingleAddress(String s) {
        try {
            return new InternetAddress(s, true) != null;
        } catch (AddressException e) {
            return false;
        }
    }

    private static IllegalArgumentException bad(String setting) {
        return new IllegalArgumentException("Email setting '" + setting + "' is missing or invalid");
    }

    private static String clean(String s) {
        return s == null ? "" : s.strip();
    }

    private static boolean hasControl(String s) {
        return s.chars().anyMatch(Character::isISOControl);
    }

    private static boolean hasControlOrSpace(String s) {
        return s.chars().anyMatch(c -> Character.isISOControl(c) || Character.isWhitespace(c));
    }

    public String host() {
        return host;
    }

    public int port() {
        return port;
    }

    public String username() {
        return username;
    }

    String password() {
        return password;
    }

    public String from() {
        return from;
    }

    public Security security() {
        return security;
    }

    @Override
    public String toString() {
        return "EmailSettings[host=" + host + ", port=" + port + ", security=" + security + ", password=hidden]";
    }
}
