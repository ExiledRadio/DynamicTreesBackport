package com.exiledradio.dtbackport;

import com.exiledradio.backportcore.waterlog.Waterlogging;
import com.ferreusveritas.dynamictrees.util.SafeChunkBounds;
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
            if (!simulate(world, random, start, dir, trunk, arm, 0, false, 0)) {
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
            if (!mud(here) && !is(here, WU, "muddy_mangrove_roots") && canPlace(world, p) && random.nextFloat() < 0.5F) {
                mossy.add(p);
            }
        }
        laidOutMoss = mossy;
        laidOut = arms;
        laidOutTrunk = trunk;
    }

    /** @param trunk the trunk log the arms leave from, {@code rootOffset} above the trunk's first log */
    static void place(World world, Random random, BlockPos trunk, boolean worldgen, SafeChunkBounds bounds) {
        int flags = worldgen ? 2 | 16 : 3;
        boolean laid = trunk.equals(laidOutTrunk) && laidOut != null;
        List<List<BlockPos>> arms = laid ? laidOut : arms(world, random, trunk);
        java.util.Set<BlockPos> mossy = laid && laidOutMoss != null ? laidOutMoss : new java.util.HashSet<BlockPos>();
        laidOut = null;
        laidOutMoss = null;
        laidOutTrunk = null;
        java.util.Set<BlockPos> own = ownRoots(arms);
        for (List<BlockPos> arm : arms) {
            for (int i = 0; i < arm.size(); i++) {
                root(world, arm.get(i), FULL, flags, false, i == 0);
                evictNear(world, arm.get(i), own, flags);
            }
        }
        // The static tree's moss carpets, once every root is in (a root under another gets none).
        for (BlockPos p : mossy) {
            moss(world, p, flags);
        }
        trunkClear(world, trunk, own, flags);
        surface(world, trunk, arms, flags, bounds);
    }

    /** The trunk's lower logs push another tree's surface roots away too (the trunk may be newer than they are). */
    private static void trunkClear(World world, BlockPos trunk, java.util.Set<BlockPos> own, int flags) {
        for (int dy = -12; dy <= 2; dy++) {
            BlockPos t = trunk.up(dy);
            if (world.getBlockState(t).getBlock() instanceof com.ferreusveritas.dynamictrees.blocks.BlockBranch) {
                evictNear(world, t, own, flags);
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
    /** Where a growing tree's roots may go while it is generated young (a chunk's population area); none while it grows. */
    static final ThreadLocal<SafeChunkBounds> GROW_BOUNDS = new ThreadLocal<SafeChunkBounds>();

    static void grow(World world, BlockPos trunk, long seed, float progress, float thickness) {
        SafeChunkBounds bounds = GROW_BOUNDS.get() == null ? SafeChunkBounds.ANY : GROW_BOUNDS.get();
        long key = trunk.toLong() ^ world.provider.getDimension() * 31L;
        List<List<BlockPos>> arms = GROWING.get(key);
        if (arms == null) {
            arms = arms(world, new Random(seed), trunk);
            if (placed(world, trunk)) {
                arms = finished(world, arms);
            } else if (rootedElsewhere(world, trunk)) {
                // Roots on the trunk, none at this height: a generated tree, whose plan (and the height its roots leave
                // the trunk) came from worldgen's draws, not the plan it grows on by. Its roots are done.
                arms = new ArrayList<List<BlockPos>>();
            }
            GROWING.put(key, arms);
        }
        // The root beside the trunk is never thicker than the log it leaves while the tree grows; the others thicken
        // and turn whole on their own ({@link #radius}).
        IBlockState at = world.getBlockState(trunk);
        int cap = thickness >= 1.0F ? FULL : at.getBlock() instanceof com.ferreusveritas.dynamictrees.blocks.BlockBranch
                ? ((com.ferreusveritas.dynamictrees.blocks.BlockBranch) at.getBlock()).getRadius(at) : FULL;
        Random moss = new Random(seed ^ 0x6d6f7373L);
        java.util.Set<BlockPos> own = ownRoots(arms);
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
                if (!bounds.inBounds(p, true)) {
                    break; // beyond the chunks being populated: it grows on later
                }
                // Tapering out from the trunk, as a branch does: a step thinner than the root before it until that one
                // is whole, so roots turn whole one after another from the trunk out and none is whole beside a thin one.
                int before = i == 0 ? cap : rootRadius(world, arm.get(i - 1));
                int limit = i == 0 || before >= FULL ? before : Math.max(1, before - 1);
                if (before <= 0) {
                    break;
                }
                boolean whole = root(world, p, Math.min(limit, radius(thickness, i, arm.size())), 3, true, i == 0);
                evictNear(world, p, own, 3);
                if (whole && mossy) {
                    moss(world, p, 3);
                }
            }
        }
        trunkClear(world, trunk, own, 3);
        surface(world, trunk, arms, 3, bounds);
    }

    /**
     * The arms of a tree that already has roots when its arms are laid out (a generated tree, whose roots came from
     * worldgen's draws and not this layout; a grown tree after a relog): an arm the tree never grew, or one that goes
     * past where its root already stopped (a whole root at its tip), grows no further. Without this a finished tree
     * sprouted new arms from the trunk and from its old roots' ends. A tree still growing keeps its arms: they match the
     * roots it has, their tips thin (a tip turns whole only once the tree is grown) or muddy.
     */
    private static List<List<BlockPos>> finished(World world, List<List<BlockPos>> arms) {
        List<List<BlockPos>> out = new ArrayList<List<BlockPos>>(arms.size());
        for (List<BlockPos> arm : arms) {
            int grown = 0;
            while (grown < arm.size() && isRoot(world.getBlockState(arm.get(grown)).getBlock())) {
                grown++;
            }
            if (grown == 0) {
                continue; // no root where this arm leaves the trunk: worldgen's draws left this side bare
            }
            // A whole root at its tip (not a muddy one: a growing arm in the mud turns each block muddy as it goes).
            if (grown < arm.size() && is(world.getBlockState(arm.get(grown - 1)).getBlock(), WU, "mangrove_roots")) {
                out.add(new ArrayList<BlockPos>(arm.subList(0, grown)));
            } else {
                out.add(arm);
            }
        }
        return out;
    }

    // --- surface roots ---------------------------------------------------------------------------------------------

    /** The mangrove family's surface root block, made with the family ({@link BackportFamily}). */
    static MangroveSurfaceRoot surfaceRoots;

    /** The trunk's thickness surface roots wait for: none until the scaler gives this radius at least 2. */
    private static final int SURFACE_BASE = 6;

    /**
     * FeatureGenRoots' scaler, for the mangrove: a surface root's radius grows with the trunk's. None while the trunk's
     * radius is 3 or less, full once it is a whole log.
     */
    static final java.util.function.BiFunction<Integer, Integer, Integer> SURFACE_SCALER = (inRadius, trunkRadius) -> {
        float scale = net.minecraft.util.math.MathHelper.clamp((trunkRadius - 3) / 5.0F, 0.0F, 1.0F);
        return Math.round(inRadius * scale);
    };

    /**
     * Dynamic Trees' surface roots where each prop root lands: from the prop root's last block above the ground, 2 to 4
     * blocks along the ground away from the tree, as thick as the prop root by it and thinner to the tip (each thinner
     * than the one before, as a Dynamic Trees root must be to stay), once the trunk is thick enough
     * ({@link #SURFACE_SCALER}). They follow
     * the ground a step up or down. Without Fluidlogged API they lie only on dry ground and never take the place of
     * water; with it they keep the water they lie in. A root is never made thinner. Drawn from a random of their own,
     * so a generated tree's draws stay vanilla's.
     */
    static void surface(World world, BlockPos trunk, List<List<BlockPos>> arms, int flags, SafeChunkBounds bounds) {
        MangroveSurfaceRoot roots = surfaceRoots;
        if (roots == null || block == null) {
            return;
        }
        int trunkRadius = com.ferreusveritas.dynamictrees.api.TreeHelper.getRadius(world, trunk);
        if (SURFACE_SCALER.apply(SURFACE_BASE, trunkRadius) < 2) {
            return;
        }
        java.util.Set<BlockPos> own = ownRoots(arms);
        // The tree's runs are planned together, once, from the terrain and the arms' plan (not from what has grown),
        // so they keep their paths as they grow; then each is laid as far as its prop root's thickness reaches.
        List<Run> layout = layout(world, trunk, arms, own, bounds);
        java.util.Set<BlockPos> mine = new java.util.HashSet<BlockPos>();
        for (Run r : layout) {
            mine.addAll(r.main);
            mine.addAll(r.fork);
        }
        for (Run r : layout) {
            BlockPos landing = landing(world, r.arm);
            if (landing == null || !landing.equals(r.landing)) {
                continue; // that prop root has not landed yet
            }
            // As thick as the prop root it leaves (a whole one: a pixel short of the block), a pixel thinner every block
            // as Dynamic Trees' roots are, so a whole prop root's run is 7 blocks long and a thin one's grows with it.
            int base = Math.min(MangroveSurfaceRoot.PROP_ROOT - 1, MangroveSurfaceRoot.propRadius(world.getBlockState(landing)));
            int laid = 0;
            for (int i = 0; i < r.main.size() && base - i >= 1; i++) {
                if (!layable(world, r.main.get(i), mine, own, trunk)) {
                    break;
                }
                laid++;
            }
            // The side branch: only once the run goes on two blocks past it, three thinner than where it leaves.
            int forkLaid = 0;
            if (r.forkFrom >= 0 && r.forkFrom + 2 < laid) {
                int fr = base - r.forkFrom - 3;
                for (int k = 0; k < r.fork.size() && fr - k >= 1; k++) {
                    if (!layable(world, r.fork.get(k), mine, own, trunk)) {
                        break;
                    }
                    forkLaid++;
                }
                if (forkLaid < 2) {
                    forkLaid = 0;
                }
            }
            for (int i = 0; i < laid; i++) {
                lay(world, r.main.get(i), roots, base - i, flags);
                muddyUnder(world, r.main.get(i), flags);
            }
            for (int k = 0; k < forkLaid; k++) {
                lay(world, r.fork.get(k), roots, base - r.forkFrom - 3 - k, flags);
                muddyUnder(world, r.fork.get(k), flags);
            }
        }
    }

    /**
     * The ground under a surface root turns to muddy mangrove roots (the user's ask, past vanilla: the root reads as
     * grown into the ground, not lying on it), where a prop root could grow too: mud and {@code mangrove.growThrough}.
     */
    private static void muddyUnder(World world, BlockPos root, int flags) {
        if (surfaceRoots == null || world.getBlockState(root).getBlock() != surfaceRoots) {
            return;
        }
        BlockPos under = root.down();
        IBlockState state = world.getBlockState(under);
        Block muddy = Trees.block(WU, "muddy_mangrove_roots");
        if (muddy != null && state.getBlock() != muddy && (DTBConfig.isMud(state) || DTBConfig.rootsGrowThrough(world, under, state))) {
            world.setBlockState(under, muddy.getDefaultState(), flags);
        }
    }

    /** A planned run: from where its prop root lands, the main run and its side branch (from piece {@code forkFrom}). */
    private static final class Run {
        final List<BlockPos> arm;
        final BlockPos landing;
        final List<BlockPos> main = new ArrayList<BlockPos>();
        final List<BlockPos> fork = new ArrayList<BlockPos>();
        int forkFrom = -1;

        Run(List<BlockPos> arm, BlockPos landing) {
            this.arm = arm;
            this.landing = landing;
        }
    }

    /** A run's longest: from a whole prop root. */
    private static final int RUN = MangroveSurfaceRoot.PROP_ROOT - 1;

    /**
     * Every run of the tree at its full length, planned in arm order. Each run heads off at an angle of its own (up to
     * about 40 degrees either side of its arm, so the runs fan out), meanders about it a block aside every one to three
     * blocks, never back toward the trunk, and past its first 3 to 5 blocks bends a quarter turn to the side it leans to
     * (an L). Where the next piece would touch another run or its own run further back, it steers (the other way
     * aside, straight on, the turn early) and stops only when no clean step is left. A prop root landing within 2
     * blocks of a run already planned has none of its own: fewer, longer runs. Everything here comes from the seed,
     * the terrain and the arms' plan, never from what has grown, so a run keeps its path as it grows.
     */
    private static List<Run> layout(World world, BlockPos trunk, List<List<BlockPos>> arms, java.util.Set<BlockPos> own, SafeChunkBounds bounds) {
        List<Run> runs = new ArrayList<Run>();
        java.util.Set<BlockPos> planned = new java.util.HashSet<BlockPos>();
        for (int a = 0; a < arms.size(); a++) {
            List<BlockPos> arm = arms.get(a);
            BlockPos landing = plannedLanding(world, arm);
            if (landing == null || near(planned, landing, 2)) {
                continue;
            }
            Run run = new Run(arm, landing);
            EnumFacing out = facing(trunk, arm.get(0));
            Random rand = new Random(world.getSeed() ^ trunk.toLong() * 31L ^ (a + 1) * 0x5DEECE66DL);
            EnumFacing right = out.rotateY();
            double heading = (rand.nextDouble() * 2.0D - 1.0D) * 0.85D;
            int fork = rand.nextBoolean() ? 1 + rand.nextInt(MangroveSurfaceRoot.PROP_ROOT - 5) : -1;
            int turnAt = 3 + rand.nextInt(3);
            EnumFacing turnSide = heading >= 0 ? right : right.getOpposite();
            EnumFacing forkSide = turnSide.getOpposite();
            boolean turned = false;
            BlockPos at = landing;
            int outward = 0;
            int lateral = 0;
            int sinceSide = 0;
            List<EnumFacing> dirs = new ArrayList<EnumFacing>();
            for (int i = 0; i < RUN; i++) {
                EnumFacing dir = out;
                if (i > 0) {
                    float wander = rand.nextFloat();
                    double target = heading * (outward + 1) + (rand.nextFloat() - 0.5F) * 1.4F;
                    if (!turned && i >= turnAt && sinceSide >= 1 && i != fork && i != fork + 1) {
                        turned = true;
                    }
                    if (turned) {
                        dir = sinceSide == 0 && wander < 0.3F && dirs.size() >= 2 && dirs.get(dirs.size() - 2) == turnSide ? out : turnSide;
                    } else if (i == fork || i == fork + 1) {
                        dir = out; // straight through where a side branch leaves
                    } else if (sinceSide >= 1) {
                        if (target - lateral >= 0.7D) {
                            dir = right;
                        } else if (lateral - target >= 0.7D) {
                            dir = right.getOpposite();
                        } else if (sinceSide >= 2 && wander < 0.45F) {
                            dir = wander < 0.225F ? right : right.getOpposite();
                        }
                    }
                }
                // The wanted step, else the others away from the trunk; never back onto the run (a side step right
                // after the other way would fold onto it).
                EnumFacing last = dirs.isEmpty() ? out : dirs.get(dirs.size() - 1);
                // The first lies beside the prop root and level with it (the prop root holds it): out if it can, else aside.
                EnumFacing[] tries = new EnumFacing[] {dir, out, turnSide, turnSide.getOpposite()};
                BlockPos next = null;
                EnumFacing took = null;
                for (EnumFacing t : tries) {
                    if (t == out.getOpposite() || last != out && t == last.getOpposite()) {
                        continue;
                    }
                    BlockPos n = planStep(world, at, t, i > 0, own);
                    if (n != null && bounds.inBounds(n, true) && room(n, at, run.main, planned, own, landing) && !foreign(world, n, own, trunk)) {
                        next = n;
                        took = t;
                        break;
                    }
                }
                if (next == null) {
                    break;
                }
                run.main.add(next);
                dirs.add(took);
                if (took == out) {
                    outward++;
                    sinceSide++;
                } else {
                    lateral += took == right ? 1 : took == right.getOpposite() ? -1 : 0;
                    sinceSide = 0;
                }
                if (took != dir && took != out) {
                    turned = true; // steered aside: carry on that way, as the L would
                }
                at = next;
            }
            // The side branch, partway along a straight stretch only (the run comes straight to it and goes on straight
            // from it), two blocks aside, then out and aside by turns.
            if (fork >= 1 && fork + 2 < run.main.size() && dirs.get(fork) == out && dirs.get(fork + 1) == out) {
                BlockPos f = run.main.get(fork);
                List<BlockPos> side = new ArrayList<BlockPos>();
                java.util.Set<BlockPos> others = new java.util.HashSet<BlockPos>(planned);
                for (int k = 0; k < run.main.size(); k++) {
                    if (k != fork) {
                        others.add(run.main.get(k));
                    }
                }
                for (int k = 0; k < RUN; k++) {
                    BlockPos n = planStep(world, f, k < 2 || k % 2 == 1 ? forkSide : out, true, own);
                    if (n == null || !bounds.inBounds(n, true) || !room(n, f, side, others, own, landing) || foreign(world, n, own, trunk)) {
                        break;
                    }
                    side.add(n);
                    f = n;
                }
                if (side.size() >= 2) {
                    run.fork.addAll(side);
                    run.forkFrom = fork;
                }
            }
            planned.addAll(run.main);
            planned.addAll(run.fork);
            runs.add(run);
        }
        return runs;
    }

    /**
     * Another tree's root at or round a planned piece (corners and a step up or down included): its surface roots, its
     * prop roots, the muddy roots of either, or its wood. The plan steers round them, so two trees' roots never meet; a
     * run used to plan through them and stop where they began, touching.
     */
    private static boolean foreign(World world, BlockPos n, java.util.Set<BlockPos> own, BlockPos trunk) {
        for (BlockPos q : BlockPos.getAllInBox(n.add(-1, -1, -1), n.add(1, 1, 1))) {
            if (own.contains(q)) {
                continue;
            }
            IBlockState state = world.getBlockState(q);
            Block b = state.getBlock();
            if (surfaceRoots != null && b == surfaceRoots) {
                if (!ownPiece(world, q, null, own)) {
                    return true;
                }
            } else if (MangroveSurfaceRoot.isPropRoot(b)) {
                return true;
            } else if (is(b, WU, "muddy_mangrove_roots")) {
                IBlockState over = world.getBlockState(q.up());
                if (!(surfaceRoots != null && over.getBlock() == surfaceRoots && ownPiece(world, q.up(), null, own))) {
                    return true;
                }
            } else if (b instanceof com.ferreusveritas.dynamictrees.blocks.BlockBranch && (q.getX() != trunk.getX() || q.getZ() != trunk.getZ())) {
                return true;
            }
        }
        return false;
    }

    /** Whether any planned piece is within {@code d} blocks of {@code p} (sideways, a block up or down). */
    private static boolean near(java.util.Set<BlockPos> planned, BlockPos p, int d) {
        for (BlockPos q : planned) {
            if (Math.abs(q.getX() - p.getX()) <= d && Math.abs(q.getZ() - p.getZ()) <= d && Math.abs(q.getY() - p.getY()) <= 1) {
                return true;
            }
        }
        return false;
    }

    /**
     * Room for a planned piece: a block clear of every other run (corners and a step up or down included), touching its
     * own run only at its parent, and beside no prop root of the tree but the one it leaves.
     */
    private static boolean room(BlockPos n, BlockPos parent, List<BlockPos> runSoFar, java.util.Set<BlockPos> planned, java.util.Set<BlockPos> own,
            BlockPos landing) {
        if (planned.contains(n) || runSoFar.contains(n) || own.contains(n)) {
            return false;
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos q = n.add(dx, dy, dz);
                    if (q.equals(n)) {
                        continue;
                    }
                    if (planned.contains(q)) {
                        return false;
                    }
                    boolean side = dx == 0 ^ dz == 0;
                    if (side && runSoFar.contains(q) && !q.equals(parent)) {
                        return false;
                    }
                    if (side && dy == 0 && own.contains(q) && !(q.equals(landing) && parent.equals(landing))) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /**
     * {@link #step} for planning: the tree's own arm blocks are in the way and never ground, and its leaves (here now,
     * gone later) are open, so the plan does not change as the tree grows.
     */
    private static BlockPos planStep(World world, BlockPos from, EnumFacing dir, boolean climb, java.util.Set<BlockPos> own) {
        BlockPos level = from.offset(dir);
        if (planFree(world, level, own)) {
            if (planGround(world, level.down(), own)) {
                return level;
            }
            BlockPos down = level.down();
            if (climb && planAir(world, level) && planFree(world, down, own) && planGround(world, down.down(), own)) {
                return down;
            }
            return null;
        }
        BlockPos up = level.up();
        if (climb && planGround(world, level, own) && planAir(world, from.up()) && planAir(world, up)) {
            return up;
        }
        return null;
    }

    private static boolean planFree(World world, BlockPos pos, java.util.Set<BlockPos> own) {
        if (own.contains(pos)) {
            return false;
        }
        return world.getBlockState(pos).getBlock() instanceof com.ferreusveritas.dynamictrees.blocks.BlockDynamicLeaves || free(world, pos);
    }

    private static boolean planGround(World world, BlockPos pos, java.util.Set<BlockPos> own) {
        return !own.contains(pos) && ground(world, pos);
    }

    private static boolean planAir(World world, BlockPos pos) {
        return open(world, pos) || world.getBlockState(pos).getBlock() instanceof com.ferreusveritas.dynamictrees.blocks.BlockDynamicLeaves;
    }

    /**
     * Open over or beside a root's step: air, or with Fluidlogged API (where roots keep the water they lie in) water,
     * so a run climbs and drops under water as on land ({@link MangroveSurfaceRoot} joins it there too).
     */
    static boolean open(net.minecraft.world.IBlockAccess world, BlockPos pos) {
        IBlockState state = world.getBlockState(pos);
        return state.getBlock().isAir(state, world, pos) || Waterlogging.isAvailable() && state.getMaterial() == Material.WATER
                && !(state.getBlock() instanceof com.ferreusveritas.dynamictrees.blocks.BlockSurfaceRoot);
    }

    /**
     * Where an arm will land, from its plan and the terrain: its lowest block not in the mud with mud or solid ground
     * under it, the furthest out of those.
     */
    private static BlockPos plannedLanding(World world, List<BlockPos> arm) {
        BlockPos found = null;
        for (BlockPos p : arm) {
            Block b = world.getBlockState(p).getBlock();
            if (mud(b) || is(b, WU, "muddy_mangrove_roots") || !canPlan(world, p)) {
                continue;
            }
            Block under = world.getBlockState(p.down()).getBlock();
            boolean grounded = mud(under) || is(under, WU, "muddy_mangrove_roots") || !arm.contains(p.down()) && ground(world, p.down());
            if (grounded && (found == null || p.getY() <= found.getY())) {
                found = p;
            }
        }
        return found;
    }

    /** At laying: the piece's place is open (or holds this tree's own surface root) with solid ground under it, and
     * nothing of another tree's within a block. */
    private static boolean layable(World world, BlockPos p, java.util.Set<BlockPos> mine, java.util.Set<BlockPos> own, BlockPos trunk) {
        IBlockState here = world.getBlockState(p);
        if (here.getBlock() == surfaceRoots ? !mine.contains(p) || !ownPiece(world, p, mine, own) : !free(world, p)) {
            return false;
        }
        if (!ground(world, p.down())) {
            return false;
        }
        return clear(world, p, mine, own, trunk);
    }

    /**
     * Whether piece {@code n} of a run would touch only its parent (the prop root, for the first) and its children:
     * no other surface root (of another run, or of this one further along) beside it, level or a step up or down, and
     * no other prop root beside it.
     */
    private static boolean clean(World world, int n, List<BlockPos> pos, List<Integer> parent, boolean[] ok, BlockPos landing) {
        BlockPos p = pos.get(n);
        for (EnumFacing f : EnumFacing.HORIZONTALS) {
            for (int dy = -1; dy <= 1; dy++) {
                BlockPos q = p.offset(f).up(dy);
                int k = pos.indexOf(q);
                if (k >= 0) {
                    // Planned: fine if it is this piece's parent or child; one not checked yet checks itself later.
                    if (k == parent.get(n) || parent.get(k) == n || k > n) {
                        continue;
                    }
                    if (ok[k]) {
                        return false;
                    }
                    continue;
                }
                Block b = world.getBlockState(q).getBlock();
                if (surfaceRoots != null && b == surfaceRoots) {
                    return false; // another run's
                }
                if (dy == 0 && MangroveSurfaceRoot.isPropRoot(b) && !(parent.get(n) < 0 && q.equals(landing))) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * A surface root already where the run goes next is this run's own from an earlier pulse only if it is no thicker
     * than this piece will be and it hangs from the piece before it (its only thicker neighbor); one of another run is
     * in the way, and the run stops there.
     */
    private static boolean retrace(World world, BlockPos next, BlockPos from, int radius) {
        IBlockState here = world.getBlockState(next);
        if (surfaceRoots == null || here.getBlock() != surfaceRoots) {
            return true;
        }
        int r = surfaceRoots.getRadius(here);
        if (r > radius) {
            return false;
        }
        for (EnumFacing f : EnumFacing.HORIZONTALS) {
            for (int dy = -1; dy <= 1; dy++) {
                BlockPos q = next.offset(f).up(dy);
                IBlockState qs = world.getBlockState(q);
                if (qs.getBlock() == surfaceRoots && surfaceRoots.getRadius(qs) > r && !q.equals(from)) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Keeps a run a block clear of anything not its own: no surface root of another run, no prop root of another tree
     * (growing, whole or muddy) and no other tree's wood in the blocks around it, corners and a step up or down
     * included. So two trees' roots never meet.
     */
    /**
     * A surface root on this tree's plan is its own (laid on an earlier pulse) if its run, followed up to its thickest
     * piece, leaves one of this tree's prop roots; one that only lies there leaves another tree's.
     */
    private static boolean ownPiece(World world, BlockPos p, java.util.Collection<BlockPos> mine, java.util.Set<BlockPos> own) {
        BlockPos c = p;
        for (int guard = 0; guard < 16; guard++) {
            int r = surfaceRoots.getRadius(world.getBlockState(c));
            BlockPos up = null;
            for (EnumFacing f : EnumFacing.HORIZONTALS) {
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos q = c.offset(f).up(dy);
                    IBlockState qs = world.getBlockState(q);
                    if (qs.getBlock() == surfaceRoots && surfaceRoots.getRadius(qs) > r) {
                        up = q;
                    }
                }
            }
            if (up == null) {
                break;
            }
            c = up;
        }
        for (EnumFacing f : EnumFacing.HORIZONTALS) {
            BlockPos q = c.offset(f);
            if (own.contains(q) && MangroveSurfaceRoot.isPropRoot(world.getBlockState(q).getBlock())) {
                return true;
            }
        }
        return false;
    }

    private static boolean clear(World world, BlockPos p, java.util.Collection<BlockPos> planned, java.util.Set<BlockPos> own, BlockPos trunk) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dy = -1; dy <= 1; dy++) {
                    if (dx == 0 && dz == 0) {
                        continue;
                    }
                    BlockPos q = p.add(dx, dy, dz);
                    IBlockState state = world.getBlockState(q);
                    Block b = state.getBlock();
                    // This tree's arms are its own; another tree's surface root lying where an arm or run will grow is not.
                    if (b == surfaceRoots ? planned.contains(q) && ownPiece(world, q, planned, own) : planned.contains(q) || own.contains(q)) {
                        continue;
                    }
                    // The muddy roots under this tree's own runs ({@link #muddyUnder}).
                    if (is(b, WU, "muddy_mangrove_roots") && planned.contains(q.up())) {
                        continue;
                    }
                    if (surfaceRoots != null && b == surfaceRoots || MangroveSurfaceRoot.isPropRoot(b) || is(b, WU, "muddy_mangrove_roots")) {
                        return false;
                    }
                    if (b instanceof com.ferreusveritas.dynamictrees.blocks.BlockBranch && (q.getX() != trunk.getX() || q.getZ() != trunk.getZ())) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private static java.util.Set<BlockPos> ownRoots(List<List<BlockPos>> arms) {
        java.util.Set<BlockPos> own = new java.util.HashSet<BlockPos>();
        for (List<BlockPos> arm : arms) {
            own.addAll(arm);
        }
        return own;
    }

    /**
     * A prop root of this tree grows in beside another tree's surface roots (laid before this tree was there): those
     * roots give way, the piece by it and the thinner ones past it, so two trees' roots never meet. This tree's own
     * surface roots stay.
     */
    private static void evictNear(World world, BlockPos root, java.util.Set<BlockPos> own, int flags) {
        IBlockState at = world.getBlockState(root);
        if (surfaceRoots == null || !isRoot(at.getBlock()) && !(at.getBlock() instanceof com.ferreusveritas.dynamictrees.blocks.BlockBranch)) {
            return;
        }
        for (BlockPos q : BlockPos.getAllInBox(root.add(-1, -1, -1), root.add(1, 1, 1))) {
            if (world.getBlockState(q).getBlock() != surfaceRoots) {
                continue;
            }
            // The run it belongs to, and the prop root that run leaves.
            java.util.Set<BlockPos> run = new java.util.HashSet<BlockPos>();
            java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<BlockPos>();
            BlockPos start = q.toImmutable();
            run.add(start);
            queue.add(start);
            while (!queue.isEmpty() && run.size() < 64) {
                BlockPos c = queue.poll();
                for (EnumFacing f : EnumFacing.HORIZONTALS) {
                    BlockPos side = c.offset(f);
                    for (int dy = -1; dy <= 1; dy++) {
                        BlockPos n = side.up(dy);
                        if (!run.contains(n) && world.getBlockState(n).getBlock() == surfaceRoots) {
                            run.add(n);
                            queue.add(n);
                        }
                    }
                }
            }
            // This tree's own run if its thickest piece (where it leaves its prop root) lies beside this tree's prop
            // root; a run merely touching one of this tree's roots is another tree's.
            BlockPos thickest = start;
            for (BlockPos c : run) {
                if (surfaceRoots.getRadius(world.getBlockState(c)) > surfaceRoots.getRadius(world.getBlockState(thickest))) {
                    thickest = c;
                }
            }
            // A run is never laid beside another tree's prop root, so one whose thickest piece is beside one is that
            // tree's, even where this tree's arm has since grown in beside it too.
            boolean mine = false;
            boolean theirs = false;
            for (EnumFacing f : EnumFacing.HORIZONTALS) {
                BlockPos side = thickest.offset(f);
                boolean prop = MangroveSurfaceRoot.isPropRoot(world.getBlockState(side).getBlock());
                mine |= prop && own.contains(side);
                theirs |= prop && !own.contains(side);
            }
            mine &= !theirs;
            if (mine) {
                continue;
            }
            boolean wet = Waterlogging.hasWater(world, start);
            world.setBlockState(start, wet ? Blocks.WATER.getDefaultState() : Blocks.AIR.getDefaultState(), flags);
            // Then the pieces of that run no longer held (the thinner ones past it), pass by pass.
            boolean changed = true;
            for (int pass = 0; changed && pass < 16; pass++) {
                changed = false;
                for (BlockPos n : run) {
                    if (surfaceRoots.dropIfLoose(world, n, flags)) {
                        changed = true;
                    }
                }
            }
        }
    }

    /** A surface root here at least {@code radius} thick (one already thicker stays): @return its radius */
    private static int lay(World world, BlockPos pos, MangroveSurfaceRoot roots, int radius, int flags) {
        IBlockState here = world.getBlockState(pos);
        if (here.getBlock() == roots && roots.getRadius(here) >= radius) {
            // Already this thick (an earlier pulse, or another arm's root): it stays as it is.
            return roots.getRadius(here);
        }
        return setSurface(world, pos, roots, radius, flags);
    }

    /**
     * Surface roots placed lately, for {@link #recheckSurface}: a neighbor chunk's population (a lake) can carve the
     * ground from under one without a block update, which leaves it hanging. Bounded; random ticks catch the rest.
     */
    private static final java.util.Map<World, java.util.Set<BlockPos>> PLACED = new java.util.WeakHashMap<World, java.util.Set<BlockPos>>();
    private static final int PLACED_LIMIT = 8192;

    private static int setSurface(World world, BlockPos pos, MangroveSurfaceRoot roots, int radius, int flags) {
        synchronized (PLACED) {
            java.util.Set<BlockPos> placed = PLACED.computeIfAbsent(world, w -> java.util.Collections.newSetFromMap(
                    new java.util.LinkedHashMap<BlockPos, Boolean>(64, 0.75F, false) {
                        @Override
                        protected boolean removeEldestEntry(java.util.Map.Entry<BlockPos, Boolean> eldest) {
                            return size() > PLACED_LIMIT;
                        }
                    }));
            placed.add(pos.toImmutable());
        }
        IBlockState state = roots.getStateForRadius(radius);
        if (holdsWater(world, pos, world.getBlockState(pos))) {
            Waterlogging.placeWithWater(world, pos, state, flags);
        } else {
            world.setBlockState(pos, state, flags);
        }
        return radius;
    }

    /**
     * After a chunk's population: the surface roots placed near it that lost the ground under them (or the root that
     * held them) go, as Dynamic Trees' do on a block update, and so do the roots they held.
     */
    public static void recheckSurface(World world, net.minecraft.util.math.ChunkPos chunk) {
        if (surfaceRoots == null) {
            return;
        }
        java.util.List<BlockPos> near = new ArrayList<BlockPos>();
        int x0 = chunk.getXStart() - 16;
        int z0 = chunk.getZStart() - 16;
        synchronized (PLACED) {
            java.util.Set<BlockPos> placed = PLACED.get(world);
            if (placed == null) {
                return;
            }
            java.util.Iterator<BlockPos> it = placed.iterator();
            while (it.hasNext()) {
                BlockPos p = it.next();
                if (p.getX() >= x0 && p.getX() < x0 + 64 && p.getZ() >= z0 && p.getZ() < z0 + 64) {
                    near.add(p);
                }
            }
        }
        // Each pass takes the roots left without ground or holder; those they held go on the next.
        boolean changed = true;
        for (int pass = 0; changed && pass < 16; pass++) {
            changed = false;
            for (BlockPos p : near) {
                if (world.isBlockLoaded(p) && surfaceRoots.dropIfLoose(world, p, 2)) {
                    changed = true;
                }
            }
        }
        synchronized (PLACED) {
            java.util.Set<BlockPos> placed = PLACED.get(world);
            if (placed != null) {
                for (BlockPos p : near) {
                    if (!world.isBlockLoaded(p) || world.getBlockState(p).getBlock() != surfaceRoots) {
                        placed.remove(p);
                    }
                }
            }
        }
    }

    /**
     * Where a prop root lands, once it has grown all the way: its lowest block above the ground (a growing root or a
     * whole one, on whole ground), the furthest out of those.
     */
    private static BlockPos landing(World world, List<BlockPos> arm) {
        BlockPos found = null;
        for (BlockPos p : arm) {
            Block b = world.getBlockState(p).getBlock();
            if (!isRoot(b)) {
                if (canPlace(world, p)) {
                    return null; // still growing
                }
                break; // stopped for good (kelp in its way): it lands as far as it got
            }
            Block under = world.getBlockState(p.down()).getBlock();
            if ((found == null || p.getY() <= found.getY()) && MangroveSurfaceRoot.isPropRoot(b)
                    && (ground(world, p.down()) || is(under, WU, "muddy_mangrove_roots") || mud(under))) {
                found = p;
            }
        }
        return found;
    }

    private static EnumFacing facing(BlockPos trunk, BlockPos first) {
        BlockPos d = first.subtract(trunk);
        return EnumFacing.getFacingFromVector(d.getX(), 0, d.getZ());
    }

    /**
     * The next block of a surface root, {@code dir} of {@code from}: level with it, or (when {@code climb}) a step up or
     * down, as Dynamic Trees' roots follow the ground. Null where none can go.
     */
    private static BlockPos step(World world, BlockPos from, EnumFacing dir, boolean climb) {
        BlockPos level = from.offset(dir);
        if (free(world, level)) {
            if (ground(world, level.down())) {
                return level;
            }
            // Down a step: open air over it, so Dynamic Trees joins it to the root above.
            BlockPos down = level.down();
            if (climb && open(world, level) && free(world, down) && ground(world, down.down())) {
                return down;
            }
            return null;
        }
        // Up a step onto the block in the way, with air (or water, with Fluidlogged API) over this root and the step.
        BlockPos up = level.up();
        if (climb && ground(world, level) && open(world, from.up()) && open(world, up)) {
            return up;
        }
        return null;
    }

    /** Ground a surface root lies on: a whole solid block (Dynamic Trees' rule for a root to stay). */
    private static boolean ground(World world, BlockPos pos) {
        return world.getBlockState(pos).isNormalCube();
    }

    /**
     * Room for a surface root: air, a plant or snow it grows over, or one already there. Water only with Fluidlogged
     * API, where the root keeps it: without it a root never takes the place of water.
     */
    private static boolean free(World world, BlockPos pos) {
        IBlockState state = world.getBlockState(pos);
        Block b = state.getBlock();
        if (surfaceRoots != null && b == surfaceRoots) {
            return true;
        }
        if (state.getMaterial() == Material.WATER || holdsWater(world, pos, state) && replaceableByTrees(world, pos, state)) {
            return Waterlogging.isAvailable() && (b.isReplaceable(world, pos) || replaceableByTrees(world, pos, state))
                    && !(b instanceof com.ferreusveritas.dynamictrees.blocks.BlockDynamicLeaves);
        }
        if (state.getMaterial().isLiquid() || Waterlogging.hasWater(world, pos)
                || b instanceof com.ferreusveritas.dynamictrees.blocks.BlockDynamicLeaves) {
            return false;
        }
        return b.isAir(state, world, pos) || b.isReplaceable(world, pos);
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
        // The root by the trunk is whole by five eighths of the way, the tip by the end: each block turns whole on its
        // own as the tree grows, from the trunk out.
        float along = index / (float) Math.max(1, length - 1);
        float t = net.minecraft.util.math.MathHelper.clamp(progress * 1.6F - 0.6F * along, 0.0F, 1.0F);
        return Math.max(1, Math.round(1 + (FULL - 1) * t));
    }

    /** The four arms, each from the trunk outward (vanilla places the arm, then the block next to the trunk). */
    private static List<List<BlockPos>> arms(World world, Random random, BlockPos trunk) {
        List<List<BlockPos>> out = new ArrayList<List<BlockPos>>();
        for (EnumFacing dir : Shapes.PLANE) {
            BlockPos start = trunk.offset(dir);
            List<BlockPos> arm = new ArrayList<BlockPos>();
            if (!simulate(world, random, start, dir, trunk, arm, 0, true, 0)) {
                continue;
            }
            arm.add(0, start);
            out.add(joinThroughFaces(world, arm));
        }
        return out;
    }

    /**
     * A growing arm joined through faces: where vanilla's arm steps aside and down at once (the block below was ground),
     * whole blocks still touch across the edge, but a growing root, drawn only toward its faces, would hang apart. The
     * block over the lower root (beside the upper one) joins them, placed just before it.
     */
    private static List<BlockPos> joinThroughFaces(World world, List<BlockPos> arm) {
        List<BlockPos> out = new ArrayList<BlockPos>(arm.size() + 4);
        java.util.Set<BlockPos> placed = new java.util.HashSet<BlockPos>();
        for (BlockPos p : arm) {
            if (!out.isEmpty() && !touches(placed, p)) {
                BlockPos over = p.up();
                for (EnumFacing f : EnumFacing.HORIZONTALS) {
                    if (placed.contains(over.offset(f)) && !placed.contains(over) && canPlan(world, over)) {
                        out.add(over);
                        placed.add(over);
                        break;
                    }
                }
            }
            if (placed.add(p)) {
                out.add(p);
            }
        }
        return out;
    }

    private static boolean touches(java.util.Set<BlockPos> placed, BlockPos p) {
        for (EnumFacing f : EnumFacing.VALUES) {
            if (placed.contains(p.offset(f))) {
                return true;
            }
        }
        return false;
    }

    /**
     * @param plan a growing tree's arms: laid out through anything a root could grow through once it is gone
     *             ({@link #canPlan}), so they come out the same whenever they are laid out again (after a relog)
     */
    /**
     * @param ground how many blocks of ground ({@link DTBConfig.Mangrove#growThrough}) the arm has just grown into in a
     *               row: past vanilla's rule a root also grows into that ground, as far as
     *               {@link DTBConfig.Mangrove#groundDepth}, each block of it becoming muddy mangrove roots
     */
    private static boolean simulate(World world, Random random, BlockPos pos, EnumFacing dir, BlockPos trunk, List<BlockPos> arm, int depth,
            boolean plan, int ground) {
        if (depth == 15 || arm.size() > 15) {
            return false;
        }
        for (BlockPos next : next(pos, dir, random, trunk)) {
            boolean vanilla = plan ? canPlan(world, next) : canPlace(world, next);
            boolean into = !vanilla && ground < DTBConfig.mangrove.groundDepth && growsInto(world, next);
            if (vanilla || into) {
                arm.add(next);
                if (!simulate(world, random, next, dir, trunk, arm, depth + 1, plan, into ? ground + 1 : 0)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Ground a root grows into beyond vanilla's mud ({@link DTBConfig.Mangrove#growThrough}); mud itself is vanilla's. */
    static boolean growsInto(World world, BlockPos pos) {
        IBlockState state = world.getBlockState(pos);
        return !DTBConfig.isMud(state) && !is(state.getBlock(), WU, "muddy_mangrove_roots") && Trees.block(WU, "muddy_mangrove_roots") != null
                && DTBConfig.rootsGrowThrough(world, pos, state);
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

    /**
     * Vanilla's rule for a mangrove root: {@code #mangrove_roots_can_grow_through} (mud, muddy and whole mangrove roots,
     * moss carpet, vine, the propagule, snow) or a tree's valid place (air, or {@code #replaceable_by_trees}), here with
     * the growing root and surface roots too. Kelp is in neither: a root stops at it, as vanilla's does. Never lava.
     */
    private static boolean canPlace(World world, BlockPos pos) {
        IBlockState state = world.getBlockState(pos);
        Block block = state.getBlock();
        if (block.isAir(state, world, pos) || block == Blocks.SNOW_LAYER || state.getMaterial() == Material.VINE || replaceableByTrees(world, pos, state)) {
            return true;
        }
        return (MangroveRoots.block != null && block == MangroveRoots.block) || (surfaceRoots != null && block == surfaceRoots) || mud(block) || is(block, WU, "muddy_mangrove_roots") || is(block, WU, "mangrove_roots")
                || is(block, WU, "mangrove_propagule") || path(block).equals("moss_carpet");
    }

    /** 26.3's {@code #replaceable_by_trees}, as the 1.12 blocks and the backports' (any mod's of the same name). */
    private static final java.util.Set<String> REPLACEABLE = new java.util.HashSet<String>(java.util.Arrays.asList(
            "pale_moss_carpet", "short_grass", "fern", "dead_bush", "vine", "glow_lichen", "sunflower", "lilac", "rose_bush",
            "peony", "tall_grass", "large_fern", "hanging_roots", "pitcher_plant", "seagrass", "tall_seagrass", "bush",
            "firefly_bush", "warped_roots", "nether_sprouts", "crimson_roots", "leaf_litter", "short_dry_grass", "tall_dry_grass",
            "shelf_mushroom"));

    static boolean replaceableByTrees(World world, BlockPos pos, IBlockState state) {
        Block b = state.getBlock();
        // A growing tree's own leaves are there before its roots (vanilla places roots first): roots grow through them.
        if (b instanceof net.minecraft.block.BlockLeaves || b instanceof com.ferreusveritas.dynamictrees.blocks.BlockDynamicLeaves) {
            return true;
        }
        if (b == Blocks.WATER || b == Blocks.FLOWING_WATER || b == Blocks.TALLGRASS || b == Blocks.DEADBUSH || b == Blocks.DOUBLE_PLANT
                || b instanceof net.minecraft.block.BlockFlower) {
            return true;
        }
        return REPLACEABLE.contains(path(b));
    }

    /** A plant that holds water where it grows (seagrass): a root in its place keeps the water. */
    static boolean holdsWater(World world, BlockPos pos, IBlockState state) {
        return state.getMaterial() == Material.WATER || Waterlogging.hasWater(world, pos) || path(state.getBlock()).contains("seagrass");
    }

    private static String path(Block b) {
        return b.getRegistryName() == null ? "" : b.getRegistryName().getPath();
    }

    /**
     * Where a growing tree's arm may be laid out: where a root may grow ({@link #canPlace}), or a plant or water that may
     * be there one day and gone the next (kelp, a flower). The arm only grows where {@link #canPlace} allows; this keeps
     * its layout the same whatever grows in its way meanwhile. Never lava, solid ground or the tree's wood.
     */
    private static boolean canPlan(World world, BlockPos pos) {
        if (canPlace(world, pos)) {
            return true;
        }
        IBlockState state = world.getBlockState(pos);
        Material m = state.getMaterial();
        if (state.getBlock() instanceof com.ferreusveritas.dynamictrees.blocks.BlockBranch) {
            return false;
        }
        return m == Material.WATER || !m.isLiquid() && !m.blocksMovement();
    }

    /** Mud of any mod ({@link DTBConfig#isMud}), by the block alone where only the block is at hand. */
    private static boolean mud(Block b) {
        return DTBConfig.isMud(b.getDefaultState());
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

    /** A root's thickness where it stands: a whole or muddy root a whole block, a growing one its radius, else none. */
    private static int rootRadius(World world, BlockPos pos) {
        IBlockState state = world.getBlockState(pos);
        Block b = state.getBlock();
        if (block != null && b == block) {
            return MangroveRootBlock.radius(state);
        }
        return isRoot(b) ? FULL : 0;
    }

    /** A root beside the trunk's logs at another height than {@code trunk} (up to 8 above or below it). */
    private static boolean rootedElsewhere(World world, BlockPos trunk) {
        for (int dy = -8; dy <= 8; dy++) {
            BlockPos log = trunk.up(dy);
            if (dy == 0 || !com.ferreusveritas.dynamictrees.api.TreeHelper.isBranch(world.getBlockState(log))) {
                continue;
            }
            for (EnumFacing f : EnumFacing.HORIZONTALS) {
                if (isRoot(world.getBlockState(log.offset(f)).getBlock())) {
                    return true;
                }
            }
        }
        return false;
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
        // Mud, as vanilla's placer (#muddy_roots_in), and the ground a root grows into past vanilla's rule.
        if (DTBConfig.isMud(state) || is(here, WU, "muddy_mangrove_roots") || DTBConfig.rootsGrowThrough(world, pos, state)) {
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
        if (holdsWater(world, pos, state)) {
            Waterlogging.placeWithWater(world, pos, root, flags);
        } else {
            world.setBlockState(pos, root, flags);
        }
        return full;
    }
}
