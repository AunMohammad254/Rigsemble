package com.rigsemble.build;

/** Video editing uses the graphics card and processor equally, and memory too. */
final class EditingProfile extends PurposeProfile {

    EditingProfile() {
        super("Editing", "Prism");
    }

    @Override
    protected int hundredths(int gpu, int cpu, int memory) {
        return 40 * gpu + 40 * cpu + 20 * memory;
    }
}
