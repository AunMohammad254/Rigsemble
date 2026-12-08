package com.rigsemble.build;

import com.rigsemble.catalog.Catalog;
import com.rigsemble.catalog.Part;
import com.rigsemble.catalog.SampleCatalog;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PurposeProfileTest {

    private final Catalog catalog = SampleCatalog.create();
    private final Build starter = Build.starter(catalog);

    @Test
    void eachPurposeScoresTheSameBuildInItsOwnWay() {
        assertEquals(List.of(78, 84, 80, 72), PurposeProfile.all().stream().map(p -> p.score(starter)).toList());
    }

    @Test
    void purposesAreInTheOrderShownToCustomers() {
        assertEquals(List.of("Gaming", "Programming", "Editing", "AI / ML"),
                PurposeProfile.all().stream().map(PurposeProfile::label).toList());
        assertEquals(List.of("Vanguard", "Forge", "Prism", "Synapse"),
                PurposeProfile.all().stream().map(PurposeProfile::namePrefix).toList());
    }

    @Test
    void theBuildAddsUpThePowerEachPartDraws() {
        int parts = starter.parts().stream().mapToInt(Part::powerDrawW).sum();
        assertEquals(120 + 220, parts);
        assertEquals(parts + 110, starter.drawW());
        assertEquals(0, starter.pcCase().powerDrawW());
    }
}
