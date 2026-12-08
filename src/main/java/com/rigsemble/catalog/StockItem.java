package com.rigsemble.catalog;

import java.util.Objects;

/**
 * A part on the shop's shelf: how many there are and whether customers can see it. The quantity is private and only
 * changes through methods that check it, so it can never go below zero.
 */
public final class StockItem {

    private Part part;
    private int quantity;
    private boolean hidden;

    public StockItem(Part part, int quantity, boolean hidden) {
        this.part = Objects.requireNonNull(part, "part");
        setQuantity(quantity);
        this.hidden = hidden;
    }

    public Part part() {
        return part;
    }

    public int quantity() {
        return quantity;
    }

    public boolean hidden() {
        return hidden;
    }

    /** Whether a customer can buy this many. */
    public boolean canSell(int count) {
        return !hidden && quantity >= count;
    }

    /** Takes sold parts off the shelf. */
    public void take(int count) {
        requirePositive(count);
        if (count > quantity) {
            throw new IllegalStateException("Not enough " + part.name() + " in stock");
        }
        quantity -= count;
    }

    /** Returns parts to the shelf, for example from a cancelled order. */
    public void putBack(int count) {
        requirePositive(count);
        quantity = Math.addExact(quantity, count);
    }

    public void setQuantity(int newQuantity) {
        if (newQuantity < 0) {
            throw new IllegalArgumentException("Stock can't be below 0");
        }
        quantity = newQuantity;
    }

    public void setPrice(long pricePkr) {
        part = part.withPrice(pricePkr);
    }

    public void setHidden(boolean hidden) {
        this.hidden = hidden;
    }

    private static void requirePositive(int count) {
        if (count <= 0) {
            throw new IllegalArgumentException("The count must be above 0");
        }
    }
}
