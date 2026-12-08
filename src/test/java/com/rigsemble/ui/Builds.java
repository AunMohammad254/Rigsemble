package com.rigsemble.ui;

import com.rigsemble.build.Build;
import com.rigsemble.catalog.Catalog;
import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.Part;
import com.rigsemble.catalog.SampleCatalog;

import java.util.ArrayList;
import java.util.List;

/** Test helper: builds made from the sample catalog. */
final class Builds {

    static final Catalog CATALOG = SampleCatalog.create();

    private Builds() {
    }

    /** The starter build with the given parts swapped in. */
    static Build with(String... partIds) {
        Build build = Build.starter(CATALOG);
        for (String id : partIds) {
            build = build.with(CATALOG.byId(id));
        }
        return build;
    }

    /** Every combination of sample parts. */
    static List<Build> all() {
        List<Build> builds = List.of(Build.starter(CATALOG));
        for (Category category : Category.values()) {
            List<Build> next = new ArrayList<>();
            for (Build build : builds) {
                for (Part part : CATALOG.parts(category)) {
                    next.add(build.with(part));
                }
            }
            builds = next;
        }
        return builds;
    }
}
