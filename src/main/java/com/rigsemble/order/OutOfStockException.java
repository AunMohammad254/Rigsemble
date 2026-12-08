package com.rigsemble.order;

import com.rigsemble.catalog.Part;

import java.util.List;

/** Some parts can't be sold in the wanted amount. Nothing was saved or charged. */
public final class OutOfStockException extends RuntimeException {

    private final List<String> partNames;

    public OutOfStockException(List<Part> parts) {
        this("Not enough in stock: " + parts.stream().map(Part::id).toList(), parts.stream().map(Part::name).toList());
    }

    private OutOfStockException(String message, List<String> partNames) {
        super(message);
        this.partNames = partNames;
    }

    /** For a part that the shop doesn't have any more, not even hidden. */
    public static OutOfStockException forUnknownPart() {
        return new OutOfStockException("A part is gone from the shop", List.of("A part the shop no longer has"));
    }

    public List<String> partNames() {
        return partNames;
    }
}
