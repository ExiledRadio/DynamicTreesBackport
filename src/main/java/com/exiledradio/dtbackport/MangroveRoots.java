package com.exiledradio.dtbackport;

import com.exiledradio.backportcore.waterlog.Waterlogging;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * {@code MangroveRootPlacer(max 15 blocks out, 8-15 steps, 20% a side step)} with {@code AboveRootPlacement} (moss
 * carpet on 50% of the roots), the same steps as Wild Update Backport's static mangrove: from the trunk at the height
 * where vanilla's raised trunk starts, four arms arch out and down into the mud or water, mangrove roots (waterlogged
 * in water) on the way and muddy mangrove roots where they reach mud.
 */
final class MangroveRoots {

    private static final String WU = "wildupdatebackport";
    private static final String CC = "cavesandcliffsbackport";

    private MangroveRoots() {
    }

    /** Whether the arms are already there (checked before regrowing them on a grown tree). */
    static boolean placed(World world, BlockPos trunk) {
        Block roots = Trees.block(WU, "mangrove_roots");
        Block muddy = Trees.block(WU, "muddy_mangrove_roots");
        for (EnumFacing f : EnumFacing.HORIZONTALS) {
            Block b = world.getBlockState(trunk.offset(f)).getBlock();
            if (b != Blocks.AIR && (b == roots || b == muddy)) {
                return true;
            }
        }
        return false;
    }

    /** @param trunk the trunk log the arms leave from, {@code rootOffset} above the trunk's first log */
    static void place(World world, Random random, BlockPos trunk, boolean worldgen) {
        int flags = worldgen ? 2 | 16 : 3;
        for (EnumFacing dir : EnumFacing.HORIZONTALS) {
            BlockPos start = trunk.offset(dir);
            List<BlockPos> arm = new ArrayList<BlockPos>();
            if (!simulate(world, random, start, dir, trunk, arm, 0)) {
                continue;
            }
            for (BlockPos p : arm) {
                root(world, random, p, flags);
            }
            root(world, random, start, flags);
        }
    }

    private static boolean simulate(World world, Random random, BlockPos pos, EnumFacing dir, BlockPos trunk, List<BlockPos> arm, int depth) {
        if (depth == 15 || arm.size() > 15) {
            return false;
        }
        for (BlockPos next : next(pos, dir, random, trunk)) {
            if (canPlace(world, next)) {
                arm.add(next);
                if (!simulate(world, random, next, dir, trunk, arm, depth + 1)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static List<BlockPos> next(BlockPos pos, EnumFacing dir, Random random, BlockPos trunk) {
        BlockPos below = pos.down();
        BlockPos side = pos.offset(dir);
        int distance = Math.abs(pos.getX() - trunk.getX()) + Math.abs(pos.getY() - trunk.getY()) + Math.abs(pos.getZ() - trunk.getZ());
        List<BlockPos> out = new ArrayList<BlockPos>(2);
        if (distance > 5 && distance <= 8) {
            out.add(below);
            if (random.nextFloat() < 0.2F) {
                out.add(side.down());
            }
        } else if (distance > 8) {
            out.add(below);
        } else if (random.nextFloat() < 0.2F) {
            out.add(below);
        } else {
            out.add(random.nextBoolean() ? side : below);
        }
        return out;
    }

    private static boolean canPlace(World world, BlockPos pos) {
        IBlockState state = world.getBlockState(pos);
        Block block = state.getBlock();
        if (block.isAir(state, world, pos) || state.getMaterial() == Material.VINE || block == Blocks.WATER
                || block == Blocks.FLOWING_WATER || block == Blocks.SNOW_LAYER) {
            return true;
        }
        return is(block, WU, "mud") || is(block, WU, "muddy_mangrove_roots") || is(block, WU, "mangrove_roots")
                || is(block, WU, "mangrove_propagule") || is(block, CC, "moss_carpet");
    }

    private static boolean is(Block block, String modid, String name) {
        Block b = Trees.block(modid, name);
        return b != null && block == b;
    }

    private static void root(World world, Random random, BlockPos pos, int flags) {
        Block here = world.getBlockState(pos).getBlock();
        if (is(here, WU, "mud") || is(here, WU, "muddy_mangrove_roots")) {
            Block muddy = Trees.block(WU, "muddy_mangrove_roots");
            if (muddy != null) {
                world.setBlockState(pos, muddy.getDefaultState(), flags);
            }
            return;
        }
        if (!canPlace(world, pos)) {
            return;
        }
        Block roots = Trees.block(WU, "mangrove_roots");
        if (roots == null) {
            return;
        }
        if (Waterlogging.hasWater(world, pos)) {
            Waterlogging.placeWithWater(world, pos, roots.getDefaultState(), flags);
        } else {
            world.setBlockState(pos, roots.getDefaultState(), flags);
        }
        if (random.nextFloat() < 0.5F && world.isAirBlock(pos.up())) {
            Block moss = Trees.block(CC, "moss_carpet");
            if (moss != null) {
                world.setBlockState(pos.up(), moss.getDefaultState(), flags);
            }
        }
    }
}
