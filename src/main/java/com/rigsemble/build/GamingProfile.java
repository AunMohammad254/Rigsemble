package com.rigsemble.build;

/** Games depend mostly on the graphics card. */
final class GamingProfile extends PurposeProfile {

    GamingProfile() {
        super("Gaming", "Vanguard");
    }

    @Override
    protected int hundredths(int gpu, int cpu, int memory) {
        return 72 * gpu + 28 * cpu;
    }
}
