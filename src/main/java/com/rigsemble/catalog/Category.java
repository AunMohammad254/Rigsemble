package com.rigsemble.catalog;

public enum Category {
    CPU("Processor"),
    GPU("Graphics"),
    MOTHERBOARD("Motherboard"),
    MEMORY("Memory"),
    STORAGE("Storage"),
    PSU("Power"),
    CASE("Case");

    private final String label;

    Category(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
