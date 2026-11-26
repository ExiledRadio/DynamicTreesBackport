package com.exiledradio.dtbackport;

import com.ferreusveritas.dynamictrees.ModBlocks;
import com.ferreusveritas.dynamictrees.api.TreeHelper;
import com.ferreusveritas.dynamictrees.blocks.BlockDynamicLeaves;
import net.minecraft.block.Block;
import net.minecraft.block.BlockBush;
import net.minecraft.block.BlockLeaves;
import net.minecraft.block.BlockLog;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The vanilla rules a backport tree's canopy and trunk keep, where Dynamic Trees' own differ.
 *
 * <ul>
 *   <li><b>Leaves</b> live while wood is within {@link #HOLD} leaves of them, counting leaf to leaf (vanilla's
 *   {@code LeavesBlock} distance, which decays at 7): any log or branch holds any leaves, a neighbor's too, as vanilla's
 *   do. Dynamic Trees' leaves keep only 4 (their hydro), which a vanilla canopy outreaches.</li>
 *   <li><b>Trunks</b> replace what vanilla trees replace ({@code #replaceable_by_trees}: plants, vines, leaves, moss
 *   carpets, hanging moss, leaf litter) where a thick trunk's shell goes. Dynamic Trees grows a trunk past one block only
 *   where all eight blocks around are free, and otherwise stops the tree's growth.</li>
 * </ul>
 */
final class Canopy {

    /** The farthest a vanilla leaf lives from wood: distance 1 to 6 stay, 7 decays. */
    static final int HOLD = 6;

    private static final Set<String> REPLACEABLE_BY_TREES = new HashSet<String>(Arrays.asList(
            "trickytrialsbackport:pale_moss_carpet", "trickytrialsbackport:pale_hanging_moss", "trickytrialsbackport:leaf_litter",
            "cavesandcliffsbackport:moss_carpet", "cavesandcliffsbackport:hanging_roots", "cavesandcliffsbackport:glow_lichen",
            "cavesandcliffsbackport:small_dripleaf", "cavesandcliffsbackport:big_dripleaf", "cavesandcliffsbackport:big_dripleaf_stem",
            "wildupdatebackport:mangrove_propagule", "gamedropsbackport:leaf_litter", "gamedropsbackport:bush",
            "gamedropsbackport:firefly_bush", "gamedropsbackport:short_dry_grass", "gamedropsbackport:tall_dry_grass"));

    private Canopy() {
    }

    /** Wood that holds leaves: a Dynamic Trees branch or any log, as vanilla's {@code #logs}. */
    static boolean isWood(IBlockState state) {
        return TreeHelper.isBranch(state) || state.getBlock() instanceof BlockLog;
    }

    static boolean isLeaves(IBlockState state) {
        return state.getBlock() instanceof BlockDynamicLeaves || state.getBlock() instanceof BlockLeaves;
    }

    /** Leaf steps from {@code pos} to the nearest wood (1 beside it), or 0 when none is within {@link #HOLD}. */
    static int distance(IBlockAccess world, BlockPos pos) {
        Map<BlockPos, Integer> seen = new HashMap<BlockPos, Integer>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<BlockPos>();
        seen.put(pos, 0);
        queue.add(pos);
        while (!queue.isEmpty()) {
            BlockPos p = queue.poll();
            int d = seen.get(p);
            for (EnumFacing f : EnumFacing.VALUES) {
                BlockPos n = p.offset(f);
                if (seen.containsKey(n)) {
                    continue;
                }
                IBlockState s = world.getBlockState(n);
                if (isWood(s)) {
                    return d + 1;
                }
                if (d + 1 < HOLD && isLeaves(s)) {
                    seen.put(n, d + 1);
                    queue.add(n);
                }
            }
        }
        return 0;
    }

    /** Dynamic Trees' hydro (1-4) for a leaf at a vanilla distance (1-6): nearer is wetter. */
    static int hydro(int distance) {
        return Math.max(1, Math.min(4, 5 - (distance + 1) / 2));
    }

    /** {@code #replaceable_by_trees}, for what stands beside a trunk. Never a tree's own part or another trunk's shell. */
    static boolean replaceableByTrees(World world, BlockPos pos, IBlockState state) {
        Block b = state.getBlock();
        if (b == ModBlocks.blockTrunkShell || TreeHelper.isTreePart(b) || state.getMaterial().isLiquid()) {
            return false;
        }
        if (b instanceof BlockBush || state.getMaterial() == Material.PLANTS || state.getMaterial() == Material.VINE
                || state.getMaterial() == Material.LEAVES) {
            return true;
        }
        return b.getRegistryName() != null && REPLACEABLE_BY_TREES.contains(b.getRegistryName().toString());
    }

    /** Clears the eight blocks around a trunk log of what a vanilla tree would grow through. */
    static void clearShell(World world, BlockPos core, int flags) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                BlockPos p = core.add(dx, 0, dz);
                IBlockState s = world.getBlockState(p);
                if (!world.isAirBlock(p) && replaceableByTrees(world, p, s)) {
                    world.setBlockState(p, net.minecraft.init.Blocks.AIR.getDefaultState(), flags);
                }
            }
        }
    }

    /**
     * After a cut: the leaves in a box that no wood holds any more (more than {@link #HOLD} leaves from all wood), which
     * vanilla would let decay and Dynamic Trees fells with the tree.
     */
    static Set<BlockPos> unheld(World world, BlockPos lo, BlockPos hi) {
        Map<BlockPos, Integer> dist = new HashMap<BlockPos, Integer>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<BlockPos>();
        for (BlockPos p : BlockPos.getAllInBox(lo.add(-HOLD, -HOLD, -HOLD), hi.add(HOLD, HOLD, HOLD))) {
            if (isWood(world.getBlockState(p))) {
                dist.put(p, 0);
                queue.add(p);
            }
        }
        while (!queue.isEmpty()) {
            BlockPos p = queue.poll();
            int d = dist.get(p);
            if (d >= HOLD) {
                continue;
            }
            for (EnumFacing f : EnumFacing.VALUES) {
                BlockPos n = p.offset(f);
                if (!dist.containsKey(n) && isLeaves(world.getBlockState(n))) {
                    dist.put(n, d + 1);
                    queue.add(n);
                }
            }
        }
        Set<BlockPos> out = new HashSet<BlockPos>();
        for (BlockPos p : BlockPos.getAllInBox(lo, hi)) {
            if (!dist.containsKey(p) && world.getBlockState(p).getBlock() instanceof BackportLeaves) {
                out.add(p);
            }
        }
        return out;
    }
}
