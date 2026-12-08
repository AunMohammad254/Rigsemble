package com.rigsemble.catalog;

import java.util.Map;

/** A motherboard. Its socket and memory type decide which processors and memory work with it. */
public final class Motherboard extends Part {

    private final Socket socket;
    private final MemoryType memoryType;

    public Motherboard(String id, String name, String shortName, String spec, long pricePkr, Socket socket,
                       MemoryType memoryType) {
        super(id, name, shortName, spec, pricePkr);
        this.socket = socket;
        this.memoryType = memoryType;
    }

    public Socket socket() {
        return socket;
    }

    public MemoryType memoryType() {
        return memoryType;
    }

    @Override
    public Category category() {
        return Category.MOTHERBOARD;
    }

    @Override
    public Motherboard withPrice(long pricePkr) {
        return new Motherboard(id(), name(), shortName(), spec(), pricePkr, socket, memoryType);
    }

    @Override
    public Map<String, Object> details() {
        return Map.of("socket", socket.name(), "memory_type", memoryType.name());
    }
}
