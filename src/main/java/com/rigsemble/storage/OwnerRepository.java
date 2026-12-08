package com.rigsemble.storage;

import com.rigsemble.owner.OwnerAccount;
import com.rigsemble.owner.OwnerStore;
import com.rigsemble.owner.PasswordHash;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;

/** Keeps the owner's account in the database. Only the hash of the password is stored. */
public final class OwnerRepository implements OwnerStore {

    private final Database db;

    public OwnerRepository(Database db) {
        this.db = Objects.requireNonNull(db, "db");
    }

    @Override
    public Optional<OwnerAccount> load() {
        return db.read("load the owner's account", c -> {
            try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("SELECT * FROM owner")) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                String waitStarted = rs.getString("wait_started");
                return Optional.of(new OwnerAccount(
                        new PasswordHash(rs.getBytes("salt"), rs.getBytes("hash"), PartRows.num(rs, "rounds")),
                        PartRows.num(rs, "wrong_tries"), waitStarted == null ? null : Instant.parse(waitStarted)));
            } catch (RuntimeException e) {
                throw new SQLException("Unreadable owner row", e);
            }
        });
    }

    @Override
    public void save(OwnerAccount account) {
        PasswordHash password = account.password();
        String waitStarted = account.waitStarted() == null ? null : account.waitStarted().toString();
        db.write("save the owner's account", c -> {
            PartRows.run(c, "INSERT INTO owner (id, salt, hash, rounds, wrong_tries, wait_started) VALUES (1, ?, ?, ?, ?, ?)"
                            + " ON CONFLICT (id) DO UPDATE SET salt = excluded.salt, hash = excluded.hash,"
                            + " rounds = excluded.rounds, wrong_tries = excluded.wrong_tries,"
                            + " wait_started = excluded.wait_started",
                    Arrays.asList(password.salt(), password.hash(), password.rounds(), account.wrongTries(), waitStarted));
            return null;
        });
    }
}
