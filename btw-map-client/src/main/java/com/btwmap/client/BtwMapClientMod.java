package com.btwmap.client;

import com.btwmap.client.config.ClientMapConfig;
import com.btwmap.client.input.MapKeyBindings;
import com.btwmap.client.network.ClientNetworkManager;
import com.btwmap.client.network.ClientProtocolConstants;
import com.btwmap.client.render.MinimapRenderer;
import com.btwmap.client.render.WorldMapScreen;
import com.btwmap.client.scanner.BudgetedChunkScanner;
import com.btwmap.client.scanner.CaveMapScanner;
import com.btwmap.client.scanner.EntityRadarCache;
import com.btwmap.client.storage.RegionStorageManager;
import com.btwmap.client.storage.RegionTextureCache;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.src.Minecraft;
import net.minecraft.src.WorldClient;

import java.nio.file.Path;

/**
 * Client-only entrypoint for btw-map-client (Minecraft 1.6.4 / BTW CE 3.1.1).
 * Fully optimized for ARM Mali-G68 / OpenGL ES (GL4ES):
 * - Power-of-two textures with one-time glTexImage2D + tick-throttled glTexSubImage2D
 * - Zero per-frame buffer allocations, zero glPushAttrib/glPopAttrib, single-call dot batching
 * - Real-time Cave Mode (AUTO/ON/OFF) isolated from disk-persisted World Map surface regions
 */
public final class BtwMapClientMod implements ClientModInitializer {
    public static final String MOD_ID = "btw-map-client";

    private static ClientMapConfig config;
    private static ClientNetworkManager networkManager;
    private static BudgetedChunkScanner chunkScanner;
    private static CaveMapScanner caveMapScanner;
    private static EntityRadarCache entityRadarCache;
    private static RegionStorageManager storageManager;
    private static RegionTextureCache textureCache;
    private static MinimapRenderer minimapRenderer;

    @Override
    public void onInitializeClient() {
        Path configPath = FabricLoader.getInstance().getConfigDir().resolve("btw-map-client.properties");
        config = ClientMapConfig.loadOrCreate(configPath);
        networkManager = new ClientNetworkManager();
        chunkScanner = new BudgetedChunkScanner(config);
        caveMapScanner = new CaveMapScanner(config);
        entityRadarCache = new EntityRadarCache(config);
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
                        entityRadarCache,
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
                + ", players=" + config.isShowPlayerDots()
                + ", animals=" + config.isShowAnimalDots()
                + ", caveMode=" + config.getCaveMode() + ")");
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
        if (minimapRenderer != null) {
            minimapRenderer.onClientTick();
        }
        if (mc.theWorld != null && mc.thePlayer != null) {
            boolean contextSwitched = storageManager.ensureContext(mc);
            if (contextSwitched) {
                textureCache.clearAndUnloadAll();
                chunkScanner.reset();
                caveMapScanner.reset();
                entityRadarCache.clear();
                minimapRenderer.markDirty();
            }
            networkManager.onClientTick(mc);
            entityRadarCache.tick(mc, networkManager);
            chunkScanner.tick(mc, storageManager);
            caveMapScanner.tick(mc);
            storageManager.tickAutosave();
        }
    }

    public static void onRenderHud(Minecraft mc) {
        if (minimapRenderer != null && storageManager != null) {
            boolean caveActive = caveMapScanner != null && caveMapScanner.isCaveActive();
            int[] cavePixels = caveActive ? caveMapScanner.getPixels() : null;
            long caveRevision = caveActive ? caveMapScanner.getRevision() : 0L;
            minimapRenderer.renderHud(mc, storageManager, cavePixels, caveRevision, caveActive, entityRadarCache);
        }
    }

    public static void onWorldChanged(Minecraft mc, WorldClient newWorld) {
        if (chunkScanner != null) {
            chunkScanner.reset();
        }
        if (caveMapScanner != null) {
            caveMapScanner.reset();
        }
        if (entityRadarCache != null) {
            entityRadarCache.clear();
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
