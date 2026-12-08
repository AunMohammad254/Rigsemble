package com.rigsemble.build;

/** AI work runs mostly on the graphics card, and needs memory for its data. */
final class AiProfile extends PurposeProfile {

    AiProfile() {
        super("AI / ML", "Synapse");
    }

    @Override
    protected int hundredths(int gpu, int cpu, int memory) {
        return 78 * gpu + 22 * memory;
    }
}
