package com.customworldgen.client.live;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;

/**
 * The hold-to-edit key for the live world type.
 *
 * <p>Held rather than toggled, because Minecraft cannot have a grabbed camera and a usable cursor at
 * the same time: holding the key frees the cursor to reach the panel, releasing it hands the camera
 * straight back.
 *
 * <p>Two ways of asking whether it is down, because neither works on its own. The key mapping is
 * reliable while playing but vanilla releases all mappings when a screen opens — and the panel is a
 * screen, so it would close the instant it appeared. Reading the keyboard directly survives that, but
 * it depends on the bound key being expressed as a scancode, which is a detail of how the game talks
 * to the platform and changed in 26.3 when it moved from GLFW to SDL. Whichever answers first is used
 * to open, and the one that worked is remembered for deciding when it has been let go.
 */
public final class LiveEditorKeys {

    public static final KeyMapping EDIT = new KeyMapping(
            "key.customworldgen.live_edit", InputConstants.KEY_LALT, KeyMapping.Category.GAMEPLAY);

    private LiveEditorKeys() {
    }

    public static void register() {
        KeyMappingHelper.registerKeyMapping(EDIT);
    }

    /** The bound key, or {@code null} when the player has unbound it. */
    public static InputConstants.Key bound() {
        InputConstants.Key key = KeyMappingHelper.getBoundKeyOf(EDIT);
        if (key == null || key.getType() != InputConstants.Type.KEYBOARD
                || key.getValue() == InputConstants.UNKNOWN.getValue()) {
            return null;
        }
        return key;
    }

    /** What the mapping thinks, which is only meaningful while no screen is open. */
    public static boolean mappingDown() {
        return EDIT.isDown();
    }

    /** What the keyboard says, which keeps working while a screen is open. */
    public static boolean keyboardDown() {
        InputConstants.Key key = bound();
        if (key == null) {
            return false;
        }
        try {
            return InputConstants.isKeyDown(key.getValue());
        } catch (RuntimeException | LinkageError e) {
            // The keyboard is read by scancode; if that ever stops lining up, fall back to the
            // mapping rather than making the panel unopenable.
            return false;
        }
    }

    public static boolean matches(int input) {
        InputConstants.Key key = bound();
        return key != null && key.getValue() == input;
    }
}
