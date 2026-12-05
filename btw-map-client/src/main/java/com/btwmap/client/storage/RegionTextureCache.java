package com.btwmap.client.storage;

import com.btwmap.client.config.ClientMapConfig;
import com.btwmap.client.render.MapGlTexture;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Strict LRU cache for 512x512 region GPU textures (Mali-G68 / GL4ES optimized).
 * - Uses MapGlTexture (glTexImage2D once, glTexSubImage2D on dirty revision, GL_NEAREST, reusable ByteBuffer)
 * - Caps active VRAM tiles strictly to config.regionTextureCacheCapacity (default 20, range 8-32)
 * - Immediately calls glDeleteTextures via dispose() on LRU eviction or when WorldMapScreen closes
 */
public final class RegionTextureCache {
    private static final class CachedRegionTexture {
        final MapGlTexture texture;
        long uploadedRevision;

        CachedRegionTexture(MapGlTexture texture, long uploadedRevision) {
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
     * Returns a GL texture ID for the given RegionData, uploading pixels only on initial load
     * or when RegionData.getRevision() changed (using glTexSubImage2D).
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
            MapGlTexture glTex = new MapGlTexture(RegionData.REGION_SIZE, RegionData.REGION_SIZE);
            glTex.uploadArgbPixels(region.getArgbPixels());
            entry = new CachedRegionTexture(glTex, region.getRevision());
            lruCache.put(key, entry);
        } else if (entry.uploadedRevision != region.getRevision()) {
            entry.texture.uploadArgbPixels(region.getArgbPixels());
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
     * Immediately deletes all cached GL textures from VRAM.
     * Called on world switch, disconnect, AND when closing WorldMapScreen.
     */
    public void clearAndUnloadAll() {
        for (CachedRegionTexture entry : lruCache.values()) {
            if (entry != null && entry.texture != null) {
                entry.texture.dispose();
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
                evicted.texture.dispose();
            }
        }
    }
}
