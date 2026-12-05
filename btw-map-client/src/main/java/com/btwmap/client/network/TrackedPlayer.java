package com.btwmap.client.network;

/**
 * Immutable snapshot of a tracked player's position and heading.
 */
public final class TrackedPlayer {
    public final int entityId;
    public final String username;
    public final double x;
    public final double z;
    public final float yaw;
    public final boolean fromServerSync;

    public TrackedPlayer(int entityId, String username, double x, double z, float yaw, boolean fromServerSync) {
        this.entityId = entityId;
        this.username = username;
        this.x = x;
        this.z = z;
        this.yaw = yaw;
        this.fromServerSync = fromServerSync;
    }
}
