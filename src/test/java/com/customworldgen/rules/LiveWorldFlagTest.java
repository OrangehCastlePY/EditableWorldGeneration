package com.customworldgen.rules;

import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The live flag is what tells the client to put the editor on screen, and it rides along in the
 * generator's rules — the only per-world storage the mod owns. Two things therefore matter: it has to
 * survive a save and reload, and it has to stop the editor unwrapping the generator back to vanilla.
 */
class LiveWorldFlagTest {

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void liveSurvivesARoundTrip() {
        CustomRules rules = CustomRules.defaultsFor(DimensionSlot.OVERWORLD);
        rules.live = true;

        DataResult<com.google.gson.JsonElement> encoded = CustomRules.CODEC.encodeStart(JsonOps.INSTANCE, rules);
        CustomRules decoded = CustomRules.CODEC.parse(JsonOps.INSTANCE, encoded.getOrThrow()).getOrThrow();

        assertTrue(decoded.live, "a reopened live world would lose its editor");
    }

    /** Settings files written before the flag existed must still load, as not-live. */
    @Test
    void absentLiveFieldDefaultsToOff() {
        CustomRules plain = CustomRules.defaultsFor(DimensionSlot.OVERWORLD);
        com.google.gson.JsonObject json = CustomRules.CODEC
                .encodeStart(JsonOps.INSTANCE, plain).getOrThrow().getAsJsonObject();
        json.remove("live");

        CustomRules decoded = CustomRules.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        assertFalse(decoded.live);
    }

    /**
     * A live world left at defaults must not count as default, or resetting a tab would unwrap the
     * generator and the flag would go with it.
     */
    @Test
    void aLiveWorldIsNeverDefault() {
        WorldRules world = WorldRules.defaults();
        assertTrue(world.isDefault(DimensionSlot.OVERWORLD), "an untouched world should be default");

        world.get(DimensionSlot.OVERWORLD).live = true;
        assertFalse(world.isDefault(DimensionSlot.OVERWORLD),
                "a live dimension must stay wrapped so the flag is kept");
    }
}
