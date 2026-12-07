package com.rigsemble.order;

import com.rigsemble.catalog.Part;

import java.util.List;
import java.util.Objects;

/** A saved copy of a cart line: names and prices as they were when ordered. */
public record OrderLine(String name, List<String> partNames, long unitPricePkr, int quantity) {

    public OrderLine {
        Objects.requireNonNull(name, "name");
        partNames = List.copyOf(partNames);
    }

    public static OrderLine from(CartLine line) {
        List<String> names = line.build().parts().stream().map(Part::name).toList();
        return new OrderLine(line.name(), names, line.unitPricePkr(), line.quantity());
    }

    public long totalPkr() {
        return unitPricePkr * quantity;
    }
}
