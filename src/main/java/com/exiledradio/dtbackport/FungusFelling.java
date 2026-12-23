package com.exiledradio.dtbackport;

import com.ferreusveritas.dynamictrees.api.TreeHelper;
import com.ferreusveritas.dynamictrees.blocks.BlockBranch;
import com.ferreusveritas.dynamictrees.trees.Species;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What falls with a felled fungus: its own hat, wart and shroomlights, all of it and nothing of a neighbor's.
 *
 * <p>Dynamic Trees' own clearing takes the leaves within 3 blocks of the felled tips and leaves those within a whole leaf
 * cluster of any standing tip. In a fungus forest the hats touch, so it left pieces of the felled hat wherever a
 * neighbor's rib was near, held by nothing. Here each block goes to the fungus whose wood holds it, by the same rule the
 * hat grows by ({@link FungusKit}): wart beside thin wood, the ring round that, and two blocks hanging under it.</p>
 *
 * <ul>
 *   <li>Held by standing wood: it stays, shared or not.</li>
 *   <li>Held only by the felled wood: it falls.</li>
 *   <li>Wart by the felled wood that no wood holds and that is joined to none: it falls too (an old hat's leftovers).</li>
 *   <li>A shroomlight falls only where the felled hat's inside had one to place (never beside the wood, as the hat never
 *   has one there), so a lamp a player hung on, under or by the hat stays. One that touched the felled wood and is left
 *   with only air round it falls too.</li>
 * </ul>
 */
final class FungusFelling {

    /** How far from its wood a hat reaches, hanging rim included. */
    private static final int REACH = 4;
    /** How far from the felled wood joined-to-nothing wart is still this hat's. */
    private static final int LOOSE = 6;

    private FungusFelling() {
    }

    /** @param wood the wood standing before the cut, joined to it, and its radii ({@link Branches#mapWood}) */
    static void fell(BlockBranch branch, World world, BlockPos cutPos, Species species, Map<BlockPos, Integer> wood,
            Map<BlockPos, IBlockState> destroyedLeaves, List<BlockBranch.BlockItemStack> drops) {
        Map<BlockPos, Integer> felled = new HashMap<BlockPos, Integer>();
        BlockPos lo = cutPos;
        BlockPos hi = cutPos;
        for (Map.Entry<BlockPos, Integer> e : wood.entrySet()) {
            BlockPos p = e.getKey();
            if (!TreeHelper.isBranch(world.getBlockState(p))) {
                felled.put(p, e.getValue());
                lo = new BlockPos(Math.min(lo.getX(), p.getX()), Math.min(lo.getY(), p.getY()), Math.min(lo.getZ(), p.getZ()));
                hi = new BlockPos(Math.max(hi.getX(), p.getX()), Math.max(hi.getY(), p.getY()), Math.max(hi.getZ(), p.getZ()));
            }
        }
        // The hat and whatever wood can hold a block of it, and beyond it what loose wart may be joined to.
        int r = LOOSE + REACH;
        lo = lo.add(-r, -r, -r);
        hi = hi.add(r, r, r);
        Block shroomlight = Trees.block(Trees.NU, "shroomlight");
        Map<BlockPos, IBlockState> hat = new HashMap<BlockPos, IBlockState>();
        Map<BlockPos, Integer> standing = new HashMap<BlockPos, Integer>();
        // A fungus of the other wood beside it: its shroomlights are its own.
        Set<BlockPos> otherHat = new HashSet<BlockPos>();
        Map<BlockPos, Integer> otherWood = new HashMap<BlockPos, Integer>();
        for (BlockPos q : BlockPos.getAllInBoxMutable(lo, hi)) {
            if (!world.isBlockLoaded(q)) {
                continue;
            }
            IBlockState s = world.getBlockState(q);
            if (s.getBlock() instanceof WartLeaves && species.getFamily().isCompatibleDynamicLeaves(s, world, q)
                    || shroomlight != null && s.getBlock() == shroomlight) {
                hat.put(q.toImmutable(), s);
                if (s.getBlock() == shroomlight) {
                    otherHat.add(q.toImmutable());
                }
            } else if (s.getBlock() instanceof WartLeaves) {
                otherHat.add(q.toImmutable());
            } else if (TreeHelper.isBranch(s)) {
                (((BlockBranch) s.getBlock()).getFamily() == branch.getFamily() ? standing : otherWood).put(q.toImmutable(), TreeHelper.getRadius(world, q));
            }
        }
        Map<BlockPos, Integer> mine = water(hat.keySet(), felled, FungusKit.THIN);
        Map<BlockPos, Integer> others = water(hat.keySet(), standing, FungusKit.THIN);
        // A thick fungus's ribs can be thicker than the wood that waters wart: wart only they touch is still theirs.
        Map<BlockPos, Integer> mineAny = water(hat.keySet(), felled, 8);
        Map<BlockPos, Integer> othersAny = water(hat.keySet(), standing, 8);

        Map<BlockPos, Integer> otherWater = water(otherHat, otherWood, FungusKit.THIN);

        Set<BlockPos> falling = new HashSet<BlockPos>();
        for (Map.Entry<BlockPos, IBlockState> e : hat.entrySet()) {
            BlockPos p = e.getKey();
            if (others.containsKey(p)) {
                continue;
            }
            if (e.getValue().getBlock() == shroomlight) {
                int water = mine.getOrDefault(p, mineAny.getOrDefault(p, 0));
                if (water > 0 && water < 4 && !otherWater.containsKey(p)) {
                    falling.add(p);
                }
            } else if (mine.containsKey(p) || mineAny.containsKey(p) && !othersAny.containsKey(p)) {
                falling.add(p);
            }
        }
        loose(hat, standing, felled.keySet(), falling, shroomlight, lo, hi);

        List<ItemStack> dropList = new ArrayList<ItemStack>();
        for (BlockPos p : falling) {
            IBlockState state = hat.get(p);
            BlockPos rel = p.subtract(cutPos);
            destroyedLeaves.put(rel, state);
            if (state.getBlock() == shroomlight) {
                // The falling tree tells clients only of Dynamic Trees' leaves: taken quietly, as the wart is, a
                // shroomlight stayed on the player's screen, hanging in the air.
                world.setBlockState(p, Blocks.AIR.getDefaultState(), 3);
                drops.add(branch.new BlockItemStack(new ItemStack(shroomlight), rel));
                continue;
            }
            dropList.clear();
            species.getTreeHarvestDrops(world, p, dropList, world.rand);
            // As Dynamic Trees' own: quietly on the server; the falling tree takes them off the client.
            world.setBlockState(p, Blocks.AIR.getDefaultState(), 0);
            for (ItemStack s : dropList) {
                drops.add(branch.new BlockItemStack(s, rel));
            }
        }
        // A rib that grew beside a shroomlight after the hat placed it: the light reads as one put by the wood, but with the
        // rib gone nothing at all is round it.
        for (Map.Entry<BlockPos, IBlockState> e : hat.entrySet()) {
            BlockPos p = e.getKey();
            if (e.getValue().getBlock() == shroomlight && !falling.contains(p) && mineAny.getOrDefault(p, 0) == 4
                    && world.getBlockState(p).getBlock() == shroomlight && BackportSpecies.floats(world, p)) {
                destroyedLeaves.put(p.subtract(cutPos), e.getValue());
                world.setBlockState(p, Blocks.AIR.getDefaultState(), 3);
                drops.add(branch.new BlockItemStack(new ItemStack(shroomlight), p.subtract(cutPos)));
            }
        }
        breakVines(world, falling);
    }

    /**
     * How wet wood keeps each block of the hats ({@link FungusKit}): 4 beside wood no thicker than {@code thickest}, 3
     * beside that, then 2 and 1 straight down. Blocks it does not reach are not in the map.
     */
    private static Map<BlockPos, Integer> water(Set<BlockPos> hat, Map<BlockPos, Integer> wood, int thickest) {
        Map<BlockPos, Integer> water = new HashMap<BlockPos, Integer>();
        List<BlockPos> edge = new ArrayList<BlockPos>();
        for (Map.Entry<BlockPos, Integer> e : wood.entrySet()) {
            if (e.getValue() > thickest) {
                continue;
            }
            for (EnumFacing f : EnumFacing.VALUES) {
                BlockPos n = e.getKey().offset(f);
                if (hat.contains(n) && water.putIfAbsent(n, 4) == null) {
                    edge.add(n);
                }
            }
        }
        for (int value = 3; value > 0; value--) {
            List<BlockPos> next = new ArrayList<BlockPos>();
            for (BlockPos p : edge) {
                for (EnumFacing f : value == 3 ? EnumFacing.VALUES : new EnumFacing[] {EnumFacing.DOWN}) {
                    BlockPos n = p.offset(f);
                    if (hat.contains(n) && water.putIfAbsent(n, value) == null) {
                        next.add(n);
                    }
                }
            }
            edge = next;
        }
        return water;
    }

    /** Adds the wart near the felled wood that, with the falling blocks gone, is joined to no wood. */
    private static void loose(Map<BlockPos, IBlockState> hat, Map<BlockPos, Integer> standing, Set<BlockPos> felled, Set<BlockPos> falling,
            Block shroomlight, BlockPos lo, BlockPos hi) {
        Set<BlockPos> seen = new HashSet<BlockPos>();
        for (BlockPos start : hat.keySet()) {
            if (falling.contains(start) || !seen.add(start)) {
                continue;
            }
            boolean held = false;
            List<BlockPos> piece = new ArrayList<BlockPos>();
            ArrayDeque<BlockPos> queue = new ArrayDeque<BlockPos>();
            queue.add(start);
            while (!queue.isEmpty()) {
                BlockPos p = queue.poll();
                piece.add(p);
                // Cut off by the box's side: what holds it may be past it.
                held |= p.getX() == lo.getX() || p.getX() == hi.getX() || p.getZ() == lo.getZ() || p.getZ() == hi.getZ() || p.getY() == lo.getY()
                        || p.getY() == hi.getY();
                for (EnumFacing f : EnumFacing.VALUES) {
                    BlockPos n = p.offset(f);
                    held |= standing.containsKey(n);
                    if (hat.containsKey(n) && !falling.contains(n) && seen.add(n)) {
                        queue.add(n);
                    }
                }
            }
            if (held) {
                continue;
            }
            for (BlockPos p : piece) {
                if (hat.get(p).getBlock() != shroomlight && near(felled, p)) {
                    falling.add(p);
                }
            }
        }
    }

    private static boolean near(Set<BlockPos> wood, BlockPos p) {
        for (BlockPos w : wood) {
            if (Math.abs(w.getX() - p.getX()) <= LOOSE && Math.abs(w.getY() - p.getY()) <= LOOSE && Math.abs(w.getZ() - p.getZ()) <= LOOSE) {
                return true;
            }
        }
        return false;
    }

    /** Weeping vines that hung from the fallen hat break, as they do when their support goes. */
    private static void breakVines(World world, Set<BlockPos> hat) {
        Block tip = Trees.block(Trees.NU, "weeping_vines");
        Block body = Trees.block(Trees.NU, "weeping_vines_plant");
        if (tip == null) {
            return;
        }
        List<BlockPos> vines = new ArrayList<BlockPos>();
        for (BlockPos p : hat) {
            for (BlockPos q = p.down(); vine(world, q, tip, body); q = q.down()) {
                vines.add(q);
            }
        }
        vines.sort((x, y) -> y.getY() - x.getY());
        for (BlockPos q : vines) {
            if (vine(world, q, tip, body)) {
                world.destroyBlock(q, true);
            }
        }
    }

    private static boolean vine(World world, BlockPos p, Block tip, Block body) {
        Block b = world.getBlockState(p).getBlock();
        return b == tip || b == body;
    }
}
