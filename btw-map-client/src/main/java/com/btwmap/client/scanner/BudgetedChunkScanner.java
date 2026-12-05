package com.btwmap.client.scanner;

import com.btwmap.client.config.ClientMapConfig;
import com.btwmap.client.storage.MapRegionStore;
import net.minecraft.src.Chunk;
import net.minecraft.src.IChunkProvider;
import net.minecraft.src.Minecraft;
import net.minecraft.src.WorldClient;

/**
 * FPS-friendly budgeted block scanner.
 * Scans only a small configurable number of (X, Z) columns per client tick around the player
 * in an expanding square grid so terrain updates smoothly without frame drops.
 */
public final class BudgetedChunkScanner {
    private static final int SCAN_RADIUS_BLOCKS = 72;
    private static final int SCAN_SPAN = SCAN_RADIUS_BLOCKS * 2 + 1;
    private static final int TOTAL_COLUMNS = SCAN_SPAN * SCAN_SPAN;

    private final ClientMapConfig config;
    private final BlockColorResolver.SurfaceSample sampleBuffer = new BlockColorResolver.SurfaceSample();

    private int scanCursor = 0;
    private int anchorX = Integer.MIN_VALUE;
    private int anchorZ = Integer.MIN_VALUE;

    public BudgetedChunkScanner(ClientMapConfig config) {
        this.config = config;
    }

    public void reset() {
        this.scanCursor = 0;
        this.anchorX = Integer.MIN_VALUE;
        this.anchorZ = Integer.MIN_VALUE;
    }

    public void tick(Minecraft mc, MapRegionStore store) {
        if (mc == null || mc.theWorld == null || mc.thePlayer == null || store == null) {
            return;
        }
        WorldClient world = mc.theWorld;
        IChunkProvider chunkProvider = world.getChunkProvider();
        if (chunkProvider == null) {
            return;
        }

        int playerBlockX = (int) Math.floor(mc.thePlayer.posX);
        int playerBlockZ = (int) Math.floor(mc.thePlayer.posZ);

        // Always keep an immediate 5x5 block neighborhood around the player crisp every tick
        for (int dz = -2; dz <= 2; dz++) {
            for (int dx = -2; dx <= 2; dx++) {
                scanSingleColumn(world, chunkProvider, store, playerBlockX + dx, playerBlockZ + dz);
            }
        }

        // Recenter the rolling scan window if the player moved significantly
        if (anchorX == Integer.MIN_VALUE
                || Math.abs(playerBlockX - anchorX) > 24
                || Math.abs(playerBlockZ - anchorZ) > 24) {
            anchorX = playerBlockX;
            anchorZ = playerBlockZ;
            scanCursor = 0;
        }

        int budget = config.getSurfaceScanColumnsPerTick();
        int scanned = 0;
        int attempts = 0;
        int maxAttempts = budget * 3;

        while (scanned < budget && attempts < maxAttempts) {
            attempts++;
            int idx = scanCursor;
            scanCursor++;
            if (scanCursor >= TOTAL_COLUMNS) {
                scanCursor = 0;
                anchorX = playerBlockX;
                anchorZ = playerBlockZ;
            }

            int offsetX = (idx % SCAN_SPAN) - SCAN_RADIUS_BLOCKS;
            int offsetZ = (idx / SCAN_SPAN) - SCAN_RADIUS_BLOCKS;
            int worldX = anchorX + offsetX;
            int worldZ = anchorZ + offsetZ;

            if (scanSingleColumn(world, chunkProvider, store, worldX, worldZ)) {
                scanned++;
            }
        }
    }

    private boolean scanSingleColumn(
            WorldClient world,
            IChunkProvider chunkProvider,
            MapRegionStore store,
            int worldX,
            int worldZ
    ) {
        int chunkX = worldX >> 4;
        int chunkZ = worldZ >> 4;
        if (!chunkProvider.chunkExists(chunkX, chunkZ)) {
            return false;
        }
        Chunk chunk = world.getChunkFromChunkCoords(chunkX, chunkZ);
        if (chunk == null || !chunk.isChunkLoaded || chunk.isEmpty()) {
            return false;
        }
        if (!BlockColorResolver.sampleColumn(world, chunk, worldX, worldZ, sampleBuffer)) {
            return false;
        }
        store.updateSample(worldX, worldZ, sampleBuffer.argb, sampleBuffer.heightY);
        return true;
    }
}
