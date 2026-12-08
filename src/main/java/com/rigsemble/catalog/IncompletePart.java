package com.rigsemble.catalog;

/** A part saved without the measurements its type needs. Customers never see it until the owner fills them in. */
public record IncompletePart(String id, Category category, String name, long pricePkr, int quantity) {
}
