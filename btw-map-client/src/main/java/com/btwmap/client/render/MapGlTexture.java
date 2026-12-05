package com.btwmap.client.render;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Mali-G68 / OpenGL ES (GL4ES) optimized 2D dynamic RGBA texture wrapper.
 * - Power-of-two dimensions only (128x128, 256x256, 512x512)
 * - Allocates ONE reusable direct ByteBuffer (zero per-frame allocations / zero GC stutter)
 * - Calls glTexImage2D EXACTLY ONCE on creation with GL_RGBA + GL_UNSIGNED_BYTE (Mali native fast path)
 * - All subsequent updates use glTexSubImage2D ONLY when dirty
 * - GL_NEAREST filtering, GL_CLAMP_TO_EDGE, mipmaps disabled
 */
public final class MapGlTexture {
    private final int width;
    private final int height;
    private final ByteBuffer rgbaBuffer;
    private int glTextureId = -1;
    private boolean allocatedOnGpu = false;

    public MapGlTexture(int width, int height) {
        if ((width & (width - 1)) != 0 || (height & (height - 1)) != 0) {
            throw new IllegalArgumentException("Texture dimensions must be powers of two: " + width + "x" + height);
        }
        this.width = width;
        this.height = height;
        this.rgbaBuffer = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder());
    }

    /**
     * Uploads ARGB (0xAARRGGBB) pixels into GPU texture.
     * Uses glTexImage2D once at allocation time, then glTexSubImage2D for all future updates.
     * MUST be called on the OpenGL render thread.
     */
    public void uploadArgbPixels(int[] argbPixels) {
        int pixelCount = width * height;
        rgbaBuffer.clear();
        for (int i = 0; i < pixelCount; i++) {
            int argb = argbPixels[i];
            rgbaBuffer.put((byte) ((argb >> 16) & 0xFF)); // R
            rgbaBuffer.put((byte) ((argb >> 8) & 0xFF));  // G
            rgbaBuffer.put((byte) (argb & 0xFF));         // B
            rgbaBuffer.put((byte) ((argb >>> 24) & 0xFF));// A
        }
        rgbaBuffer.flip();

        if (glTextureId < 0) {
            glTextureId = GL11.glGenTextures();
        }

        GL11.glBindTexture(GL11.GL_TEXTURE_2D, glTextureId);
        if (!allocatedOnGpu) {
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexImage2D(
                    GL11.GL_TEXTURE_2D,
                    0,
                    GL11.GL_RGBA,
                    width,
                    height,
                    0,
                    GL11.GL_RGBA,
                    GL11.GL_UNSIGNED_BYTE,
                    rgbaBuffer
            );
            allocatedOnGpu = true;
        } else {
            GL11.glTexSubImage2D(
                    GL11.GL_TEXTURE_2D,
                    0,
                    0,
                    0,
                    width,
                    height,
                    GL11.GL_RGBA,
                    GL11.GL_UNSIGNED_BYTE,
                    rgbaBuffer
            );
        }
    }

    public int getGlTextureId() {
        return glTextureId;
    }

    public boolean isAllocatedOnGpu() {
        return allocatedOnGpu && glTextureId >= 0;
    }

    public void dispose() {
        if (glTextureId >= 0) {
            GL11.glDeleteTextures(glTextureId);
            glTextureId = -1;
        }
        allocatedOnGpu = false;
    }
}
