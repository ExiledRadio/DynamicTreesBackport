package com.exiledradio.dtbackport;

import com.exiledradio.backportcore.waterlog.Waterlogging;
import com.ferreusveritas.dynamictrees.api.TreeHelper;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * A dynamic mangrove's roots cut off from the tree when a player breaks a mangrove roots block (a whole one or a
 * growing prop root). By default they stay, every one, as vanilla's mangrove roots do (plain blocks that nothing
 * removes): {@link CutOff#KEEP_ALL}. Modern Dynamic Trees keeps only roots in water or mud ({@link CutOff#KEEP_WET}):
 * then the growing prop roots ({@link MangroveRootBlock}) no longer joined to a trunk through other roots go unless
 * they stand in water or on mud, dropping as they do when the tree is felled, and the surface roots
 * ({@link MangroveSurfaceRoot}) beside them go as Dynamic Trees' roots do, without drops. Whole mangrove roots always
 * stay.
 */
@Mod.EventBusSubscriber(modid = DynamicTreesBackport.MOD_ID)
public final class MangroveRootSupport {

    /** Which cut-off roots stay. */
    public enum CutOff {
        /** Every one, as vanilla's (the default). */
        KEEP_ALL,
        /** Only those in water or on mud, as modern Dynamic Trees' (its roots in water never rot; covered ones stay). */
        KEEP_WET
    }

    /** Vanilla's rule unless the user picks modern Dynamic Trees' (T1 in docs/FUNGI_PLAN.md). */
    public static CutOff cutOff = CutOff.KEEP_ALL;

    /** Roots looked through per break before giving up (a piece this big is left as it is). */
    private static final int LIMIT = 1024;

    /** Broken roots, checked at the end of the tick, once the block is gone. */
    private static final Map<World, Set<BlockPos>> PENDING = new WeakHashMap<World, Set<BlockPos>>();

    private MangroveRootSupport() {
    }

    @SubscribeEvent
    public static void broken(BlockEvent.BreakEvent event) {
        World world = event.getWorld();
        if (world.isRemote || MangroveRoots.block == null || !connector(event.getState().getBlock())) {
            return;
        }
        synchronized (PENDING) {
            PENDING.computeIfAbsent(world, w -> new HashSet<BlockPos>()).add(event.getPos().toImmutable());
        }
    }

    /** A neighbor's population can carve the ground from under surface roots (a lake): they go. */
    @SubscribeEvent
    public static void populated(net.minecraftforge.event.terraingen.PopulateChunkEvent.Post event) {
        if (!event.getWorld().isRemote) {
            MangroveRoots.recheckSurface(event.getWorld(), new net.minecraft.util.math.ChunkPos(event.getChunkX(), event.getChunkZ()));
        }
    }

    /** The surface roots placed around this chunk that lost their ground go ({@link MangroveRoots#recheckSurface}). */
    public static void recheck(World world, net.minecraft.util.math.ChunkPos chunk) {
        MangroveRoots.recheckSurface(world, chunk);
    }

    @SubscribeEvent
    public static void tick(TickEvent.WorldTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !event.world.isRemote) {
            process(event.world);
        }
    }

    /** Checks the roots around every root broken in this world since the last check. */
    public static void process(World world) {
        Set<BlockPos> broken;
        synchronized (PENDING) {
            broken = PENDING.remove(world);
        }
        if (broken == null) {
            return;
        }
        for (BlockPos pos : broken) {
            if (!connector(world.getBlockState(pos).getBlock())) {
                cut(world, pos);
            }
        }
    }

    /** Each root piece beside {@code pos} that no longer reaches a trunk goes, as far as {@link #cutOff} lets it. */
    static void cut(World world, BlockPos pos) {
        if (cutOff == CutOff.KEEP_ALL) {
            return;
        }
        Set<BlockPos> seen = new HashSet<BlockPos>();
        for (BlockPos n : around(pos)) {
            if (seen.contains(n) || !connector(world.getBlockState(n).getBlock())) {
                continue;
            }
            Set<BlockPos> piece = new HashSet<BlockPos>();
            if (piece(world, n, piece)) {
                seen.addAll(piece);
                continue;
            }
            seen.addAll(piece);
            for (BlockPos p : piece) {
                IBlockState state = world.getBlockState(p);
                if (wet(world, p)) {
                    continue;
                }
                for (EnumFacing f : EnumFacing.HORIZONTALS) {
                    BlockPos s = p.offset(f);
                    if (MangroveRoots.surfaceRoots != null && world.getBlockState(s).getBlock() == MangroveRoots.surfaceRoots) {
                        remove(world, s, false);
                    }
                }
                if (state.getBlock() == MangroveRoots.block) {
                    remove(world, p, true);
                }
            }
        }
    }

    /**
     * Collects the roots joined to {@code start}: through their faces, and whole blocks across an edge too (as an arm
     * steps aside and down). @return true if they reach a trunk, or there are too many to tell
     */
    private static boolean piece(World world, BlockPos start, Set<BlockPos> piece) {
        ArrayDeque<BlockPos> queue = new ArrayDeque<BlockPos>();
        queue.add(start);
        piece.add(start);
        while (!queue.isEmpty()) {
            BlockPos p = queue.poll();
            IBlockState state = world.getBlockState(p);
            boolean growing = state.getBlock() == MangroveRoots.block;
            // Joined to the tree as it is drawn: a whole root beside a trunk log, a growing one where its arm leaves it.
            if (!growing || MangroveRootBlock.origin(state)) {
                for (EnumFacing f : EnumFacing.HORIZONTALS) {
                    if (TreeHelper.isBranch(world.getBlockState(p.offset(f)))) {
                        return true;
                    }
                }
            }
            for (BlockPos n : around(p)) {
                Block nb = world.getBlockState(n).getBlock();
                // Across an edge only whole blocks touch; a growing root joins only through its faces.
                boolean face = Math.abs(n.getX() - p.getX()) + Math.abs(n.getY() - p.getY()) + Math.abs(n.getZ() - p.getZ()) == 1;
                if (!piece.contains(n) && connector(nb) && (face || !growing && nb != MangroveRoots.block)) {
                    if (piece.size() >= LIMIT) {
                        return true;
                    }
                    piece.add(n);
                    queue.add(n);
                }
            }
        }
        return false;
    }

    /** In water, or on mud or muddy roots: a root modern Dynamic Trees never takes. */
    private static boolean wet(World world, BlockPos pos) {
        if (Waterlogging.hasWater(world, pos) || world.getBlockState(pos).getMaterial() == net.minecraft.block.material.Material.WATER) {
            return true;
        }
        net.minecraft.block.state.IBlockState under = world.getBlockState(pos.down());
        net.minecraft.util.ResourceLocation below = under.getBlock().getRegistryName();
        return DTBConfig.isMud(under) || below != null && below.getNamespace().equals(Trees.WU) && below.getPath().equals("muddy_mangrove_roots");
    }

    /** The 18 blocks sharing a face or an edge with {@code pos}. */
    private static BlockPos[] around(BlockPos pos) {
        BlockPos[] out = new BlockPos[18];
        int n = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    int d = Math.abs(dx) + Math.abs(dy) + Math.abs(dz);
                    if (d == 1 || d == 2) {
                        out[n++] = pos.add(dx, dy, dz);
                    }
                }
            }
        }
        return out;
    }

    /** A root a dynamic mangrove's roots join through: a growing prop root or a whole mangrove roots block. */
    private static boolean connector(Block b) {
        return MangroveSurfaceRoot.isPropRoot(b);
    }

    private static void remove(World world, BlockPos pos, boolean drops) {
        IBlockState state = world.getBlockState(pos);
        if (drops) {
            state.getBlock().dropBlockAsItem(world, pos, state, 0);
        }
        boolean wet = Waterlogging.hasWater(world, pos);
        world.setBlockState(pos, wet ? Blocks.WATER.getDefaultState() : Blocks.AIR.getDefaultState(), 3);
    }
}
