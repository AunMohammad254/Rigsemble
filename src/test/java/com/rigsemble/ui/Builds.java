package com.rigsemble.ui;

import com.rigsemble.build.Build;
import com.rigsemble.catalog.Catalog;
import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.Inventory;
import com.rigsemble.catalog.Part;
import com.rigsemble.catalog.SampleCatalog;

import java.util.ArrayList;
import java.util.List;

/** Test helper: builds made from the sample catalog. */
final class Builds {

    static final Catalog CATALOG = SampleCatalog.create();

    private Builds() {
    }

    /** An app with plenty of every part, the suggested PC and the graphics options on show. */
    static AppState state() {
        AppState state = new AppState(Inventory.of(CATALOG, 100));
        state.setBuild(Build.starter(CATALOG));
        state.setActiveCategory(Category.GPU);
        return state;
    }

    /** The starter build with the given parts swapped in. */
    static Build with(String... partIds) {
        Build build = Build.starter(CATALOG);
        for (String id : partIds) {
            build = build.with(CATALOG.byId(id));
        }
        return build;
    }

    /**
     * Every graphics card, power supply and case together, each with every other part swapped in one at a time. All
     * combinations would be thousands of builds that are drawn the same way.
     */
    static List<Build> all() {
        List<Build> builds = new ArrayList<>();
        for (Part gpu : CATALOG.parts(Category.GPU)) {
            for (Part psu : CATALOG.parts(Category.PSU)) {
                for (Part pcCase : CATALOG.parts(Category.CASE)) {
                    Build base = Build.starter(CATALOG).with(gpu).with(psu).with(pcCase);
                    CATALOG.all().stream()
                            .filter(part -> part.category() != Category.GPU && part.category() != Category.PSU
                                    && part.category() != Category.CASE)
                            .forEach(part -> builds.add(base.with(part)));
                }
            }
        }
        return builds;
    }
}
