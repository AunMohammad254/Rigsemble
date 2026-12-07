package com.rigsemble.build;

/** One compatibility check over a whole build. */
public interface CompatibilityRule {

    CheckResult check(Build build);
}
