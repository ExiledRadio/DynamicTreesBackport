package com.exiledradio.dtbackport;

import com.ferreusveritas.dynamictrees.blocks.BlockBranch;
import com.ferreusveritas.dynamictrees.blocks.BlockBranchBasic;
import com.ferreusveritas.dynamictrees.blocks.BlockBranchThick;
import com.ferreusveritas.dynamictrees.trees.Species;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The backport families' branch blocks (the same names Dynamic Trees gives them), keeping {@link Canopy}'s vanilla rules:
 * a cut takes every leaf of the tree that no wood holds any more, not only those within three blocks of a branch's
 * tip; a thick trunk grows through what vanilla trees grow through.
 */
final class Branches {

    private Branches() {
    }

    /**
     * Who is felling a tree on this thread while Dynamic Trees takes it down ({@link Thick#futureBreak}), for the
     * creaking heart's drops. Here, not in {@code CreakingHearts}: that class names Tricky Trials' classes.
     */
    static final ThreadLocal<net.minecraft.entity.EntityLivingBase> FELLER = new ThreadLocal<>();

    /** A thick branch's pair block, as Dynamic Trees makes it, keeping who cut ({@link #FELLER}). */
    static final class Pair extends BlockBranchThick {
        Pair(String name) {
            super(net.minecraft.block.material.Material.WOOD, name, true);
        }

        @Override
        public void futureBreak(IBlockState state, World world, BlockPos cutPos, net.minecraft.entity.EntityLivingBase entity) {
            felledBy(entity, () -> super.futureBreak(state, world, cutPos, entity));
        }

        /** Cut here (a thick trunk's base), the tree falls as it does cut at any other log: {@link Thick}'s rules. */
        @Override
        public com.ferreusveritas.dynamictrees.util.BranchDestructionData destroyBranchFromNode(World world, BlockPos cutPos, EnumFacing toolDir,
                boolean wholeTree) {
            return mapped(this, world, cutPos, () -> super.destroyBranchFromNode(world, cutPos, toolDir, wholeTree));
        }

        @Override
        protected void destroyLeaves(World world, BlockPos cutPos, Species species, List<BlockPos> endPoints,
                Map<BlockPos, IBlockState> destroyedLeaves, List<BlockItemStack> drops) {
            fellLeaves(this, world, cutPos, species, endPoints, destroyedLeaves, drops,
                    () -> super.destroyLeaves(world, cutPos, species, endPoints, destroyedLeaves, drops));
        }

        @Override
        public int getRadiusForConnection(IBlockState state, net.minecraft.world.IBlockAccess world, BlockPos pos, BlockBranch from,
                EnumFacing side, int fromRadius) {
            return from.getFamily() == getFamily() ? getRadius(state) : super.getRadiusForConnection(state, world, pos, from, side, fromRadius);
        }

        @Override
        public int setRadius(World world, BlockPos pos, int radius, EnumFacing originDir, int flags) {
            if (radius > 8 && !world.isRemote) {
                Canopy.clearShell(world, pos, flags);
            }
            return super.setRadius(world, pos, radius, originDir, flags);
        }
    }

    /** Runs a felling with the tree's wood mapped first ({@link #mapWood}). */
    static com.ferreusveritas.dynamictrees.util.BranchDestructionData mapped(BlockBranch branch, World world, BlockPos cutPos,
            java.util.function.Supplier<com.ferreusveritas.dynamictrees.util.BranchDestructionData> fell) {
        if (!world.isRemote) {
            mapWood(branch, world, cutPos);
        }
        try {
            return fell.get();
        } finally {
            WOOD_BOX.remove();
            WOOD.remove();
        }
    }

    /**
     * The leaves that fall with a tree: a fungus's whole hat and no other's ({@link FungusFelling}); else what Dynamic
     * Trees takes ({@code dynamicTrees}), then what no wood holds any more.
     */
    static void fellLeaves(BlockBranch branch, World world, BlockPos cutPos, Species species, List<BlockPos> endPoints,
            Map<BlockPos, IBlockState> destroyedLeaves, List<BlockBranch.BlockItemStack> drops, Runnable dynamicTrees) {
        Map<BlockPos, Integer> wood = WOOD.get();
        if (!world.isRemote && wood != null && branch.getFamily() instanceof BackportFamily && ((BackportFamily) branch.getFamily()).def.fungus) {
            WOOD_BOX.remove();
            Species fungus = species instanceof BackportSpecies ? species : branch.getFamily().getCommonSpecies();
            FungusFelling.fell(branch, world, cutPos, fungus, wood, destroyedLeaves, drops);
            return;
        }
        dynamicTrees.run();
        unheldLeaves(branch, world, cutPos, species, endPoints, destroyedLeaves, drops);
    }

    /** Runs a branch's {@code futureBreak} with {@link #FELLER} set to who cut. */
    static void felledBy(net.minecraft.entity.EntityLivingBase entity, Runnable fell) {
        net.minecraft.entity.EntityLivingBase was = FELLER.get();
        FELLER.set(entity);
        try {
            fell.run();
        } finally {
            if (was == null) {
                FELLER.remove();
            } else {
                FELLER.set(was);
            }
        }
    }

    /** @param holdsWater the mangrove's: its trunk grows up through water and keeps it (Backport Core's waterlogging) */
    static BlockBranch create(String name, boolean thick, boolean holdsWater) {
        return thick ? new Thick(name) : holdsWater ? new Wet(name) : new Basic(name);
    }

    /** A branch that holds water where it grows through it, as vanilla's mangrove logs do. */
    static final class Wet extends BasicBranch implements com.exiledradio.backportcore.waterlog.Waterloggable {
        Wet(String name) {
            super(name);
        }

        /** The leaves, then the growing prop roots of the felled trunk ({@link #fellRoots}). */
        @Override
        protected void destroyLeaves(World world, BlockPos cutPos, Species species, List<BlockPos> endPoints,
                Map<BlockPos, IBlockState> destroyedLeaves, List<BlockItemStack> drops) {
            super.destroyLeaves(world, cutPos, species, endPoints, destroyedLeaves, drops);
            fellRoots(this, world, cutPos, destroyedLeaves, drops);
        }

        /**
         * The trunk reaches out to its prop roots, as it does to its branches: a root beside it is drawn joined at the
         * root's thickness, flush with the root's arm. Only the look and the hit box; the roots stay out of the network.
         */
        @Override
        protected int getSideConnectionRadius(net.minecraft.world.IBlockAccess world, BlockPos pos, int radius, EnumFacing side) {
            net.minecraft.block.state.IBlockState s = world.getBlockState(pos.offset(side));
            if (MangroveRoots.block != null && s.getBlock() == MangroveRoots.block) {
                // Only the arm that leaves this log: a root passing the trunk lower down is not joined to it.
                return MangroveRootBlock.origin(s) && side.getAxis() != EnumFacing.Axis.Y ? Math.min(radius, MangroveRootBlock.radius(s)) : 0;
            }
            return super.getSideConnectionRadius(world, pos, radius, side);
        }
    }

    /**
     * The box of the tree's wood from the cut, mapped before Dynamic Trees takes it: its leaf clearing works from the
     * thinnest branches' tips, which a grown vanilla-shaped tree (whole logs throughout) has none of.
     */
    private static final ThreadLocal<int[]> WOOD_BOX = new ThreadLocal<int[]>();
    /** The tree's wood from the cut and its radii, as {@link #WOOD_BOX} maps it: what the cut leaves gone is what was felled. */
    private static final ThreadLocal<Map<BlockPos, Integer>> WOOD = new ThreadLocal<Map<BlockPos, Integer>>();

    static void mapWood(BlockBranch branch, World world, BlockPos cutPos) {
        int[] box = {cutPos.getX(), cutPos.getY(), cutPos.getZ(), cutPos.getX(), cutPos.getY(), cutPos.getZ()};
        Map<BlockPos, Integer> seen = new java.util.HashMap<BlockPos, Integer>();
        java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<BlockPos>();
        seen.put(cutPos, branch.getRadius(world.getBlockState(cutPos)));
        queue.add(cutPos);
        while (!queue.isEmpty() && seen.size() < 4096) {
            BlockPos p = queue.poll();
            box[0] = Math.min(box[0], p.getX());
            box[1] = Math.min(box[1], p.getY());
            box[2] = Math.min(box[2], p.getZ());
            box[3] = Math.max(box[3], p.getX());
            box[4] = Math.max(box[4], p.getY());
            box[5] = Math.max(box[5], p.getZ());
            for (EnumFacing f : EnumFacing.VALUES) {
                BlockPos n = p.offset(f);
                IBlockState ns = world.getBlockState(n);
                net.minecraft.block.Block nb = ns.getBlock();
                if (!seen.containsKey(n) && nb instanceof BlockBranch && ((BlockBranch) nb).getFamily() == branch.getFamily()) {
                    seen.put(n, ((BlockBranch) nb).getRadius(ns));
                    queue.add(n);
                }
            }
        }
        WOOD_BOX.set(box);
        WOOD.set(seen);
    }

    /**
     * A mangrove's growing prop roots go with the trunk they leave: an arm whose first root stood beside a felled log,
     * as far as it is still growing roots, goes as the tree falls, its roots dropped with the tree's wood.
     * Roots grown into whole blocks stay, as vanilla's do when a mangrove is cut; growing roots past them go too.
     */
    static void fellRoots(BlockBranch branch, World world, BlockPos cutPos, Map<BlockPos, IBlockState> fallen,
            List<BlockBranch.BlockItemStack> drops) {
        Map<BlockPos, Integer> wood = WOOD.get();
        WOOD.remove();
        if (world.isRemote || wood == null || MangroveRoots.block == null) {
            return;
        }
        java.util.Set<BlockPos> seen = new java.util.HashSet<BlockPos>();
        java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<BlockPos>();
        for (BlockPos log : wood.keySet()) {
            if (com.ferreusveritas.dynamictrees.api.TreeHelper.isBranch(world.getBlockState(log))) {
                continue; // still standing: not felled
            }
            for (EnumFacing f : EnumFacing.HORIZONTALS) {
                BlockPos n = log.offset(f);
                IBlockState s = world.getBlockState(n);
                // The arm's first root, growing or whole (vanilla's roots beside the trunk are whole blocks).
                if ((s.getBlock() == MangroveRoots.block && MangroveRootBlock.origin(s)
                        || s.getBlock() == Trees.block("wildupdatebackport", "mangrove_roots")) && seen.add(n)) {
                    queue.add(n);
                }
            }
        }
        net.minecraft.util.NonNullList<ItemStack> dropList = net.minecraft.util.NonNullList.create();
        net.minecraft.block.Block whole = Trees.block("wildupdatebackport", "mangrove_roots");
        while (!queue.isEmpty() && seen.size() < 512) {
            BlockPos at = queue.poll();
            IBlockState state = world.getBlockState(at);
            if (whole != null && state.getBlock() == whole) {
                // A root already whole stays, as vanilla's do; the growing roots past it go.
                for (EnumFacing f : EnumFacing.VALUES) {
                    BlockPos n = at.offset(f);
                    net.minecraft.block.Block nb = world.getBlockState(n).getBlock();
                    if ((nb == MangroveRoots.block || nb == whole) && seen.add(n)) {
                        queue.add(n);
                    }
                }
                continue;
            }
            if (state.getBlock() != MangroveRoots.block) {
                continue;
            }
            BlockPos rel = at.subtract(cutPos);
            dropList.clear();
            MangroveRoots.block.getDrops(dropList, world, at, state, 0);
            boolean wet = com.exiledradio.backportcore.waterlog.Waterlogging.hasWater(world, at);
            // Gone as the tree falls (the falling tree draws only leaves, so this is sent to the client); a root in
            // water leaves its water. Its drops fall with the tree's.
            world.setBlockState(at, wet ? Blocks.WATER.getDefaultState() : Blocks.AIR.getDefaultState(), 3);
            for (ItemStack d : dropList) {
                drops.add(branch.new BlockItemStack(d, rel));
            }
            for (EnumFacing f : EnumFacing.VALUES) {
                BlockPos n = at.offset(f);
                net.minecraft.block.Block nb = world.getBlockState(n).getBlock();
                if (n.distanceSq(at) <= 1 && (nb == MangroveRoots.block && !MangroveRootBlock.origin(world.getBlockState(n)) || nb == whole)
                        && seen.add(n)) {
                    queue.add(n);
                }
            }
        }
    }

    /** Dynamic Trees' leaf clearing, then the leaves around the cut that no wood holds, felled with the tree. */
    static void unheldLeaves(BlockBranch branch, World world, BlockPos cutPos, Species species, List<BlockPos> endPoints,
            Map<BlockPos, IBlockState> destroyedLeaves, List<BlockBranch.BlockItemStack> drops) {
        if (world.isRemote || !(species instanceof BackportSpecies)) {
            return;
        }
        int[] box = WOOD_BOX.get();
        WOOD_BOX.remove();
        int x0 = cutPos.getX(), y0 = cutPos.getY(), z0 = cutPos.getZ(), x1 = x0, y1 = y0, z1 = z0;
        if (box != null) {
            x0 = box[0];
            y0 = box[1];
            z0 = box[2];
            x1 = box[3];
            y1 = box[4];
            z1 = box[5];
        }
        for (BlockPos p : endPoints) {
            x0 = Math.min(x0, p.getX());
            y0 = Math.min(y0, p.getY());
            z0 = Math.min(z0, p.getZ());
            x1 = Math.max(x1, p.getX());
            y1 = Math.max(y1, p.getY());
            z1 = Math.max(z1, p.getZ());
        }
        int r = Canopy.HOLD + 1;
        List<ItemStack> dropList = new ArrayList<ItemStack>();
        for (BlockPos pos : Canopy.unheld(world, new BlockPos(x0 - r, y0 - r, z0 - r), new BlockPos(x1 + r, y1 + r, z1 + r))) {
            IBlockState state = world.getBlockState(pos);
            BlockPos rel = pos.subtract(cutPos);
            dropList.clear();
            species.getTreeHarvestDrops(world, pos, dropList, world.rand);
            // As Dynamic Trees' own: quietly on the server; the falling tree takes them off the client.
            world.setBlockState(pos, Blocks.AIR.getDefaultState(), 0);
            destroyedLeaves.put(rel, state);
            for (ItemStack s : dropList) {
                drops.add(branch.new BlockItemStack(s, rel));
            }
        }
    }

    static final class Basic extends BasicBranch {
        Basic(String name) {
            super(name);
        }
    }

    static class BasicBranch extends BlockBranchBasic {
        BasicBranch(String name) {
            super(name);
        }

        /** Keeps who cut for a creaking heart in the felled part ({@link Branches#FELLER}). */
        @Override
        public void futureBreak(IBlockState state, World world, BlockPos cutPos, net.minecraft.entity.EntityLivingBase entity) {
            felledBy(entity, () -> super.futureBreak(state, world, cutPos, entity));
        }

        /** The thickest a limb grows: a limb off the trunk stays plainly thinner than the trunk it leaves. */
        static final int LIMB_RADIUS = 5;

        /**
         * A log off the trunk (not on the column of logs standing straight up from the tree's root) grows no thicker
         * than {@link #LIMB_RADIUS}: Dynamic Trees' pipe rule made a cherry's lower limbs, which carry much of its crown,
         * as wide as its trunk.
         */
        @Override
        public int setRadius(World world, BlockPos pos, int radius, EnumFacing originDir, int flags) {
            if (radius > LIMB_RADIUS && !onTrunk(world, pos)) {
                radius = LIMB_RADIUS;
            }
            return super.setRadius(world, pos, radius, originDir, flags);
        }

        /** On a straight column of this tree's logs from its rooty soil. */
        private static boolean onTrunk(World world, BlockPos pos) {
            for (BlockPos q = pos.down(); q.getY() > 0 && pos.getY() - q.getY() < 48; q = q.down()) {
                IBlockState s = world.getBlockState(q);
                if (com.ferreusveritas.dynamictrees.api.TreeHelper.isRooty(s)) {
                    return true;
                }
                if (!com.ferreusveritas.dynamictrees.api.TreeHelper.isBranch(s)) {
                    return false;
                }
            }
            return false;
        }

        @Override
        public com.ferreusveritas.dynamictrees.util.BranchDestructionData destroyBranchFromNode(World world, BlockPos cutPos, EnumFacing toolDir,
                boolean wholeTree) {
            return mapped(this, world, cutPos, () -> super.destroyBranchFromNode(world, cutPos, toolDir, wholeTree));
        }

        @Override
        protected void destroyLeaves(World world, BlockPos cutPos, Species species, List<BlockPos> endPoints,
                Map<BlockPos, IBlockState> destroyedLeaves, List<BlockItemStack> drops) {
            fellLeaves(this, world, cutPos, species, endPoints, destroyedLeaves, drops,
                    () -> super.destroyLeaves(world, cutPos, species, endPoints, destroyedLeaves, drops));
        }
    }

    static class Thick extends BlockBranchThick {
        Thick(String name) {
            super(name);
            // Dynamic Trees makes the pair block (radius 17-24, "<name>x") as its own class; ours keeps who cut, as a
            // trunk that thick is where a creaking pale oak is cut. Swapped before anything registers it.
            Pair pair = new Pair(name + "x");
            pair.otherBlock = this;
            this.otherBlock = pair;
            cacheBranchThickStates();
        }

        /**
         * Whether a trunk log here has room to be wider than a block: none of the eight blocks round it stops Dynamic
         * Trees' shell (ground, a build, another trunk), after what a tree grows through has given way.
         */
        boolean roomForShell(World world, BlockPos pos) {
            for (com.ferreusveritas.dynamictrees.util.CoordUtils.Surround dir : com.ferreusveritas.dynamictrees.util.CoordUtils.Surround.values()) {
                BlockPos at = pos.add(dir.getOffset());
                // Dynamic Trees' answer is an enum of its own package: read by name.
                Object says = getReplaceability(world, at, pos);
                if ("BLOCKING".equals(String.valueOf(says)) && !Canopy.replaceableByTrees(world, at, world.getBlockState(at))) {
                    return false;
                }
            }
            return true;
        }

        /**
         * A trunk block meets the one above or below it at full thickness when both are this tree's (the creaking heart
         * is a block of its own in the pale oak's trunk): Dynamic Trees caps a join between two different blocks at a
         * whole log, which pinched a thick trunk at the heart.
         */
        @Override
        public int getRadiusForConnection(IBlockState state, net.minecraft.world.IBlockAccess world, BlockPos pos, BlockBranch from,
                EnumFacing side, int fromRadius) {
            return from.getFamily() == getFamily() ? getRadius(state) : super.getRadiusForConnection(state, world, pos, from, side, fromRadius);
        }

        @Override
        public com.ferreusveritas.dynamictrees.util.BranchDestructionData destroyBranchFromNode(World world, BlockPos cutPos, EnumFacing toolDir,
                boolean wholeTree) {
            return mapped(this, world, cutPos, () -> super.destroyBranchFromNode(world, cutPos, toolDir, wholeTree));
        }

        @Override
        protected void destroyLeaves(World world, BlockPos cutPos, Species species, List<BlockPos> endPoints,
                Map<BlockPos, IBlockState> destroyedLeaves, List<BlockItemStack> drops) {
            fellLeaves(this, world, cutPos, species, endPoints, destroyedLeaves, drops,
                    () -> super.destroyLeaves(world, cutPos, species, endPoints, destroyedLeaves, drops));
        }

        /** Keeps who cut for a creaking heart in the felled part ({@link Branches#FELLER}). */
        @Override
        public void futureBreak(IBlockState state, World world, BlockPos cutPos, net.minecraft.entity.EntityLivingBase entity) {
            felledBy(entity, () -> super.futureBreak(state, world, cutPos, entity));
        }

        @Override
        public int setRadius(World world, BlockPos pos, int radius, EnumFacing originDir, int flags) {
            if (radius > 8 && !world.isRemote) {
                Canopy.clearShell(world, pos, flags);
            }
            return super.setRadius(world, pos, radius, originDir, flags);
        }
    }
}
