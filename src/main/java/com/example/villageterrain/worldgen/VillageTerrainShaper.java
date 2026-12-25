package com.example.villageterrain.worldgen;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.structure.PoolStructurePiece;
import net.minecraft.structure.StructurePiece;
import net.minecraft.structure.pool.StructurePool;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.StructureWorldAccess;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Re-shapes the ground around rigid village pieces before the pieces are placed.
 * Roads are deliberately skipped: vanilla village roads use TERRAIN_MATCHING.
 */
public final class VillageTerrainShaper {
    /** Maximum outward distance used to blend a building foundation into existing terrain. */
    private static final int MAX_SLOPE_RADIUS = 64;

    /** Minimum blend radius for small height differences. */
    private static final int MIN_SLOPE_RADIUS = 10;

    /** Adds roughly two blocks of horizontal blend distance per block of height difference. */
    private static final double RADIUS_PER_BLOCK_OF_HEIGHT = 2.0D;

    /** Ignore tiny rigid pieces such as lamps and small decorations. */
    private static final int MIN_PIECE_WIDTH = 4;
    private static final int MIN_PIECE_DEPTH = 4;
    private static final int MIN_PIECE_HEIGHT = 4;

    /** Do not create or remove a single column more than this many blocks high. */
    private static final int MAX_COLUMN_CHANGE = 96;

    private static final Heightmap.Type SURFACE_HEIGHTMAP = Heightmap.Type.OCEAN_FLOOR_WG;
    private static final int SET_BLOCK_FLAGS = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;

    private VillageTerrainShaper() {
    }

    public static void shape(StructureWorldAccess world, List<StructurePiece> pieces, BlockBox chunkBox) {
        List<Building> buildings = collectBuildings(pieces, world);
        if (buildings.isEmpty()) {
            return;
        }

        // All original heights are sampled before making any edits. This avoids later
        // buildings in the same village using already-shaped terrain as their baseline.
        Map<Long, Integer> originalHeights = new HashMap<>();
        Map<Long, ColumnPlan> plans = new HashMap<>();

        for (Building building : buildings) {
            int scanMinX = Math.max(chunkBox.getMinX(), building.bounds.getMinX() - MAX_SLOPE_RADIUS);
            int scanMaxX = Math.min(chunkBox.getMaxX(), building.bounds.getMaxX() + MAX_SLOPE_RADIUS);
            int scanMinZ = Math.max(chunkBox.getMinZ(), building.bounds.getMinZ() - MAX_SLOPE_RADIUS);
            int scanMaxZ = Math.min(chunkBox.getMaxZ(), building.bounds.getMaxZ() + MAX_SLOPE_RADIUS);

            if (scanMinX > scanMaxX || scanMinZ > scanMaxZ) {
                continue;
            }

            for (int x = scanMinX; x <= scanMaxX; x++) {
                for (int z = scanMinZ; z <= scanMaxZ; z++) {
                    int dx = distanceOutsideInterval(x, building.bounds.getMinX(), building.bounds.getMaxX());
                    int dz = distanceOutsideInterval(z, building.bounds.getMinZ(), building.bounds.getMaxZ());
                    double distance = Math.sqrt((double) dx * dx + (double) dz * dz);

                    if (distance > MAX_SLOPE_RADIUS) {
                        continue;
                    }

                    long key = columnKey(x, z);
                    Integer cachedSurfaceY = originalHeights.get(key);
                    int originalSurfaceY;
                    if (cachedSurfaceY == null) {
                        originalSurfaceY = world.getTopY(SURFACE_HEIGHTMAP, x, z) - 1;
                        originalHeights.put(key, originalSurfaceY);
                    } else {
                        originalSurfaceY = cachedSurfaceY;
                    }

                    int heightDifference = Math.abs(building.targetGroundY - originalSurfaceY);
                    if (heightDifference > MAX_COLUMN_CHANGE) {
                        continue;
                    }

                    int radius = Math.min(
                            MAX_SLOPE_RADIUS,
                            Math.max(MIN_SLOPE_RADIUS,
                                    (int) Math.ceil(MIN_SLOPE_RADIUS + heightDifference * RADIUS_PER_BLOCK_OF_HEIGHT))
                    );

                    if (distance >= radius) {
                        continue;
                    }

                    double t = distance / radius;
                    double blend = smoothStep(t);
                    int targetSurfaceY = building.targetGroundY
                            + (int) Math.round((originalSurfaceY - building.targetGroundY) * blend);
                    double influence = 1.0D - blend;

                    ColumnPlan existing = plans.get(key);
                    if (existing == null || influence > existing.influence) {
                        plans.put(key, new ColumnPlan(x, z, originalSurfaceY, targetSurfaceY, influence));
                    }
                }
            }
        }

        for (ColumnPlan plan : plans.values()) {
            applyColumnPlan(world, plan);
        }
    }

    private static List<Building> collectBuildings(List<StructurePiece> pieces, StructureWorldAccess world) {
        List<Building> buildings = new ArrayList<>();
        int bottomY = world.getBottomY();
        int topY = world.getTopY();

        for (StructurePiece piece : pieces) {
            if (!(piece instanceof PoolStructurePiece poolPiece)) {
                continue;
            }

            // Vanilla roads and paths use TERRAIN_MATCHING. Leave those and any other
            // terrain-matching elements untouched so paths continue to follow the ground.
            if (poolPiece.getPoolElement().getProjection() != StructurePool.Projection.RIGID) {
                continue;
            }

            BlockBox bounds = poolPiece.getBoundingBox();
            int width = bounds.getMaxX() - bounds.getMinX() + 1;
            int depth = bounds.getMaxZ() - bounds.getMinZ() + 1;
            int height = bounds.getMaxY() - bounds.getMinY() + 1;

            if (width < MIN_PIECE_WIDTH || depth < MIN_PIECE_DEPTH || height < MIN_PIECE_HEIGHT) {
                continue;
            }

            // A rigid piece's bounding-box bottom is the stable Y reference for its
            // foundation. The terrain surface is built up to one block below it.
            int targetGroundY = bounds.getMinY() - 1;
            if (targetGroundY <= bottomY || targetGroundY >= topY - 1) {
                continue;
            }

            buildings.add(new Building(bounds, targetGroundY));
        }

        return buildings;
    }

    private static void applyColumnPlan(StructureWorldAccess world, ColumnPlan plan) {
        int originalSurfaceY = plan.originalSurfaceY;
        int targetSurfaceY = plan.targetSurfaceY;

        if (targetSurfaceY == originalSurfaceY) {
            return;
        }

        if (originalSurfaceY <= world.getBottomY()
                || originalSurfaceY >= world.getTopY() - 1
                || targetSurfaceY >= world.getTopY() - 1) {
            return;
        }

        BlockPos.Mutable pos = new BlockPos.Mutable(plan.x, originalSurfaceY, plan.z);
        BlockState originalTop = world.getBlockState(pos);

        // Do not terraform a column if it is waterlogged above the actual seabed.
        // This avoids turning an offshore building into a huge artificial island.
        if (!world.getBlockState(pos.set(plan.x, originalSurfaceY + 1, plan.z)).getFluidState().isEmpty()) {
            return;
        }

        if (targetSurfaceY > originalSurfaceY) {
            fillColumn(world, plan, originalTop, pos);
        } else {
            cutColumn(world, plan, originalTop, pos);
        }
    }

    private static void fillColumn(StructureWorldAccess world, ColumnPlan plan, BlockState topState, BlockPos.Mutable pos) {
        if (!isNaturalTerrain(topState)) {
            return;
        }

        BlockState fillerState = world.getBlockState(pos.set(plan.x, plan.originalSurfaceY - 1, plan.z));
        if (!isNaturalTerrain(fillerState)) {
            fillerState = topState;
        }

        // Preflight the entire volume before editing anything. This prevents a partial
        // embankment if a tree, plant, or another non-air block occupies the fill space.
        for (int y = plan.originalSurfaceY + 1; y <= plan.targetSurfaceY; y++) {
            pos.set(plan.x, y, plan.z);
            BlockState existing = world.getBlockState(pos);
            if (!existing.isAir() && existing.getFluidState().isEmpty()) {
                return;
            }
            if (!world.isValidForSetBlock(pos)) {
                return;
            }
        }

        // Bury the old surface layer so a grass block, podzol or mycelium block does
        // not remain as an odd stripe halfway through the new embankment.
        if (!topState.equals(fillerState)) {
            if (!setBlock(world, pos.set(plan.x, plan.originalSurfaceY, plan.z), fillerState)) {
                return;
            }
        }

        for (int y = plan.originalSurfaceY + 1; y < plan.targetSurfaceY; y++) {
            if (!setBlock(world, pos.set(plan.x, y, plan.z), fillerState)) {
                return;
            }
        }

        // Preserve the top material at the new surface, matching the biome's existing
        // soil or stone rather than painting every village foundation with plain dirt.
        setBlock(world, pos.set(plan.x, plan.targetSurfaceY, plan.z), topState);
    }

    private static void cutColumn(
            StructureWorldAccess world,
            ColumnPlan plan,
            BlockState originalTop,
            BlockPos.Mutable pos
    ) {
        // Preflight the complete cut before editing. If a tree, structure, or other
        // non-natural block interrupts the column, leave the whole column untouched.
        for (int y = plan.originalSurfaceY; y > plan.targetSurfaceY; y--) {
            pos.set(plan.x, y, plan.z);
            if (!isNaturalTerrain(world.getBlockState(pos)) || !world.isValidForSetBlock(pos)) {
                return;
            }
        }

        // Only natural terrain is removed; the original biome surface cap is restored
        // at the new level after the excess height has been cut away.
        for (int y = plan.originalSurfaceY; y > plan.targetSurfaceY; y--) {
            if (!setBlock(world, pos.set(plan.x, y, plan.z), Blocks.AIR.getDefaultState())) {
                return;
            }
        }

        pos.set(plan.x, plan.targetSurfaceY, plan.z);
        BlockState targetState = world.getBlockState(pos);
        if (isNaturalTerrain(targetState)) {
            setBlock(world, pos, originalTop);
        }
    }

    private static boolean setBlock(StructureWorldAccess world, BlockPos.Mutable pos, BlockState state) {
        return world.isValidForSetBlock(pos) && world.setBlockState(pos, state, SET_BLOCK_FLAGS);
    }

    private static boolean isNaturalTerrain(BlockState state) {
        if (state.isOf(Blocks.DIRT_PATH) || state.isOf(Blocks.FARMLAND)) {
            return false;
        }
        return state.isIn(BlockTags.DIRT)
                || state.isIn(BlockTags.BASE_STONE_OVERWORLD)
                || state.isIn(BlockTags.TERRACOTTA)
                || state.isOf(Blocks.SAND)
                || state.isOf(Blocks.RED_SAND)
                || state.isOf(Blocks.GRAVEL)
                || state.isOf(Blocks.CLAY)
                || state.isOf(Blocks.SNOW_BLOCK)
                || state.isOf(Blocks.ICE)
                || state.isOf(Blocks.PACKED_ICE)
                || state.isOf(Blocks.BLUE_ICE)
                || state.isOf(Blocks.MUD)
                || state.isOf(Blocks.PACKED_MUD)
                || state.isOf(Blocks.SANDSTONE)
                || state.isOf(Blocks.RED_SANDSTONE)
                || state.isOf(Blocks.CALCITE)
                || state.isOf(Blocks.TUFF);
    }

    private static int distanceOutsideInterval(int value, int min, int max) {
        if (value < min) {
            return min - value;
        }
        if (value > max) {
            return value - max;
        }
        return 0;
    }

    private static double smoothStep(double value) {
        double clamped = Math.max(0.0D, Math.min(1.0D, value));
        return clamped * clamped * (3.0D - 2.0D * clamped);
    }

    private static long columnKey(int x, int z) {
        return ((long) x << 32) ^ (z & 0xFFFFFFFFL);
    }

    private record Building(BlockBox bounds, int targetGroundY) {
    }

    private record ColumnPlan(int x, int z, int originalSurfaceY, int targetSurfaceY, double influence) {
    }
}
