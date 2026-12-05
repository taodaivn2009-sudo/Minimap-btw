package com.btwmap.client;

import com.btwmap.client.config.ClientMapConfig;
import com.btwmap.client.input.MapKeyBindings;
import com.btwmap.client.network.ClientNetworkManager;
import com.btwmap.client.network.ClientProtocolConstants;
import com.btwmap.client.render.MinimapRenderer;
import com.btwmap.client.render.WorldMapScreen;
import com.btwmap.client.scanner.BudgetedChunkScanner;
import com.btwmap.client.storage.RegionStorageManager;
import com.btwmap.client.storage.RegionTextureCache;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.src.Minecraft;
import net.minecraft.src.WorldClient;

import java.nio.file.Path;

/**
 * Client-only entrypoint for btw-map-client.
 * Works standalone in Singleplayer and Multiplayer, automatically upgrading to
 * whole-world player dots whenever btw-map-server is installed on the server.
 */
public final class BtwMapClientMod implements ClientModInitializer {
    public static final String MOD_ID = "btw-map-client";

    private static ClientMapConfig config;
    private static ClientNetworkManager networkManager;
    private static BudgetedChunkScanner chunkScanner;
    private static RegionStorageManager storageManager;
    private static RegionTextureCache textureCache;
    private static MinimapRenderer minimapRenderer;

    @Override
    public void onInitializeClient() {
        Path configPath = FabricLoader.getInstance().getConfigDir().resolve("btw-map-client.properties");
        config = ClientMapConfig.loadOrCreate(configPath);
        networkManager = new ClientNetworkManager();
        chunkScanner = new BudgetedChunkScanner(config);
        storageManager = new RegionStorageManager(config);
        textureCache = new RegionTextureCache(config);
        minimapRenderer = new MinimapRenderer(config);

        MapKeyBindings.setWorldMapOpener(() -> {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc != null && mc.theWorld != null && mc.thePlayer != null) {
                storageManager.ensureContext(mc);
                mc.displayGuiScreen(new WorldMapScreen(
                        config,
                        storageManager,
                        textureCache,
                        networkManager,
                        mc.thePlayer.posX,
                        mc.thePlayer.posZ
                ));
            }
        });

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            if (storageManager != null) {
                storageManager.saveAllDirty();
            }
        }, "btw-map-shutdown-save"));

        System.out.println("[BTW-Map-Client] Initialized (protocol v"
                + ClientProtocolConstants.PROTOCOL_VERSION
                + ", minimap=" + config.isMinimapEnabled()
                + ", players=" + config.isShowPlayerDots() + ")");
    }

    public static ClientMapConfig getConfig() {
        return config;
    }

    public static ClientNetworkManager getNetworkManager() {
        return networkManager;
    }

    public static void onClientTick(Minecraft mc) {
        if (config == null || mc == null) {
            return;
        }
        MapKeyBindings.onClientTick(mc);
        if (mc.theWorld != null && mc.thePlayer != null) {
            boolean contextSwitched = storageManager.ensureContext(mc);
            if (contextSwitched) {
                textureCache.clearAndUnloadAll();
                chunkScanner.reset();
            }
            networkManager.onClientTick(mc);
            chunkScanner.tick(mc, storageManager);
            storageManager.tickAutosave();
        }
    }

    public static void onRenderHud(Minecraft mc) {
        if (minimapRenderer != null && storageManager != null) {
            minimapRenderer.renderHud(mc, storageManager, networkManager);
        }
    }

    public static void onWorldChanged(Minecraft mc, WorldClient newWorld) {
        if (chunkScanner != null) {
            chunkScanner.reset();
        }
        if (storageManager != null) {
            storageManager.flushAndClear();
        }
        if (textureCache != null) {
            textureCache.clearAndUnloadAll();
        }
        if (newWorld == null) {
            if (networkManager != null) {
                networkManager.onDisconnectOrWorldUnload();
            }
            if (minimapRenderer != null) {
                minimapRenderer.dispose();
            }
        }
    }
}
