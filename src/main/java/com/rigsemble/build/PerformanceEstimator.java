package com.rigsemble.build;

/** Estimated scores, frame rate, grade and name for a build. All arithmetic is on integers. */
public final class PerformanceEstimator {

    private static final String[] PREFIXES = {"Vanguard", "Forge", "Prism", "Synapse"};

    /** The 0-100 score for the purpose, rounded to the nearest whole number (halves round up). */
    public int score(Build build, Purpose purpose) {
        int g = build.gpu().score();
        int c = build.cpu().score();
        int r = build.memory().score();
        // Weights in hundredths, so the sum is in hundredths of a point.
        int hundredths = switch (purpose) {
            case GAMING -> 72 * g + 28 * c;
            case PROGRAMMING -> 60 * c + 40 * r;
            case EDITING -> 40 * g + 40 * c + 20 * r;
            case AI_ML -> 78 * g + 22 * r;
        };
        return roundHundredths(hundredths);
    }

    /** Estimated 1440p ultra frames per second: 1.55 x GPU + 0.25 x CPU, rounded. */
    public int fps(Build build) {
        return roundHundredths(155 * build.gpu().score() + 25 * build.cpu().score());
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
    public String buildName(Build build, Purpose purpose) {
        String suffix = build.gpu().score() >= 100 ? "Ultra" : build.cpu().score() >= 90 ? "Pro" : "Core";
        return PREFIXES[purpose.ordinal()] + " " + suffix;
    }

    private static int roundHundredths(int hundredths) {
        return (hundredths + 50) / 100;
    }
}
