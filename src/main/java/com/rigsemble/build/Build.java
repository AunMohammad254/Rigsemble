package com.rigsemble.build;

import com.rigsemble.catalog.Case;
import com.rigsemble.catalog.Catalog;
import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.Cooler;
import com.rigsemble.catalog.Cpu;
import com.rigsemble.catalog.Gpu;
import com.rigsemble.catalog.Memory;
import com.rigsemble.catalog.Motherboard;
import com.rigsemble.catalog.Part;
import com.rigsemble.catalog.PowerSupply;
import com.rigsemble.catalog.Storage;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** An immutable PC build: at most one part for every category. It may still be unfinished. */
public final class Build {

    /** Fixed allowance for everything besides CPU and GPU. */
    private static final int BASE_DRAW_W = 110;

    private final Map<Category, Part> chosen;
    private final List<Part> parts;

    private Build(Map<Category, Part> chosen) {
        this.chosen = chosen;
        this.parts = List.copyOf(chosen.values());
    }

    /** A build with nothing chosen yet. */
    public static Build empty() {
        return new Build(new EnumMap<>(Category.class));
    }

    /** A build made of the first catalog part of each category. */
    public static Build starter(Catalog catalog) {
        Map<Category, Part> map = new EnumMap<>(Category.class);
        for (Category c : Category.values()) {
            List<Part> options = catalog.parts(c);
            if (options.isEmpty()) {
                throw new IllegalArgumentException("Catalog has no " + c + " part");
            }
            map.put(c, options.getFirst());
        }
        return new Build(map);
    }

    /** A new build with the given part in place of this build's part of the same category. */
    public Build with(Part part) {
        Objects.requireNonNull(part, "part");
        Map<Category, Part> map = new EnumMap<>(chosen);
        map.put(part.category(), part);
        return new Build(map);
    }

    /** A new build without a part of this category. */
    public Build without(Category category) {
        Map<Category, Part> map = new EnumMap<>(chosen);
        map.remove(category);
        return new Build(map);
    }

    public boolean has(Category category) {
        return chosen.containsKey(category);
    }

    public Optional<Part> find(Category category) {
        return Optional.ofNullable(chosen.get(category));
    }

    /** The chosen part. Only for categories that are known to be chosen. */
    public Part part(Category category) {
        return find(category).orElseThrow(() -> new IllegalStateException("No " + category + " chosen"));
    }

    public boolean isComplete() {
        return missing().isEmpty();
    }

    /** The categories still to choose, in order. */
    public List<Category> missing() {
        return Arrays.stream(Category.values()).filter(category -> !has(category)).toList();
    }

    public Cpu cpu() {
        return (Cpu) part(Category.CPU);
    }

    public Cooler cooler() {
        return (Cooler) part(Category.COOLER);
    }

    public Gpu gpu() {
        return (Gpu) part(Category.GPU);
    }

    public Motherboard motherboard() {
        return (Motherboard) part(Category.MOTHERBOARD);
    }

    public Memory memory() {
        return (Memory) part(Category.MEMORY);
    }

    public Storage storage() {
        return (Storage) part(Category.STORAGE);
    }

    public PowerSupply psu() {
        return (PowerSupply) part(Category.PSU);
    }

    public Case pcCase() {
        return (Case) part(Category.CASE);
    }

    /** The chosen parts in {@link Category} order. */
    public List<Part> parts() {
        return parts;
    }

    public long totalPkr() {
        long total = 0;
        for (Part p : parts) {
            total += p.pricePkr();
        }
        return total;
    }

    /** Estimated power draw in watts: what each part draws, plus a fixed allowance for the rest. */
    public int drawW() {
        return parts().stream().mapToInt(Part::powerDrawW).sum() + BASE_DRAW_W;
    }

    @Override
    public boolean equals(Object o) {
        return this == o || (o instanceof Build b && parts.equals(b.parts));
    }

    @Override
    public int hashCode() {
        return parts.hashCode();
    }

    @Override
    public String toString() {
        return "Build" + parts;
    }
}
