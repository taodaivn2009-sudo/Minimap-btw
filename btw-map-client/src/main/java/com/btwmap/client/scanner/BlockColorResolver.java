package com.btwmap.client.scanner;

import net.minecraft.src.BiomeGenBase;
import net.minecraft.src.Block;
import net.minecraft.src.Chunk;
import net.minecraft.src.MapColor;
import net.minecraft.src.Material;
import net.minecraft.src.World;

/**
 * Resolves top-down ARGB (0xAARRGGBB) surface colors for vanilla and BTW CE 3.1.1 blocks.
 * Includes Nether ceiling-skipping, biome tinting, water depth shading, relief shading,
 * and safe fallbacks for custom BTW blocks whose MapColor may be air/null.
 */
public final class BlockColorResolver {
    private static final int MAX_NETHER_SCAN_Y = 120;
    private static final int UNEXPLORED_FALLBACK_RGB = 0x5A5E62;

    private BlockColorResolver() {
    }

    public static final class SurfaceSample {
        public int argb;
        public int heightY;
    }

    public static boolean sampleColumn(World world, Chunk chunk, int worldX, int worldZ, SurfaceSample out) {
        if (world == null || chunk == null || chunk.isEmpty()) {
            return false;
        }
        int localX = worldX & 15;
        int localZ = worldZ & 15;
        boolean noSky = world.provider != null && (world.provider.hasNoSky || world.provider.isHellWorld);

        int startY;
        if (noSky) {
            startY = findNetherSurfaceY(chunk, localX, localZ);
        } else {
            int heightMapY = chunk.getHeightValue(localX, localZ);
            startY = Math.min(255, Math.max(heightMapY, 1));
        }

        int waterDepth = 0;
        int surfaceBlockId = 0;
        int surfaceMeta = 0;
        int surfaceY = 0;

        for (int y = startY; y >= 0; y--) {
            int blockId = chunk.getBlockID(localX, y, localZ);
            if (blockId <= 0 || blockId >= Block.blocksList.length) {
                continue;
            }
            Block block = Block.blocksList[blockId];
            if (block == null) {
                continue;
            }
            Material mat = block.blockMaterial;
            if (mat == null || mat == Material.air) {
                continue;
            }

            if (mat == Material.water) {
                if (waterDepth == 0) {
                    surfaceY = y;
                }
                waterDepth++;
                continue;
            }

            // Skip invisible/negligible non-solid air-like blocks unless they have a distinct color
            if (isSkippableDecoration(block, mat)) {
                continue;
            }

            surfaceBlockId = blockId;
            surfaceMeta = chunk.getBlockMetadata(localX, y, localZ);
            if (waterDepth == 0) {
                surfaceY = y;
            }
            break;
        }

        if (surfaceBlockId == 0 && waterDepth == 0) {
            out.argb = 0xFF14181E;
            out.heightY = 0;
            return true;
        }

        BiomeGenBase biome = null;
        try {
            biome = world.getBiomeGenForCoords(worldX, worldZ);
        } catch (Throwable ignored) {
            // Safe fallback if chunk biome lookup fails near boundary
        }

        int rgb;
        if (waterDepth > 0) {
            rgb = computeWaterColor(biome, waterDepth);
        } else {
            rgb = resolveBlockRgb(surfaceBlockId, surfaceMeta, biome);
        }

        out.argb = 0xFF000000 | (rgb & 0x00FFFFFF);
        out.heightY = surfaceY;
        return true;
    }

    /**
     * Applies subtle north-slope height relief shading to an ARGB pixel.
     */
    public static int applyReliefShading(int baseArgb, int heightY, int northHeightY) {
        if ((baseArgb & 0xFF000000) == 0 || northHeightY < 0) {
            return baseArgb;
        }
        int diff = heightY - northHeightY;
        if (diff == 0) {
            return baseArgb;
        }
        float factor;
        if (diff > 0) {
            factor = 1.0f + Math.min(diff, 4) * 0.045f;
        } else {
            factor = 1.0f - Math.min(-diff, 4) * 0.055f;
        }
        return scaleRgb(baseArgb, factor);
    }

    private static int findNetherSurfaceY(Chunk chunk, int localX, int localZ) {
        boolean foundAir = false;
        for (int y = MAX_NETHER_SCAN_Y; y >= 1; y--) {
            int id = chunk.getBlockID(localX, y, localZ);
            if (id == 0) {
                foundAir = true;
            } else if (foundAir) {
                return y;
            }
        }
        // Solid column (e.g., inside wall): sample mid-elevation
        return 64;
    }

    private static boolean isSkippableDecoration(Block block, Material mat) {
        int id = block.blockID;
        if (id == Block.torchWood.blockID
                || id == Block.torchRedstoneActive.blockID
                || id == Block.torchRedstoneIdle.blockID
                || id == Block.tallGrass.blockID
                || id == Block.deadBush.blockID
                || id == Block.plantYellow.blockID
                || id == Block.plantRed.blockID
                || id == Block.mushroomBrown.blockID
                || id == Block.mushroomRed.blockID
                || id == Block.redstoneWire.blockID) {
            return true;
        }
        return mat == Material.circuits;
    }

    private static int computeWaterColor(BiomeGenBase biome, int depth) {
        int base = 0x2F5FA8;
        if (biome != null && biome.waterColorMultiplier != 0 && biome.waterColorMultiplier != 0xFFFFFF) {
            base = blendRgb(base, biome.waterColorMultiplier, 0.35f);
        }
        float depthDarken = Math.max(0.55f, 1.0f - Math.min(depth, 14) * 0.032f);
        return scaleRgb(0xFF000000 | base, depthDarken) & 0x00FFFFFF;
    }

    private static int resolveBlockRgb(int blockId, int meta, BiomeGenBase biome) {
        Block block = (blockId >= 0 && blockId < Block.blocksList.length) ? Block.blocksList[blockId] : null;
        if (block == null) {
            return UNEXPLORED_FALLBACK_RGB;
        }

        // Well-known vanilla terrain blocks with crisp, natural colors
        if (block == Block.grass) {
            int grassTint = biome != null ? biome.getBiomeGrassColor() : 0x6AA84F;
            return blendRgb(0x639E46, grassTint, 0.72f);
        }
        if (block == Block.leaves || block == Block.vine) {
            int foliageTint = biome != null ? biome.getBiomeFoliageColor() : 0x4A8233;
            return blendRgb(0x3F762A, foliageTint, 0.70f);
        }
        if (block == Block.sand) {
            return 0xDDD39A;
        }
        if (block == Block.sandStone) {
            return 0xD3C892;
        }
        if (block == Block.dirt || block == Block.tilledField) {
            return 0x8B6342;
        }
        if (block == Block.mycelium) {
            return 0x7A687A;
        }
        if (block == Block.stone || block == Block.cobblestone || block == Block.stoneBrick) {
            return 0x7E7F82;
        }
        if (block == Block.gravel) {
            return 0x8C8986;
        }
        if (block == Block.bedrock) {
            return 0x3D3D3F;
        }
        if (block == Block.wood) {
            return 0x6B5233;
        }
        if (block == Block.planks) {
            return 0xA88450;
        }
        if (block == Block.snow || block == Block.blockSnow) {
            return 0xEBF3F7;
        }
        if (block == Block.ice) {
            return 0x9BC4F2;
        }
        if (block == Block.lavaMoving || block == Block.lavaStill) {
            return 0xE65C1C;
        }
        if (block == Block.netherrack) {
            return 0x753636;
        }
        if (block == Block.slowSand) {
            return 0x574337;
        }
        if (block == Block.glowStone) {
            return 0xE2C16B;
        }
        if (block == Block.obsidian) {
            return 0x261E34;
        }
        if (block == Block.whiteStone) {
            return 0xDFDFA8;
        }
        if (block == Block.brick) {
            return 0x9C4F41;
        }
        if (block == Block.netherBrick) {
            return 0x3E2328;
        }
        if (block == Block.blockClay) {
            return 0x9EA6B3;
        }
        if (block == Block.waterlily) {
            return 0x3A7B32;
        }

        // Generic handling for ALL BTW CE 3.1.1 custom blocks & remaining vanilla blocks:
        // 1. Try Material's MapColor
        Material mat = block.blockMaterial;
        if (mat != null) {
            MapColor mapColor = mat.materialMapColor;
            if (mapColor != null && mapColor != MapColor.airColor && mapColor.colorValue != 0) {
                int base = mapColor.colorValue & 0x00FFFFFF;
                // Slightly differentiate custom BTW blocks sharing a base MapColor
                if (blockId >= 160) {
                    return applySubtleBlockVariation(base, blockId, meta);
                }
                return base;
            }

            // 2. Fallback by Material category if MapColor is air/0
            int matFallback = resolveMaterialFallback(mat);
            if (matFallback != 0) {
                return applySubtleBlockVariation(matFallback, blockId, meta);
            }
        }

        // 3. Last-resort deterministic color so no custom block ever renders black/crashes
        return applySubtleBlockVariation(UNEXPLORED_FALLBACK_RGB, blockId, meta);
    }

    private static int resolveMaterialFallback(Material mat) {
        if (mat == Material.grass) return 0x669E45;
        if (mat == Material.ground) return 0x8A6343;
        if (mat == Material.wood) return 0x8F6B3E;
        if (mat == Material.rock) return 0x7A7C80;
        if (mat == Material.sand) return 0xD8CE94;
        if (mat == Material.leaves || mat == Material.plants || mat == Material.vine) return 0x4A8233;
        if (mat == Material.snow) return 0xEAF2F6;
        if (mat == Material.ice) return 0x9AC3F0;
        if (mat == Material.lava) return 0xE65C1C;
        if (mat == Material.water) return 0x2F5FA8;
        if (mat.isSolid()) return 0x7A746E;
        return 0;
    }

    private static int applySubtleBlockVariation(int baseRgb, int blockId, int meta) {
        int hash = (blockId * 37 + meta * 13) & 31;
        float factor = 0.90f + (hash / 31.0f) * 0.20f;
        return scaleRgb(0xFF000000 | baseRgb, factor) & 0x00FFFFFF;
    }

    private static int blendRgb(int rgbA, int rgbB, float t) {
        int rA = (rgbA >> 16) & 0xFF;
        int gA = (rgbA >> 8) & 0xFF;
        int bA = rgbA & 0xFF;
        int rB = (rgbB >> 16) & 0xFF;
        int gB = (rgbB >> 8) & 0xFF;
        int bB = rgbB & 0xFF;
        int r = clampByte(Math.round(rA + (rB - rA) * t));
        int g = clampByte(Math.round(gA + (gB - gA) * t));
        int b = clampByte(Math.round(bA + (bB - bA) * t));
        return (r << 16) | (g << 8) | b;
    }

    private static int scaleRgb(int argb, float factor) {
        int a = (argb >>> 24) & 0xFF;
        int r = clampByte(Math.round(((argb >> 16) & 0xFF) * factor));
        int g = clampByte(Math.round(((argb >> 8) & 0xFF) * factor));
        int b = clampByte(Math.round((argb & 0xFF) * factor));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int clampByte(int value) {
        return value < 0 ? 0 : (Math.min(value, 255));
    }
}
