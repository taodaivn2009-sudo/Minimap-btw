package com.btwmap.client.config;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Client-side configuration stored in config/btw-map-client.properties.
 * Automatically persists feature toggles and map preferences across restarts.
 */
public final class ClientMapConfig {
    public static final int CURRENT_CONFIG_VERSION = 1;

    private final Path filePath;
    private int configVersion = CURRENT_CONFIG_VERSION;
    private boolean minimapEnabled = true;
    private boolean showPlayerDots = true;
    private boolean showCoordinates = true;
    private boolean showPlayerNamesOnWorldMap = true;
    private int minimapSize = 112;
    private int minimapMargin = 8;
    private float minimapZoom = 1.0f;
    private int scanColumnsPerTick = 48;
    private int regionTextureCacheCapacity = 16;
    private int regionDataCacheCapacity = 32;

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
            this.showCoordinates = parseBoolean(props.getProperty("showCoordinates"), true);
            this.showPlayerNamesOnWorldMap = parseBoolean(props.getProperty("showPlayerNamesOnWorldMap"), true);
            this.minimapSize = parseInt(props.getProperty("minimapSize"), 112, 64, 224);
            this.minimapMargin = parseInt(props.getProperty("minimapMargin"), 8, 2, 48);
            this.minimapZoom = parseFloat(props.getProperty("minimapZoom"), 1.0f, 0.5f, 2.0f);
            this.scanColumnsPerTick = parseInt(props.getProperty("scanColumnsPerTick"), 48, 8, 256);
            this.regionTextureCacheCapacity = parseInt(props.getProperty("regionTextureCacheCapacity"), 16, 4, 64);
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
        props.setProperty("showCoordinates", Boolean.toString(this.showCoordinates));
        props.setProperty("showPlayerNamesOnWorldMap", Boolean.toString(this.showPlayerNamesOnWorldMap));
        props.setProperty("minimapSize", Integer.toString(this.minimapSize));
        props.setProperty("minimapMargin", Integer.toString(this.minimapMargin));
        props.setProperty("minimapZoom", Float.toString(this.minimapZoom));
        props.setProperty("scanColumnsPerTick", Integer.toString(this.scanColumnsPerTick));
        props.setProperty("regionTextureCacheCapacity", Integer.toString(this.regionTextureCacheCapacity));
        props.setProperty("regionDataCacheCapacity", Integer.toString(this.regionDataCacheCapacity));

        try {
            Path parent = filePath.getParent();
            if (parent != null && !Files.exists(parent)) {
                Files.createDirectories(parent);
            }
            try (OutputStream out = Files.newOutputStream(filePath)) {
                props.store(out, "BTW Map Client Configuration (MC 1.6.4 / BTW CE 3.1.1)");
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

    public int getScanColumnsPerTick() {
        return scanColumnsPerTick;
    }

    public int getRegionTextureCacheCapacity() {
        return regionTextureCacheCapacity;
    }

    public int getRegionDataCacheCapacity() {
        return regionDataCacheCapacity;
    }
}
