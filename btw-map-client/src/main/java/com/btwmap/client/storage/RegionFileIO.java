package com.btwmap.client.storage;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Compact GZIP-compressed binary reader/writer for 512x512 map region files (r.<rx>.<rz>.btwmap).
 * Uses atomic write-then-move to prevent corruption if the game crashes mid-save.
 */
public final class RegionFileIO {
    private static final int FILE_MAGIC = 0x4254574D; // "BTWM"
    private static final int FILE_FORMAT_VERSION = 1;

    private RegionFileIO() {
    }

    public static Path getRegionFilePath(Path dimensionDir, RegionKey key) {
        return dimensionDir.resolve(key.toString() + ".btwmap");
    }

    public static RegionData load(Path dimensionDir, RegionKey key) {
        Path file = getRegionFilePath(dimensionDir, key);
        if (!Files.exists(file)) {
            return null;
        }
        try (DataInputStream in = new DataInputStream(
                new BufferedInputStream(new GZIPInputStream(Files.newInputStream(file)), 16384))) {
            int magic = in.readInt();
            if (magic != FILE_MAGIC) {
                return null;
            }
            int version = in.readInt();
            if (version != FILE_FORMAT_VERSION) {
                return null;
            }
            int size = in.readInt();
            if (size != RegionData.REGION_SIZE) {
                return null;
            }

            int[] pixels = new int[RegionData.PIXEL_COUNT];
            for (int i = 0; i < RegionData.PIXEL_COUNT; i++) {
                pixels[i] = in.readInt();
            }
            byte[] heights = new byte[RegionData.PIXEL_COUNT];
            in.readFully(heights);
            return new RegionData(key, pixels, heights);
        } catch (IOException e) {
            System.err.println("[BTW-Map-Client] Failed to load region " + file + ": " + e.getMessage());
            return null;
        }
    }

    public static boolean save(Path dimensionDir, RegionData region) {
        if (dimensionDir == null || region == null) {
            return false;
        }
        Path target = getRegionFilePath(dimensionDir, region.getKey());
        Path temp = dimensionDir.resolve(region.getKey().toString() + ".btwmap.tmp");
        try {
            if (!Files.exists(dimensionDir)) {
                Files.createDirectories(dimensionDir);
            }
            try (DataOutputStream out = new DataOutputStream(
                    new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(temp)), 16384))) {
                out.writeInt(FILE_MAGIC);
                out.writeInt(FILE_FORMAT_VERSION);
                out.writeInt(RegionData.REGION_SIZE);

                int[] pixels = region.getArgbPixels();
                for (int i = 0; i < RegionData.PIXEL_COUNT; i++) {
                    out.writeInt(pixels[i]);
                }
                out.write(region.getHeights());
                out.flush();
            }
            try {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicUnsupported) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            region.clearDirty();
            return true;
        } catch (IOException e) {
            System.err.println("[BTW-Map-Client] Failed to save region " + target + ": " + e.getMessage());
            try {
                Files.deleteIfExists(temp);
            } catch (IOException ignored) {
            }
            return false;
        }
    }
}
