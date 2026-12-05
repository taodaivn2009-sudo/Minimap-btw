package com.btwmap.client.scanner;

import com.btwmap.client.config.ClientMapConfig;
import com.btwmap.client.network.ClientNetworkManager;
import com.btwmap.client.network.TrackedPlayer;
import net.minecraft.src.Entity;
import net.minecraft.src.EntityAnimal;
import net.minecraft.src.EntityBat;
import net.minecraft.src.EntityItem;
import net.minecraft.src.EntityMob;
import net.minecraft.src.IMob;
import net.minecraft.src.Minecraft;
import net.minecraft.src.WorldClient;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Tick-throttled client-side Entity cache for both players and passive animals.
 * Scanning world.loadedEntityList ONLY happens once every N ticks (default 6 ticks,
 * configurable 5-20) so render frames NEVER iterate world entity lists or trigger GC churn.
 */
public final class EntityRadarCache {
    public static final class AnimalPoint {
        public final double x;
        public final double z;

        public AnimalPoint(double x, double z) {
            this.x = x;
            this.z = z;
        }
    }

    private final ClientMapConfig config;
    private List<TrackedPlayer> cachedPlayers = Collections.emptyList();
    private List<AnimalPoint> cachedAnimals = Collections.emptyList();
    private int tickCounter = 0;

    public EntityRadarCache(ClientMapConfig config) {
        this.config = config;
    }

    public void clear() {
        this.cachedPlayers = Collections.emptyList();
        this.cachedAnimals = Collections.emptyList();
        this.tickCounter = 0;
    }

    public void tick(Minecraft mc, ClientNetworkManager networkManager) {
        if (mc == null || mc.theWorld == null || mc.thePlayer == null) {
            clear();
            return;
        }

        int interval = config.getEntityCacheIntervalTicks();
        tickCounter++;
        if (tickCounter < interval && (!cachedPlayers.isEmpty() || !cachedAnimals.isEmpty() || tickCounter > 1)) {
            return;
        }
        tickCounter = 0;

        // 1. Refresh player snapshot (server-wide sync + local client players)
        if (config.isShowPlayerDots() && networkManager != null) {
            this.cachedPlayers = networkManager.collectOtherPlayers(mc);
        } else {
            this.cachedPlayers = Collections.emptyList();
        }

        // 2. Refresh client-only passive animal snapshot from world.loadedEntityList
        if (!config.isShowAnimalDots()) {
            this.cachedAnimals = Collections.emptyList();
            return;
        }

        WorldClient world = mc.theWorld;
        List<?> entities = world.loadedEntityList;
        if (entities == null || entities.isEmpty()) {
            this.cachedAnimals = Collections.emptyList();
            return;
        }

        List<AnimalPoint> animals = new ArrayList<>(32);
        int size = entities.size();
        for (int i = 0; i < size; i++) {
            Object obj = entities.get(i);
            if (!(obj instanceof Entity)) {
                continue;
            }
            Entity entity = (Entity) obj;
            if (entity.isDead) {
                continue;
            }
            if (isTrackablePassiveAnimal(entity)) {
                animals.add(new AnimalPoint(entity.posX, entity.posZ));
            }
        }
        this.cachedAnimals = animals;
    }

    /**
     * Strictly accepts passive land animals (EntityAnimal: cows, sheep, pigs, chickens, wolves, etc.)
     * while explicitly excluding hostile mobs (EntityMob/IMob), dropped items (EntityItem), and bats (EntityBat).
     */
    private static boolean isTrackablePassiveAnimal(Entity entity) {
        if (entity instanceof EntityMob || entity instanceof IMob) {
            return false;
        }
        if (entity instanceof EntityItem || entity instanceof EntityBat) {
            return false;
        }
        return entity instanceof EntityAnimal;
    }

    public List<TrackedPlayer> getCachedPlayers() {
        return cachedPlayers;
    }

    public List<AnimalPoint> getCachedAnimals() {
        return cachedAnimals;
    }
}
