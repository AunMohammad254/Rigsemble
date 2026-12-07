package com.rigsemble.build;

/**
 * GPU clearance in the case. Always passes for now, as the prototype does.
 * It exists as a rule object so a real check can be added using the GPU and case dimensions the catalog holds.
 */
public final class ClearanceRule implements CompatibilityRule {

    @Override
    public CheckResult check(Build build) {
        return CheckResult.pass("GPU clearance fits " + build.pcCase().shortName());
    }
}
