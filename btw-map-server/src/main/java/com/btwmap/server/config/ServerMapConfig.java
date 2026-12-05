package com.btwmap.server.config;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Server-side configuration stored in config/btw-map-server.properties.
 * Always includes configVersion for safe forward migrations.
 */
public final class ServerMapConfig {
    public static final int CURRENT_CONFIG_VERSION = 1;

    private final Path filePath;
    private int configVersion = CURRENT_CONFIG_VERSION;
    private boolean coordinateSyncEnabled = true;
    private int syncIntervalTicks = 20;
    private int maxPlayersPerPacket = 128;
    private boolean debugLogging = false;

    private ServerMapConfig(Path filePath) {
        this.filePath = filePath;
    }

    public static ServerMapConfig loadOrCreate(Path filePath) {
        ServerMapConfig cfg = new ServerMapConfig(filePath);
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
            this.coordinateSyncEnabled = parseBoolean(props.getProperty("enableCoordinateSync"), true);
            this.syncIntervalTicks = parseInt(props.getProperty("syncIntervalTicks"), 20, 5, 1200);
            this.maxPlayersPerPacket = parseInt(props.getProperty("maxPlayersPerPacket"), 128, 1, 512);
            this.debugLogging = parseBoolean(props.getProperty("debugLogging"), false);

            // Migrate forward if older version detected
            if (this.configVersion < CURRENT_CONFIG_VERSION) {
                this.configVersion = CURRENT_CONFIG_VERSION;
            }
        } catch (IOException e) {
            System.err.println("[BTW-Map-Server] Failed to read config " + filePath + ": " + e.getMessage());
        }
    }

    public void save() {
        Properties props = new Properties();
        props.setProperty("configVersion", Integer.toString(this.configVersion));
        props.setProperty("enableCoordinateSync", Boolean.toString(this.coordinateSyncEnabled));
        props.setProperty("syncIntervalTicks", Integer.toString(this.syncIntervalTicks));
        props.setProperty("maxPlayersPerPacket", Integer.toString(this.maxPlayersPerPacket));
        props.setProperty("debugLogging", Boolean.toString(this.debugLogging));

        try {
            Path parent = filePath.getParent();
            if (parent != null && !Files.exists(parent)) {
                Files.createDirectories(parent);
            }
            try (OutputStream out = Files.newOutputStream(filePath)) {
                props.store(out, "BTW Map Server Configuration (MC 1.6.4 / BTW CE 3.1.1)");
            }
        } catch (IOException e) {
            System.err.println("[BTW-Map-Server] Failed to save config " + filePath + ": " + e.getMessage());
        }
    }

    private static int parseInt(String value, int fallback, int min, int max) {
        if (value == null) return fallback;
        try {
            int parsed = Integer.parseInt(value.trim());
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

    public boolean isCoordinateSyncEnabled() {
        return coordinateSyncEnabled;
    }

    public int getSyncIntervalTicks() {
        return syncIntervalTicks;
    }

    public int getMaxPlayersPerPacket() {
        return maxPlayersPerPacket;
    }

    public boolean isDebugLogging() {
        return debugLogging;
    }
}
