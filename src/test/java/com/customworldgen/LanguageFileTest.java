package com.customworldgen;

import com.customworldgen.rules.RuleCategory;
import com.customworldgen.rules.RuleDef;
import com.customworldgen.rules.RuleRegistry;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The language file is loaded whole: one syntax error anywhere in it and Minecraft silently falls
 * back to raw keys for every string the mod owns, so the world type reads
 * "generator.customworldgen.custom" and every button shows its key instead of its label. Nothing
 * about that failure looks like a language problem from the game's side, and it survives a clean
 * build, so it is checked here instead.
 */
class LanguageFileTest {

    private static JsonObject lang;

    @BeforeAll
    static void loadLanguageFile() throws IOException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        try (InputStream in = LanguageFileTest.class
                .getResourceAsStream("/assets/customworldgen/lang/en_us.json")) {
            assertNotNull(in, "en_us.json is missing from the built resources");
            lang = JsonParser.parseReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    /** Every rule is labelled from its id, so a new rule without strings shows a key in the editor. */
    @Test
    void everyRuleHasALabelAndTooltip() {
        List<String> missing = new ArrayList<>();
        for (RuleDef<?> rule : RuleRegistry.all()) {
            String label = "customworldgen.rule." + rule.id;
            if (!lang.has(label)) {
                missing.add(label);
            }
            if (!lang.has(label + ".tooltip")) {
                missing.add(label + ".tooltip");
            }
        }
        assertTrue(missing.isEmpty(), "rules with no strings: " + missing);
    }

    /** The tabs are labelled the same way. */
    @Test
    void everyCategoryHasATitle() {
        List<String> missing = new ArrayList<>();
        for (RuleCategory category : RuleCategory.values()) {
            if (!lang.has(category.titleKey())) {
                missing.add(category.titleKey());
            }
        }
        assertTrue(missing.isEmpty(), "categories with no title: " + missing);
    }

    /** The world type's own name, which is what the create-world screen shows. */
    @Test
    void worldTypeIsNamed() {
        assertTrue(lang.has("generator.customworldgen.custom"),
                "the world type would show its raw key in the world list");
    }
}
