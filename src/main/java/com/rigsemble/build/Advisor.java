package com.rigsemble.build;

import com.rigsemble.catalog.Socket;

import java.util.List;

/** Upgrade advice for a build: memory headroom, socket longevity and power readiness. */
public final class Advisor {

    public List<Advice> advise(Build build) {
        Advice memory = build.memory().capacityGb() == 32
            ? new Advice("Memory headroom",
                "2 free DIMM slots \u2014 drop in another 32GB later for large AI and 4K timelines.")
            : new Advice("Memory maxed for now",
                "64GB covers local LLMs up to ~13B params; board supports 192GB.");
        Advice socket = build.cpu().socket() == Socket.AM5
            ? new Advice("Socket longevity",
                "AM5 is expected to see further CPU generations \u2014 a drop-in upgrade path (advisory estimate).")
            : new Advice("End-of-line socket",
                "LGA1700 is unlikely to get new CPUs \u2014 a future CPU upgrade means a new board.");
        int watts = build.psu().watts();
        Advice power = watts >= 1000
            ? new Advice("Power ready", "1000W leaves room for a next-gen flagship GPU.")
            : new Advice("Watch the PSU", watts + "W caps future GPU upgrades around 300W cards.");
        return List.of(memory, socket, power);
    }
}
