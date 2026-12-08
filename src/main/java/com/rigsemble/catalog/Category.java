package com.rigsemble.catalog;

/** The kinds of part a PC needs, in the order customers choose them. */
public enum Category {
    CPU("Processor", "a processor"),
    COOLER("Cooler", "a cooler"),
    GPU("Graphics", "a graphics card"),
    MOTHERBOARD("Motherboard", "a motherboard"),
    MEMORY("Memory", "memory"),
    STORAGE("Storage", "a storage drive"),
    PSU("Power", "a power supply"),
    CASE("Case", "a case");

    private final String label;
    private final String inSentence;

    Category(String label, String inSentence) {
        this.label = label;
        this.inSentence = inSentence;
    }

    public String label() {
        return label;
    }

    /** For use in a sentence, such as "Choose a processor". */
    public String inSentence() {
        return inSentence;
    }
}
