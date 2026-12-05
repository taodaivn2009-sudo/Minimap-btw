package com.btwmap.client.storage;

import com.btwmap.client.mixin.MinecraftAccessor;
import net.minecraft.src.IntegratedServer;
import net.minecraft.src.Minecraft;
import net.minecraft.src.ServerData;
import net.minecraft.src.WorldClient;

import java.nio.file.Path;

/**
 * Resolves a stable, filesystem-safe storage directory per WorldName/ServerIP + DimensionID:
 *   <mcDataDir>/btw-map-data/<sp_worldName OR mp_serverIP>/dim_<dimensionId>/
 */
public final class WorldContextResolver {
    private WorldContextResolver() {
    }

    public static final class WorldContext {
        public final String storageKey;
        public final int dimensionId;
        public final Path directory;

        public WorldContext(String storageKey, int dimensionId, Path directory) {
            this.storageKey = storageKey;
            this.dimensionId = dimensionId;
            this.directory = directory;
        }

        public boolean matches(String otherKey, int otherDim) {
            return this.dimensionId == otherDim && this.storageKey.equals(otherKey);
        }
    }

    public static WorldContext resolve(Minecraft mc) {
        if (mc == null || mc.theWorld == null) {
            return null;
        }
        WorldClient world = mc.theWorld;
        int dimId = (world.provider != null) ? world.provider.dimensionId : 0;
        String worldKey = resolveWorldOrServerKey(mc, world);
        Path baseDir = mc.mcDataDir.toPath()
                .resolve("btw-map-data")
                .resolve(worldKey)
                .resolve("dim_" + dimId);
        return new WorldContext(worldKey, dimId, baseDir);
    }

    public static String resolveDimensionDisplayName(WorldClient world) {
        if (world == null || world.provider == null) {
            return "Overworld";
        }
        int dim = world.provider.dimensionId;
        if (dim == 0) return "Overworld";
        if (dim == -1) return "Nether";
        if (dim == 1) return "The End";
        String name = world.provider.getDimensionName();
        return (name != null && !name.isEmpty()) ? name : ("Dim " + dim);
    }

    private static String resolveWorldOrServerKey(Minecraft mc, WorldClient world) {
        if (mc.isSingleplayer()) {
            IntegratedServer integrated = mc.getIntegratedServer();
            if (integrated != null && integrated.getFolderName() != null && !integrated.getFolderName().isEmpty()) {
                return "sp_" + sanitizePathSegment(integrated.getFolderName());
            }
            if (world.getWorldInfo() != null && world.getWorldInfo().getWorldName() != null) {
                return "sp_" + sanitizePathSegment(world.getWorldInfo().getWorldName());
            }
            return "sp_local";
        }

        ServerData serverData = ((MinecraftAccessor) (Object) mc).btwMap$getCurrentServerData();
        if (serverData != null && serverData.serverIP != null && !serverData.serverIP.isEmpty()) {
            return "mp_" + sanitizePathSegment(serverData.serverIP);
        }
        if (world.getWorldInfo() != null && world.getWorldInfo().getWorldName() != null) {
            return "mp_" + sanitizePathSegment(world.getWorldInfo().getWorldName());
        }
        return "mp_unknown";
    }

    private static String sanitizePathSegment(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "default";
        }
        String sanitized = raw.trim().replaceAll("[^a-zA-Z0-9._-]", "_");
        if (sanitized.isEmpty() || ".".equals(sanitized) || "..".equals(sanitized)) {
            return "default";
        }
        if (sanitized.length() > 64) {
            sanitized = sanitized.substring(0, 64);
        }
        return sanitized;
    }
}
