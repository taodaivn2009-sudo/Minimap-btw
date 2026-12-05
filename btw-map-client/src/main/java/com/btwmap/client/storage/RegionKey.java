package com.btwmap.client.storage;

/**
 * Immutable 512x512 region coordinate key.
 */
public final class RegionKey {
    public final int regionX;
    public final int regionZ;

    public RegionKey(int regionX, int regionZ) {
        this.regionX = regionX;
        this.regionZ = regionZ;
    }

    public static RegionKey fromBlockCoords(int blockX, int blockZ) {
        return new RegionKey(blockX >> 9, blockZ >> 9);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof RegionKey)) return false;
        RegionKey other = (RegionKey) o;
        return this.regionX == other.regionX && this.regionZ == other.regionZ;
    }

    @Override
    public int hashCode() {
        return 31 * regionX + regionZ;
    }

    @Override
    public String toString() {
        return "r." + regionX + "." + regionZ;
    }
}
