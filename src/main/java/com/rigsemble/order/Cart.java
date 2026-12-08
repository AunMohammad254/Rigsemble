package com.rigsemble.order;

import com.rigsemble.build.Build;
import com.rigsemble.build.Compatibility;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.UUID;

/** Builds waiting to be bought. Builds are immutable, so a line is a safe copy. */
public final class Cart {

    public static final int MIN_QUANTITY = 1;
    public static final int MAX_QUANTITY = 10;

    private final Compatibility compatibility = new Compatibility();
    private final List<CartLine> lines = new ArrayList<>();

    /** Adds a build as a new line with quantity 1. Refuses a build with any compatibility issue. */
    public CartLine add(String name, Build build) {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(build, "build");
        if (!compatibility.isCompatible(build)) {
            throw new IllegalArgumentException("This build has compatibility issues and can't be added to the cart");
        }
        CartLine line = new CartLine(UUID.randomUUID(), name, build, 1);
        lines.add(line);
        return line;
    }

    public void setQuantity(UUID lineId, int quantity) {
        if (quantity < MIN_QUANTITY || quantity > MAX_QUANTITY) {
            throw new IllegalArgumentException("Quantity must be " + MIN_QUANTITY + " to " + MAX_QUANTITY);
        }
        for (int i = 0; i < lines.size(); i++) {
            CartLine l = lines.get(i);
            if (l.id().equals(lineId)) {
                lines.set(i, new CartLine(l.id(), l.name(), l.build(), quantity));
                return;
            }
        }
        throw new NoSuchElementException("No cart line " + lineId);
    }

    public void remove(UUID lineId) {
        lines.removeIf(l -> l.id().equals(lineId));
    }

    /** A snapshot in the order added. */
    public List<CartLine> lines() {
        return List.copyOf(lines);
    }

    public int itemCount() {
        return lines.stream().mapToInt(CartLine::quantity).sum();
    }

    /** How many of each part all the builds need together, by part id. */
    public Map<String, Integer> partCounts() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (CartLine line : lines) {
            line.build().parts().forEach(part -> counts.merge(part.id(), line.quantity(), Integer::sum));
        }
        return counts;
    }

    /** How many of each part the cart would need with one more of this build. */
    public Map<String, Integer> partCountsWith(Build build) {
        Map<String, Integer> counts = partCounts();
        build.parts().forEach(part -> counts.merge(part.id(), 1, Integer::sum));
        return counts;
    }

    public long subtotalPkr() {
        return lines.stream().mapToLong(CartLine::totalPkr).sum();
    }

    public void clear() {
        lines.clear();
    }
}
