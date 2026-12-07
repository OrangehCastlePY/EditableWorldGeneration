package com.customworldgen.client.live;

import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * A slider has to show its rule and value from the moment it is built.
 *
 * <p>{@code AbstractSliderButton} does not set its own label — it expects the subclass to ask for one
 * — so a slider that never calls {@code updateMessage} renders as a blank bar. That is invisible to a
 * compile and to every other test here, and it is what the first in-game build of the live panel did.
 */
class RuleSliderTest {

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void aFreshSliderAlreadyShowsItsLabel() {
        LiveEditorScreen.RuleSlider slider = new LiveEditorScreen.RuleSlider(
                0.5, () -> Component.literal("Landmass Size: 1.0x"), value -> {
        });

        assertNotEquals(Component.empty(), slider.getMessage(),
                "the slider would render as a blank bar");
        assertEquals("Landmass Size: 1.0x", slider.getMessage().getString());
    }

    /** Dragging has to refresh the label, not just the stored value. */
    @Test
    void movingTheSliderUpdatesItsLabel() {
        double[] applied = {Double.NaN};
        LiveEditorScreen.RuleSlider slider = new LiveEditorScreen.RuleSlider(
                0.0, () -> Component.literal("value " + applied[0]), value -> applied[0] = value);

        slider.moveTo(1.0);
        assertEquals(1.0, applied[0], 1.0e-6, "the value never reached the rule");
        assertEquals("value 1.0", slider.getMessage().getString(),
                "the label still shows the value from before the drag");
    }
}
