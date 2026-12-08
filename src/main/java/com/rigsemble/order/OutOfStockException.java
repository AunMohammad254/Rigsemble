package com.rigsemble.order;

import com.rigsemble.catalog.Part;

import java.util.List;

/** Some parts can't be sold in the wanted amount. Nothing was saved or charged. */
public final class OutOfStockException extends RuntimeException {

    private final List<String> partNames;

    public OutOfStockException(List<Part> parts) {
        super("Not enough in stock: " + parts.stream().map(Part::id).toList());
        this.partNames = parts.stream().map(Part::name).toList();
    }

    public List<String> partNames() {
        return partNames;
    }
}
