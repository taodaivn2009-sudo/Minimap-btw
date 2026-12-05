package com.btwmap.client.scanner;

import com.btwmap.client.config.CaveMode;
import com.btwmap.client.config.ClientMapConfig;
import com.btwmap.client.render.MinimapRenderer;
import net.minecraft.src.BiomeGenBase;
import net.minecraft.src.Block;
import net.minecraft.src.Chunk;
import net.minecraft.src.IChunkProvider;
import net.minecraft.src.Material;
import net.minecraft.src.Minecraft;
import net.minecraft.src.WorldClient;

import java.util.Arrays;

/**
 * Minimap-only real-time Cave Mode scanner (NEVER writes to RegionStorageManager / World Map disk files).
 * - Supports AUTO / ON / OFF modes
 * - Anti-flicker solid ceiling detection in AUTO mode (ignores leaves, glass, torches, fences, vines, etc.)
 *   with hysteresis ticks so walking under trees/overhangs never causes flicker
 * - Budgeted vertical slice scan [playerY - rangeBelow .. playerY + rangeAbove] capped by caveScanColumnsPerTick
 * - Depth shading by (floorY - playerY) + pitch-dark solid rock walls (0xFF0A0C10) for instant tunnel legibility
 */
public final class CaveMapScanner {
    private static final int SIZE = MinimapRenderer.TEXTURE_SIZE; // 128
    private static final int HALF = SIZE / 2;
    private static final int TOTAL_PIXELS = SIZE * SIZE;

    private static final int COLOR_SOLID_ROCK = 0xFF0A0C10;
    private static final int COLOR_DEEP_ABYSS = 0xFF1A2230;
    private static final int COLOR_LAVA_GLOW = 0xFFFF6A1A;
    private static final int COLOR_CAVE_WATER = 0xFF28559A;

    private static final int ENTER_CAVE_TICKS = 4;
    private static final int EXIT_CAVE_TICKS = 6;

    private final ClientMapConfig config;
    private final int[] pixelBuffer = new int[TOTAL_PIXELS];
    private final int[] shiftScratch = new int[TOTAL_PIXELS];

    private boolean caveActive = false;
    private int coveredTicks = 0;
    private int openSkyTicks = 0;

    private int centerBlockX = Integer.MIN_VALUE;
    private int centerBlockZ = Integer.MIN_VALUE;
    private int lastSlicePlayerY = Integer.MIN_VALUE;
    private int scanCursor = 0;
    private long revision = 0L;

    public CaveMapScanner(ClientMapConfig config) {
        this.config = config;
        Arrays.fill(pixelBuffer, COLOR_SOLID_ROCK);
    }

    public void reset() {
        this.caveActive = false;
        this.coveredTicks = 0;
        this.openSkyTicks = 0;
        this.centerBlockX = Integer.MIN_VALUE;
        this.centerBlockZ = Integer.MIN_VALUE;
        this.lastSlicePlayerY = Integer.MIN_VALUE;
        this.scanCursor = 0;
        Arrays.fill(pixelBuffer, COLOR_SOLID_ROCK);
        this.revision++;
    }

    public boolean isCaveActive() {
        return caveActive;
    }

    public int[] getPixels() {
        return pixelBuffer;
    }

    public long getRevision() {
        return revision;
    }

    public void tick(Minecraft mc) {
        if (mc == null || mc.theWorld == null || mc.thePlayer == null) {
            caveActive = false;
            return;
        }
        if (!config.isMinimapEnabled()) {
            return;
        }

        WorldClient world = mc.theWorld;
        IChunkProvider chunkProvider = world.getChunkProvider();
        if (chunkProvider == null) {
            return;
        }

        int playerX = (int) Math.floor(mc.thePlayer.posX);
        int playerY = (int) Math.floor(mc.thePlayer.posY);
        int playerZ = (int) Math.floor(mc.thePlayer.posZ);

        boolean wasActive = caveActive;
        updateCaveActivationState(world, chunkProvider, playerX, playerY, playerZ);
        if (!caveActive) {
            return;
        }

        if (!wasActive || centerBlockX == Integer.MIN_VALUE) {
            Arrays.fill(pixelBuffer, COLOR_SOLID_ROCK);
            centerBlockX = playerX;
            centerBlockZ = playerZ;
            lastSlicePlayerY = playerY;
            scanCursor = 0;
            revision++;
        } else if (playerX != centerBlockX || playerZ != centerBlockZ) {
            shiftBufferInPlace(playerX - centerBlockX, playerZ - centerBlockZ);
            centerBlockX = playerX;
            centerBlockZ = playerZ;
            revision++;
        }

        if (Math.abs(playerY - lastSlicePlayerY) >= 2) {
            lastSlicePlayerY = playerY;
            scanCursor = 0;
        }

        int topY = Math.min(255, playerY + config.getCaveScanRangeAbove());
        int bottomY = Math.max(0, playerY - config.getCaveScanRangeBelow());
        boolean changed = false;

        // Keep immediate 5x5 area right around player always fresh
        for (int dz = -2; dz <= 2; dz++) {
            for (int dx = -2; dx <= 2; dx++) {
                int px = HALF + dx;
                int pz = HALF + dz;
                int color = sampleCaveColumn(world, chunkProvider, centerBlockX + dx, centerBlockZ + dz, playerY, topY, bottomY);
                int idx = pz * SIZE + px;
                if (pixelBuffer[idx] != color) {
                    pixelBuffer[idx] = color;
                    changed = true;
                }
            }
        }

        // Budgeted rolling scan across the 128x128 minimap slice (default 8-16 columns/tick)
        int budget = config.getCaveScanColumnsPerTick();
        int scanned = 0;
        int attempts = 0;
        int maxAttempts = budget * 2;

        while (scanned < budget && attempts < maxAttempts) {
            attempts++;
            int idx = scanCursor;
            scanCursor++;
            if (scanCursor >= TOTAL_PIXELS) {
                scanCursor = 0;
            }
            int px = idx % SIZE;
            int pz = idx / SIZE;
            int worldX = centerBlockX + (px - HALF);
            int worldZ = centerBlockZ + (pz - HALF);

            int chunkX = worldX >> 4;
            int chunkZ = worldZ >> 4;
            if (!chunkProvider.chunkExists(chunkX, chunkZ)) {
                continue;
            }

            int color = sampleCaveColumn(world, chunkProvider, worldX, worldZ, playerY, topY, bottomY);
            if (pixelBuffer[idx] != color) {
                pixelBuffer[idx] = color;
                changed = true;
            }
            scanned++;
        }

        if (changed) {
            revision++;
        }
    }

    private void updateCaveActivationState(
            WorldClient world,
            IChunkProvider chunkProvider,
            int playerX,
            int playerY,
            int playerZ
    ) {
        CaveMode mode = config.getCaveMode();
        if (mode == CaveMode.OFF) {
            caveActive = false;
            coveredTicks = 0;
            openSkyTicks = 0;
            return;
        }
        if (mode == CaveMode.ON) {
            caveActive = true;
            return;
        }

        // AUTO mode: always engage in Nether / no-sky dimensions
        if (world.provider != null && (world.provider.hasNoSky || world.provider.isHellWorld)) {
            caveActive = true;
            return;
        }

        // Check a 5-point cross overhead (0,0), (+-1,0), (0,+-1) for solid opaque ceiling blocks
        int coveredColumns = 0;
        if (hasSolidCeilingOverhead(world, chunkProvider, playerX, playerY, playerZ)) coveredColumns++;
        if (hasSolidCeilingOverhead(world, chunkProvider, playerX + 1, playerY, playerZ)) coveredColumns++;
        if (hasSolidCeilingOverhead(world, chunkProvider, playerX - 1, playerY, playerZ)) coveredColumns++;
        if (hasSolidCeilingOverhead(world, chunkProvider, playerX, playerY, playerZ + 1)) coveredColumns++;
        if (hasSolidCeilingOverhead(world, chunkProvider, playerX, playerY, playerZ - 1)) coveredColumns++;

        if (coveredColumns >= 4) {
            coveredTicks++;
            openSkyTicks = 0;
            if (!caveActive && coveredTicks >= ENTER_CAVE_TICKS) {
                caveActive = true;
            }
        } else if (coveredColumns <= 2) {
            openSkyTicks++;
            coveredTicks = 0;
            if (caveActive && openSkyTicks >= EXIT_CAVE_TICKS) {
                caveActive = false;
            }
        }
    }

    private boolean hasSolidCeilingOverhead(
            WorldClient world,
            IChunkProvider chunkProvider,
            int worldX,
            int playerY,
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
        int localX = worldX & 15;
        int localZ = worldZ & 15;
        int maxY = Math.min(255, Math.max(chunk.getHeightValue(localX, localZ), playerY + 2));

        for (int y = Math.max(0, playerY + 2); y <= maxY; y++) {
            int blockId = chunk.getBlockID(localX, y, localZ);
            if (isSolidCeilingBlock(blockId)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Strictly accepts solid opaque blocks for cave roof detection.
     * Excludes leaves, glass, torches, plants, vines, fences, webs, snow layers, water, etc.
     * so standing under trees or non-solid structures never triggers false cave flickering.
     */
    private static boolean isSolidCeilingBlock(int blockId) {
        if (blockId <= 0 || blockId >= Block.blocksList.length) {
            return false;
        }
        Block block = Block.blocksList[blockId];
        if (block == null) {
            return false;
        }
        Material mat = block.blockMaterial;
        if (mat == null
                || mat == Material.air
                || mat == Material.leaves
                || mat == Material.glass
                || mat == Material.plants
                || mat == Material.vine
                || mat == Material.circuits
                || mat == Material.web
                || mat == Material.snow
                || mat == Material.water
                || mat == Material.portal) {
            return false;
        }
        return block.isOpaqueCube() && Block.opaqueCubeLookup[blockId];
    }

    private int sampleCaveColumn(
            WorldClient world,
            IChunkProvider chunkProvider,
            int worldX,
            int worldZ,
            int playerY,
            int topY,
            int bottomY
    ) {
        int chunkX = worldX >> 4;
        int chunkZ = worldZ >> 4;
        if (!chunkProvider.chunkExists(chunkX, chunkZ)) {
            return COLOR_SOLID_ROCK;
        }
        Chunk chunk = world.getChunkFromChunkCoords(chunkX, chunkZ);
        if (chunk == null || !chunk.isChunkLoaded || chunk.isEmpty()) {
            return COLOR_SOLID_ROCK;
        }

        int localX = worldX & 15;
        int localZ = worldZ & 15;

        boolean foundOpenSpace = false;
        int floorBlockId = 0;
        int floorMeta = 0;
        int floorY = -1;
        boolean hitWater = false;
        boolean hitLava = false;

        for (int y = topY; y >= bottomY; y--) {
            int blockId = chunk.getBlockID(localX, y, localZ);
            if (isOpenCaveSpace(blockId)) {
                foundOpenSpace = true;
                continue;
            }

            if (!foundOpenSpace) {
                // Still inside solid ceiling rock above the cave cavity
                continue;
            }

            Block block = Block.blocksList[blockId];
            if (block == null) {
                continue;
            }
            Material mat = block.blockMaterial;
            if (mat == Material.lava) {
                hitLava = true;
                floorY = y;
                break;
            }
            if (mat == Material.water) {
                hitWater = true;
                floorY = y;
                break;
            }

            floorBlockId = blockId;
            floorMeta = chunk.getBlockMetadata(localX, y, localZ);
            floorY = y;
            break;
        }

        if (!foundOpenSpace) {
            // Completely solid rock column in [bottomY..topY] -> dark wall contrast
            return COLOR_SOLID_ROCK;
        }

        if (floorY < 0) {
            // Open air all the way down past bottomY -> deep pit/chasm
            return COLOR_DEEP_ABYSS;
        }

        int baseArgb;
        if (hitLava) {
            baseArgb = COLOR_LAVA_GLOW;
        } else if (hitWater) {
            baseArgb = COLOR_CAVE_WATER;
        } else {
            BiomeGenBase biome = null;
            try {
                biome = world.getBiomeGenForCoords(worldX, worldZ);
            } catch (Throwable ignored) {
            }
            int rgb = BlockColorResolver.resolveBlockRgb(floorBlockId, floorMeta, biome);
            baseArgb = 0xFF000000 | (rgb & 0x00FFFFFF);
        }

        // Depth shading strictly by (floorY - playerY)
        int deltaY = floorY - playerY;
        float shade;
        if (deltaY >= 0) {
            shade = Math.min(1.28f, 1.0f + deltaY * 0.055f);
        } else {
            shade = Math.max(0.38f, 1.0f + deltaY * 0.075f);
        }
        return BlockColorResolver.scaleRgb(baseArgb, shade);
    }

    private static boolean isOpenCaveSpace(int blockId) {
        if (blockId <= 0 || blockId >= Block.blocksList.length) {
            return true;
        }
        Block block = Block.blocksList[blockId];
        if (block == null) {
            return true;
        }
        Material mat = block.blockMaterial;
        if (mat == null || mat == Material.air || mat == Material.circuits || mat == Material.plants || mat == Material.vine) {
            return true;
        }
        if (mat == Material.water || mat == Material.lava) {
            return false;
        }
        // Treat non-opaque thin blocks (torches, rails, signs, cobwebs) as passable space above floor
        return !block.isOpaqueCube() && !mat.blocksMovement();
    }

    private void shiftBufferInPlace(int dx, int dz) {
        if (Math.abs(dx) >= SIZE || Math.abs(dz) >= SIZE) {
            Arrays.fill(pixelBuffer, COLOR_SOLID_ROCK);
            scanCursor = 0;
            return;
        }
        Arrays.fill(shiftScratch, COLOR_SOLID_ROCK);
        for (int z = 0; z < SIZE; z++) {
            int srcZ = z + dz;
            if (srcZ < 0 || srcZ >= SIZE) continue;
            int dstRow = z * SIZE;
            int srcRow = srcZ * SIZE;
            for (int x = 0; x < SIZE; x++) {
                int srcX = x + dx;
                if (srcX < 0 || srcX >= SIZE) continue;
                shiftScratch[dstRow + x] = pixelBuffer[srcRow + srcX];
            }
        }
        System.arraycopy(shiftScratch, 0, pixelBuffer, 0, TOTAL_PIXELS);
    }
}
