package com.rigsemble.catalog;

public final class Memory extends Part {

    private final int capacityGb;
    private final int score;

    public Memory(String id, String name, String shortName, String spec, long pricePkr, int capacityGb, int score) {
        super(id, name, shortName, spec, pricePkr);
        this.capacityGb = capacityGb;
        this.score = score;
    }

    public int capacityGb() {
        return capacityGb;
    }

    public int score() {
        return score;
    }

    @Override
    public Category category() {
        return Category.MEMORY;
    }
}
