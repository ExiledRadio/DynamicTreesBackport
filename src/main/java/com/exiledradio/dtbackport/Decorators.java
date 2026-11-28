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
        } else if (family.equals("poplar") && (flags != 2 || !grownForBackport())) {
            // A poplar Game Drops Backport asked Core to grow (a camp's) gets its decorators there. One Dynamic Trees'
            // biome worldgen placed (the dappled forest's) is 26.3's _leaf_litter tree: leaf litter and shelf mushrooms
            // here, as is a grown one's mushrooms.
            if (flags == 2) {
                leafLitter(world, rand, logs, 96, 4, 2, false, flags);
                leafLitter(world, rand, logs, 150, 2, 2, true, flags);
            }
            shelfMushrooms(world, rand, rootPos.up(), flags);
        }
    }

    // --- poplar: the shelf mushroom decorator on a standing tree (Game Drops Backport's PoplarFeatures, 0.4) ---------

    /**
     * Two neighboring sides picked once; each trunk log 1 to 4 above the first tries them in order (a quarter each) and
     * takes the first spot that is free, not wet and has no mushroom under it. Up to the highest mushroom the trunk is
     * a whole log, as a shelf mushroom sits against one.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void shelfMushrooms(World world, Random rand, BlockPos base, int flags) {
        Block shelf = Trees.block(Trees.GD, "shelf_mushroom");
        if (shelf == null || rand.nextFloat() >= 0.4F) {
            return;
        }
        EnumFacing[] horizontal = {EnumFacing.NORTH, EnumFacing.EAST, EnumFacing.SOUTH, EnumFacing.WEST};
        EnumFacing a = horizontal[rand.nextInt(4)];
        EnumFacing[] sides = {a, a.rotateY()};
        int top = -1;
        // The trunk's bottom two logs only (vanilla's 1 to 4 up made a dynamic poplar a whole log to its limbs).
        for (int dy = 0; dy <= 1; dy++) {
            BlockPos log = base.up(dy);
            if (!TreeHelper.isBranch(world.getBlockState(log))) {
                break;
            }
            for (EnumFacing f : sides) {
                if (!(rand.nextFloat() > 0.25F)) {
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
        if (top < 0) {
            return;
        }
        // A whole log behind the mushrooms, then two sizes thinner a block up, to the trunk's own thickness; the top two
        // logs (and the leaves they feed) stay as grown.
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
        java.util.Set<BlockPos> all = new java.util.HashSet<BlockPos>(plan.allLeaves());
        all.addAll(plan.logs());
        return decorated(world, family, rootPos, all, 0);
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
