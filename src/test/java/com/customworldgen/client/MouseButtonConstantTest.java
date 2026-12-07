package com.customworldgen.client;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Mouse buttons must be compared against {@code InputConstants}, never against a number.
 *
 * <p>26.3 renumbered them when it moved to SDL: left click went from 0 to 1. Code testing for zero
 * therefore stopped recognising a left click, which silently disabled everything the editor
 * hit-tests by hand — the category tabs and dragging the preview — while vanilla's own widgets
 * carried on working normally. It compiles on every version and misbehaves on exactly one, which is
 * the hardest shape of bug to notice, and it cost several rounds of looking in the wrong place.
 *
 * <p>Checked by reading the sources because the mistake is a literal: there is nothing in the
 * compiled output to inspect once the comparison has been folded into a constant.
 */
class MouseButtonConstantTest {

    /** Catches {@code button() == 0}, {@code button == 2} and the reversed forms. */
    private static final Pattern NUMERIC_COMPARISON = Pattern.compile(
            "button\\s*\\(\\s*\\)\\s*[!=]=\\s*-?\\d|\\bbutton\\s*[!=]=\\s*-?\\d|-?\\d\\s*[!=]=\\s*button\\s*\\(");

    @Test
    void noMouseButtonIsComparedAgainstANumber() throws IOException {
        Path sources = Path.of("src/main/java/com/customworldgen");
        assertTrue(Files.isDirectory(sources),
                "the sources are not where this test expects them, so it would pass without checking");

        List<String> offenders = new ArrayList<>();
        try (Stream<Path> files = Files.walk(sources)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                String body = Files.readString(file);
                Matcher matcher = NUMERIC_COMPARISON.matcher(body);
                while (matcher.find()) {
                    int line = (int) body.substring(0, matcher.start()).lines().count() + 1;
                    offenders.add(sources.relativize(file) + ":" + line + " — " + matcher.group().trim());
                }
            }
        }
        assertTrue(offenders.isEmpty(),
                "compare mouse buttons against InputConstants.MOUSE_BUTTON_* instead: " + offenders);
    }
}
