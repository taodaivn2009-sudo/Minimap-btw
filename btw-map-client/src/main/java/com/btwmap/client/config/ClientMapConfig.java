package com.btwmap.client.config;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Client-side configuration stored in config/btw-map-client.properties.
 * Exposes all feature toggles, cave mode settings, and Mali-G68 / GL4ES performance budgets.
 */
public final class ClientMapConfig {
    public static final int CURRENT_CONFIG_VERSION = 2;

    private final Path filePath;
    private int configVersion = CURRENT_CONFIG_VERSION;

    // Feature toggles
    private boolean minimapEnabled = true;
    private boolean showPlayerDots = true;
    private boolean showAnimalDots = true;
    private CaveMode caveMode = CaveMode.AUTO;
    private boolean showCoordinates = true;
    private boolean showPlayerNamesOnWorldMap = true;

    // Minimap layout
    private int minimapSize = 112;
    private int minimapMargin = 8;
    private float minimapZoom = 1.0f;

    // Mali-G68 / GL4ES CPU, GPU & VRAM budgets
    private int surfaceScanColumnsPerTick = 24;   // Recommended 16-32
    private int caveScanColumnsPerTick = 12;      // Recommended 8-16
    private int caveScanRangeAbove = 6;           // playerY + 6
    private int caveScanRangeBelow = 8;           // playerY - 8
    private int minimapUploadIntervalTicks = 3;   // Upload glTexSubImage2D at most once every 2-4 ticks
    private int entityCacheIntervalTicks = 6;     // Scan loadedEntityList once every 5-10 ticks
    private int regionTextureCacheCapacity = 20;  // Strict VRAM LRU cap (16-25)
    private int regionDataCacheCapacity = 32;     // RAM LRU cap

    private ClientMapConfig(Path filePath) {
        this.filePath = filePath;
    }

    public static ClientMapConfig loadOrCreate(Path filePath) {
        ClientMapConfig cfg = new ClientMapConfig(filePath);
        cfg.load();
        cfg.save();
        return cfg;
    }

    public void load() {
        if (!Files.exists(filePath)) {
            return;
        }
        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(filePath)) {
            props.load(in);
            this.configVersion = parseInt(props.getProperty("configVersion"), CURRENT_CONFIG_VERSION, 1, 999);
            this.minimapEnabled = parseBoolean(props.getProperty("minimapEnabled"), true);
            this.showPlayerDots = parseBoolean(props.getProperty("showPlayerDots"), true);
            this.showAnimalDots = parseBoolean(props.getProperty("showAnimalDots"), true);
            this.caveMode = CaveMode.fromString(props.getProperty("caveMode"), CaveMode.AUTO);
            this.showCoordinates = parseBoolean(props.getProperty("showCoordinates"), true);
            this.showPlayerNamesOnWorldMap = parseBoolean(props.getProperty("showPlayerNamesOnWorldMap"), true);

            this.minimapSize = parseInt(props.getProperty("minimapSize"), 112, 64, 224);
            this.minimapMargin = parseInt(props.getProperty("minimapMargin"), 8, 2, 48);
            this.minimapZoom = parseFloat(props.getProperty("minimapZoom"), 1.0f, 0.5f, 2.0f);

            // Migrate legacy scanColumnsPerTick if upgrading from configVersion 1
            String surfaceScanProp = props.getProperty("surfaceScanColumnsPerTick");
            if (surfaceScanProp == null) {
                surfaceScanProp = props.getProperty("scanColumnsPerTick");
            }
            this.surfaceScanColumnsPerTick = parseInt(surfaceScanProp, 24, 8, 128);
            this.caveScanColumnsPerTick = parseInt(props.getProperty("caveScanColumnsPerTick"), 12, 4, 64);
            this.caveScanRangeAbove = parseInt(props.getProperty("caveScanRangeAbove"), 6, 2, 24);
            this.caveScanRangeBelow = parseInt(props.getProperty("caveScanRangeBelow"), 8, 2, 32);
            this.minimapUploadIntervalTicks = parseInt(props.getProperty("minimapUploadIntervalTicks"), 3, 2, 20);
            this.entityCacheIntervalTicks = parseInt(props.getProperty("entityCacheIntervalTicks"), 6, 5, 20);
            this.regionTextureCacheCapacity = parseInt(props.getProperty("regionTextureCacheCapacity"), 20, 8, 32);
            this.regionDataCacheCapacity = parseInt(props.getProperty("regionDataCacheCapacity"), 32, 8, 128);

            if (this.configVersion < CURRENT_CONFIG_VERSION) {
                this.configVersion = CURRENT_CONFIG_VERSION;
            }
        } catch (IOException e) {
            System.err.println("[BTW-Map-Client] Failed to load config " + filePath + ": " + e.getMessage());
        }
    }

    public void save() {
        Properties props = new Properties();
        props.setProperty("configVersion", Integer.toString(this.configVersion));
        props.setProperty("minimapEnabled", Boolean.toString(this.minimapEnabled));
        props.setProperty("showPlayerDots", Boolean.toString(this.showPlayerDots));
        props.setProperty("showAnimalDots", Boolean.toString(this.showAnimalDots));
        props.setProperty("caveMode", this.caveMode.name());
        props.setProperty("showCoordinates", Boolean.toString(this.showCoordinates));
        props.setProperty("showPlayerNamesOnWorldMap", Boolean.toString(this.showPlayerNamesOnWorldMap));
        props.setProperty("minimapSize", Integer.toString(this.minimapSize));
        props.setProperty("minimapMargin", Integer.toString(this.minimapMargin));
        props.setProperty("minimapZoom", Float.toString(this.minimapZoom));
        props.setProperty("surfaceScanColumnsPerTick", Integer.toString(this.surfaceScanColumnsPerTick));
        props.setProperty("caveScanColumnsPerTick", Integer.toString(this.caveScanColumnsPerTick));
        props.setProperty("caveScanRangeAbove", Integer.toString(this.caveScanRangeAbove));
        props.setProperty("caveScanRangeBelow", Integer.toString(this.caveScanRangeBelow));
        props.setProperty("minimapUploadIntervalTicks", Integer.toString(this.minimapUploadIntervalTicks));
        props.setProperty("entityCacheIntervalTicks", Integer.toString(this.entityCacheIntervalTicks));
        props.setProperty("regionTextureCacheCapacity", Integer.toString(this.regionTextureCacheCapacity));
        props.setProperty("regionDataCacheCapacity", Integer.toString(this.regionDataCacheCapacity));

        try {
            Path parent = filePath.getParent();
            if (parent != null && !Files.exists(parent)) {
                Files.createDirectories(parent);
            }
            try (OutputStream out = Files.newOutputStream(filePath)) {
                props.store(out, "BTW Map Client Configuration (MC 1.6.4 / BTW CE 3.1.1 - Mali-G68 / GL4ES Optimized)");
            }
        } catch (IOException e) {
            System.err.println("[BTW-Map-Client] Failed to save config " + filePath + ": " + e.getMessage());
        }
    }

    private static int parseInt(String value, int fallback, int min, int max) {
        if (value == null) return fallback;
        try {
            return Math.max(min, Math.min(max, Integer.parseInt(value.trim())));
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static float parseFloat(String value, float fallback, float min, float max) {
        if (value == null) return fallback;
        try {
            float parsed = Float.parseFloat(value.trim());
            if (Float.isNaN(parsed) || Float.isInfinite(parsed)) return fallback;
            return Math.max(min, Math.min(max, parsed));
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static boolean parseBoolean(String value, boolean fallback) {
        if (value == null) return fallback;
        String trimmed = value.trim().toLowerCase();
        if ("true".equals(trimmed)) return true;
        if ("false".equals(trimmed)) return false;
        return fallback;
    }

    public int getConfigVersion() {
        return configVersion;
    }

    public boolean isMinimapEnabled() {
        return minimapEnabled;
    }

    public void setMinimapEnabled(boolean minimapEnabled) {
        this.minimapEnabled = minimapEnabled;
        save();
    }

    public void toggleMinimap() {
        setMinimapEnabled(!this.minimapEnabled);
    }

    public boolean isShowPlayerDots() {
        return showPlayerDots;
    }

    public void setShowPlayerDots(boolean showPlayerDots) {
        this.showPlayerDots = showPlayerDots;
        save();
    }

    public void togglePlayerDots() {
        setShowPlayerDots(!this.showPlayerDots);
    }

    public boolean isShowAnimalDots() {
        return showAnimalDots;
    }

    public void setShowAnimalDots(boolean showAnimalDots) {
        this.showAnimalDots = showAnimalDots;
        save();
    }

    public void toggleAnimalDots() {
        setShowAnimalDots(!this.showAnimalDots);
    }

    public CaveMode getCaveMode() {
        return caveMode;
    }

    public void setCaveMode(CaveMode caveMode) {
        this.caveMode = (caveMode != null) ? caveMode : CaveMode.AUTO;
        save();
    }

    public CaveMode cycleCaveMode() {
        setCaveMode(this.caveMode.next());
        return this.caveMode;
    }

    public boolean isShowCoordinates() {
        return showCoordinates;
    }

    public boolean isShowPlayerNamesOnWorldMap() {
        return showPlayerNamesOnWorldMap;
    }

    public int getMinimapSize() {
        return minimapSize;
    }

    public int getMinimapMargin() {
        return minimapMargin;
    }

    public float getMinimapZoom() {
        return minimapZoom;
    }

    public int getSurfaceScanColumnsPerTick() {
        return surfaceScanColumnsPerTick;
    }

    public int getCaveScanColumnsPerTick() {
        return caveScanColumnsPerTick;
    }

    public int getCaveScanRangeAbove() {
        return caveScanRangeAbove;
    }

    public int getCaveScanRangeBelow() {
        return caveScanRangeBelow;
    }

    public int getMinimapUploadIntervalTicks() {
        return minimapUploadIntervalTicks;
    }

    public int getEntityCacheIntervalTicks() {
        return entityCacheIntervalTicks;
    }

    public int getRegionTextureCacheCapacity() {
        return regionTextureCacheCapacity;
    }

    public int getRegionDataCacheCapacity() {
        return regionDataCacheCapacity;
    }
}
