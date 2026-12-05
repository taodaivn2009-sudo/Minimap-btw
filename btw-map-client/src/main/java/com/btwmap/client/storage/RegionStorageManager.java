package com.btwmap.client.storage;

import com.btwmap.client.config.ClientMapConfig;
import net.minecraft.src.Minecraft;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Manages disk-persisted 512x512 map regions separated by WorldName/ServerIP + DimensionID.
 * Uses a bounded access-order LRU cache in RAM and flushes dirty regions cleanly on eviction,
 * periodic autosave ticks, dimension change, or world unload.
 */
public final class RegionStorageManager implements MapRegionStore {
    private static final int AUTOSAVE_INTERVAL_TICKS = 100; // Every ~5 seconds
    private static final int MAX_SAVES_PER_AUTOSAVE = 2;

    private final int maxRegionsInMemory;
    private final LinkedHashMap<RegionKey, RegionData> dataCache;
    private final Set<RegionKey> missingOnDisk = new HashSet<>();

    private WorldContextResolver.WorldContext currentContext;
    private long dataVersion = 0L;
    private int autosaveTickCounter = 0;

    public RegionStorageManager(ClientMapConfig config) {
        this.maxRegionsInMemory = Math.max(8, config.getRegionDataCacheCapacity());
        this.dataCache = new LinkedHashMap<>(maxRegionsInMemory + 4, 0.75f, true);
    }

    /**
     * Ensures storage matches the active world and dimension.
     *
     * @return true if the world/dimension context switched (callers should clear GPU texture cache).
     */
    public boolean ensureContext(Minecraft mc) {
        WorldContextResolver.WorldContext resolved = WorldContextResolver.resolve(mc);
        if (resolved == null) {
            if (currentContext != null) {
                flushAndClear();
                return true;
            }
            return false;
        }
        if (currentContext != null && currentContext.matches(resolved.storageKey, resolved.dimensionId)) {
            return false;
        }
        flushAndClear();
        this.currentContext = resolved;
        this.dataVersion++;
        return true;
    }

    public void tickAutosave() {
        if (currentContext == null) {
            return;
        }
        autosaveTickCounter++;
        if (autosaveTickCounter < AUTOSAVE_INTERVAL_TICKS) {
            return;
        }
        autosaveTickCounter = 0;

        int saved = 0;
        for (RegionData region : dataCache.values()) {
            if (region.isDirty()) {
                RegionFileIO.save(currentContext.directory, region);
                saved++;
                if (saved >= MAX_SAVES_PER_AUTOSAVE) {
                    break;
                }
            }
        }
    }

    public void saveAllDirty() {
        if (currentContext == null) {
            return;
        }
        for (RegionData region : dataCache.values()) {
            if (region.isDirty()) {
                RegionFileIO.save(currentContext.directory, region);
            }
        }
    }

    public void flushAndClear() {
        saveAllDirty();
        dataCache.clear();
        missingOnDisk.clear();
        currentContext = null;
        autosaveTickCounter = 0;
        dataVersion++;
    }

    public Path getCurrentDirectory() {
        return currentContext != null ? currentContext.directory : null;
    }

    /**
     * Loads a region from cache or disk if it exists, without creating an empty region file.
     * Used by WorldMapScreen when panning across explored and unexplored areas.
     */
    public RegionData getExistingRegion(RegionKey key) {
        if (currentContext == null || key == null) {
            return null;
        }
        RegionData cached = dataCache.get(key);
        if (cached != null) {
            return cached;
        }
        if (missingOnDisk.contains(key)) {
            return null;
        }
        RegionData loaded = RegionFileIO.load(currentContext.directory, key);
        if (loaded != null) {
            putInCache(key, loaded);
            return loaded;
        }
        missingOnDisk.add(key);
        return null;
    }

    private RegionData getOrCreateRegion(RegionKey key) {
        if (currentContext == null) {
            return null;
        }
        RegionData existing = getExistingRegion(key);
        if (existing != null) {
            return existing;
        }
        RegionData created = new RegionData(key);
        missingOnDisk.remove(key);
        putInCache(key, created);
        return created;
    }

    private void putInCache(RegionKey key, RegionData region) {
        while (dataCache.size() >= maxRegionsInMemory) {
            Iterator<Map.Entry<RegionKey, RegionData>> it = dataCache.entrySet().iterator();
            if (!it.hasNext()) {
                break;
            }
            Map.Entry<RegionKey, RegionData> eldest = it.next();
            it.remove();
            RegionData evicted = eldest.getValue();
            if (evicted != null && evicted.isDirty() && currentContext != null) {
                RegionFileIO.save(currentContext.directory, evicted);
            }
        }
        dataCache.put(key, region);
    }

    @Override
    public void updateSample(int blockX, int blockZ, int baseArgb, int heightY) {
        if (currentContext == null) {
            return;
        }
        RegionKey key = RegionKey.fromBlockCoords(blockX, blockZ);
        RegionData region = getOrCreateRegion(key);
        if (region == null) {
            return;
        }
        int localX = blockX & RegionData.REGION_MASK;
        int localZ = blockZ & RegionData.REGION_MASK;
        int shaded = shadeWithNorthNeighbor(blockX, blockZ, baseArgb, heightY);
        if (region.setSample(localX, localZ, shaded, heightY)) {
            dataVersion++;
        }
    }

    @Override
    public int getPixelArgb(int blockX, int blockZ) {
        RegionData region = getExistingRegion(RegionKey.fromBlockCoords(blockX, blockZ));
        if (region == null) {
            return 0;
        }
        return region.getPixel(blockX & RegionData.REGION_MASK, blockZ & RegionData.REGION_MASK);
    }

    @Override
    public int getHeightY(int blockX, int blockZ) {
        RegionData region = getExistingRegion(RegionKey.fromBlockCoords(blockX, blockZ));
        if (region == null) {
            return 0;
        }
        return region.getHeight(blockX & RegionData.REGION_MASK, blockZ & RegionData.REGION_MASK);
    }

    @Override
    public long getDataVersion() {
        return dataVersion;
    }
}
