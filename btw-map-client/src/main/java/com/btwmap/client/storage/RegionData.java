package com.btwmap.client.storage;

/**
 * Holds 512x512 surface color (ARGB) and height values for a single map region.
 */
public final class RegionData {
    public static final int REGION_SHIFT = 9;
    public static final int REGION_SIZE = 1 << REGION_SHIFT; // 512
    public static final int REGION_MASK = REGION_SIZE - 1;   // 511
    public static final int PIXEL_COUNT = REGION_SIZE * REGION_SIZE;

    private final RegionKey key;
    private final int[] argbPixels;
    private final byte[] heights; // unsigned 0..255 stored in byte
    private boolean dirty;
    private long revision;

    public RegionData(RegionKey key) {
        this.key = key;
        this.argbPixels = new int[PIXEL_COUNT];
        this.heights = new byte[PIXEL_COUNT];
        this.dirty = false;
        this.revision = 1L;
    }

    public RegionData(RegionKey key, int[] argbPixels, byte[] heights) {
        this.key = key;
        this.argbPixels = argbPixels;
        this.heights = heights;
        this.dirty = false;
        this.revision = 1L;
    }

    public RegionKey getKey() {
        return key;
    }

    public int[] getArgbPixels() {
        return argbPixels;
    }

    public byte[] getHeights() {
        return heights;
    }

    public int getPixel(int localX, int localZ) {
        return argbPixels[(localZ << REGION_SHIFT) | localX];
    }

    public int getHeight(int localX, int localZ) {
        return heights[(localZ << REGION_SHIFT) | localX] & 0xFF;
    }

    public boolean setSample(int localX, int localZ, int argb, int heightY) {
        int idx = (localZ << REGION_SHIFT) | localX;
        byte hByte = (byte) (heightY & 0xFF);
        if (argbPixels[idx] == argb && heights[idx] == hByte) {
            return false;
        }
        argbPixels[idx] = argb;
        heights[idx] = hByte;
        dirty = true;
        revision++;
        return true;
    }

    public boolean isDirty() {
        return dirty;
    }

    public void clearDirty() {
        this.dirty = false;
    }

    public long getRevision() {
        return revision;
    }
}
