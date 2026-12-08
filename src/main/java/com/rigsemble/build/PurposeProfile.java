package com.rigsemble.build;

import com.rigsemble.catalog.Category;

import java.util.List;

/**
 * What a PC is mainly for. Every purpose can score a build, and each subclass decides which parts matter most to it.
 * The rest of the app calls {@link #score} without knowing which purpose it has.
 */
public abstract class PurposeProfile {

    public static final PurposeProfile GAMING = new GamingProfile();
    public static final PurposeProfile PROGRAMMING = new ProgrammingProfile();
    public static final PurposeProfile EDITING = new EditingProfile();
    public static final PurposeProfile AI_ML = new AiProfile();

    private static final List<PurposeProfile> ALL = List.of(GAMING, PROGRAMMING, EDITING, AI_ML);

    private final String label;
    private final String namePrefix;

    PurposeProfile(String label, String namePrefix) {
        this.label = label;
        this.namePrefix = namePrefix;
    }

    /** Every purpose, in the order customers see them. */
    public static List<PurposeProfile> all() {
        return ALL;
    }

    public String label() {
        return label;
    }

    /** The first word of the names given to builds for this purpose. */
    public String namePrefix() {
        return namePrefix;
    }

    /** Whether the parts that decide the score are chosen. */
    static boolean canScore(Build build) {
        return build.has(Category.GPU) && build.has(Category.CPU) && build.has(Category.MEMORY);
    }

    /** How well the build suits this purpose, from 0 to 100, rounded to the nearest whole number. */
    public final int score(Build build) {
        int hundredths = hundredths(build.gpu().score(), build.cpu().score(), build.memory().score());
        return (hundredths + 50) / 100;
    }

    /** The score in hundredths of a point, from the scores of the three parts. The weights add up to 100. */
    protected abstract int hundredths(int gpu, int cpu, int memory);

    @Override
    public String toString() {
        return label;
    }
}
