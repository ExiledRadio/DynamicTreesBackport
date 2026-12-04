package com.exiledradio.dtbackport;

import com.ferreusveritas.dynamictrees.blocks.BlockBranch;
import com.ferreusveritas.dynamictrees.blocks.BlockBranchBasic;
import com.ferreusveritas.dynamictrees.blocks.BlockDynamicLeaves;
import com.ferreusveritas.dynamictrees.trees.Species;
import com.ferreusveritas.dynamictrees.util.BranchDestructionData;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A huge fungus's stem: whole blocks, fireproof as nether stems are. Felled, it takes its hat with it: the wart blocks
 * and shroomlights joined to the felled stem fall as the tree does and drop as vanilla's blocks; the weeping vines under
 * them break (their own drops), as vanilla's do when their support goes.
 */
final class FungusBranch extends BlockBranchBasic {

    /** How far the hat reaches from its stem (vanilla's widest planted hat is 3 out; 4 more for its skirt). */
    private static final int HAT_REACH = 7;

    private static final ThreadLocal<Set<BlockPos>> FELLED = new ThreadLocal<Set<BlockPos>>();

    /**
     * A thick (3x3) fungus's stem: its stem blocks join their neighbors sideways too, so the whole 3x3 is one tree. A
     * 1-wide stem joins only up and down: two fungi whose stems touch stay two trees.
     */
    final boolean mega;

    FungusBranch(String name) {
        this(name, false);
    }

    FungusBranch(String name, boolean mega) {
        super(name);
        this.mega = mega;
        setFlammability(0);
        setFireSpreadSpeed(0);
    }

    /** The stem blocks each walk has been through: a thick stem's 3x3 joins in loops, which Dynamic Trees' walk does not expect. */
    private static final java.util.Map<com.ferreusveritas.dynamictrees.api.network.MapSignal, Set<BlockPos>> VISITED =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<com.ferreusveritas.dynamictrees.api.network.MapSignal, Set<BlockPos>>());

    /**
     * Dynamic Trees' walk through a tree, as {@code BlockBranchBasic.analyse}, but only along the stem: up and down, and
     * for a thick stem sideways into the same thick stem's blocks, each block once.
     */
    @Override
    public com.ferreusveritas.dynamictrees.api.network.MapSignal analyse(IBlockState blockState, World world, BlockPos pos, EnumFacing fromDir,
            com.ferreusveritas.dynamictrees.api.network.MapSignal signal) {
        if (signal.overflow) {
            return signal;
        }
        if (this.mega) {
            Set<BlockPos> seen = VISITED.computeIfAbsent(signal, s -> new HashSet<BlockPos>());
            if (!seen.add(pos.toImmutable())) {
                return signal;
            }
        }
        if (signal.depth++ < getFamily().getMaxSignalDepth()) {
            signal.run(blockState, world, pos, fromDir);
            for (EnumFacing dir : EnumFacing.VALUES) {
                if (dir == fromDir) {
                    continue;
                }
                BlockPos deltaPos = pos.offset(dir);
                IBlockState deltaState = world.getBlockState(deltaPos);
                if (dir.getAxis() != EnumFacing.Axis.Y
                        && !(this.mega && deltaState.getBlock() instanceof FungusBranch && ((FungusBranch) deltaState.getBlock()).mega
                        && ((FungusBranch) deltaState.getBlock()).getFamily() == getFamily())) {
                    continue;
                }
                com.ferreusveritas.dynamictrees.api.treedata.ITreePart part = com.ferreusveritas.dynamictrees.api.TreeHelper.getTreePart(deltaState);
                if (part.shouldAnalyse()) {
                    signal = part.analyse(deltaState, world, deltaPos, dir.getOpposite(), signal);
                    if (signal.found && signal.localRootDir == null && fromDir == null) {
                        signal.localRootDir = dir;
                    }
                }
            }
            signal.returnRun(blockState, world, pos, fromDir);
        } else {
            signal.overflow = true;
        }
        --signal.depth;
        return signal;
    }

    @Override
    public boolean isFlammable(IBlockAccess world, BlockPos pos, EnumFacing face) {
        return false;
    }

    // --- a whole stem block is the stem block --------------------------------------------------------------------------
    // Dynamic Trees' branch lets light through and is never a full cube. A fungus's stem is whole blocks, and what
    // generates around it asks: a mushroom wants light under 13 and a full block under it. As the stem block, so the
    // forest around a dynamic fungus generates as around the static one.

    private boolean whole(IBlockState state) {
        return state.getBlock() == this && getRadius(state) == 8;
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getLightOpacity(IBlockState state) {
        return whole(state) ? 255 : super.getLightOpacity(state);
    }

    @Override
    public int getLightOpacity(IBlockState state, IBlockAccess world, BlockPos pos) {
        return whole(state) ? 255 : super.getLightOpacity(state, world, pos);
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean isFullCube(IBlockState state) {
        return whole(state) || super.isFullCube(state);
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean isFullBlock(IBlockState state) {
        return whole(state) || super.isFullBlock(state);
    }

    @Override
    @SuppressWarnings("deprecation")
    public net.minecraft.block.state.BlockFaceShape getBlockFaceShape(IBlockAccess world, IBlockState state, BlockPos pos, EnumFacing face) {
        return whole(state) ? net.minecraft.block.state.BlockFaceShape.SOLID : super.getBlockFaceShape(world, state, pos, face);
    }

    @Override
    public BranchDestructionData destroyBranchFromNode(World world, BlockPos cutPos, EnumFacing toolDir, boolean wholeTree) {
        if (!world.isRemote) {
            FELLED.set(stemFrom(world, cutPos));
        }
        try {
            return super.destroyBranchFromNode(world, cutPos, toolDir, wholeTree);
        } finally {
            FELLED.remove();
        }
    }

    /** This family's stem blocks joined to the cut, before it is felled. */
    private Set<BlockPos> stemFrom(World world, BlockPos cutPos) {
        Set<BlockPos> seen = new HashSet<BlockPos>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<BlockPos>();
        seen.add(cutPos);
        queue.add(cutPos);
        while (!queue.isEmpty() && seen.size() < 512) {
            BlockPos p = queue.poll();
            for (EnumFacing f : EnumFacing.VALUES) {
                BlockPos n = p.offset(f);
                Block b = world.getBlockState(n).getBlock();
                if (b instanceof BlockBranch && ((BlockBranch) b).getFamily() == getFamily() && seen.add(n)) {
                    queue.add(n);
                }
            }
        }
        return seen;
    }

    @Override
    protected void destroyLeaves(World world, BlockPos cutPos, Species species, List<BlockPos> endPoints,
            Map<BlockPos, IBlockState> destroyedLeaves, List<BlockItemStack> drops) {
        Set<BlockPos> stem = FELLED.get();
        Fungi.Wood wood = Fungi.wood(species);
        if (world.isRemote || stem == null || wood == null) {
            return;
        }
        // The felled stem is gone now (still standing below the cut: not felled).
        Set<BlockPos> felled = new HashSet<BlockPos>();
        for (BlockPos p : stem) {
            if (!(world.getBlockState(p).getBlock() instanceof BlockBranch)) {
                felled.add(p);
            }
        }
        Set<BlockPos> hat = hat(world, felled, wood);
        NonNullList<ItemStack> dropList = NonNullList.create();
        Set<BlockPos> vines = new HashSet<BlockPos>();
        for (BlockPos p : hat) {
            IBlockState state = world.getBlockState(p);
            dropList.clear();
            if (state.getBlock() instanceof WartLeaves) {
                dropList.add(new ItemStack(wood.hat));
            } else {
                state.getBlock().getDrops(dropList, world, p, state, 0);
            }
            // As Dynamic Trees' own leaves: quietly on the server; the falling tree takes them off the client.
            world.setBlockState(p, Blocks.AIR.getDefaultState(), 0);
            BlockPos rel = p.subtract(cutPos);
            destroyedLeaves.put(rel, state);
            for (ItemStack s : dropList) {
                drops.add(new BlockItemStack(s, rel));
            }
            for (BlockPos q = p.down(); isVine(world.getBlockState(q), wood); q = q.down()) {
                vines.add(q);
            }
        }
        // Vines hanging from the hat break as their support goes, top first, each with its own drops.
        java.util.List<BlockPos> order = new java.util.ArrayList<BlockPos>(vines);
        order.sort((a, b) -> b.getY() - a.getY());
        for (BlockPos q : order) {
            if (isVine(world.getBlockState(q), wood)) {
                world.destroyBlock(q, true);
            }
        }
    }

    private static boolean isVine(IBlockState state, Fungi.Wood wood) {
        return state.getBlock() == wood.vines || state.getBlock() == wood.vinesPlant;
    }

    /**
     * The hat of a felled stem: this family's wart blocks and the shroomlights among them, joined to the felled stem
     * (block to block, by a face, an edge or a corner, as {@link WartLeaves} holds them) and within {@link #HAT_REACH} of it. A neighbor's hat is another family's leaves or held by its
     * own stem, so it stays.
     */
    static Set<BlockPos> hat(World world, Set<BlockPos> felled, Fungi.Wood wood) {
        Set<BlockPos> out = new HashSet<BlockPos>();
        if (felled.isEmpty()) {
            return out;
        }
        int x0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE, y0 = Integer.MAX_VALUE, y1 = Integer.MIN_VALUE;
        for (BlockPos p : felled) {
            x0 = Math.min(x0, p.getX());
            x1 = Math.max(x1, p.getX());
            z0 = Math.min(z0, p.getZ());
            z1 = Math.max(z1, p.getZ());
            y0 = Math.min(y0, p.getY());
            y1 = Math.max(y1, p.getY());
        }
        // From every stem around at once, the felled one and its standing neighbors: each hat block goes with the stem
        // nearest it through the hat, so where two hats touch the neighbor keeps its own.
        java.util.Map<BlockPos, Boolean> owner = new java.util.HashMap<BlockPos, Boolean>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<BlockPos>();
        java.util.List<BlockPos> sources = new java.util.ArrayList<BlockPos>(felled);
        for (BlockPos p : BlockPos.getAllInBox(x0 - 2 * HAT_REACH, Math.max(0, y0 - 2), z0 - 2 * HAT_REACH, x1 + 2 * HAT_REACH, y1 + 2,
                z1 + 2 * HAT_REACH)) {
            Block b = world.getBlockState(p).getBlock();
            if (b instanceof BlockBranch && ((BlockBranch) b).getFamily() == wood.family && !felled.contains(p)) {
                sources.add(p.toImmutable());
            }
        }
        for (BlockPos p : sources) {
            boolean ours = felled.contains(p);
            for (BlockPos n : WartLeaves.around(p)) {
                if (!owner.containsKey(n) && isHat(world.getBlockState(n), wood)) {
                    owner.put(n, ours);
                    queue.add(n);
                }
            }
        }
        while (!queue.isEmpty() && owner.size() < 4096) {
            BlockPos p = queue.poll();
            boolean ours = owner.get(p);
            for (BlockPos n : WartLeaves.around(p)) {
                if (n.getX() < x0 - HAT_REACH || n.getX() > x1 + HAT_REACH || n.getZ() < z0 - HAT_REACH || n.getZ() > z1 + HAT_REACH
                        || n.getY() < y0 || n.getY() > y1 + 2) {
                    continue;
                }
                if (!owner.containsKey(n) && isHat(world.getBlockState(n), wood)) {
                    owner.put(n, ours);
                    queue.add(n);
                }
            }
        }
        for (java.util.Map.Entry<BlockPos, Boolean> e : owner.entrySet()) {
            if (e.getValue()) {
                out.add(e.getKey());
            }
        }
        return out;
    }

    /** This wood's dynamic wart block, or a shroomlight (a fungus's hat is all a shroomlight grows in). */
    static boolean isHat(IBlockState state, Fungi.Wood wood) {
        Block b = state.getBlock();
        if (b instanceof WartLeaves) {
            return ((BlockDynamicLeaves) b).getProperties(state) == wood.leaves;
        }
        return b == wood.shroomlight;
    }
}
