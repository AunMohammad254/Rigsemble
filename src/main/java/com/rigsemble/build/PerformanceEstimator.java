package com.rigsemble.build;

import com.rigsemble.catalog.Category;

import java.util.OptionalInt;

/** Estimated scores, frame rate, grade and name for a build. All arithmetic is on integers. */
public final class PerformanceEstimator {

    /** The 0-100 score for the purpose, or empty until the processor, graphics card and memory are chosen. */
    public OptionalInt score(Build build, PurposeProfile purpose) {
        return PurposeProfile.canScore(build) ? OptionalInt.of(purpose.score(build)) : OptionalInt.empty();
    }

    /** A rough guess at 1440p ultra frames per second, or empty until the processor and graphics card are chosen. */
    public OptionalInt fps(Build build) {
        return build.has(Category.GPU) && build.has(Category.CPU)
            ? OptionalInt.of(roundHundredths(155 * build.gpu().score() + 25 * build.cpu().score()))
            : OptionalInt.empty();
    }

    public String grade(int score) {
        if (score >= 90) {
            return "Elite";
        }
        if (score >= 75) {
            return "Excellent";
        }
        if (score >= 60) {
            return "Strong";
        }
        return "Capable";
    }

    /** A name such as "Vanguard Pro": purpose prefix, then Ultra / Pro / Core by GPU and CPU score. */
    public String buildName(Build build, PurposeProfile purpose) {
        if (!build.has(Category.GPU) || !build.has(Category.CPU)) {
            return "Your " + purpose.label() + " PC";
        }
        String suffix = build.gpu().score() >= 100 ? "Ultra" : build.cpu().score() >= 90 ? "Pro" : "Core";
        return purpose.namePrefix() + " " + suffix;
    }

    private static int roundHundredths(int hundredths) {
        return (hundredths + 50) / 100;
    }
}
