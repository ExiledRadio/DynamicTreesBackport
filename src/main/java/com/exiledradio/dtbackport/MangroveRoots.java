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

    /** The growing root ({@link MangroveRootBlock}), made with the mangrove tree. */
    static MangroveRootBlock block;
    /** A root of a grown tree is a whole block: Wild Update Backport's mangrove roots, as vanilla's. */
    private static final int FULL = 8;

    private MangroveRoots() {
    }

    /** Whether the arms are already there (checked before regrowing them on a grown tree). */
    static boolean placed(World world, BlockPos trunk) {
        Block roots = Trees.block(WU, "mangrove_roots");
        Block muddy = Trees.block(WU, "muddy_mangrove_roots");
        for (EnumFacing f : EnumFacing.HORIZONTALS) {
            Block b = world.getBlockState(trunk.offset(f)).getBlock();
            if (b != Blocks.AIR && (b == roots || b == muddy || (block != null && b == block))) {
                return true;
            }
        }
        return false;
    }

    /** The arms laid out while a generated mangrove's plan was built ({@link #worldgenArms}), for the tree it built. */
    static List<List<BlockPos>> laidOut;
    static java.util.Set<BlockPos> laidOutMoss;
    static BlockPos laidOutTrunk;

    /**
     * Wild Update Backport's {@code simulateRoots} and {@code placeRoot} draws, at the point vanilla makes them: the four
     * arms north, east, south, west, then a moss draw for every root that would be placed (the block under the trunk
     * first, then each arm, then its first block), mud aside.
     */
    static void worldgenArms(World world, Random random, BlockPos trunk) {
        List<List<BlockPos>> arms = new ArrayList<List<BlockPos>>();
        List<BlockPos> order = new ArrayList<BlockPos>();
        order.add(trunk.down());
        for (EnumFacing dir : Shapes.PLANE) {
            BlockPos start = trunk.offset(dir);
            List<BlockPos> arm = new ArrayList<BlockPos>();
            if (!simulate(world, random, start, dir, trunk, arm, 0)) {
                continue;
            }
            order.addAll(arm);
            order.add(start);
            arm.add(0, start);
            arms.add(arm);
        }
        java.util.Set<BlockPos> mossy = new java.util.HashSet<BlockPos>();
        for (BlockPos p : order) {
            Block here = world.getBlockState(p).getBlock();
            if (!is(here, WU, "mud") && !is(here, WU, "muddy_mangrove_roots") && canPlace(world, p) && random.nextFloat() < 0.5F) {
                mossy.add(p);
            }
        }
        laidOutMoss = mossy;
        laidOut = arms;
        laidOutTrunk = trunk;
    }

    /** @param trunk the trunk log the arms leave from, {@code rootOffset} above the trunk's first log */
    static void place(World world, Random random, BlockPos trunk, boolean worldgen) {
        int flags = worldgen ? 2 | 16 : 3;
        boolean laid = trunk.equals(laidOutTrunk) && laidOut != null;
        List<List<BlockPos>> arms = laid ? laidOut : arms(world, random, trunk);
        java.util.Set<BlockPos> mossy = laid && laidOutMoss != null ? laidOutMoss : new java.util.HashSet<BlockPos>();
        laidOut = null;
        laidOutMoss = null;
        laidOutTrunk = null;
        for (List<BlockPos> arm : arms) {
            for (int i = 0; i < arm.size(); i++) {
                root(world, arm.get(i), FULL, flags, false, i == 0);
            }
        }
        // The static tree's moss carpets, once every root is in (a root under another gets none).
        for (BlockPos p : mossy) {
            moss(world, p, flags);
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
    static void grow(World world, BlockPos trunk, long seed, float progress, float thickness) {
        long key = trunk.toLong() ^ world.provider.getDimension() * 31L;
        List<List<BlockPos>> arms = GROWING.get(key);
        if (arms == null) {
            arms = arms(world, new Random(seed), trunk);
            GROWING.put(key, arms);
        }
        // While growing, never thicker than the trunk they leave; a grown tree's roots are whole blocks.
        IBlockState at = world.getBlockState(trunk);
        int cap = thickness >= 1.0F ? FULL : at.getBlock() instanceof com.ferreusveritas.dynamictrees.blocks.BlockBranch
                ? ((com.ferreusveritas.dynamictrees.blocks.BlockBranch) at.getBlock()).getRadius(at) : FULL;
        Random moss = new Random(seed ^ 0x6d6f7373L);
        for (List<BlockPos> arm : arms) {
            // As a limb grows: one block further each pulse, never the whole way at once.
            int grown = 0;
            while (grown < arm.size() && isRoot(world.getBlockState(arm.get(grown)).getBlock())) {
                grown++;
            }
            int n = Math.min(Math.min(arm.size(), grown + 1), (int) Math.ceil(arm.size() * Math.min(1.0F, progress)));
            for (int i = 0; i < n; i++) {
                BlockPos p = arm.get(i);
                boolean mossy = moss.nextFloat() < 0.5F;
                if (root(world, p, Math.min(cap, radius(thickness, i, arm.size())), 3, true, i == 0) && mossy) {
                    moss(world, p, 3);
                }
            }
        }
    }

    /** AboveRootPlacement: a moss carpet on a whole root with air above (from Caves and Cliffs Backport). */
    private static void moss(World world, BlockPos root, int flags) {
        Block carpet = Trees.block(CC, "moss_carpet");
        if (carpet != null && is(world.getBlockState(root).getBlock(), WU, "mangrove_roots") && world.isAirBlock(root.up())) {
            world.setBlockState(root.up(), carpet.getDefaultState(), flags);
        }
    }

    /**
     * A root's thickness: thin when it first grows, thickening with the tree to {@link #MAX_RADIUS} by the trunk, and
     * thinner toward its tip, as a branch tapers.
     */
    static int radius(float progress, int index, int length) {
        if (progress >= 1.0F) {
            return FULL;
        }
        float taper = 1.0F - 0.5F * index / Math.max(1, length - 1);
        return Math.max(1, Math.min(FULL - 1, Math.round((1 + (FULL - 1) * progress) * taper)));
    }

    /** The four arms, each from the trunk outward (vanilla places the arm, then the block next to the trunk). */
    private static List<List<BlockPos>> arms(World world, Random random, BlockPos trunk) {
        List<List<BlockPos>> out = new ArrayList<List<BlockPos>>();
        for (EnumFacing dir : Shapes.PLANE) {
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
        return (MangroveRoots.block != null && block == MangroveRoots.block) || is(block, WU, "mud") || is(block, WU, "muddy_mangrove_roots") || is(block, WU, "mangrove_roots")
                || is(block, WU, "mangrove_propagule") || is(block, CC, "moss_carpet");
    }

    private static boolean is(Block block, String modid, String name) {
        Block b = Trees.block(modid, name);
        return b != null && block == b;
    }

    /**
     * One root block: muddy mangrove roots where it reaches mud (as vanilla), elsewhere the growing root at this
     * radius, holding any water that was there. A root never gets thinner.
     */
    /** @return true if this made a whole root (a moss carpet may go on it) */
    private static boolean root(World world, BlockPos pos, int radius, int flags) {
        return root(world, pos, radius, flags, false, false);
    }

    /** A root block already there: growing, whole, or muddy where it reached mud. */
    private static boolean isRoot(Block b) {
        return (block != null && b == block) || is(b, WU, "mangrove_roots") || is(b, WU, "muddy_mangrove_roots");
    }

    /**
     * @param gradual a growing tree's root: a new one starts thin and an old one thickens one step a pulse, a whole
     *                block only once it is nearly one (worldgen places them at their size)
     */
    private static boolean root(World world, BlockPos pos, int radius, int flags, boolean gradual, boolean origin) {
        IBlockState state = world.getBlockState(pos);
        Block here = state.getBlock();
        if (is(here, WU, "mud") || is(here, WU, "muddy_mangrove_roots")) {
            Block muddy = Trees.block(WU, "muddy_mangrove_roots");
            if (muddy != null && here != muddy) {
                world.setBlockState(pos, muddy.getDefaultState(), flags);
            }
            return false;
        }
        if (block == null || !canPlace(world, pos) || is(here, WU, "mangrove_roots")) {
            return false;
        }
        if (here == block && MangroveRootBlock.radius(state) >= radius) {
            return false;
        }
        if (gradual) {
            radius = Math.min(radius, here == block ? MangroveRootBlock.radius(state) + 1 : 1);
        }
        Block whole = Trees.block(WU, "mangrove_roots");
        boolean full = radius >= FULL && whole != null;
        IBlockState root = full ? whole.getDefaultState() : block.getDefaultState().withProperty(MangroveRootBlock.RADIUS, radius)
                .withProperty(MangroveRootBlock.ORIGIN, origin || here == block && MangroveRootBlock.origin(state));
        if (Waterlogging.hasWater(world, pos) || here == Blocks.WATER || here == Blocks.FLOWING_WATER) {
            Waterlogging.placeWithWater(world, pos, root, flags);
        } else {
            world.setBlockState(pos, root, flags);
        }
        return full;
    }
}
