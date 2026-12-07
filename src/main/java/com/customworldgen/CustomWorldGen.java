package com.customworldgen;

import com.customworldgen.worldgen.LiveWorldController;
import com.customworldgen.worldgen.ModWorldgen;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class CustomWorldGen implements ModInitializer {
    public static final String MOD_ID = "customworldgen";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        ModWorldgen.register();

        // The live world type refreshes loaded chunks a few at a time, which needs a tick to run on.
        ServerTickEvents.END_LEVEL_TICK.register(LiveWorldController::tickLevel);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> LiveWorldController.clearAll());

        LOGGER.info("Custom World Generation ready");
    }
}
