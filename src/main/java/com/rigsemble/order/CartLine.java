package com.rigsemble.order;

import com.rigsemble.build.Build;

import java.util.Objects;
import java.util.UUID;

/** One build in the cart with its quantity. */
public record CartLine(UUID id, String name, Build build, int quantity) {

    public CartLine {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(build, "build");
    }

    public long unitPricePkr() {
        return build.totalPkr();
    }

    public long totalPkr() {
        return unitPricePkr() * quantity;
    }
}
