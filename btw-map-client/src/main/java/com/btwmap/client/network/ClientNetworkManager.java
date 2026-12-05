package com.btwmap.client.network;

import net.minecraft.src.EntityPlayer;
import net.minecraft.src.Minecraft;
import net.minecraft.src.NetClientHandler;
import net.minecraft.src.Packet250CustomPayload;
import net.minecraft.src.WorldClient;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Handles opt-in handshake with btw-map-server via Packet250CustomPayload and merges
 * server-wide coordinates with local client-loaded players seamlessly.
 */
public final class ClientNetworkManager {
    private static final long SERVER_SYNC_TIMEOUT_MS = 10_000L;

    private volatile List<TrackedPlayer> serverSyncedPlayers = Collections.emptyList();
    private volatile int syncedDimension = Integer.MIN_VALUE;
    private volatile long lastServerSyncTimeMs = 0L;
    private boolean handshakePending = false;
    private int handshakeDelayTicks = 0;

    public void onLogin() {
        this.serverSyncedPlayers = Collections.emptyList();
        this.syncedDimension = Integer.MIN_VALUE;
        this.lastServerSyncTimeMs = 0L;
        this.handshakePending = true;
        this.handshakeDelayTicks = 10;
    }

    public void onDisconnectOrWorldUnload() {
        this.serverSyncedPlayers = Collections.emptyList();
        this.syncedDimension = Integer.MIN_VALUE;
        this.lastServerSyncTimeMs = 0L;
        this.handshakePending = false;
        this.handshakeDelayTicks = 0;
    }

    public void onClientTick(Minecraft mc) {
        if (mc == null || mc.theWorld == null || mc.thePlayer == null) {
            return;
        }
        if (handshakePending) {
            if (handshakeDelayTicks > 0) {
                handshakeDelayTicks--;
                return;
            }
            NetClientHandler netHandler = mc.getNetHandler();
            if (netHandler != null) {
                sendHelloHandshake(netHandler);
                handshakePending = false;
            }
        }
    }

    public void sendHelloHandshake(NetClientHandler netHandler) {
        if (netHandler == null) {
            return;
        }
        ByteArrayOutputStream baos = new ByteArrayOutputStream(4);
        try (DataOutputStream out = new DataOutputStream(baos)) {
            out.writeInt(ClientProtocolConstants.PROTOCOL_VERSION);
            out.flush();
            Packet250CustomPayload packet = new Packet250CustomPayload(
                    ClientProtocolConstants.CHANNEL_HELLO,
                    baos.toByteArray()
            );
            netHandler.addToSendQueue(packet);
        } catch (IOException e) {
            System.err.println("[BTW-Map-Client] Failed to send handshake packet: " + e.getMessage());
        }
    }

    /**
     * Handles incoming custom payload packets on the client.
     *
     * @return true if the packet belonged to BTW Map and was consumed.
     */
    public boolean handleIncomingCustomPayload(Packet250CustomPayload packet) {
        if (packet == null || packet.channel == null) {
            return false;
        }
        if (!ClientProtocolConstants.CHANNEL_POS.equals(packet.channel)) {
            return false;
        }
        if (packet.data == null || packet.data.length < 10) {
            return true;
        }

        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(packet.data))) {
            int protocolVersion = in.readInt();
            if (protocolVersion != ClientProtocolConstants.PROTOCOL_VERSION) {
                return true;
            }
            int dimensionId = in.readInt();
            int count = in.readUnsignedShort();
            List<TrackedPlayer> parsed = new ArrayList<>(Math.min(count, 256));
            for (int i = 0; i < count; i++) {
                int entityId = in.readInt();
                String username = in.readUTF();
                float x = in.readFloat();
                float z = in.readFloat();
                float yaw = in.readFloat();
                parsed.add(new TrackedPlayer(entityId, username, x, z, yaw, true));
            }
            this.syncedDimension = dimensionId;
            this.serverSyncedPlayers = Collections.unmodifiableList(parsed);
            this.lastServerSyncTimeMs = System.currentTimeMillis();
        } catch (IOException e) {
            System.err.println("[BTW-Map-Client] Malformed position packet: " + e.getMessage());
        }
        return true;
    }

    public boolean isServerSyncActive(int currentDimension) {
        long now = System.currentTimeMillis();
        return this.lastServerSyncTimeMs > 0L
                && (now - this.lastServerSyncTimeMs) <= SERVER_SYNC_TIMEOUT_MS
                && this.syncedDimension == currentDimension;
    }

    /**
     * Returns all other players in the current dimension.
     * Local client entities have smooth per-frame coordinates and override slower server
     * snapshots for nearby players; distant players come from btw-map-server when available.
     */
    public List<TrackedPlayer> collectOtherPlayers(Minecraft mc) {
        if (mc == null || mc.theWorld == null || mc.thePlayer == null) {
            return Collections.emptyList();
        }
        WorldClient world = mc.theWorld;
        String selfName = mc.thePlayer.username;
        int currentDim = world.provider != null ? world.provider.dimensionId : mc.thePlayer.dimension;

        Map<String, TrackedPlayer> merged = new LinkedHashMap<>();

        if (isServerSyncActive(currentDim)) {
            for (TrackedPlayer remote : this.serverSyncedPlayers) {
                if (remote.username == null || remote.username.equals(selfName)) {
                    continue;
                }
                merged.put(remote.username, remote);
            }
        }

        if (world.playerEntities != null) {
            for (Object obj : world.playerEntities) {
                if (!(obj instanceof EntityPlayer)) {
                    continue;
                }
                EntityPlayer other = (EntityPlayer) obj;
                if (other == mc.thePlayer || other.isDead || other.username == null || other.username.equals(selfName)) {
                    continue;
                }
                // Local entity coordinates are interpolated every tick, so prefer them when in render range
                merged.put(other.username, new TrackedPlayer(
                        other.entityId,
                        other.username,
                        other.posX,
                        other.posZ,
                        other.rotationYaw,
                        false
                ));
            }
        }

        return new ArrayList<>(merged.values());
    }
}
