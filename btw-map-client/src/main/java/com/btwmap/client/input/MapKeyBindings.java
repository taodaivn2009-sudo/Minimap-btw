package com.btwmap.client.input;

import com.btwmap.client.BtwMapClientMod;
import com.btwmap.client.config.ClientMapConfig;
import net.minecraft.src.KeyBinding;
import net.minecraft.src.Minecraft;
import org.lwjgl.input.Keyboard;

import java.util.Arrays;

/**
 * Registers customizable keybindings into Minecraft 1.6.4 Options -> Controls
 * and safely handles key presses only when no blocking GUI/chat screen is open.
 */
public final class MapKeyBindings {
    public static final String KEY_TOGGLE_MINIMAP_ID = "key.btwmap.toggle_minimap";
    public static final String KEY_TOGGLE_PLAYERS_ID = "key.btwmap.toggle_players";
    public static final String KEY_WORLD_MAP_ID = "key.btwmap.world_map";

    public static final KeyBinding TOGGLE_MINIMAP = new KeyBinding(KEY_TOGGLE_MINIMAP_ID, Keyboard.KEY_N);
    public static final KeyBinding TOGGLE_PLAYERS = new KeyBinding(KEY_TOGGLE_PLAYERS_ID, Keyboard.KEY_P);
    public static final KeyBinding OPEN_WORLD_MAP = new KeyBinding(KEY_WORLD_MAP_ID, Keyboard.KEY_M);

    private static Runnable worldMapOpener;

    private MapKeyBindings() {
    }

    public static void setWorldMapOpener(Runnable opener) {
        worldMapOpener = opener;
    }

    /**
     * Appends our three KeyBindings to GameSettings.keyBindings if not already present.
     */
    public static KeyBinding[] appendTo(KeyBinding[] existing) {
        if (existing == null) {
            return new KeyBinding[]{TOGGLE_MINIMAP, TOGGLE_PLAYERS, OPEN_WORLD_MAP};
        }
        for (KeyBinding kb : existing) {
            if (kb == TOGGLE_MINIMAP) {
                return existing;
            }
        }
        KeyBinding[] extended = Arrays.copyOf(existing, existing.length + 3);
        extended[existing.length] = TOGGLE_MINIMAP;
        extended[existing.length + 1] = TOGGLE_PLAYERS;
        extended[existing.length + 2] = OPEN_WORLD_MAP;
        return extended;
    }

    /**
     * Returns clean human-readable labels for Options -> Controls without requiring external lang packs.
     */
    public static String getDisplayLabel(String keyDescription) {
        if (KEY_TOGGLE_MINIMAP_ID.equals(keyDescription)) {
            return "BTW Map: Toggle Minimap";
        }
        if (KEY_TOGGLE_PLAYERS_ID.equals(keyDescription)) {
            return "BTW Map: Toggle Players";
        }
        if (KEY_WORLD_MAP_ID.equals(keyDescription)) {
            return "BTW Map: World Map";
        }
        return null;
    }

    public static void onClientTick(Minecraft mc) {
        if (mc == null || mc.theWorld == null || mc.thePlayer == null) {
            return;
        }
        // Strictly ignore key presses while chat, inventory, or any other screen is open
        if (mc.currentScreen != null) {
            // Drain queued press counts so keys pressed while in chat don't fire upon closing chat
            while (TOGGLE_MINIMAP.isPressed()) { /* drain */ }
            while (TOGGLE_PLAYERS.isPressed()) { /* drain */ }
            while (OPEN_WORLD_MAP.isPressed()) { /* drain */ }
            return;
        }

        ClientMapConfig config = BtwMapClientMod.getConfig();
        if (config == null) {
            return;
        }

        if (TOGGLE_MINIMAP.isPressed()) {
            config.toggleMinimap();
            if (mc.thePlayer != null) {
                mc.thePlayer.addChatMessage("[BTW Map] Minimap: " + (config.isMinimapEnabled() ? "ON" : "OFF"));
            }
        }

        if (TOGGLE_PLAYERS.isPressed()) {
            config.togglePlayerDots();
            if (mc.thePlayer != null) {
                mc.thePlayer.addChatMessage("[BTW Map] Player Dots: " + (config.isShowPlayerDots() ? "ON" : "OFF"));
            }
        }

        if (OPEN_WORLD_MAP.isPressed() && worldMapOpener != null) {
            worldMapOpener.run();
        }
    }
}
