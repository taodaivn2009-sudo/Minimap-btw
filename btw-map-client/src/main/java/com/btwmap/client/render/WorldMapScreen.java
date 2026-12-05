package com.btwmap.client.render;

import com.btwmap.client.config.ClientMapConfig;
import com.btwmap.client.input.MapKeyBindings;
import com.btwmap.client.network.ClientNetworkManager;
import com.btwmap.client.network.TrackedPlayer;
import com.btwmap.client.scanner.EntityRadarCache;
import com.btwmap.client.storage.RegionData;
import com.btwmap.client.storage.RegionKey;
import com.btwmap.client.storage.RegionStorageManager;
import com.btwmap.client.storage.RegionTextureCache;
import com.btwmap.client.storage.WorldContextResolver;
import net.minecraft.src.GuiButton;
import net.minecraft.src.GuiScreen;
import net.minecraft.src.Tessellator;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.util.List;

/**
 * Mali-G68 / GL4ES optimized Full-Screen World Map GuiScreen.
 * - Smooth mouse drag panning & cursor-anchored scroll-wheel zoom
 * - Strict Tessellator batching: ALL animal dots + ALL player dots in ONE draw call
 * - Reads EntityRadarCache only (never iterates world.loadedEntityList on render thread)
 * - Immediately releases all World Map GPU tile textures in onGuiClosed() to keep VRAM low
 */
public final class WorldMapScreen extends GuiScreen {
    private static final double MIN_ZOOM = 0.125;
    private static final double MAX_ZOOM = 8.0;

    private static final int BTN_CENTER = 1;
    private static final int BTN_ZOOM_IN = 2;
    private static final int BTN_ZOOM_OUT = 3;
    private static final int BTN_TOGGLE_MINIMAP = 4;
    private static final int BTN_TOGGLE_PLAYERS = 5;
    private static final int BTN_TOGGLE_ANIMALS = 6;
    private static final int BTN_CLOSE = 7;

    private final ClientMapConfig config;
    private final RegionStorageManager storageManager;
    private final RegionTextureCache textureCache;
    private final ClientNetworkManager networkManager;
    private final EntityRadarCache radarCache;

    private double cameraX;
    private double cameraZ;
    private double zoom = 1.0;
    private double targetZoom = 1.0;

    private boolean dragging = false;
    private int lastDragMouseX = 0;
    private int lastDragMouseY = 0;

    private GuiButton minimapButton;
    private GuiButton playersButton;
    private GuiButton animalsButton;

    public WorldMapScreen(
            ClientMapConfig config,
            RegionStorageManager storageManager,
            RegionTextureCache textureCache,
            ClientNetworkManager networkManager,
            EntityRadarCache radarCache,
            double initialX,
            double initialZ
    ) {
        this.config = config;
        this.storageManager = storageManager;
        this.textureCache = textureCache;
        this.networkManager = networkManager;
        this.radarCache = radarCache;
        this.cameraX = initialX;
        this.cameraZ = initialZ;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        this.buttonList.clear();
        int topY = 6;
        int x = 6;

        this.buttonList.add(new GuiButton(BTN_CENTER, x, topY, 48, 18, "Center"));
        x += 51;
        this.buttonList.add(new GuiButton(BTN_ZOOM_IN, x, topY, 18, 18, "+"));
        x += 20;
        this.buttonList.add(new GuiButton(BTN_ZOOM_OUT, x, topY, 18, 18, "-"));
        x += 22;

        this.minimapButton = new GuiButton(BTN_TOGGLE_MINIMAP, x, topY, 64, 18, getMinimapLabel());
        this.buttonList.add(this.minimapButton);
        x += 67;

        this.playersButton = new GuiButton(BTN_TOGGLE_PLAYERS, x, topY, 68, 18, getPlayersLabel());
        this.buttonList.add(this.playersButton);
        x += 71;

        this.animalsButton = new GuiButton(BTN_TOGGLE_ANIMALS, x, topY, 68, 18, getAnimalsLabel());
        this.buttonList.add(this.animalsButton);

        this.buttonList.add(new GuiButton(BTN_CLOSE, this.width - 48, topY, 42, 18, "Close"));
    }

    private String getMinimapLabel() {
        return "Map:" + (config.isMinimapEnabled() ? "ON" : "OFF");
    }

    private String getPlayersLabel() {
        return "Plr:" + (config.isShowPlayerDots() ? "ON" : "OFF");
    }

    private String getAnimalsLabel() {
        return "Ani:" + (config.isShowAnimalDots() ? "ON" : "OFF");
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button == null || !button.enabled) {
            return;
        }
        switch (button.id) {
            case BTN_CENTER:
                if (this.mc != null && this.mc.thePlayer != null) {
                    this.cameraX = this.mc.thePlayer.posX;
                    this.cameraZ = this.mc.thePlayer.posZ;
                }
                break;
            case BTN_ZOOM_IN:
                adjustZoom(1.4);
                break;
            case BTN_ZOOM_OUT:
                adjustZoom(1.0 / 1.4);
                break;
            case BTN_TOGGLE_MINIMAP:
                config.toggleMinimap();
                if (this.minimapButton != null) {
                    this.minimapButton.displayString = getMinimapLabel();
                }
                break;
            case BTN_TOGGLE_PLAYERS:
                config.togglePlayerDots();
                if (this.playersButton != null) {
                    this.playersButton.displayString = getPlayersLabel();
                }
                break;
            case BTN_TOGGLE_ANIMALS:
                config.toggleAnimalDots();
                if (this.animalsButton != null) {
                    this.animalsButton.displayString = getAnimalsLabel();
                }
                break;
            case BTN_CLOSE:
                this.mc.displayGuiScreen(null);
                break;
            default:
                break;
        }
    }

    @Override
    public void onGuiClosed() {
        super.onGuiClosed();
        // Immediately release World Map GPU textures to keep Mali-G68 VRAM footprint minimal
        if (textureCache != null) {
            textureCache.clearAndUnloadAll();
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE || keyCode == MapKeyBindings.OPEN_WORLD_MAP.keyCode) {
            this.mc.displayGuiScreen(null);
            return;
        }
        double panStep = 48.0 / this.zoom;
        if (keyCode == Keyboard.KEY_W || keyCode == Keyboard.KEY_UP) {
            this.cameraZ -= panStep;
        } else if (keyCode == Keyboard.KEY_S || keyCode == Keyboard.KEY_DOWN) {
            this.cameraZ += panStep;
        } else if (keyCode == Keyboard.KEY_A || keyCode == Keyboard.KEY_LEFT) {
            this.cameraX -= panStep;
        } else if (keyCode == Keyboard.KEY_D || keyCode == Keyboard.KEY_RIGHT) {
            this.cameraX += panStep;
        } else if (keyCode == Keyboard.KEY_EQUALS || keyCode == Keyboard.KEY_ADD) {
            adjustZoom(1.35);
        } else if (keyCode == Keyboard.KEY_MINUS || keyCode == Keyboard.KEY_SUBTRACT) {
            adjustZoom(1.0 / 1.35);
        } else if (keyCode == Keyboard.KEY_SPACE) {
            if (this.mc != null && this.mc.thePlayer != null) {
                this.cameraX = this.mc.thePlayer.posX;
                this.cameraZ = this.mc.thePlayer.posZ;
            }
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            int mouseX = Mouse.getEventX() * this.width / Math.max(1, this.mc.displayWidth);
            int mouseY = this.height - Mouse.getEventY() * this.height / Math.max(1, this.mc.displayHeight) - 1;
            double worldBeforeX = screenToWorldX(mouseX);
            double worldBeforeZ = screenToWorldZ(mouseY);

            double factor = wheel > 0 ? 1.28 : (1.0 / 1.28);
            this.targetZoom = clampZoom(this.targetZoom * factor);
            this.zoom = clampZoom(this.zoom * (wheel > 0 ? 1.15 : (1.0 / 1.15)));

            double worldAfterX = screenToWorldX(mouseX);
            double worldAfterZ = screenToWorldZ(mouseY);
            this.cameraX += (worldBeforeX - worldAfterX);
            this.cameraZ += (worldBeforeZ - worldAfterZ);
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        super.mouseClicked(mouseX, mouseY, button);
        if (button == 0 && mouseY > 28 && mouseY < this.height - 20) {
            this.dragging = true;
            this.lastDragMouseX = mouseX;
            this.lastDragMouseY = mouseY;
        }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        super.mouseClickMove(mouseX, mouseY, clickedMouseButton, timeSinceLastClick);
        if (this.dragging && clickedMouseButton == 0) {
            int dx = mouseX - this.lastDragMouseX;
            int dy = mouseY - this.lastDragMouseY;
            this.cameraX -= dx / this.zoom;
            this.cameraZ -= dy / this.zoom;
            this.lastDragMouseX = mouseX;
            this.lastDragMouseY = mouseY;
        }
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int which) {
        super.mouseMovedOrUp(mouseX, mouseY, which);
        if (which == 0) {
            this.dragging = false;
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        if (Math.abs(this.targetZoom - this.zoom) > 0.001) {
            this.zoom += (this.targetZoom - this.zoom) * 0.25;
        } else {
            this.zoom = this.targetZoom;
        }

        Tessellator t = Tessellator.instance;

        GL11.glPushMatrix();
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(false);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);

        // Background void fill
        MinimapRenderer.drawSolidRect(0, 0, this.width, this.height, 0xFF0E131A);

        // Visible 512x512 regions via LRU VRAM cache
        renderVisibleRegions(t);

        // Batched animal + player dots (1 quad draw call) + self arrow (1 triangle draw call)
        renderEntitiesBatched(t, mouseX, mouseY);

        // Top & bottom chrome bars batched into 1 single draw call
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        t.startDrawingQuads();
        MinimapRenderer.addColorQuad(t, 0, 0, this.width, 28, 0xDD0B0F15);
        MinimapRenderer.addColorQuad(t, 0, 28, this.width, 29, 0xFF2B3544);
        MinimapRenderer.addColorQuad(t, 0, this.height - 20, this.width, this.height, 0xDD0B0F15);
        MinimapRenderer.addColorQuad(t, 0, this.height - 21, this.width, this.height - 20, 0xFF2B3544);
        t.draw();

        // Status labels
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        int cursorWorldX = (int) Math.floor(screenToWorldX(mouseX));
        int cursorWorldZ = (int) Math.floor(screenToWorldZ(mouseY));
        String dimName = WorldContextResolver.resolveDimensionDisplayName(this.mc.theWorld);
        int currentDim = (this.mc.theWorld != null && this.mc.theWorld.provider != null)
                ? this.mc.theWorld.provider.dimensionId : 0;
        boolean serverSynced = networkManager != null && networkManager.isServerSyncActive(currentDim);
        String syncLabel = serverSynced ? "Server Sync" : "Local Only";

        String leftStatus = dimName + " | Cursor: " + cursorWorldX + ", " + cursorWorldZ
                + " | Zoom: " + String.format("%.2fx", this.zoom);
        this.fontRenderer.drawStringWithShadow(leftStatus, 8, this.height - 14, 0xFFE5E9F0);

        String rightStatus = syncLabel
                + " | VRAM: " + textureCache.getActiveTextureCount() + "/" + textureCache.getMaxCapacity();
        int rightW = this.fontRenderer.getStringWidth(rightStatus);
        this.fontRenderer.drawStringWithShadow(
                rightStatus,
                this.width - rightW - 8,
                this.height - 14,
                serverSynced ? 0xFF8BE9FD : 0xFFA3B1C6
        );

        // Manually restore exact changed GL states (no glPushAttrib/glPopAttrib)
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDepthMask(true);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
        GL11.glPopMatrix();

        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private void renderVisibleRegions(Tessellator t) {
        double minWorldX = screenToWorldX(0);
        double maxWorldX = screenToWorldX(this.width);
        double minWorldZ = screenToWorldZ(28);
        double maxWorldZ = screenToWorldZ(this.height - 20);

        int minRegionX = ((int) Math.floor(minWorldX)) >> RegionData.REGION_SHIFT;
        int maxRegionX = ((int) Math.floor(maxWorldX)) >> RegionData.REGION_SHIFT;
        int minRegionZ = ((int) Math.floor(minWorldZ)) >> RegionData.REGION_SHIFT;
        int maxRegionZ = ((int) Math.floor(maxWorldZ)) >> RegionData.REGION_SHIFT;

        int spanX = maxRegionX - minRegionX + 1;
        int spanZ = maxRegionZ - minRegionZ + 1;
        if (spanX * spanZ > 144) {
            return;
        }

        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);

        for (int rz = minRegionZ; rz <= maxRegionZ; rz++) {
            for (int rx = minRegionX; rx <= maxRegionX; rx++) {
                RegionKey key = new RegionKey(rx, rz);
                RegionData data = storageManager.getExistingRegion(key);
                if (data == null) {
                    continue;
                }
                int glTexId = textureCache.getOrUploadGlTexture(data);
                if (glTexId < 0) {
                    continue;
                }

                double worldX0 = rx << RegionData.REGION_SHIFT;
                double worldZ0 = rz << RegionData.REGION_SHIFT;
                double worldX1 = worldX0 + RegionData.REGION_SIZE;
                double worldZ1 = worldZ0 + RegionData.REGION_SIZE;

                double sx0 = worldToScreenX(worldX0);
                double sy0 = worldToScreenY(worldZ0);
                double sx1 = worldToScreenX(worldX1);
                double sy1 = worldToScreenY(worldZ1);

                GL11.glBindTexture(GL11.GL_TEXTURE_2D, glTexId);
                t.startDrawingQuads();
                t.addVertexWithUV(sx0, sy1, 0.0, 0.0, 1.0);
                t.addVertexWithUV(sx1, sy1, 0.0, 1.0, 1.0);
                t.addVertexWithUV(sx1, sy0, 0.0, 1.0, 0.0);
                t.addVertexWithUV(sx0, sy0, 0.0, 0.0, 0.0);
                t.draw();
            }
        }
    }

    private void renderEntitiesBatched(Tessellator t, int mouseX, int mouseY) {
        if (this.mc == null || this.mc.thePlayer == null) {
            return;
        }

        // Batch ALL animal dots + ALL player dots into ONE single Tessellator draw call
        boolean hasDots = false;
        GL11.glDisable(GL11.GL_TEXTURE_2D);

        if (radarCache != null && config.isShowAnimalDots()) {
            List<EntityRadarCache.AnimalPoint> animals = radarCache.getCachedAnimals();
            int count = animals.size();
            for (int i = 0; i < count; i++) {
                EntityRadarCache.AnimalPoint animal = animals.get(i);
                double sx = worldToScreenX(animal.x);
                double sy = worldToScreenY(animal.z);
                if (sx < -16 || sx > this.width + 16 || sy < 24 || sy > this.height - 16) {
                    continue;
                }
                if (!hasDots) {
                    t.startDrawingQuads();
                    hasDots = true;
                }
                MinimapRenderer.addDotQuads(t, sx, sy, 2.0, MinimapRenderer.COLOR_ANIMAL, MinimapRenderer.COLOR_DOT_OUTLINE);
            }
        }

        List<TrackedPlayer> players = (radarCache != null && config.isShowPlayerDots())
                ? radarCache.getCachedPlayers() : null;
        if (players != null) {
            int count = players.size();
            for (int i = 0; i < count; i++) {
                TrackedPlayer other = players.get(i);
                double sx = worldToScreenX(other.x);
                double sy = worldToScreenY(other.z);
                if (sx < -16 || sx > this.width + 16 || sy < 24 || sy > this.height - 16) {
                    continue;
                }
                if (!hasDots) {
                    t.startDrawingQuads();
                    hasDots = true;
                }
                int dotColor = other.fromServerSync
                        ? MinimapRenderer.COLOR_PLAYER_SERVER
                        : MinimapRenderer.COLOR_PLAYER_LOCAL;
                MinimapRenderer.addDotQuads(t, sx, sy, 3.0, dotColor, MinimapRenderer.COLOR_DOT_OUTLINE);
            }
        }

        if (hasDots) {
            t.draw();
        }

        // Self player directional arrow in 1 batched triangle call
        double selfSx = worldToScreenX(this.mc.thePlayer.posX);
        double selfSy = worldToScreenY(this.mc.thePlayer.posZ);
        if (selfSx >= -16 && selfSx <= this.width + 16 && selfSy >= 24 && selfSy <= this.height - 16) {
            MinimapRenderer.drawSelfArrowBatched(t, selfSx, selfSy, this.mc.thePlayer.rotationYaw, 5.5);
        }

        // Draw player name labels (tag backgrounds batched into 1 draw call, then strings)
        if (players != null && !players.isEmpty()) {
            boolean hasTagBoxes = false;
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            int count = players.size();
            for (int i = 0; i < count; i++) {
                TrackedPlayer other = players.get(i);
                if (other.username == null) continue;
                double sx = worldToScreenX(other.x);
                double sy = worldToScreenY(other.z);
                if (sx < -16 || sx > this.width + 16 || sy < 30 || sy > this.height - 20) continue;
                boolean hovered = Math.abs(mouseX - sx) <= 8 && Math.abs(mouseY - sy) <= 8;
                if (!config.isShowPlayerNamesOnWorldMap() && !hovered) continue;

                String label = hovered
                        ? (other.username + " (" + (int) Math.floor(other.x) + ", " + (int) Math.floor(other.z) + ")")
                        : other.username;
                int textW = this.fontRenderer.getStringWidth(label);
                int x0 = (int) Math.round(sx - textW * 0.5) - 2;
                int y0 = (int) Math.round(sy - 13);
                if (!hasTagBoxes) {
                    t.startDrawingQuads();
                    hasTagBoxes = true;
                }
                MinimapRenderer.addColorQuad(t, x0, y0, x0 + textW + 4, y0 + 10, 0xB80B0F15);
            }
            if (hasTagBoxes) {
                t.draw();
            }

            GL11.glEnable(GL11.GL_TEXTURE_2D);
            for (int i = 0; i < count; i++) {
                TrackedPlayer other = players.get(i);
                if (other.username == null) continue;
                double sx = worldToScreenX(other.x);
                double sy = worldToScreenY(other.z);
                if (sx < -16 || sx > this.width + 16 || sy < 30 || sy > this.height - 20) continue;
                boolean hovered = Math.abs(mouseX - sx) <= 8 && Math.abs(mouseY - sy) <= 8;
                if (!config.isShowPlayerNamesOnWorldMap() && !hovered) continue;

                String label = hovered
                        ? (other.username + " (" + (int) Math.floor(other.x) + ", " + (int) Math.floor(other.z) + ")")
                        : other.username;
                int textW = this.fontRenderer.getStringWidth(label);
                int x0 = (int) Math.round(sx - textW * 0.5);
                int y0 = (int) Math.round(sy - 12);
                this.fontRenderer.drawStringWithShadow(label, x0, y0, 0xFFFFFFFF);
            }
        }
    }

    private void adjustZoom(double multiplier) {
        this.targetZoom = clampZoom(this.targetZoom * multiplier);
    }

    private static double clampZoom(double value) {
        if (value < MIN_ZOOM) return MIN_ZOOM;
        if (value > MAX_ZOOM) return MAX_ZOOM;
        return value;
    }

    private double worldToScreenX(double worldX) {
        return (this.width * 0.5) + (worldX - this.cameraX) * this.zoom;
    }

    private double worldToScreenY(double worldZ) {
        return (this.height * 0.5) + (worldZ - this.cameraZ) * this.zoom;
    }

    private double screenToWorldX(double screenX) {
        return this.cameraX + (screenX - this.width * 0.5) / this.zoom;
    }

    private double screenToWorldZ(double screenY) {
        return this.cameraZ + (screenY - this.height * 0.5) / this.zoom;
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
