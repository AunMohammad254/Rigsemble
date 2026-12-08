package com.rigsemble.order;

import com.rigsemble.catalog.Part;

import java.util.List;
import java.util.Objects;

/** A saved copy of a cart line: names and prices as they were when ordered. */
public record OrderLine(String name, List<String> partNames, List<String> partIds, long unitPricePkr,
                        int quantity) {

    public OrderLine {
        Objects.requireNonNull(name, "name");
        partNames = List.copyOf(partNames);
        partIds = List.copyOf(partIds);
    }

    /** A line that doesn't know its part ids, as saved by version 1. */
    public OrderLine(String name, List<String> partNames, long unitPricePkr, int quantity) {
        this(name, partNames, List.of(), unitPricePkr, quantity);
    }

    public static OrderLine from(CartLine line) {
        List<String> names = line.build().parts().stream().map(Part::name).toList();
        List<String> ids = line.build().parts().stream().map(Part::id).toList();
        return new OrderLine(line.name(), names, ids, line.unitPricePkr(), line.quantity());
    }

    public long totalPkr() {
        return unitPricePkr * quantity;
    }
}
