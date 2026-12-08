package com.rigsemble.owner;

import java.util.Optional;

/** Where the owner's account is kept. The sign-in rules don't need to know that it is a database. */
public interface OwnerStore {

    /** Empty until the owner chooses a password. */
    Optional<OwnerAccount> load();

    void save(OwnerAccount account);
}
