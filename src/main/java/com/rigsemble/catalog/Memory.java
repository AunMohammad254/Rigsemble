package com.rigsemble.catalog;

import java.util.Map;

/** A memory kit. */
public final class Memory extends Part {

    private final MemoryType memoryType;
    private final int capacityGb;
    private final int score;

    public Memory(String id, String name, String shortName, String spec, long pricePkr, MemoryType memoryType,
                  int capacityGb, int score) {
        super(id, name, shortName, spec, pricePkr);
        this.memoryType = memoryType;
        this.capacityGb = capacityGb;
        this.score = score;
    }

    public MemoryType memoryType() {
        return memoryType;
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

    @Override
    public Memory withPrice(long pricePkr) {
        return new Memory(id(), name(), shortName(), spec(), pricePkr, memoryType, capacityGb, score);
    }

    @Override
    public Map<String, Object> details() {
        return Map.of("memory_type", memoryType.name(), "capacity_gb", capacityGb, "score", score);
    }
}
