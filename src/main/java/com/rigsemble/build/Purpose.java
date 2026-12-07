package com.rigsemble.build;

/** What a build is mainly for. */
public enum Purpose {
    GAMING("Gaming"),
    PROGRAMMING("Programming"),
    EDITING("Editing"),
    AI_ML("AI / ML");

    private final String label;

    Purpose(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
