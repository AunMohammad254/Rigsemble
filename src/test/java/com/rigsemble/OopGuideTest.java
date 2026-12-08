package com.rigsemble;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Keeps docs/OOP-GUIDE.md and its diagram true: everything they name has to exist in the code. */
class OopGuideTest {

    private static final Path SOURCES = Path.of("src/main/java");
    private static final Path DOCS = Path.of("docs");

    private final String guide = Files.readString(DOCS.resolve("OOP-GUIDE.md")).replace("\r\n", "\n");
    private final String diagram = Files.readString(DOCS.resolve("class-diagram.svg"));
    private final Map<String, Path> files;

    OopGuideTest() throws IOException {
        try (Stream<Path> all = Files.walk(SOURCES)) {
            files = all.filter(file -> file.toString().endsWith(".java"))
                    .collect(Collectors.toMap(file -> file.getFileName().toString().replace(".java", ""), file -> file));
        }
    }

    private Class<?> find(String name) throws ClassNotFoundException {
        Path file = files.get(name);
        assertNotNull(file, "There is no class " + name);
        String full = SOURCES.relativize(file).toString().replace(".java", "").replace('\\', '.').replace('/', '.');
        return Class.forName(full, false, getClass().getClassLoader());
    }

    private static List<MatchResult> matches(String pattern, String text) {
        return Pattern.compile(pattern, Pattern.MULTILINE).matcher(text).results().toList();
    }

    private static boolean hasMethod(Class<?> type, String name) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            if (Arrays.stream(c.getDeclaredMethods()).anyMatch(method -> method.getName().equals(name))) {
                return true;
            }
        }
        return false;
    }

    @Test
    void everyLinkLeadsToItsFile() {
        List<MatchResult> links = matches("\\[`?(\\w+)`?]\\((\\.\\./src/[^)]+|[\\w-]+\\.\\w+)\\)", guide);
        assertTrue(links.size() >= 20, "only " + links.size());
        for (MatchResult link : links) {
            Path target = DOCS.resolve(link.group(2)).normalize();
            assertTrue(Files.exists(target), link.group());
            if (link.group(2).endsWith(".java")) {
                assertEquals(link.group(1) + ".java", target.getFileName().toString());
            }
        }
    }

    @Test
    void everyNamedClassAndMethodExists() throws Exception {
        List<MatchResult> names = matches("`([A-Z][a-z]\\w*)(?:\\.(\\w+)\\([^`]*\\))?`", guide);
        assertTrue(names.size() >= 40, "only " + names.size());
        for (MatchResult name : names) {
            Class<?> type = find(name.group(1));
            if (name.group(2) != null) {
                assertTrue(hasMethod(type, name.group(2)), name.group());
            }
        }
    }

    @Test
    void everyExampleIsRealCode() throws Exception {
        List<MatchResult> examples = matches("```java\\n// (\\w+)\\.java\\n([\\s\\S]*?)```", guide);
        assertEquals(matches("```java", guide).size(), examples.size(), "every example names its file");
        assertTrue(examples.size() >= 8);
        for (MatchResult example : examples) {
            List<String> source = Files.readAllLines(files.get(example.group(1))).stream().map(String::strip).toList();
            int from = 0;
            for (String line : example.group(2).lines().map(String::strip).toList()) {
                if (line.isEmpty() || line.equals("...")) {
                    continue;
                }
                int found = source.subList(from, source.size()).indexOf(line);
                assertTrue(found >= 0, example.group(1) + " doesn't have, in this order: " + line);
                from += found + 1;
            }
        }
    }

    @Test
    void everyNamedInheritanceIsReal() throws Exception {
        List<MatchResult> guided = matches("`(\\w+)` (?:extends|implements) `(\\w+)`", guide);
        List<MatchResult> drawn = matches("data-child=\"(\\w+)\" data-parent=\"(\\w+)\"", diagram);
        assertTrue(guided.size() >= 3 && drawn.size() >= 35, guided.size() + " and " + drawn.size());
        for (MatchResult pair : Stream.concat(guided.stream(), drawn.stream()).toList()) {
            Class<?> child = find(pair.group(1));
            Class<?> parent = find(pair.group(2));
            assertTrue(child.getSuperclass() == parent || List.of(child.getInterfaces()).contains(parent), pair.group());
        }
    }

    @Test
    void theDiagramMarksAbstractClassesAndListsRealMembers() throws Exception {
        for (MatchResult box : matches("data-class=\"(\\w+)\" data-kind=\"(\\w+)\"", diagram)) {
            Class<?> type = find(box.group(1));
            String kind = type.isInterface() ? "interface" : Modifier.isAbstract(type.getModifiers()) ? "abstract" : "class";
            assertEquals(kind, box.group(2), box.group(1));
        }
        for (MatchResult member : matches("data-owner=\"(\\w+)\" data-member=\"([^\"]+)\"", diagram)) {
            Class<?> type = find(member.group(1));
            String name = member.group(2);
            if (name.endsWith("()")) {
                assertTrue(hasMethod(type, name.substring(0, name.length() - 2)), member.group());
            } else {
                assertTrue(Modifier.isPrivate(type.getDeclaredField(name).getModifiers()), member.group() + " is private");
            }
        }
    }
}
