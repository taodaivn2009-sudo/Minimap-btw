package com.btwmap.client.storage;

import com.btwmap.client.scanner.BlockColorResolver;

/**
 * Storage contract for reading and writing sampled block surface pixels.
 * Upgraded in Stage 3 with full disk persistence and LRU GPU texture cache.
 */
public interface MapRegionStore {
    void updateSample(int blockX, int blockZ, int baseArgb, int heightY);

    int getPixelArgb(int blockX, int blockZ);

    int getHeightY(int blockX, int blockZ);

    long getDataVersion();

    /**
     * Helper applying north-neighbor height relief shading consistently.
     */
    default int shadeWithNorthNeighbor(int blockX, int blockZ, int baseArgb, int heightY) {
        int northPixel = getPixelArgb(blockX, blockZ - 1);
        int northHeight = (northPixel != 0) ? getHeightY(blockX, blockZ - 1) : -1;
        return BlockColorResolver.applyReliefShading(baseArgb, heightY, northHeight);
    }
}
