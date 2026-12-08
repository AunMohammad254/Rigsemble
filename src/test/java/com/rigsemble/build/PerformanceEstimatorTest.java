package com.rigsemble.build;

import com.rigsemble.catalog.Catalog;
import com.rigsemble.catalog.SampleCatalog;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PerformanceEstimatorTest {

    private final Catalog catalog = SampleCatalog.create();
    private final Build starter = Build.starter(catalog);
    private final PerformanceEstimator estimator = new PerformanceEstimator();
    private final Advisor advisor = new Advisor();

    @Test
    void purposeLabels() {
        assertEquals(List.of("Gaming", "Programming", "Editing", "AI / ML"),
            PurposeProfile.all().stream().map(PurposeProfile::label).toList());
    }

    @Test
    void starterScores() {
        assertEquals(78, estimator.score(starter, PurposeProfile.GAMING));
        assertEquals(84, estimator.score(starter, PurposeProfile.PROGRAMMING));
        assertEquals(80, estimator.score(starter, PurposeProfile.EDITING));
        assertEquals(72, estimator.score(starter, PurposeProfile.AI_ML));
        assertEquals(135, estimator.fps(starter));
        assertEquals("Vanguard Pro", estimator.buildName(starter, PurposeProfile.GAMING));
    }

    @Test
    void scoresRoundHalvesUpExactly() {
        // 4090 (100) + 7600 (68) + 64GB (96): programming 0.6*68+0.4*96 = 79.2; gaming 0.72*100+0.28*68 = 91.04
        Build b = starter.with(catalog.byId("gpu-rtx-4090")).with(catalog.byId("cpu-7600")).with(catalog.byId("ram-64"));
        assertEquals(79, estimator.score(b, PurposeProfile.PROGRAMMING));
        assertEquals(91, estimator.score(b, PurposeProfile.GAMING));
        // fps: 155*100 + 25*68 = 17200 -> 172 exactly
        assertEquals(172, estimator.fps(b));
        // 4070S (72) + 7600 (68): fps 111.6 + 17 = 128.6 -> 129
        assertEquals(129, estimator.fps(starter.with(catalog.byId("cpu-7600"))));
        // 7800X3D (92) + 4090: AI 78 + 0.22*72 = 93.84 -> 94 ; editing 40+36.8+14.4 = 91.2 -> 91
        Build c = starter.with(catalog.byId("gpu-rtx-4090"));
        assertEquals(94, estimator.score(c, PurposeProfile.AI_ML));
        assertEquals(91, estimator.score(c, PurposeProfile.EDITING));
    }

    @Test
    void gradeBoundaries() {
        assertEquals("Elite", estimator.grade(100));
        assertEquals("Elite", estimator.grade(90));
        assertEquals("Excellent", estimator.grade(89));
        assertEquals("Excellent", estimator.grade(75));
        assertEquals("Strong", estimator.grade(74));
        assertEquals("Strong", estimator.grade(60));
        assertEquals("Capable", estimator.grade(59));
        assertEquals("Capable", estimator.grade(0));
    }

    @Test
    void buildNamePrefixesAndSuffixes() {
        assertEquals("Vanguard Pro", estimator.buildName(starter, PurposeProfile.GAMING));
        assertEquals("Forge Pro", estimator.buildName(starter, PurposeProfile.PROGRAMMING));
        assertEquals("Prism Pro", estimator.buildName(starter, PurposeProfile.EDITING));
        assertEquals("Synapse Pro", estimator.buildName(starter, PurposeProfile.AI_ML));
        Build ultra = starter.with(catalog.byId("gpu-rtx-4090"));
        assertEquals("Vanguard Ultra", estimator.buildName(ultra, PurposeProfile.GAMING));
        // GPU 100 wins over a high CPU score.
        assertEquals("Synapse Ultra", estimator.buildName(ultra, PurposeProfile.AI_ML));
        Build core = starter.with(catalog.byId("cpu-7600"));
        assertEquals("Prism Core", estimator.buildName(core, PurposeProfile.EDITING));
        assertEquals("Forge Core", estimator.buildName(core, PurposeProfile.PROGRAMMING));
        // CPU of exactly 90 is Pro.
        Build intel = starter.with(catalog.byId("cpu-14700k"));
        assertEquals("Vanguard Pro", estimator.buildName(intel, PurposeProfile.GAMING));
    }

    @Test
    void adviceMemory32() {
        Advice a = advisor.advise(starter).get(0);
        assertEquals("Memory headroom", a.title());
        assertEquals("2 free DIMM slots \u2014 drop in another 32GB later for large AI and 4K timelines.", a.text());
    }

    @Test
    void adviceMemory64() {
        Advice a = advisor.advise(starter.with(catalog.byId("ram-64"))).get(0);
        assertEquals("Memory maxed for now", a.title());
        assertEquals("64GB covers local LLMs up to ~13B params; board supports 192GB.", a.text());
    }

    @Test
    void adviceSocketAm5() {
        Advice a = advisor.advise(starter).get(1);
        assertEquals("Socket longevity", a.title());
        assertEquals("AM5 is expected to see further CPU generations \u2014 a drop-in upgrade path (advisory estimate).", a.text());
    }

    @Test
    void adviceSocketLga1700() {
        Advice a = advisor.advise(starter.with(catalog.byId("cpu-14700k"))).get(1);
        assertEquals("End-of-line socket", a.title());
        assertEquals("LGA1700 is unlikely to get new CPUs \u2014 a future CPU upgrade means a new board.", a.text());
    }

    @Test
    void advicePsu750() {
        List<Advice> all = advisor.advise(starter);
        assertEquals(3, all.size());
        assertEquals("Watch the PSU", all.get(2).title());
        assertEquals("750W caps future GPU upgrades around 300W cards.", all.get(2).text());
    }

    @Test
    void advicePsu1000() {
        Advice a = advisor.advise(starter.with(catalog.byId("psu-1000"))).get(2);
        assertEquals("Power ready", a.title());
        assertEquals("1000W leaves room for a next-gen flagship GPU.", a.text());
    }
}
