package com.rigsemble.build;

import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.Memory;
import com.rigsemble.catalog.Socket;

import java.util.ArrayList;
import java.util.List;

/** Upgrade advice about the chosen parts: memory, socket and power. */
public final class Advisor {

    private static final int PLENTY_OF_MEMORY_GB = 64;
    private static final int BIG_GRAPHICS_CARD_W = 450;

    public List<Advice> advise(Build build) {
        List<Advice> advice = new ArrayList<>();
        if (build.has(Category.MEMORY)) {
            advice.add(memory(build.memory()));
        }
        if (build.has(Category.CPU)) {
            advice.add(socket(build.cpu().socket()));
        }
        if (build.has(Category.CPU) && build.has(Category.PSU)) {
            advice.add(power(build.psu().watts(), build.cpu().tdpW()));
        }
        return List.copyOf(advice);
    }

    private static Advice memory(Memory memory) {
        String size = memory.capacityGb() + "GB " + memory.memoryType();
        return memory.capacityGb() >= PLENTY_OF_MEMORY_GB
            ? new Advice("Plenty of memory", size + " is enough for heavy multitasking and video editing.")
            : new Advice("Memory headroom", size + " now. A matching kit can be added later if slots are free.");
    }

    private static Advice socket(Socket socket) {
        return socket == Socket.AM5
            ? new Advice("Socket longevity",
                "AM5 is expected to see further CPU generations — a drop-in upgrade path (advisory estimate).")
            : new Advice("End-of-line socket",
                socket + " is unlikely to get new CPUs — a future CPU upgrade means a new board.");
    }

    private static Advice power(int supplyW, int cpuW) {
        int forGraphics = Math.max(0, (Compatibility.maxDrawW(supplyW) - Build.BASE_DRAW_W - cpuW) / 10 * 10);
        String text = supplyW + "W can run a graphics card of up to about " + forGraphics + "W with this processor.";
        return new Advice(forGraphics >= BIG_GRAPHICS_CARD_W ? "Power ready" : "Watch the PSU", text);
    }
}
