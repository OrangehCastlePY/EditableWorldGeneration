package com.customworldgen.client.live;

import com.customworldgen.rules.CustomRules;
import com.customworldgen.rules.DimensionSlot;
import com.customworldgen.worldgen.CustomChunkGenerator;
import com.customworldgen.worldgen.LiveWorldController;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.server.level.ServerLevel;

import static com.customworldgen.CustomWorldGen.LOGGER;

/**
 * Opens the in-game rules panel while the hold key is down.
 *
 * <p>Single player only, deliberately. Live editing works by replacing what a running level generates
 * with, which is a server-side change; on a remote server the client has no business doing it, and
 * there is nothing to change locally.
 */
public final class LiveEditor {

    private LiveEditor() {
    }

    public static void register() {
        LiveEditorKeys.register();
        ClientTickEvents.END_CLIENT_TICK.register(LiveEditor::tick);
    }

    /** Logged once per world, so the log says whether the mod saw a live world at all. */
    private static boolean announced;

    private static void tick(Minecraft minecraft) {
        if (minecraft.level == null || minecraft.player == null) {
            announced = false;
            return;
        }
        if (minecraft.gui.screen() != null) {
            return;
        }
        if (!minecraft.hasSingleplayerServer()) {
            return;
        }
        MinecraftServer running = minecraft.getSingleplayerServer();
        DimensionSlot here = DimensionSlot.forLevel(minecraft.level.dimension());
        if (running == null || here == null) {
            return;
        }
        ServerLevel current = running.getLevel(here.levelKey());
        boolean live = current != null && LiveWorldController.isLive(current);

        if (!announced) {
            announced = true;
            InputConstants.Key key = LiveEditorKeys.bound();
            LOGGER.info("Live world editor: live={} key={} dimension={}",
                    live, key == null ? "unbound" : key.getName(), here.id());
        }
        if (!live) {
            return;
        }

        boolean fromKeyboard = LiveEditorKeys.keyboardDown();
        if (!fromKeyboard && !LiveEditorKeys.mappingDown()) {
            return;
        }
        MinecraftServer server = running;
        DimensionSlot slot = here;

        CustomRules rules = current.getChunkSource().getGenerator() instanceof CustomChunkGenerator custom
                ? custom.rules().copy()
                : CustomRules.defaultsFor(slot);

        LOGGER.info("Opening the live rules panel (held via {})", fromKeyboard ? "keyboard" : "key mapping");
        minecraft.setScreenAndShow(new LiveEditorScreen(slot, rules, fromKeyboard, ruleSet ->
                // The swap and the refresh both touch state the chunk system reads, so they are
                // handed to the server thread rather than run from the client's.
                server.execute(() -> {
                    ServerLevel target = server.getLevel(slot.levelKey());
                    if (target != null) {
                        LiveWorldController.of(target).apply(ruleSet);
                    }
                })));
    }
}
