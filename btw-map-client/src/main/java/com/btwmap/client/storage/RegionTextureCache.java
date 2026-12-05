package com.btwmap.client.storage;

import com.btwmap.client.config.ClientMapConfig;
import net.minecraft.src.DynamicTexture;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Strict LRU cache for 512x512 region DynamicTextures in GPU VRAM.
 * Automatically calls DynamicTexture.unloadGLTexture() on eviction or clear to prevent VRAM leaks.
 */
public final class RegionTextureCache {
    private static final class CachedRegionTexture {
        final DynamicTexture texture;
        long uploadedRevision;

        CachedRegionTexture(DynamicTexture texture, long uploadedRevision) {
            this.texture = texture;
            this.uploadedRevision = uploadedRevision;
        }
    }

    private final int maxEntries;
    private final LinkedHashMap<RegionKey, CachedRegionTexture> lruCache;

    public RegionTextureCache(ClientMapConfig config) {
        this.maxEntries = Math.max(4, config.getRegionTextureCacheCapacity());
        this.lruCache = new LinkedHashMap<>(maxEntries + 2, 0.75f, true);
    }

    /**
     * Returns a GL texture ID for the given RegionData, uploading pixels only if newly cached
     * or if the region's revision changed since the last upload.
     * MUST be called on the OpenGL render thread.
     */
    public int getOrUploadGlTexture(RegionData region) {
        if (region == null) {
            return -1;
        }
        RegionKey key = region.getKey();
        CachedRegionTexture entry = lruCache.get(key);
        if (entry == null) {
            evictIfNeeded();
            DynamicTexture dynTex = new DynamicTexture(RegionData.REGION_SIZE, RegionData.REGION_SIZE);
            copyAndUpload(dynTex, region.getArgbPixels());
            entry = new CachedRegionTexture(dynTex, region.getRevision());
            lruCache.put(key, entry);
        } else if (entry.uploadedRevision != region.getRevision()) {
            copyAndUpload(entry.texture, region.getArgbPixels());
            entry.uploadedRevision = region.getRevision();
        }
        return entry.texture.getGlTextureId();
    }

    public int getActiveTextureCount() {
        return lruCache.size();
    }

    public int getMaxCapacity() {
        return maxEntries;
    }

    /**
     * Releases all cached GPU textures cleanly. MUST be called on the OpenGL thread.
     */
    public void clearAndUnloadAll() {
        for (CachedRegionTexture entry : lruCache.values()) {
            if (entry != null && entry.texture != null) {
                entry.texture.unloadGLTexture();
            }
        }
        lruCache.clear();
    }

    private void evictIfNeeded() {
        while (lruCache.size() >= maxEntries) {
            Iterator<Map.Entry<RegionKey, CachedRegionTexture>> it = lruCache.entrySet().iterator();
            if (!it.hasNext()) {
                break;
            }
            Map.Entry<RegionKey, CachedRegionTexture> eldest = it.next();
            it.remove();
            CachedRegionTexture evicted = eldest.getValue();
            if (evicted != null && evicted.texture != null) {
                evicted.texture.unloadGLTexture();
            }
        }
    }

    private static void copyAndUpload(DynamicTexture dynTex, int[] sourcePixels) {
        int[] dest = dynTex.getTextureData();
        System.arraycopy(sourcePixels, 0, dest, 0, RegionData.PIXEL_COUNT);
        dynTex.updateDynamicTexture();
    }
}
