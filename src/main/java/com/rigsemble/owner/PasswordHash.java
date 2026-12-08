package com.rigsemble.owner;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * What is stored instead of a password. It can tell whether a password is the right one, but the password can't be read
 * from it. The many rounds make guessing slow.
 */
public final class PasswordHash {

    private static final String ALGORITHM = "PBKDF2WithHmacSHA256";
    private static final int ROUNDS = 600_000;
    private static final int SALT_BYTES = 16;
    private static final int HASH_BYTES = 32;

    private final byte[] salt;
    private final byte[] hash;
    private final int rounds;

    /** A hash that was stored earlier. */
    public PasswordHash(byte[] salt, byte[] hash, int rounds) {
        if (salt.length == 0 || hash.length != HASH_BYTES || rounds <= 0) {
            throw new IllegalArgumentException("Not a stored password hash");
        }
        this.salt = salt.clone();
        this.hash = hash.clone();
        this.rounds = rounds;
    }

    /** Slow on purpose, so don't call it on the JavaFX thread. */
    static PasswordHash of(char[] password) {
        byte[] salt = new byte[SALT_BYTES];
        new SecureRandom().nextBytes(salt);
        return new PasswordHash(salt, derive(password, salt, ROUNDS), ROUNDS);
    }

    /** As slow as {@link #of}. Takes equally long for every wrong password. */
    boolean matches(char[] password) {
        return MessageDigest.isEqual(hash, derive(password, salt, rounds));
    }

    public byte[] salt() {
        return salt.clone();
    }

    public byte[] hash() {
        return hash.clone();
    }

    public int rounds() {
        return rounds;
    }

    private static byte[] derive(char[] password, byte[] salt, int rounds) {
        PBEKeySpec spec = new PBEKeySpec(password, salt, rounds, HASH_BYTES * 8);
        try {
            return SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("This Java can't check passwords", e);
        } finally {
            spec.clearPassword();
        }
    }
}
