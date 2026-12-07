package com.customworldgen.client.live;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static com.customworldgen.CustomWorldGen.LOGGER;

/**
 * Remembers whether the beta notice for the live world type has been acknowledged.
 *
 * <p>Kept as a marker file next to the mod's other files rather than in the game's options, which
 * belong to Minecraft. If it cannot be written the notice simply appears again next time: showing it
 * twice is a far better failure than never showing it, or than refusing to start.
 */
public final class BetaNotice {

    private static final String FILE_NAME = "live-beta-acknowledged";

    private static boolean shownThisRun;

    private BetaNotice() {
    }

    /**
     * Shows the notice once the menu is up, rather than during startup.
     *
     * <p>It waits for the title screen because that is the first point there is something to return to
     * — putting a screen up before then would have nothing behind it to go back to.
     */
    public static void register() {
        if (alreadyShown()) {
            return;
        }
        ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
            if (shownThisRun || !(minecraft.gui.screen() instanceof TitleScreen title)) {
                return;
            }
            shownThisRun = true;
            minecraft.setScreenAndShow(new BetaNoticeScreen(title));
        });
    }

    private static Path marker() {
        return FabricLoader.getInstance().getConfigDir().resolve("customworldgen").resolve(FILE_NAME);
    }

    public static boolean alreadyShown() {
        try {
            return Files.exists(marker());
        } catch (RuntimeException e) {
            return false;
        }
    }

    public static void remember() {
        Path file = marker();
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, "The live world type beta notice has been acknowledged.\n");
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Could not record that the beta notice was shown: {}", file, e);
        }
    }
}
