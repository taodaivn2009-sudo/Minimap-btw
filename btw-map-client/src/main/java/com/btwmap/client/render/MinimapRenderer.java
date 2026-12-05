package com.btwmap.client.render;

import com.btwmap.client.config.ClientMapConfig;
import com.btwmap.client.network.TrackedPlayer;
import com.btwmap.client.scanner.EntityRadarCache;
import com.btwmap.client.storage.MapRegionStore;
import net.minecraft.src.Minecraft;
import net.minecraft.src.ScaledResolution;
import net.minecraft.src.Tessellator;
import org.lwjgl.opengl.GL11;

import java.util.List;

/**
 * Mali-G68 / GL4ES optimized Square Minimap renderer.
 * - Power-of-two 128x128 RGBA texture via MapGlTexture (glTexImage2D once, glTexSubImage2D rate-limited every 2-4 ticks)
 * - ZERO glPushAttrib/glPopAttrib, ZERO stencil buffer, ZERO shaders, ZERO per-frame buffer allocations
 * - Strict Tessellator batching: ALL animal dots + ALL player dots drawn in ONE single startDrawingQuads()..draw()
 * - Reads pre-cached EntityRadarCache only (never iterates world.loadedEntityList on the render thread)
 */
public final class MinimapRenderer {
    public static final int TEXTURE_SIZE = 128;
    private static final int UNEXPLORED_COLOR = 0xFF14181F;

    // Distinct marker colors
    public static final int COLOR_PLAYER_SERVER = 0xFFFFD166; // Warm Gold (server-synced)
    public static final int COLOR_PLAYER_LOCAL = 0xFF5CE1E6;  // Bright Cyan (local range)
    public static final int COLOR_ANIMAL = 0xFF7CFC66;        // Vivid Lime Green (passive animals)
    public static final int COLOR_DOT_OUTLINE = 0xFF0A0D12;

    private final ClientMapConfig config;
    private final int[] reusablePixelBuffer = new int[TEXTURE_SIZE * TEXTURE_SIZE];
    private MapGlTexture minimapTexture;

    private int lastCenterX = Integer.MIN_VALUE;
    private int lastCenterZ = Integer.MIN_VALUE;
    private long lastSourceRevision = -1L;
    private boolean lastWasCaveMode = false;
    private boolean dirty = true;
    private int ticksSinceLastUpload = 999;

    public MinimapRenderer(ClientMapConfig config) {
        this.config = config;
    }

    public void onClientTick() {
        if (ticksSinceLastUpload < 1000) {
            ticksSinceLastUpload++;
        }
    }

    public void markDirty() {
        this.dirty = true;
    }

    public void dispose() {
        if (minimapTexture != null) {
            minimapTexture.dispose();
            minimapTexture = null;
        }
        lastCenterX = Integer.MIN_VALUE;
        lastCenterZ = Integer.MIN_VALUE;
        lastSourceRevision = -1L;
        lastWasCaveMode = false;
        dirty = true;
        ticksSinceLastUpload = 999;
    }

    /**
     * Renders the square minimap on the HUD using either the surface region store or
     * a real-time Cave Mode pixel source (when cavePixels != null).
     */
    public void renderHud(
            Minecraft mc,
            MapRegionStore surfaceStore,
            int[] cavePixelsOrNull,
            long caveRevision,
            boolean caveActive,
            EntityRadarCache radarCache
    ) {
        if (mc == null || mc.theWorld == null || mc.thePlayer == null || surfaceStore == null) {
            return;
        }
        if (!config.isMinimapEnabled() || mc.gameSettings.hideGUI || mc.currentScreen != null) {
            return;
        }

        if (minimapTexture == null) {
            minimapTexture = new MapGlTexture(TEXTURE_SIZE, TEXTURE_SIZE);
            dirty = true;
        }

        double playerX = mc.thePlayer.posX;
        double playerZ = mc.thePlayer.posZ;
        int centerBlockX = (int) Math.floor(playerX);
        int centerBlockZ = (int) Math.floor(playerZ);
        float zoom = config.getMinimapZoom();

        // Check whether CPU pixel buffer needs rebuilding and GPU upload is allowed by tick budget
        long sourceRevision = caveActive ? caveRevision : surfaceStore.getDataVersion();
        if (caveActive != lastWasCaveMode
                || centerBlockX != lastCenterX
                || centerBlockZ != lastCenterZ
                || sourceRevision != lastSourceRevision) {
            dirty = true;
        }

        int uploadInterval = config.getMinimapUploadIntervalTicks();
        if (dirty && (!minimapTexture.isAllocatedOnGpu() || ticksSinceLastUpload >= uploadInterval)) {
            if (caveActive && cavePixelsOrNull != null && cavePixelsOrNull.length == TEXTURE_SIZE * TEXTURE_SIZE) {
                System.arraycopy(cavePixelsOrNull, 0, reusablePixelBuffer, 0, reusablePixelBuffer.length);
            } else {
                fillSurfacePixels(surfaceStore, centerBlockX, centerBlockZ);
            }
            minimapTexture.uploadArgbPixels(reusablePixelBuffer);
            lastCenterX = centerBlockX;
            lastCenterZ = centerBlockZ;
            lastSourceRevision = sourceRevision;
            lastWasCaveMode = caveActive;
            dirty = false;
            ticksSinceLastUpload = 0;
        }

        ScaledResolution res = new ScaledResolution(mc.gameSettings, mc.displayWidth, mc.displayHeight);
        int screenW = res.getScaledWidth();
        int size = config.getMinimapSize();
        int margin = config.getMinimapMargin();
        int x0 = screenW - size - margin;
        int y0 = margin;
        int x1 = x0 + size;
        int y1 = y0 + size;

        GL11.glPushMatrix();
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(false);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);

        Tessellator t = Tessellator.instance;

        // Draw Call 1: Border frame + optional coordinates backdrop batched into 1 quad draw
        int borderAccent = caveActive ? 0xEE5E81AC : 0xEE3B4252;
        int coordY = y1 + 4;
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        t.startDrawingQuads();
        addColorQuad(t, x0 - 2, y0 - 2, x1 + 2, y1 + 2, 0xCC0D1117);
        addColorQuad(t, x0 - 1, y0 - 1, x1 + 1, y1 + 1, borderAccent);
        if (config.isShowCoordinates()) {
            addColorQuad(t, x0 - 1, coordY - 1, x1 + 1, coordY + 10, 0x990D1117);
        }
        t.draw();

        // Draw Call 2: Minimap texture quad
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, minimapTexture.getGlTextureId());

        double blocksShown = TEXTURE_SIZE / zoom;
        double halfSpanUv = (blocksShown * 0.5) / TEXTURE_SIZE;
        double subFracX = (playerX - lastCenterX) / TEXTURE_SIZE;
        double subFracZ = (playerZ - lastCenterZ) / TEXTURE_SIZE;

        double uMin = clamp01(0.5 - halfSpanUv + subFracX);
        double uMax = clamp01(0.5 + halfSpanUv + subFracX);
        double vMin = clamp01(0.5 - halfSpanUv + subFracZ);
        double vMax = clamp01(0.5 + halfSpanUv + subFracZ);

        t.startDrawingQuads();
        t.addVertexWithUV(x0, y1, 0.0, uMin, vMax);
        t.addVertexWithUV(x1, y1, 0.0, uMax, vMax);
        t.addVertexWithUV(x1, y0, 0.0, uMax, vMin);
        t.addVertexWithUV(x0, y0, 0.0, uMin, vMin);
        t.draw();

        // Draw Call 3: STRICT BATCHING - ALL animal dots + ALL player dots in ONE single draw call!
        if (radarCache != null && (config.isShowAnimalDots() || config.isShowPlayerDots())) {
            double pixelsPerBlock = size / blocksShown;
            double centerScreenX = x0 + size * 0.5;
            double centerScreenY = y0 + size * 0.5;
            double minX = x0 + 2.0;
            double maxX = x1 - 2.0;
            double minY = y0 + 2.0;
            double maxY = y1 - 2.0;

            boolean hasAnyDot = false;
            GL11.glDisable(GL11.GL_TEXTURE_2D);

            if (config.isShowAnimalDots()) {
                List<EntityRadarCache.AnimalPoint> animals = radarCache.getCachedAnimals();
                int count = animals.size();
                for (int i = 0; i < count; i++) {
                    EntityRadarCache.AnimalPoint animal = animals.get(i);
                    double dotX = centerScreenX + (animal.x - playerX) * pixelsPerBlock;
                    double dotY = centerScreenY + (animal.z - playerZ) * pixelsPerBlock;
                    if (dotX >= minX && dotX <= maxX && dotY >= minY && dotY <= maxY) {
                        if (!hasAnyDot) {
                            t.startDrawingQuads();
                            hasAnyDot = true;
                        }
                        addDotQuads(t, dotX, dotY, 1.6, COLOR_ANIMAL, COLOR_DOT_OUTLINE);
                    }
                }
            }

            if (config.isShowPlayerDots()) {
                List<TrackedPlayer> players = radarCache.getCachedPlayers();
                int count = players.size();
                for (int i = 0; i < count; i++) {
                    TrackedPlayer player = players.get(i);
                    double dotX = centerScreenX + (player.x - playerX) * pixelsPerBlock;
                    double dotY = centerScreenY + (player.z - playerZ) * pixelsPerBlock;
                    if (dotX >= minX && dotX <= maxX && dotY >= minY && dotY <= maxY) {
                        if (!hasAnyDot) {
                            t.startDrawingQuads();
                            hasAnyDot = true;
                        }
                        int fill = player.fromServerSync ? COLOR_PLAYER_SERVER : COLOR_PLAYER_LOCAL;
                        addDotQuads(t, dotX, dotY, 2.2, fill, COLOR_DOT_OUTLINE);
                    }
                }
            }

            if (hasAnyDot) {
                t.draw();
            }
        }

        // Draw Call 4: Self player directional arrow (outline + fill batched into ONE GL_TRIANGLES call)
        drawSelfArrowBatched(t, x0 + size * 0.5, y0 + size * 0.5, mc.thePlayer.rotationYaw, 4.2);

        // HUD Labels (N marker, optional CAVE indicator, optional coordinates)
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        int nWidth = mc.fontRenderer.getStringWidth("N");
        mc.fontRenderer.drawStringWithShadow("N", x0 + (size - nWidth) / 2, y0 + 2, 0xFFFF6B6B);

        if (caveActive) {
            mc.fontRenderer.drawStringWithShadow("CAVE", x0 + 3, y0 + 2, 0xFF88C0D0);
        }

        if (config.isShowCoordinates()) {
            String coords = centerBlockX + ", " + (int) Math.floor(mc.thePlayer.posY) + ", " + centerBlockZ;
            int cw = mc.fontRenderer.getStringWidth(coords);
            mc.fontRenderer.drawStringWithShadow(coords, x0 + (size - cw) / 2, coordY, 0xFFE5E9F0);
        }

        // Manually restore exact changed GL states (no glPushAttrib/glPopAttrib)
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDepthMask(true);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
        GL11.glPopMatrix();
    }

    private void fillSurfacePixels(MapRegionStore store, int centerX, int centerZ) {
        int half = TEXTURE_SIZE / 2;
        int startX = centerX - half;
        int startZ = centerZ - half;
        for (int pz = 0; pz < TEXTURE_SIZE; pz++) {
            int worldZ = startZ + pz;
            int rowOffset = pz * TEXTURE_SIZE;
            for (int px = 0; px < TEXTURE_SIZE; px++) {
                int argb = store.getPixelArgb(startX + px, worldZ);
                reusablePixelBuffer[rowOffset + px] = (argb != 0) ? argb : UNEXPLORED_COLOR;
            }
        }
    }

    /**
     * Appends an outlined square dot into an active Tessellator quad batch.
     */
    public static void addDotQuads(Tessellator t, double cx, double cy, double radius, int fillArgb, int borderArgb) {
        addColorQuad(t, cx - radius - 0.9, cy - radius - 0.9, cx + radius + 0.9, cy + radius + 0.9, borderArgb);
        addColorQuad(t, cx - radius, cy - radius, cx + radius, cy + radius, fillArgb);
    }

    /**
     * Appends a solid colored quad into an active Tessellator quad batch (ZERO draw calls inside loops).
     */
    public static void addColorQuad(Tessellator t, double x0, double y0, double x1, double y1, int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        t.setColorRGBA(r, g, b, a);
        t.addVertex(x0, y1, 0.0);
        t.addVertex(x1, y1, 0.0);
        t.addVertex(x1, y0, 0.0);
        t.addVertex(x0, y0, 0.0);
    }

    /**
     * Draws self player directional arrow (dark outline + bright inner triangle) in 1 single draw call.
     */
    public static void drawSelfArrowBatched(Tessellator t, double cx, double cy, float yawDegrees, double size) {
        double rad = Math.toRadians(yawDegrees);
        double dirX = -Math.sin(rad);
        double dirY = Math.cos(rad);
        double perpX = -dirY;
        double perpY = dirX;

        double tipX = cx + dirX * size * 1.35;
        double tipY = cy + dirY * size * 1.35;
        double leftX = cx - dirX * size * 0.85 + perpX * size * 0.85;
        double leftY = cy - dirY * size * 0.85 + perpY * size * 0.85;
        double rightX = cx - dirX * size * 0.85 - perpX * size * 0.85;
        double rightY = cy - dirY * size * 0.85 - perpY * size * 0.85;

        double outline = 1.28;
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        t.startDrawing(GL11.GL_TRIANGLES);
        t.setColorRGBA(10, 14, 20, 245);
        t.addVertex(cx + (tipX - cx) * outline, cy + (tipY - cy) * outline, 0.0);
        t.addVertex(cx + (leftX - cx) * outline, cy + (leftY - cy) * outline, 0.0);
        t.addVertex(cx + (rightX - cx) * outline, cy + (rightY - cy) * outline, 0.0);

        t.setColorRGBA(255, 255, 255, 255);
        t.addVertex(tipX, tipY, 0.0);
        t.addVertex(leftX, leftY, 0.0);
        t.addVertex(rightX, rightY, 0.0);
        t.draw();
    }

    public static void drawSolidRect(double x0, double y0, double x1, double y1, int argb) {
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        addColorQuad(t, x0, y0, x1, y1, argb);
        t.draw();
    }

    private static double clamp01(double v) {
        if (v < 0.0) return 0.0;
        if (v > 1.0) return 1.0;
        return v;
    }
}
