package com.rigsemble.catalog;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.function.Predicate;

/** An ordered, immutable collection of parts with unique ids. */
public final class Catalog {

    private final List<Part> all;
    private final Map<String, Part> byId = new HashMap<>();

    public Catalog(List<Part> parts) {
        for (Part p : parts) {
            if (byId.putIfAbsent(p.id(), p) != null) {
                throw new IllegalArgumentException("Duplicate part id: " + p.id());
            }
        }
        this.all = List.copyOf(parts);
    }

    public List<Part> all() {
        return all;
    }

    public List<Part> parts(Category category) {
        List<Part> out = new ArrayList<>();
        for (Part p : all) {
            if (p.category() == category) {
                out.add(p);
            }
        }
        return List.copyOf(out);
    }

    /** A catalog with only the parts that pass the test, in the same order. */
    public Catalog where(Predicate<Part> test) {
        return new Catalog(all.stream().filter(test).toList());
    }

    public Optional<Part> find(String id) {
        return Optional.ofNullable(byId.get(id));
    }

    public Part byId(String id) {
        Part p = byId.get(id);
        if (p == null) {
            throw new NoSuchElementException("Unknown part id: " + id);
        }
        return p;
    }
}
