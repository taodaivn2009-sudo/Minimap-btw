package com.btwmap.server.network;

/**
 * Shared wire protocol constants for BTW Map server-side networking.
 * Channel names must stay <= 20 characters for Minecraft 1.6.4 Packet250CustomPayload.
 */
public final class ProtocolConstants {
    public static final int PROTOCOL_VERSION = 1;
    public static final String CHANNEL_HELLO = "btwmap|hello";
    public static final String CHANNEL_POS = "btwmap|pos";
    public static final int MAX_PAYLOAD_BYTES = 30000;
    public static final int MAX_USERNAME_LEN = 32;

    private ProtocolConstants() {
    }
}
