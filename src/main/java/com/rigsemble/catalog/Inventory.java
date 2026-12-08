package com.rigsemble.catalog;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;

/** Everything the shop sells, with its stock. Customers see only the parts that aren't hidden. */
public final class Inventory {

    private final Map<String, StockItem> items = new LinkedHashMap<>();
    private final List<IncompletePart> incomplete;

    public Inventory(List<StockItem> items, List<IncompletePart> incomplete) {
        for (StockItem item : items) {
            this.items.put(item.part().id(), item);
        }
        this.incomplete = List.copyOf(incomplete);
    }

    /** An inventory with the same number of every part. */
    public static Inventory of(Catalog catalog, int quantity) {
        return new Inventory(catalog.all().stream().map(part -> new StockItem(part, quantity, false)).toList(), List.of());
    }

    public List<StockItem> items() {
        return List.copyOf(items.values());
    }

    public List<IncompletePart> incomplete() {
        return incomplete;
    }

    public StockItem item(String partId) {
        StockItem item = items.get(partId);
        if (item == null) {
            throw new NoSuchElementException("Unknown part id: " + partId);
        }
        return item;
    }

    /** The parts customers can see, including those that are sold out. */
    public Catalog visibleCatalog() {
        return new Catalog(items.values().stream().filter(item -> !item.hidden()).map(StockItem::part).toList());
    }

    /** Whether at least one can be bought now. */
    public boolean isAvailable(Part part) {
        StockItem item = items.get(part.id());
        return item != null && item.canSell(1);
    }

    /** The parts that can't be sold in these amounts, by part id. Empty if everything can. */
    public List<Part> shortages(Map<String, Integer> wanted) {
        return items.values().stream()
                .filter(item -> wanted.containsKey(item.part().id()) && !item.canSell(wanted.get(item.part().id())))
                .map(StockItem::part).toList();
    }

    /** Hides a part from customers. The last visible part of a type stays, or no PC could be finished. */
    public void hide(String partId) {
        StockItem item = item(partId);
        if (visibleCatalog().parts(item.part().category()).equals(List.of(item.part()))) {
            throw new IllegalStateException("This is the only "
                    + item.part().category().label().toLowerCase(Locale.ROOT) + " option customers can see");
        }
        item.setHidden(true);
    }

    public void show(String partId) {
        item(partId).setHidden(false);
    }
}
