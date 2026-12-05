package com.btwmap.server;

import com.btwmap.server.config.ServerMapConfig;
import com.btwmap.server.network.PlayerTrackerManager;
import com.btwmap.server.network.ProtocolConstants;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Path;

/**
 * Entrypoint for btw-map-server.
 * Uses pure Fabric ModInitializer (NOT BTWAddon) so BTW CE never enforces
 * addon version-matching against players who do not install btw-map-client.
 */
public final class BtwMapServerMod implements ModInitializer {
    public static final String MOD_ID = "btw-map-server";
    private static ServerMapConfig config;
    private static PlayerTrackerManager trackerManager;

    @Override
    public void onInitialize() {
        Path configFile = FabricLoader.getInstance().getConfigDir().resolve("btw-map-server.properties");
        config = ServerMapConfig.loadOrCreate(configFile);
        trackerManager = new PlayerTrackerManager(config);
        System.out.println("[BTW-Map-Server] Initialized (protocol v"
                + ProtocolConstants.PROTOCOL_VERSION
                + ", syncIntervalTicks=" + config.getSyncIntervalTicks()
                + ", enabled=" + config.isCoordinateSyncEnabled() + ")");
    }

    public static ServerMapConfig getConfig() {
        return config;
    }

    public static PlayerTrackerManager getTrackerManager() {
        return trackerManager;
    }
}
