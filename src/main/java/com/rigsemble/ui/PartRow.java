package com.rigsemble.ui;

import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.IncompletePart;
import com.rigsemble.catalog.Inventory;
import com.rigsemble.catalog.StockItem;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** A part in the owner's list. Exactly one of {@code item} and {@code incomplete} is there. */
record PartRow(String id, Category category, String name, long pricePkr, String state, boolean needsAttention,
               Optional<StockItem> item, Optional<IncompletePart> incomplete) {

    static List<PartRow> of(Inventory inventory) {
        List<PartRow> rows = new ArrayList<>();
        // First, because customers can't buy them until the owner does something.
        inventory.incomplete().forEach(part -> rows.add(new PartRow(part.id(), part.category(), part.name(), part.pricePkr(),
                "Needs measurements", true, Optional.empty(), Optional.of(part))));
        inventory.items().forEach(item -> rows.add(new PartRow(item.part().id(), item.part().category(), item.part().name(),
                item.part().pricePkr(), state(item), item.quantity() == 0, Optional.of(item), Optional.empty())));
        rows.sort(Comparator.comparing((PartRow row) -> row.incomplete.isEmpty()).thenComparing(PartRow::category));
        return rows;
    }

    private static String state(StockItem item) {
        String stock = item.quantity() == 0 ? "Out of stock" : item.quantity() + " in stock";
        return item.hidden() ? "Hidden · " + stock : stock;
    }
}
