package com.customworldgen.client;

import com.customworldgen.client.live.BetaNotice;
import com.customworldgen.client.live.LiveEditor;
import net.fabricmc.api.ClientModInitializer;

import static com.customworldgen.CustomWorldGen.LOGGER;

public class CustomWorldGenClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        LOGGER.info("Custom World Generation client initializing");
        LiveEditor.register();
        BetaNotice.register();
    }
}
