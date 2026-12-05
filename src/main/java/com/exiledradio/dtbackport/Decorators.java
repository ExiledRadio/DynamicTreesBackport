package com.exiledradio.dtbackport;

import com.ferreusveritas.dynamictrees.api.TreeHelper;
import com.ferreusveritas.dynamictrees.api.treedata.ILeavesProperties;
import com.ferreusveritas.dynamictrees.blocks.BlockDynamicLeaves;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import net.minecraft.block.Block;
import net.minecraft.block.BlockVine;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.util.EnumFacing;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * The vanilla tree decorators the static trees have, on the dynamic ones, with the static trees' numbers: a mangrove's
 * leaf vines and hanging propagules (Wild Update Backport's {@code WorldGenMangroveTree}), a pale oak's pale moss
 * (Tricky Trials Backport's {@code PaleMossDecorator}). Run once per tree: when it generates, or when a growing tree's
 * shape is complete.
 */
final class Decorators {

    private Decorators() {
    }

    /** The tree's logs (its planned branches that are there) and its leaves, both sorted by height as vanilla sorts them. */
    static void decorate(World world, Random rand, String family, BlockPos rootPos, Plan plan, List<Trees.LeavesDef> leavesDefs, int flags) {
        decorate(world, rand, family, rootPos, plan.logs(), leavesDefs, flags);
    }

    /** @param treeLogs the tree's logs, relative to its root (a plan's, or a Dynamic Trees-grown tree's branches) */
    static void decorate(World world, Random rand, String family, BlockPos rootPos, java.util.Collection<BlockPos> treeLogs,
            List<Trees.LeavesDef> leavesDefs, int flags) {
        List<BlockPos> logs = new ArrayList<BlockPos>();
        int minX = 0, maxX = 0, minY = 0, maxY = 0, minZ = 0, maxZ = 0;
        for (BlockPos p : treeLogs) {
            BlockPos at = rootPos.add(p);
            if (TreeHelper.isBranch(world.getBlockState(at))) {
                logs.add(at);
            }
            minX = Math.min(minX, p.getX());
            maxX = Math.max(maxX, p.getX());
            minY = Math.min(minY, p.getY());
            maxY = Math.max(maxY, p.getY());
            minZ = Math.min(minZ, p.getZ());
            maxZ = Math.max(maxZ, p.getZ());
        }
        Set<ILeavesProperties> ours = new HashSet<ILeavesProperties>();
        for (Trees.LeavesDef l : leavesDefs) {
            ours.add(l.properties);
        }
        List<BlockPos> leaves = new ArrayList<BlockPos>();
        for (BlockPos p : BlockPos.getAllInBox(rootPos.add(minX - 6, minY, minZ - 6), rootPos.add(maxX + 6, maxY + 6, maxZ + 6))) {
            // Only what is in the world now: reading a chunk not yet generated would generate it, populate it and
            // grow its trees from inside this one (cascading worldgen; in the 1.18 terrain, a stack overflow).
            if (!world.isBlockLoaded(p)) {
                continue;
            }
            IBlockState s = world.getBlockState(p);
            if (s.getBlock() instanceof BlockDynamicLeaves && ours.contains(((BlockDynamicLeaves) s.getBlock()).getProperties(s))) {
                leaves.add(p);
            }
        }
        Comparator<BlockPos> byY = Comparator.comparingInt(BlockPos::getY);
        logs.sort(byY);
        leaves.sort(byY);
        if (family.equals("mangrove")) {
            vines(world, rand, leaves, flags);
            hangingPropagules(world, rand, leaves, flags);
        } else if (family.equals("paleoak")) {
            paleMoss(world, rand, logs, leaves, flags);
        } else if (family.equals("crimson") || family.equals("warped")) {
            fungus(world, rand, family.equals("crimson"), own(leaves, logs), flags);
        } else if (family.equals("poplar") && (flags != 2 || !grownForBackport())) {
            // A poplar Game Drops Backport asked Core to grow (a camp's) gets its decorators there. One Dynamic Trees'
            // biome worldgen placed (the dappled forest's) is 26.3's _leaf_litter tree: leaf litter and shelf mushrooms
            // here, as is a grown one's mushrooms.
            if (flags == 2) {
                leafLitter(world, rand, logs, 96, 4, 2, false, flags);
                leafLitter(world, rand, logs, 150, 2, 2, true, flags);
            }
            shelfMushrooms(world, rootPos, flags);
        }
    }

    // --- poplar: the shelf mushroom decorator on a standing tree (Game Drops Backport's PoplarFeatures, 0.4) ---------

    /**
     * Two neighboring sides picked once; each trunk log 1 to 4 above the first tries them in order (a quarter each) and
     * takes the first spot that is free, not wet and has no mushroom under it. Up to the highest mushroom the trunk is
     * a whole log, as a shelf mushroom sits against one.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    /**
     * The poplar's one roll for shelf mushrooms (26.3's 0.4 a tree), and the draws that place them: from the world seed
     * and the tree's root, so a tree rolls once whether its mushrooms come at generation or when it is grown.
     */
    private static Random shelfRoll(World world, BlockPos rootPos) {
        return new Random(world.getSeed() ^ rootPos.toLong() * 0x9E3779B97F4A7C15L ^ 0x7368656c66L);
    }

    /** Shelf mushrooms (or Game Drops Backport's sprouts) already on the trunk's bottom two logs. */
    private static int shelvesOn(World world, BlockPos base) {
        Block shelf = Trees.block(Trees.GD, "shelf_mushroom");
        Block sprout = Trees.block(Trees.GD, "shelf_mushroom_sprout");
        int top = -1;
        for (int dy = 0; dy <= 1; dy++) {
            for (EnumFacing f : EnumFacing.HORIZONTALS) {
                Block b = world.getBlockState(base.up(dy).offset(f)).getBlock();
                if (b != Blocks.AIR && (b == shelf || b == sprout)) {
                    top = dy;
                }
            }
        }
        return top;
    }

    /**
     * A young or middling generated poplar that won its roll: Game Drops Backport's growing shelf mushroom in the
     * mushroom's place, at a stage by the tree's own, and only against a trunk log thick enough to hold one (the sprout
     * reaches 2 pixels into the block behind: radius 6 or more), with no thickening. The sprout grows into the mushroom
     * once the trunk behind it is a whole log; a tree whose trunk is still thinner gets its mushrooms when it is grown.
     */
    static void shelfSprouts(World world, BlockPos rootPos, float treeStage, int flags) {
        Block sprout = Trees.block(Trees.GD, "shelf_mushroom_sprout");
        Random rand = shelfRoll(world, rootPos);
        if (sprout == null || rand.nextFloat() >= 0.4F) {
            return;
        }
        BlockPos base = rootPos.up();
        EnumFacing[] horizontal = {EnumFacing.NORTH, EnumFacing.EAST, EnumFacing.SOUTH, EnumFacing.WEST};
        EnumFacing a = horizontal[rand.nextInt(4)];
        EnumFacing[] sides = {a, a.rotateY()};
        int stage = treeStage < 0.4F ? 0 : treeStage < 0.6F ? 1 : 2;
        boolean placed = false;
        // The tree won its roll: it has at least one, the first spot that takes it when the side draws give none.
        for (int pass = 0; pass < 2 && !placed; pass++) {
        for (int dy = 0; dy <= 1 && !placed; dy++) {
            BlockPos log = base.up(dy);
            IBlockState ls = world.getBlockState(log);
            if (!TreeHelper.isBranch(ls)) {
                break;
            }
            for (EnumFacing f : pass == 0 ? sides : horizontal) {
                if (pass == 1 || !(rand.nextFloat() > 0.25F)) {
                    BlockPos at = log.offset(f);
                    if (TreeHelper.getRadius(world, log) >= SPROUT_RADIUS && mushroomSpot(world, at)) {
                        IBlockState state = sprout.getDefaultState();
                        for (IProperty p : state.getPropertyKeys()) {
                            if (p.getName().equals("stage")) {
                                state = state.withProperty(p, stage);
                            } else if (p.getName().equals("facing") && p.getAllowedValues().contains(f)) {
                                state = state.withProperty(p, f);
                            }
                        }
                        world.setBlockState(at, state, flags);
                        placed = true;
                        break;
                    }
                }
            }
        }
        }
    }

    /** The thinnest trunk a sprout stands against (Game Drops Backport's {@code MIN_BRANCH_RADIUS}). */
    static final int SPROUT_RADIUS = 4;

    private static void shelfMushrooms(World world, BlockPos rootPos, int flags) {
        Block shelf = Trees.block(Trees.GD, "shelf_mushroom");
        BlockPos base = rootPos.up();
        // Rolled once a tree: a tree that has its sprouts (or mushrooms) from generation gets no second roll, only the
        // whole log behind them that lets a sprout grow into its mushroom.
        int already = shelvesOn(world, base);
        if (already >= 0) {
            thickenBehind(world, base, already, flags);
            return;
        }
        Random rand = shelfRoll(world, rootPos);
        if (shelf == null || rand.nextFloat() >= 0.4F) {
            return;
        }
        EnumFacing[] horizontal = {EnumFacing.NORTH, EnumFacing.EAST, EnumFacing.SOUTH, EnumFacing.WEST};
        EnumFacing a = horizontal[rand.nextInt(4)];
        EnumFacing[] sides = {a, a.rotateY()};
        int top = -1;
        // The trunk's bottom two logs only (vanilla's 1 to 4 up made a dynamic poplar a whole log to its limbs). A tree
        // that won its roll has at least one: the first spot that takes it when the side draws give none.
        for (int pass = 0; pass < 2 && top < 0; pass++) {
        for (int dy = 0; dy <= 1; dy++) {
            BlockPos log = base.up(dy);
            if (!TreeHelper.isBranch(world.getBlockState(log)) || pass == 1 && top >= 0) {
                break;
            }
            for (EnumFacing f : pass == 0 ? sides : horizontal) {
                if (pass == 1 || !(rand.nextFloat() > 0.25F)) {
                    BlockPos at = log.offset(f);
                    if (mushroomSpot(world, at) && world.getBlockState(at.down()).getBlock() != shelf) {
                        IBlockState state = shelf.getDefaultState();
                        for (IProperty p : state.getPropertyKeys()) {
                            if (p.getName().equals("age")) {
                                state = state.withProperty(p, rand.nextInt(2));
                            } else if (p.getName().equals("facing") && p.getAllowedValues().contains(f)) {
                                state = state.withProperty(p, f);
                            }
                        }
                        world.setBlockState(at, state, flags);
                        top = dy;
                        break;
                    }
                }
            }
        }
        }
        if (top < 0) {
            return;
        }
        thickenBehind(world, base, top, flags);
    }

    /**
     * A whole log behind the mushrooms (up to the trunk's {@code top} log from its base), then two sizes thinner a block
     * up, to the trunk's own thickness; the top two logs (and the leaves they feed) stay as grown.
     */
    private static void thickenBehind(World world, BlockPos base, int top, int flags) {
        int height = 0;
        while (TreeHelper.isBranch(world.getBlockState(base.up(height)))) {
            height++;
        }
        for (int dy = 0; dy < height - 2; dy++) {
            int want = dy <= top ? 8 : 8 - 2 * (dy - top);
            if (want <= 1) {
                break;
            }
            IBlockState s = world.getBlockState(base.up(dy));
            if (s.getBlock() instanceof com.ferreusveritas.dynamictrees.blocks.BlockBranch
                    && ((com.ferreusveritas.dynamictrees.blocks.BlockBranch) s.getBlock()).getRadius(s) < want) {
                ((com.ferreusveritas.dynamictrees.blocks.BlockBranch) s.getBlock()).setRadius(world, base.up(dy), want, null, flags);
            }
        }
    }

    private static java.lang.reflect.Method growing;
    private static boolean lookedForGrowing;

    /** Core 1.5.0's {@code DynamicTrees.growing()}: a backport's own decoration is growing this tree. False on an older Core. */
    private static boolean grownForBackport() {
        if (!lookedForGrowing) {
            lookedForGrowing = true;
            try {
                growing = com.exiledradio.backportcore.compat.DynamicTrees.class.getMethod("growing");
            } catch (NoSuchMethodException | LinkageError e) {
                growing = null;
            }
        }
        if (growing == null) {
            return false;
        }
        try {
            return (Boolean) growing.invoke(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    private static final EnumFacing[] HORIZONTAL = {EnumFacing.NORTH, EnumFacing.EAST, EnumFacing.SOUTH, EnumFacing.WEST};

    /**
     * Game Drops Backport's {@code leafLitter} (26.3's {@code PlaceOnGroundDecorator}): {@code tries} times, a spot within
     * {@code radius} of the trunk's bottom and {@code height} of its level; on a full block, air above, open to the sky
     * through leaves; Tricky Trials Backport's leaf litter, a random facing and 1 to 3 (or 4) segments.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void leafLitter(World world, Random rand, List<BlockPos> logs, int tries, int radius, int height,
            boolean four, int flags) {
        Block litter = Trees.block(Trees.TT, "leaf_litter");
        if (litter == null || logs.isEmpty()) {
            return;
        }
        int minY = logs.get(0).getY();
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
        for (BlockPos p : logs) {
            if (p.getY() == minY) {
                minX = Math.min(minX, p.getX());
                maxX = Math.max(maxX, p.getX());
                minZ = Math.min(minZ, p.getZ());
                maxZ = Math.max(maxZ, p.getZ());
            }
        }
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int i = 0; i < tries; i++) {
            at.setPos(minX - radius + rand.nextInt(maxX - minX + 2 * radius + 1),
                    minY - height + rand.nextInt(2 * height + 1),
                    minZ - radius + rand.nextInt(maxZ - minZ + 2 * radius + 1));
            BlockPos above = at.up();
            if (!world.isBlockLoaded(at)) {
                continue;
            }
            IBlockState aboveState = world.getBlockState(above);
            IBlockState ground = world.getBlockState(at);
            if ((aboveState.getBlock().isAir(aboveState, world, above) || aboveState.getBlock() == Blocks.VINE)
                    && ground.isOpaqueCube() && ground.isFullCube()
                    && motionBlockingNoLeaves(world, at.getX(), at.getZ()) <= above.getY()) {
                int pick = rand.nextInt(four ? 16 : 12);
                IBlockState s = litter.getDefaultState();
                for (IProperty p : s.getPropertyKeys()) {
                    if ("facing".equals(p.getName()) && p.getAllowedValues().contains(HORIZONTAL[pick % 4])) {
                        s = s.withProperty(p, HORIZONTAL[pick % 4]);
                    } else if ("segment_amount".equals(p.getName()) && p.getAllowedValues().contains(pick / 4 + 1)) {
                        s = s.withProperty(p, pick / 4 + 1);
                    }
                }
                world.setBlockState(above, s, flags);
            }
        }
    }

    /** {@code MOTION_BLOCKING_NO_LEAVES}: one above the highest solid or liquid block that is not leaves. */
    private static int motionBlockingNoLeaves(World world, int x, int z) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(x, world.getHeight(x, z) + 1, z);
        while (at.getY() > 0) {
            at.setY(at.getY() - 1);
            IBlockState s = world.getBlockState(at);
            if ((s.getMaterial().blocksMovement() || s.getMaterial().isLiquid())
                    && s.getMaterial() != net.minecraft.block.material.Material.LEAVES
                    && !(s.getBlock() instanceof BlockDynamicLeaves)) {
                return at.getY() + 1;
            }
        }
        return 0;
    }

    /** {@code isBlockReplaceableWithShelfMushroom}: replaceable, and no water there or beside it. */
    private static boolean mushroomSpot(World world, BlockPos pos) {
        if (!world.getBlockState(pos).getBlock().isReplaceable(world, pos)) {
            return false;
        }
        for (BlockPos p : new BlockPos[] {pos, pos.east(), pos.west(), pos.north(), pos.south()}) {
            Block b = world.getBlockState(p).getBlock();
            if (b == Blocks.WATER || b == Blocks.FLOWING_WATER) {
                return false;
            }
        }
        return true;
    }

    /**
     * Whether a tree already has its decorations (so a reloaded world never decorates it twice): a vine or hanging
     * propagule, or hanging pale moss, under this tree's own canopy. Not a neighbor's, and not moss carpet, which a
     * patch spreads well past its tree.
     */
    static boolean decorated(World world, String family, BlockPos rootPos, Plan plan) {
        if (family.equals("crimson") || family.equals("warped")) {
            return fungusDecorated(world, rootPos, plan);
        }
        java.util.Set<BlockPos> all = new java.util.HashSet<BlockPos>(plan.allLeaves());
        all.addAll(plan.logs());
        return decorated(world, family, rootPos, all, 0);
    }

    /** A shroomlight in this fungus's own hat (within 3 of its wood): a neighbor's in a forest is not this one's. */
    private static boolean fungusDecorated(World world, BlockPos rootPos, Plan plan) {
        Block shroomlight = Trees.block(Trees.NU, "shroomlight");
        if (shroomlight == null) {
            return true;
        }
        for (BlockPos p : plan.logs()) {
            BlockPos at = rootPos.add(p);
            if (!world.isBlockLoaded(at) || !TreeHelper.isBranch(world.getBlockState(at))) {
                continue;
            }
            for (BlockPos q : BlockPos.getAllInBoxMutable(at.add(-3, -3, -3), at.add(3, 3, 3))) {
                if (world.isBlockLoaded(q) && world.getBlockState(q).getBlock() == shroomlight) {
                    return true;
                }
            }
        }
        return false;
    }

    /** @param points the tree's blocks, relative to its root; @param pad how far its leaves reach past them */
    static boolean decorated(World world, String family, BlockPos rootPos, java.util.Collection<BlockPos> points, int pad) {
        Block[] marks;
        if (family.equals("mangrove")) {
            marks = new Block[] {Blocks.VINE, Trees.block(Trees.WU, "mangrove_propagule")};
        } else if (family.equals("paleoak")) {
            marks = new Block[] {Trees.block(Trees.TT, "pale_hanging_moss")};
        } else if (family.equals("poplar")) {
            marks = new Block[] {Trees.block(Trees.GD, "shelf_mushroom")};
        } else if (family.equals("crimson") || family.equals("warped")) {
            marks = new Block[] {Trees.block(Trees.NU, "shroomlight")};
            pad = Math.max(pad, 3);
        } else {
            return true;
        }
        int minX = 0, maxX = 0, minZ = 0, maxZ = 0, maxY = 0;
        for (BlockPos p : points) {
            minX = Math.min(minX, p.getX());
            maxX = Math.max(maxX, p.getX());
            minZ = Math.min(minZ, p.getZ());
            maxZ = Math.max(maxZ, p.getZ());
            maxY = Math.max(maxY, p.getY());
        }
        for (BlockPos p : BlockPos.getAllInBoxMutable(rootPos.add(minX - pad, 0, minZ - pad), rootPos.add(maxX + pad, maxY + pad, maxZ + pad))) {
            if (!world.isBlockLoaded(p)) {
                continue;
            }
            Block b = world.getBlockState(p).getBlock();
            for (Block m : marks) {
                if (m != null && b == m) {
                    return true;
                }
            }
        }
        return false;
    }

    // --- mangrove: LeaveVineDecorator(0.125) and AttachedToLeavesDecorator(0.14, 1, 0, propagule, 2, down) -----------

    /**
     * A huge fungus's hat, as 1.16's {@code HugeFungusFeature} decorates it: shroomlights inside the hat, seen from below,
     * at vanilla's rate (at least one in a grown hat), and under a crimson hat weeping vines, 1 to 5 long (twice that one time in
     * seven), from about one underside block in twelve.
     */
    private static void fungus(World world, Random rand, boolean crimson, List<BlockPos> leaves, int flags) {
        Block shroomlight = Trees.block(Trees.NU, "shroomlight");
        if (shroomlight == null || leaves.isEmpty()) {
            return;
        }
        // Vanilla (HugeFungusFeature.placeHat) puts shroomlights in the hat's inside, 10% of its blocks, 1% on its
        // corners and almost never on its outer faces; its rim's hanging blocks are wart only. Vanilla's inside is
        // mostly air, so they show from below: here, the underside's wart that is closed in on all four sides and
        // above, at 10%. Never two side by side. A grown hat with such a spot has at least one.
        List<BlockPos> spots = new ArrayList<>();
        List<BlockPos> lights = new ArrayList<>();
        for (BlockPos leaf : leaves) {
            if (!dry(world, leaf) || !hat(world, leaf.up(), shroomlight)) {
                continue;
            }
            int open = 0;
            for (EnumFacing f : EnumFacing.HORIZONTALS) {
                open += hat(world, leaf.offset(f), shroomlight) ? 0 : 1;
            }
            float chance;
            if (open == 0 && world.isAirBlock(leaf.down())) {
                spots.add(leaf);
                chance = 0.1F;
            } else if (open == 2) {
                chance = 0.01F;
            } else {
                chance = open == 0 ? 0.0F : 0.0005F;
            }
            if (rand.nextFloat() < chance && !nearLight(world, leaf, shroomlight, lights)) {
                lights.add(leaf);
            }
        }
        if (lights.isEmpty() && !spots.isEmpty()) {
            lights.add(spots.get(rand.nextInt(spots.size())));
        }
        for (BlockPos light : lights) {
            world.setBlockState(light, shroomlight.getDefaultState(), flags);
        }
        Block tip = Trees.block(Trees.NU, "weeping_vines");
        Block body = Trees.block(Trees.NU, "weeping_vines_plant");
        if (!crimson || tip == null || body == null) {
            return;
        }
        for (BlockPos leaf : leaves) {
            if (!(world.getBlockState(leaf).getBlock() instanceof com.ferreusveritas.dynamictrees.blocks.BlockDynamicLeaves)
                    || !world.isAirBlock(leaf.down()) || rand.nextFloat() >= 0.08F) {
                continue;
            }
            int length = net.minecraft.util.math.MathHelper.getInt(rand, 1, 5);
            if (rand.nextInt(7) == 0) {
                length *= 2;
            }
            BlockPos p = leaf.down();
            for (int i = 0; i < length && world.isAirBlock(p); i++) {
                boolean last = i == length - 1 || !world.isAirBlock(p.down());
                world.setBlockState(p, last ? vineTip(tip, net.minecraft.util.math.MathHelper.getInt(rand, 23, 25)) : body.getDefaultState(), flags);
                if (last) {
                    break;
                }
                p = p.down();
            }
        }
    }

    /** Wart, a shroomlight or stem: part of a fungus's hat. */
    static boolean hat(World world, BlockPos pos, Block shroomlight) {
        IBlockState n = world.getBlockState(pos);
        return n.getBlock() instanceof BlockDynamicLeaves || n.getBlock() == shroomlight || TreeHelper.isBranch(n);
    }

    /** A shroomlight beside it, in the world or already picked. */
    private static boolean nearLight(World world, BlockPos pos, Block shroomlight, List<BlockPos> picked) {
        for (EnumFacing f : EnumFacing.VALUES) {
            BlockPos n = pos.offset(f);
            if (world.getBlockState(n).getBlock() == shroomlight || picked.contains(n)) {
                return true;
            }
        }
        return false;
    }

    /** The leaves within 3 of one of these logs: a fungus's own hat, not a neighbor's in a forest. */
    static List<BlockPos> own(List<BlockPos> leaves, java.util.Collection<BlockPos> logs) {
        List<BlockPos> out = new ArrayList<>();
        for (BlockPos l : leaves) {
            for (BlockPos w : logs) {
                if (Math.abs(l.getX() - w.getX()) <= 3 && Math.abs(l.getY() - w.getY()) <= 3 && Math.abs(l.getZ() - w.getZ()) <= 3) {
                    out.add(l);
                    break;
                }
            }
        }
        return out;
    }

    /** A shroomlight held by its hat: wart, another shroomlight or stem beside, above or below it. */
    static boolean attached(World world, BlockPos pos, Block shroomlight) {
        for (EnumFacing f : EnumFacing.VALUES) {
            if (hat(world, pos.offset(f), shroomlight)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Wart that waters only the block below it: not wet (4) and not beside the stem or a rib. A shroomlight in place of
     * a wet one would take the wart round it.
     */
    private static boolean dry(World world, BlockPos leaf) {
        IBlockState s = world.getBlockState(leaf);
        if (!(s.getBlock() instanceof BlockDynamicLeaves) || s.getValue(BlockDynamicLeaves.HYDRO) >= 4) {
            return false;
        }
        for (EnumFacing f : EnumFacing.VALUES) {
            if (TreeHelper.isBranch(world.getBlockState(leaf.offset(f)))) {
                return false;
            }
        }
        return true;
    }

    /** A weeping vine tip at vanilla's age (0-25), folded into Nether Update Backport's age range. */
    private static IBlockState vineTip(Block tip, int age25) {
        IBlockState s = tip.getDefaultState();
        for (net.minecraft.block.properties.IProperty<?> p : s.getPropertyKeys()) {
            if (p.getName().equals("age") && p instanceof net.minecraft.block.properties.PropertyInteger) {
                net.minecraft.block.properties.PropertyInteger age = (net.minecraft.block.properties.PropertyInteger) p;
                int max = 0;
                for (Integer v : age.getAllowedValues()) {
                    max = Math.max(max, v);
                }
                return s.withProperty(age, Math.min(max, age25 * (max + 1) / 25));
            }
        }
        return s;
    }

    private static void vines(World world, Random random, List<BlockPos> leaves, int flags) {
        for (BlockPos leaf : leaves) {
            vineAt(world, random, leaf.west(), BlockVine.EAST, flags);
            vineAt(world, random, leaf.east(), BlockVine.WEST, flags);
            vineAt(world, random, leaf.north(), BlockVine.SOUTH, flags);
            vineAt(world, random, leaf.south(), BlockVine.NORTH, flags);
        }
    }

    private static void vineAt(World world, Random random, BlockPos pos, PropertyBool side, int flags) {
        if (random.nextFloat() >= 0.125F || !world.isAirBlock(pos)) {
            return;
        }
        IBlockState vine = Blocks.VINE.getDefaultState().withProperty(side, true);
        world.setBlockState(pos, vine, flags);
        BlockPos p = pos.down();
        for (int left = 4; world.isAirBlock(p) && left > 0; left--) {
            world.setBlockState(p, vine, flags);
            p = p.down();
        }
    }

    private static void hangingPropagules(World world, Random random, List<BlockPos> leaves, int flags) {
        Block propagule = Trees.block(Trees.WU, "mangrove_propagule");
        if (propagule == null) {
            return;
        }
        List<BlockPos> shuffled = new ArrayList<BlockPos>(leaves);
        Collections.shuffle(shuffled, random);
        Set<BlockPos> excluded = new HashSet<BlockPos>();
        for (BlockPos leaf : shuffled) {
            BlockPos target = leaf.down();
            if (excluded.contains(target) || random.nextFloat() >= 0.14F) {
                continue;
            }
            if (!world.isAirBlock(leaf.down(1)) || !world.isAirBlock(leaf.down(2))) {
                continue;
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    excluded.add(target.add(dx, 0, dz));
                }
            }
            world.setBlockState(target, hanging(propagule.getDefaultState(), random.nextInt(5)), flags);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static IBlockState hanging(IBlockState state, int age) {
        for (IProperty p : state.getPropertyKeys()) {
            if (p.getName().equals("hanging")) {
                state = state.withProperty(p, Boolean.TRUE);
            } else if (p.getName().equals("age") && p.getAllowedValues().contains(age)) {
                state = state.withProperty(p, age);
            }
        }
        return state;
    }

    // --- pale oak: PaleMossDecorator(ground 0.8, trunk 0.4, leaves 0.15) --------------------------------------------

    private static void paleMoss(World world, Random rand, List<BlockPos> logs, List<BlockPos> leaves, int flags) {
        Block moss = Trees.block(Trees.TT, "pale_hanging_moss");
        if (moss == null || logs.isEmpty()) {
            return;
        }
        List<BlockPos> shuffled = new ArrayList<BlockPos>(logs);
        Collections.shuffle(shuffled, rand);
        BlockPos lowest = shuffled.get(0);
        for (BlockPos p : shuffled) {
            if (p.getY() < lowest.getY()) {
                lowest = p;
            }
        }
        if (rand.nextFloat() < 0.8F) {
            try {
                Class.forName("com.exiledradio.trickytrialsbackport.palegarden.PaleGardenFeatures")
                        .getMethod("mossPatch", World.class, Random.class, BlockPos.class, boolean.class)
                        .invoke(null, world, rand, lowest.up(), false);
            } catch (ReflectiveOperationException | RuntimeException e) {
                DynamicTreesBackport.LOGGER.debug("No pale moss patch", e);
            }
        }
        for (BlockPos log : logs) {
            if (rand.nextFloat() < 0.4F && world.isAirBlock(log.down())) {
                hanger(world, rand, log.down(), moss.getDefaultState(), flags);
            }
        }
        for (BlockPos leaf : leaves) {
            if (rand.nextFloat() < 0.15F && world.isAirBlock(leaf.down())) {
                hanger(world, rand, leaf.down(), moss.getDefaultState(), flags);
            }
        }
    }

    private static void hanger(World world, Random rand, BlockPos pos, IBlockState moss, int flags) {
        while (world.isAirBlock(pos.down()) && !(rand.nextFloat() < 0.5F)) {
            world.setBlockState(pos, moss, flags);
            pos = pos.down();
        }
        world.setBlockState(pos, moss, flags);
    }
}
