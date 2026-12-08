package com.rigsemble.build;

import com.rigsemble.catalog.Category;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * One check that parts work together. This class handles what all checks share: waiting until the needed parts are
 * chosen. Each subclass only says which parts it needs and how to test them.
 */
public abstract class CompatibilityRule {

    public final CheckResult check(Build build) {
        String missing = build.missing().stream().filter(needs()::contains).map(Category::inSentence)
                .collect(Collectors.joining(" and "));
        return missing.isEmpty() ? test(build) : CheckResult.waiting("Choose " + missing + " to check this");
    }

    /** The parts this check looks at. */
    protected abstract Set<Category> needs();

    /** Tests a build that has all the needed parts. */
    protected abstract CheckResult test(Build build);
}
