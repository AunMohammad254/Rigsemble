package com.rigsemble.build;

/** Estimated scores, frame rate, grade and name for a build. All arithmetic is on integers. */
public final class PerformanceEstimator {

    /** The 0-100 score for the purpose, rounded to the nearest whole number (halves round up). */
    public int score(Build build, PurposeProfile purpose) {
        return purpose.score(build);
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
    public String buildName(Build build, PurposeProfile purpose) {
        String suffix = build.gpu().score() >= 100 ? "Ultra" : build.cpu().score() >= 90 ? "Pro" : "Core";
        return purpose.namePrefix() + " " + suffix;
    }

    private static int roundHundredths(int hundredths) {
        return (hundredths + 50) / 100;
    }
}
