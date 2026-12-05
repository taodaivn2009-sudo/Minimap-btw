package com.btwmap.client.render;

import com.btwmap.client.config.ClientMapConfig;
import com.btwmap.client.network.ClientNetworkManager;
import com.btwmap.client.network.TrackedPlayer;
import com.btwmap.client.storage.MapRegionStore;
import net.minecraft.src.DynamicTexture;
import net.minecraft.src.Minecraft;
import net.minecraft.src.ScaledResolution;
import net.minecraft.src.Tessellator;
import org.lwjgl.opengl.GL11;

import java.util.List;

/**
 * Renders a crisp square minimap in the top-right corner of the HUD.
 * Uses pure GL11 + Tessellator (Minecraft 1.6.4) with NO stencil buffer and NO shaders,
 * ensuring safe rendering on desktop OpenGL and mobile GL4ES / OpenGL ES drivers.
 */
public final class MinimapRenderer {
    private static final int TEXTURE_SIZE = 128;
    private static final int UNEXPLORED_COLOR = 0xFF14181F;

    private final ClientMapConfig config;
    private DynamicTexture minimapTexture;
    private int lastCenterX = Integer.MIN_VALUE;
    private int lastCenterZ = Integer.MIN_VALUE;
    private long lastDataVersion = -1L;
    private long lastUploadMs = 0L;

    public MinimapRenderer(ClientMapConfig config) {
        this.config = config;
    }

    public void dispose() {
        if (minimapTexture != null) {
            minimapTexture.unloadGLTexture();
            minimapTexture = null;
        }
        lastCenterX = Integer.MIN_VALUE;
        lastCenterZ = Integer.MIN_VALUE;
        lastDataVersion = -1L;
    }

    public void renderHud(Minecraft mc, MapRegionStore store, ClientNetworkManager networkManager) {
        if (mc == null || mc.theWorld == null || mc.thePlayer == null || store == null) {
            return;
        }
        if (!config.isMinimapEnabled() || mc.gameSettings.hideGUI) {
            return;
        }
        // Hide HUD minimap when a fullscreen map or blocking GUI covers the screen
        if (mc.currentScreen != null) {
            return;
        }

        ensureTexture();

        double playerX = mc.thePlayer.posX;
        double playerZ = mc.thePlayer.posZ;
        int centerBlockX = (int) Math.floor(playerX);
        int centerBlockZ = (int) Math.floor(playerZ);
        float zoom = config.getMinimapZoom();

        refreshTextureIfNeeded(store, centerBlockX, centerBlockZ);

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

        // Outer border frame
        drawSolidRect(x0 - 2, y0 - 2, x1 + 2, y1 + 2, 0xCC0D1117);
        drawSolidRect(x0 - 1, y0 - 1, x1 + 1, y1 + 1, 0xEE3B4252);

        // Bind and draw minimap DynamicTexture (sharp nearest-neighbor filtering)
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, minimapTexture.getGlTextureId());
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);

        // Compute sub-block UV offset and zoom crop within the 128x128 texture
        double blocksShown = TEXTURE_SIZE / zoom;
        double halfSpanUv = (blocksShown * 0.5) / TEXTURE_SIZE;
        double subFracX = (playerX - centerBlockX) / TEXTURE_SIZE;
        double subFracZ = (playerZ - centerBlockZ) / TEXTURE_SIZE;

        double uMin = clamp01(0.5 - halfSpanUv + subFracX);
        double uMax = clamp01(0.5 + halfSpanUv + subFracX);
        double vMin = clamp01(0.5 - halfSpanUv + subFracZ);
        double vMax = clamp01(0.5 + halfSpanUv + subFracZ);

        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.addVertexWithUV(x0, y1, 0.0, uMin, vMax);
        t.addVertexWithUV(x1, y1, 0.0, uMax, vMax);
        t.addVertexWithUV(x1, y0, 0.0, uMax, vMin);
        t.addVertexWithUV(x0, y0, 0.0, uMin, vMin);
        t.draw();

        // Draw player dots strictly clipped inside the square minimap bounds
        if (config.isShowPlayerDots() && networkManager != null) {
            List<TrackedPlayer> others = networkManager.collectOtherPlayers(mc);
            double pixelsPerBlock = size / blocksShown;
            double centerScreenX = x0 + size * 0.5;
            double centerScreenY = y0 + size * 0.5;

            for (TrackedPlayer other : others) {
                double dx = (other.x - playerX) * pixelsPerBlock;
                double dz = (other.z - playerZ) * pixelsPerBlock;
                double dotX = centerScreenX + dx;
                double dotY = centerScreenY + dz;
                if (dotX >= x0 + 2 && dotX <= x1 - 2 && dotY >= y0 + 2 && dotY <= y1 - 2) {
                    int fillColor = other.fromServerSync ? 0xFFFFD166 : 0xFF5CE1E6;
                    drawPlayerDot(dotX, dotY, 2.2, fillColor, 0xFF0A0D12);
                }
            }
        }

        // Draw self player directional arrow at exact minimap center
        drawSelfArrow(x0 + size * 0.5, y0 + size * 0.5, mc.thePlayer.rotationYaw, 4.2);

        // Cardinal N indicator & optional coordinates readout
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        int nWidth = mc.fontRenderer.getStringWidth("N");
        mc.fontRenderer.drawStringWithShadow("N", x0 + (size - nWidth) / 2, y0 + 2, 0xFFFF6B6B);

        if (config.isShowCoordinates()) {
            String coords = centerBlockX + ", " + (int) Math.floor(mc.thePlayer.posY) + ", " + centerBlockZ;
            int cw = mc.fontRenderer.getStringWidth(coords);
            int cx = x0 + (size - cw) / 2;
            int cy = y1 + 4;
            drawSolidRect(x0 - 1, cy - 1, x1 + 1, cy + 10, 0x990D1117);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            mc.fontRenderer.drawStringWithShadow(coords, cx, cy, 0xFFE5E9F0);
        }

        GL11.glDepthMask(true);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
        GL11.glPopMatrix();
    }

    private void ensureTexture() {
        if (minimapTexture == null) {
            minimapTexture = new DynamicTexture(TEXTURE_SIZE, TEXTURE_SIZE);
        }
    }

    private void refreshTextureIfNeeded(MapRegionStore store, int centerX, int centerZ) {
        long now = System.currentTimeMillis();
        long currentVersion = store.getDataVersion();
        boolean moved = (centerX != lastCenterX || centerZ != lastCenterZ);
        boolean dataChanged = (currentVersion != lastDataVersion) && (now - lastUploadMs >= 100L);

        if (!moved && !dataChanged) {
            return;
        }

        int[] pixels = minimapTexture.getTextureData();
        int half = TEXTURE_SIZE / 2;
        int startX = centerX - half;
        int startZ = centerZ - half;

        for (int pz = 0; pz < TEXTURE_SIZE; pz++) {
            int worldZ = startZ + pz;
            int rowOffset = pz * TEXTURE_SIZE;
            for (int px = 0; px < TEXTURE_SIZE; px++) {
                int argb = store.getPixelArgb(startX + px, worldZ);
                pixels[rowOffset + px] = (argb != 0) ? argb : UNEXPLORED_COLOR;
            }
        }

        minimapTexture.updateDynamicTexture();
        lastCenterX = centerX;
        lastCenterZ = centerZ;
        lastDataVersion = currentVersion;
        lastUploadMs = now;
    }

    public static void drawPlayerDot(double cx, double cy, double radius, int fillArgb, int borderArgb) {
        drawSolidRect(cx - radius - 1.0, cy - radius - 1.0, cx + radius + 1.0, cy + radius + 1.0, borderArgb);
        drawSolidRect(cx - radius, cy - radius, cx + radius, cy + radius, fillArgb);
    }

    public static void drawSelfArrow(double cx, double cy, float yawDegrees, double size) {
        // In Minecraft 1.6.4: yaw 0 = +Z (South), 90 = -X (West), 180 = -Z (North), 270 = +X (East)
        // Map screen space: +X = East (right), +Y = South (down)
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

        GL11.glDisable(GL11.GL_TEXTURE_2D);
        Tessellator t = Tessellator.instance;

        // Dark outline triangle (slightly expanded)
        double outlineScale = 1.25;
        t.startDrawing(GL11.GL_TRIANGLES);
        t.setColorRGBA(12, 16, 22, 240);
        t.addVertex(cx + (tipX - cx) * outlineScale, cy + (tipY - cy) * outlineScale, 0.0);
        t.addVertex(cx + (leftX - cx) * outlineScale, cy + (leftY - cy) * outlineScale, 0.0);
        t.addVertex(cx + (rightX - cx) * outlineScale, cy + (rightY - cy) * outlineScale, 0.0);
        t.draw();

        // Bright white/red-tinted inner arrow
        t.startDrawing(GL11.GL_TRIANGLES);
        t.setColorRGBA(255, 255, 255, 255);
        t.addVertex(tipX, tipY, 0.0);
        t.addVertex(leftX, leftY, 0.0);
        t.addVertex(rightX, rightY, 0.0);
        t.draw();
    }

    public static void drawSolidRect(double x0, double y0, double x1, double y1, int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;

        GL11.glDisable(GL11.GL_TEXTURE_2D);
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.setColorRGBA(r, g, b, a);
        t.addVertex(x0, y1, 0.0);
        t.addVertex(x1, y1, 0.0);
        t.addVertex(x1, y0, 0.0);
        t.addVertex(x0, y0, 0.0);
        t.draw();
    }

    private static double clamp01(double v) {
        if (v < 0.0) return 0.0;
        if (v > 1.0) return 1.0;
        return v;
    }
}
