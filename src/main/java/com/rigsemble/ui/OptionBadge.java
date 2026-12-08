package com.rigsemble.ui;

import com.rigsemble.build.Build;
import com.rigsemble.build.CheckResult;
import com.rigsemble.build.Compatibility;
import com.rigsemble.catalog.Case;
import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.Cooler;
import com.rigsemble.catalog.Cpu;
import com.rigsemble.catalog.Gpu;
import com.rigsemble.catalog.Memory;
import com.rigsemble.catalog.Motherboard;
import com.rigsemble.catalog.Part;
import com.rigsemble.catalog.PowerSupply;

import java.util.List;
import java.util.stream.Collectors;

/**
 * What an option's badge says about choosing it. {@code problem} describes the conflicts the option would be part of,
 * or is empty. {@code needsIcon} is true when the text alone doesn't show that there is a problem.
 */
record OptionBadge(String text, String problem, boolean needsIcon) {

    static final OptionBadge SOLD_OUT = new OptionBadge("Out of stock", "", false);

    static OptionBadge of(Build build, Part option, Compatibility compatibility) {
        // Without any part of this kind, the checks that depend on it wait. What is left has nothing to do with the option.
        List<CheckResult> unrelated = compatibility.issues(build.without(option.category()));
        List<CheckResult> issues = compatibility.issues(build.with(option)).stream()
                .filter(issue -> !unrelated.contains(issue))
                .toList();
        String problem = issues.stream().map(CheckResult::message).collect(Collectors.joining(". "));
        boolean fine = issues.isEmpty();
        return switch (option) {
            case Cpu cpu -> socket(cpu.socket().name(), issues, problem);
            case Motherboard board -> socket(board.socket().name(), issues, problem);
            case Gpu gpu -> new OptionBadge(gpu.tdpW() + "W", problem, !fine);
            case PowerSupply psu -> new OptionBadge(fine ? "Compatible" : "Too weak", problem, false);
            case Memory memory -> new OptionBadge(fine ? "Compatible" : "Needs " + memory.memoryType(), problem, false);
            case Case pcCase -> new OptionBadge(fine ? "Compatible" : "Too small", problem, false);
            case Cooler cooler -> new OptionBadge(fine ? "Compatible" : coolerProblem(build, cooler), problem, false);
            default -> new OptionBadge(fine ? "Compatible" : "Conflict", problem, false);
        };
    }

    boolean hasProblem() {
        return !problem.isEmpty();
    }

    private static OptionBadge socket(String socket, List<CheckResult> issues, String problem) {
        boolean clash = issues.stream().anyMatch(issue ->
                issue.parts().contains(Category.CPU) && issue.parts().contains(Category.MOTHERBOARD));
        return clash
                ? new OptionBadge("Socket clash", problem, false)
                : new OptionBadge("Fits " + socket, problem, !issues.isEmpty());
    }

    private static String coolerProblem(Build build, Cooler cooler) {
        if (build.has(Category.CPU) && !cooler.sockets().contains(build.cpu().socket())) {
            return "Wrong socket";
        }
        return build.has(Category.CPU) && cooler.coolingW() < build.cpu().tdpW() ? "Too weak" : "Too big";
    }
}
