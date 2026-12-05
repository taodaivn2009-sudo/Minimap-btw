package com.btwmap.client.config;

/**
 * Minimap cave rendering modes.
 * AUTO: Automatically engages underground when under a solid ceiling.
 * ON: Always render cave slice on the minimap.
 * OFF: Always render surface map on the minimap.
 */
public enum CaveMode {
    AUTO,
    ON,
    OFF;

    public CaveMode next() {
        switch (this) {
            case AUTO:
                return ON;
            case ON:
                return OFF;
            case OFF:
            default:
                return AUTO;
        }
    }

    public static CaveMode fromString(String value, CaveMode fallback) {
        if (value == null) {
            return fallback;
        }
        String normalized = value.trim().toUpperCase();
        for (CaveMode mode : values()) {
            if (mode.name().equals(normalized)) {
                return mode;
            }
        }
        return fallback;
    }
}
