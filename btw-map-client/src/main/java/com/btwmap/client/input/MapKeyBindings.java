package com.btwmap.client.input;

import com.btwmap.client.BtwMapClientMod;
import com.btwmap.client.config.CaveMode;
import com.btwmap.client.config.ClientMapConfig;
import net.minecraft.src.KeyBinding;
import net.minecraft.src.Minecraft;
import org.lwjgl.input.Keyboard;

import java.util.Arrays;

/**
 * Registers 5 customizable KeyBindings into Minecraft 1.6.4 Options -> Controls:
 *   1. Toggle Minimap (default N)
 *   2. Toggle Player Dots (default P)
 *   3. Toggle Animal Dots (default O)
 *   4. Cycle Cave Mode AUTO/ON/OFF (default C)
 *   5. Open/Close World Map (default M)
 * Strictly checks mc.currentScreen == null before activating any key.
 */
public final class MapKeyBindings {
    public static final String KEY_TOGGLE_MINIMAP_ID = "key.btwmap.toggle_minimap";
    public static final String KEY_TOGGLE_PLAYERS_ID = "key.btwmap.toggle_players";
    public static final String KEY_TOGGLE_ANIMALS_ID = "key.btwmap.toggle_animals";
    public static final String KEY_CYCLE_CAVE_MODE_ID = "key.btwmap.cycle_cave_mode";
    public static final String KEY_WORLD_MAP_ID = "key.btwmap.world_map";

    public static final KeyBinding TOGGLE_MINIMAP = new KeyBinding(KEY_TOGGLE_MINIMAP_ID, Keyboard.KEY_N);
    public static final KeyBinding TOGGLE_PLAYERS = new KeyBinding(KEY_TOGGLE_PLAYERS_ID, Keyboard.KEY_P);
    public static final KeyBinding TOGGLE_ANIMALS = new KeyBinding(KEY_TOGGLE_ANIMALS_ID, Keyboard.KEY_O);
    public static final KeyBinding CYCLE_CAVE_MODE = new KeyBinding(KEY_CYCLE_CAVE_MODE_ID, Keyboard.KEY_C);
    public static final KeyBinding OPEN_WORLD_MAP = new KeyBinding(KEY_WORLD_MAP_ID, Keyboard.KEY_M);

    private static Runnable worldMapOpener;

    private MapKeyBindings() {
    }

    public static void setWorldMapOpener(Runnable opener) {
        worldMapOpener = opener;
    }

    public static KeyBinding[] appendTo(KeyBinding[] existing) {
        if (existing == null) {
            return new KeyBinding[]{
                    TOGGLE_MINIMAP,
                    TOGGLE_PLAYERS,
                    TOGGLE_ANIMALS,
                    CYCLE_CAVE_MODE,
                    OPEN_WORLD_MAP
            };
        }
        for (KeyBinding kb : existing) {
            if (kb == TOGGLE_MINIMAP) {
                return existing;
            }
        }
        int base = existing.length;
        KeyBinding[] extended = Arrays.copyOf(existing, base + 5);
        extended[base] = TOGGLE_MINIMAP;
        extended[base + 1] = TOGGLE_PLAYERS;
        extended[base + 2] = TOGGLE_ANIMALS;
        extended[base + 3] = CYCLE_CAVE_MODE;
        extended[base + 4] = OPEN_WORLD_MAP;
        return extended;
    }

    public static String getDisplayLabel(String keyDescription) {
        if (KEY_TOGGLE_MINIMAP_ID.equals(keyDescription)) {
            return "BTW Map: Toggle Minimap";
        }
        if (KEY_TOGGLE_PLAYERS_ID.equals(keyDescription)) {
            return "BTW Map: Toggle Players";
        }
        if (KEY_TOGGLE_ANIMALS_ID.equals(keyDescription)) {
            return "BTW Map: Toggle Animals";
        }
        if (KEY_CYCLE_CAVE_MODE_ID.equals(keyDescription)) {
            return "BTW Map: Cave Mode";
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
        if (mc.currentScreen != null) {
            // Drain queued press counts so keys pressed during chat/GUI never fire after closing
            while (TOGGLE_MINIMAP.isPressed()) { /* drain */ }
            while (TOGGLE_PLAYERS.isPressed()) { /* drain */ }
            while (TOGGLE_ANIMALS.isPressed()) { /* drain */ }
            while (CYCLE_CAVE_MODE.isPressed()) { /* drain */ }
            while (OPEN_WORLD_MAP.isPressed()) { /* drain */ }
            return;
        }

        ClientMapConfig config = BtwMapClientMod.getConfig();
        if (config == null) {
            return;
        }

        if (TOGGLE_MINIMAP.isPressed()) {
            config.toggleMinimap();
            mc.thePlayer.addChatMessage("[BTW Map] Minimap: " + (config.isMinimapEnabled() ? "ON" : "OFF"));
        }

        if (TOGGLE_PLAYERS.isPressed()) {
            config.togglePlayerDots();
            mc.thePlayer.addChatMessage("[BTW Map] Player Dots: " + (config.isShowPlayerDots() ? "ON" : "OFF"));
        }

        if (TOGGLE_ANIMALS.isPressed()) {
            config.toggleAnimalDots();
            mc.thePlayer.addChatMessage("[BTW Map] Animal Dots: " + (config.isShowAnimalDots() ? "ON" : "OFF"));
        }

        if (CYCLE_CAVE_MODE.isPressed()) {
            CaveMode next = config.cycleCaveMode();
            mc.thePlayer.addChatMessage("[BTW Map] Cave Mode: " + next.name());
        }

        if (OPEN_WORLD_MAP.isPressed() && worldMapOpener != null) {
            worldMapOpener.run();
        }
    }
}
