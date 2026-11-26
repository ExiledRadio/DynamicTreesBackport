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
        for (List<BlockPos> arm : arms(world, random, trunk)) {
            for (BlockPos p : arm) {
                root(world, random, p, flags);
            }
        }
    }

    /** A growing tree's arms, laid out once (the same every time for its trunk) and placed as far as it has grown. */
    private static final java.util.Map<Long, List<List<BlockPos>>> GROWING = new java.util.LinkedHashMap<Long, List<List<BlockPos>>>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(java.util.Map.Entry<Long, List<List<BlockPos>>> eldest) {
            return size() > 256;
        }
    };

    /**
     * Grows the arms with the tree: each arm reaches out from the trunk and down {@code progress} (0 to 1) of its way
     * to the mud, so the roots grow down while the branches grow up.
     */
    static void grow(World world, BlockPos trunk, long seed, float progress) {
        long key = trunk.toLong() ^ world.provider.getDimension() * 31L;
        List<List<BlockPos>> arms = GROWING.get(key);
        if (arms == null) {
            arms = arms(world, new Random(seed), trunk);
            GROWING.put(key, arms);
        }
        Random moss = new Random(seed ^ 0x6d6f7373L);
        for (List<BlockPos> arm : arms) {
            int n = Math.min(arm.size(), (int) Math.ceil(arm.size() * progress));
            for (int i = 0; i < n; i++) {
                BlockPos p = arm.get(i);
                Block here = world.getBlockState(p).getBlock();
                boolean done = is(here, WU, "mangrove_roots") || is(here, WU, "muddy_mangrove_roots");
                float m = moss.nextFloat();
                if (!done) {
                    root(world, m < 0.5F ? AlwaysMoss.YES : AlwaysMoss.NO, p, 3);
                }
            }
        }
    }

    /** The four arms, each from the trunk outward (vanilla places the arm, then the block next to the trunk). */
    private static List<List<BlockPos>> arms(World world, Random random, BlockPos trunk) {
        List<List<BlockPos>> out = new ArrayList<List<BlockPos>>();
        for (EnumFacing dir : EnumFacing.HORIZONTALS) {
            BlockPos start = trunk.offset(dir);
            List<BlockPos> arm = new ArrayList<BlockPos>();
            if (!simulate(world, random, start, dir, trunk, arm, 0)) {
                continue;
            }
            arm.add(0, start);
            out.add(arm);
        }
        return out;
    }

    /** A fixed answer for the moss draw of one root. */
    private static final class AlwaysMoss extends Random {
        static final AlwaysMoss YES = new AlwaysMoss(0.0F);
        static final AlwaysMoss NO = new AlwaysMoss(0.99F);
        private final float value;

        private AlwaysMoss(float value) {
            this.value = value;
        }

        @Override
        public float nextFloat() {
            return this.value;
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
        // A growing tree's own leaves are there before its roots (vanilla places roots first): roots grow through them.
        if (block instanceof com.ferreusveritas.dynamictrees.blocks.BlockDynamicLeaves) {
            return true;
        }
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
