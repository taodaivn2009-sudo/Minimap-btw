package com.btwmap.client.network;

/**
 * Client-side wire protocol constants matching btw-map-server.
 */
public final class ClientProtocolConstants {
    public static final int PROTOCOL_VERSION = 1;
    public static final String CHANNEL_HELLO = "btwmap|hello";
    public static final String CHANNEL_POS = "btwmap|pos";

    private ClientProtocolConstants() {
    }
}
