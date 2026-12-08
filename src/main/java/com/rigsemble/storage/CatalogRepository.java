package com.rigsemble.storage;

import com.rigsemble.catalog.Catalog;

import java.util.Objects;

/** Loads the parts that customers can see. */
public final class CatalogRepository {

    private final InventoryRepository inventory;

    public CatalogRepository(Database db) {
        this.inventory = new InventoryRepository(Objects.requireNonNull(db, "db"));
    }

    public Catalog load() {
        return inventory.load().visibleCatalog();
    }
}
