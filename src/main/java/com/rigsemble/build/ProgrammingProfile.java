package com.rigsemble.build;

/** Programming needs a fast processor and enough memory. The graphics card doesn't matter. */
final class ProgrammingProfile extends PurposeProfile {

    ProgrammingProfile() {
        super("Programming", "Forge");
    }

    @Override
    protected int hundredths(int gpu, int cpu, int memory) {
        return 60 * cpu + 40 * memory;
    }
}
