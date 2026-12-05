package com.btwmap.server.network;

import com.btwmap.server.config.ServerMapConfig;
import net.minecraft.server.MinecraftServer;
import net.minecraft.src.EntityPlayerMP;
import net.minecraft.src.NetServerHandler;
import net.minecraft.src.Packet250CustomPayload;
import net.minecraft.src.ServerConfigurationManager;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages opt-in client registrations and periodic dimension-scoped coordinate broadcasts.
 * Strictly server-safe: never references any client-only or OpenGL classes.
 */
public final class PlayerTrackerManager {
    private final ServerMapConfig config;
    private final Set<String> registeredPlayers = ConcurrentHashMap.newKeySet();
    private int tickAccumulator = 0;

    public PlayerTrackerManager(ServerMapConfig config) {
        this.config = config;
    }

    /**
     * Handles incoming Packet250CustomPayload from a client.
     *
     * @return true if the packet belonged to BTW Map and was consumed.
     */
    public boolean handleIncomingCustomPayload(NetServerHandler handler, Packet250CustomPayload packet) {
        if (handler == null || packet == null || packet.channel == null) {
            return false;
        }
        if (!ProtocolConstants.CHANNEL_HELLO.equals(packet.channel)) {
            return false;
        }
        EntityPlayerMP player = handler.playerEntity;
        if (player == null || player.username == null) {
            return true;
        }
        if (packet.data == null || packet.data.length < 4) {
            return true;
        }

        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(packet.data))) {
            int clientProtocolVersion = in.readInt();
            if (clientProtocolVersion == ProtocolConstants.PROTOCOL_VERSION) {
                registeredPlayers.add(player.username);
                if (config.isDebugLogging()) {
                    System.out.println("[BTW-Map-Server] Registered opt-in map client: "
                            + player.username + " (protocol v" + clientProtocolVersion + ")");
                }
            } else {
                registeredPlayers.remove(player.username);
                System.out.println("[BTW-Map-Server] Ignored client " + player.username
                        + " due to protocol mismatch (client=" + clientProtocolVersion
                        + ", server=" + ProtocolConstants.PROTOCOL_VERSION + ")");
            }
        } catch (IOException e) {
            if (config.isDebugLogging()) {
                System.err.println("[BTW-Map-Server] Malformed hello packet from "
                        + player.username + ": " + e.getMessage());
            }
        }
        return true;
    }

    public void unregisterPlayer(EntityPlayerMP player) {
        if (player != null && player.username != null) {
            boolean removed = registeredPlayers.remove(player.username);
            if (removed && config.isDebugLogging()) {
                System.out.println("[BTW-Map-Server] Unregistered disconnected client: " + player.username);
            }
        }
    }

    public void onServerTick(MinecraftServer server) {
        if (server == null || !config.isCoordinateSyncEnabled()) {
            return;
        }
        if (registeredPlayers.isEmpty()) {
            tickAccumulator = 0;
            return;
        }

        tickAccumulator++;
        if (tickAccumulator < config.getSyncIntervalTicks()) {
            return;
        }
        tickAccumulator = 0;

        ServerConfigurationManager scm = server.getConfigurationManager();
        if (scm == null || scm.playerEntityList == null || scm.playerEntityList.isEmpty()) {
            registeredPlayers.clear();
            return;
        }

        // Snapshot active players grouped by dimension
        Map<Integer, List<EntityPlayerMP>> byDimension = new HashMap<>();
        Set<String> activeNames = new java.util.HashSet<>();

        for (Object obj : scm.playerEntityList) {
            if (!(obj instanceof EntityPlayerMP)) {
                continue;
            }
            EntityPlayerMP player = (EntityPlayerMP) obj;
            if (player.username == null || player.playerNetServerHandler == null || player.playerNetServerHandler.connectionClosed) {
                continue;
            }
            activeNames.add(player.username);
            byDimension.computeIfAbsent(player.dimension, k -> new ArrayList<>()).add(player);
        }

        // Prune any stale names whose disconnect hook might have been skipped
        registeredPlayers.retainAll(activeNames);
        if (registeredPlayers.isEmpty()) {
            return;
        }

        // Build one serialized payload per dimension that has at least one opted-in recipient
        for (Map.Entry<Integer, List<EntityPlayerMP>> entry : byDimension.entrySet()) {
            int dimensionId = entry.getKey();
            List<EntityPlayerMP> dimPlayers = entry.getValue();

            List<EntityPlayerMP> recipients = new ArrayList<>();
            for (EntityPlayerMP p : dimPlayers) {
                if (registeredPlayers.contains(p.username)) {
                    recipients.add(p);
                }
            }
            if (recipients.isEmpty()) {
                continue;
            }

            byte[] payload = encodeDimensionPositions(dimensionId, dimPlayers);
            if (payload == null) {
                continue;
            }

            for (EntityPlayerMP recipient : recipients) {
                NetServerHandler netHandler = recipient.playerNetServerHandler;
                if (netHandler != null && !netHandler.connectionClosed) {
                    Packet250CustomPayload packet = new Packet250CustomPayload(ProtocolConstants.CHANNEL_POS, payload);
                    netHandler.sendPacketToPlayer(packet);
                }
            }
        }
    }

    private byte[] encodeDimensionPositions(int dimensionId, List<EntityPlayerMP> dimPlayers) {
        int limit = Math.min(dimPlayers.size(), config.getMaxPlayersPerPacket());
        ByteArrayOutputStream baos = new ByteArrayOutputStream(16 + limit * 32);
        try (DataOutputStream out = new DataOutputStream(baos)) {
            out.writeInt(ProtocolConstants.PROTOCOL_VERSION);
            out.writeInt(dimensionId);

            // Count entries that safely fit within Packet250CustomPayload limit
            List<EntityPlayerMP> included = new ArrayList<>(limit);
            int estimatedBytes = 10;
            for (int i = 0; i < limit; i++) {
                EntityPlayerMP p = dimPlayers.get(i);
                String name = sanitizeName(p.username);
                int entryBytes = 4 + 2 + name.length() * 3 + 12;
                if (estimatedBytes + entryBytes > ProtocolConstants.MAX_PAYLOAD_BYTES) {
                    break;
                }
                included.add(p);
                estimatedBytes += entryBytes;
            }

            out.writeShort(included.size());
            for (EntityPlayerMP p : included) {
                out.writeInt(p.entityId);
                out.writeUTF(sanitizeName(p.username));
                out.writeFloat((float) p.posX);
                out.writeFloat((float) p.posZ);
                out.writeFloat(p.rotationYaw);
            }
            out.flush();
            return baos.toByteArray();
        } catch (IOException e) {
            if (config.isDebugLogging()) {
                System.err.println("[BTW-Map-Server] Failed to serialize position packet: " + e.getMessage());
            }
            return null;
        }
    }

    private static String sanitizeName(String username) {
        if (username == null) {
            return "";
        }
        if (username.length() > ProtocolConstants.MAX_USERNAME_LEN) {
            return username.substring(0, ProtocolConstants.MAX_USERNAME_LEN);
        }
        return username;
    }
}
