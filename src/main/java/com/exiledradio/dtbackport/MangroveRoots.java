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
            if (!simulate(world, random, start, dir, trunk, arm, 0, false)) {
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
    static void place(World world, Random random, BlockPos trunk, boolean worldgen, SafeChunkBounds bounds) {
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
        surface(world, trunk, arms, flags, bounds);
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
        // The root beside the trunk is never thicker than the log it leaves while the tree grows; the others thicken
        // and turn whole on their own ({@link #radius}).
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
                if (root(world, p, Math.min(i == 0 ? cap : FULL, radius(thickness, i, arm.size())), 3, true, i == 0) && mossy) {
                    moss(world, p, 3);
                }
            }
        }
        surface(world, trunk, arms, 3, SafeChunkBounds.ANY);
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
        for (int a = 0; a < arms.size(); a++) {
            List<BlockPos> arm = arms.get(a);
            BlockPos landing = landing(world, arm);
            if (landing == null) {
                continue;
            }
            EnumFacing out = facing(trunk, arm.get(0));
            Random rand = new Random(world.getSeed() ^ trunk.toLong() * 31L ^ (a + 1) * 0x5DEECE66DL);
            // As thick as the prop root it leaves (a whole one: a pixel short of the block), a pixel thinner every block
            // as Dynamic Trees' roots are, so a whole prop root's run is 7 blocks long and a thin one's grows with it.
            int base = Math.min(MangroveSurfaceRoot.PROP_ROOT - 1, MangroveSurfaceRoot.propRadius(world.getBlockState(landing)));
            // One step aside now and then, and a fork about half the time, from a root at least 3 thick (drawn as
            // before, so a tree's runs keep their shape).
            // Drawn the same whatever the run's length, so a run that grows longer with its prop root keeps its path.
            int aside = rand.nextInt(3) == 0 ? 1 + rand.nextInt(MangroveSurfaceRoot.PROP_ROOT - 2) : -1;
            EnumFacing side = rand.nextBoolean() ? out.rotateY() : out.rotateYCCW();
            int fork = rand.nextBoolean() ? 1 + rand.nextInt(MangroveSurfaceRoot.PROP_ROOT - 4) : -1;
            EnumFacing forkSide = side.getOpposite();
            // Laid out first (the run, then its fork), then each piece checked: it may touch only its own parent and
            // children, never another run, another prop root or a piece of its own run further along, so the roots
            // are spokes and forks, never ladders or loops. A piece with no clean room ends its run there.
            List<BlockPos> pos = new ArrayList<BlockPos>();
            List<Integer> radius = new ArrayList<Integer>();
            List<Integer> parent = new ArrayList<Integer>();
            BlockPos at = landing;
            int forkFrom = -1;
            for (int i = 0; base - i >= 1; i++) {
                // The first lies beside the prop root and level with it: the prop root holds it.
                BlockPos next = step(world, at, i == aside ? side : out, i > 0);
                if (next == null || !bounds.inBounds(next, true)) {
                    break;
                }
                pos.add(next);
                radius.add(base - i);
                parent.add(i - 1);
                if (i == fork && base - i >= 3) {
                    forkFrom = i;
                }
                at = next;
            }
            if (forkFrom >= 0) {
                // The fork leaves at an angle: two blocks aside, then out and aside by turns, a pixel thinner each block.
                BlockPos f = pos.get(forkFrom);
                int fr = radius.get(forkFrom) - 1;
                int from = forkFrom;
                for (int k = 0; fr >= 1; k++, fr--) {
                    BlockPos n = step(world, f, k < 2 || k % 2 == 1 ? forkSide : out, true);
                    if (n == null || !bounds.inBounds(n, true) || pos.contains(n)) {
                        break;
                    }
                    pos.add(n);
                    radius.add(fr);
                    parent.add(from);
                    from = pos.size() - 1;
                    f = n;
                }
            }
            boolean[] ok = new boolean[pos.size()];
            for (int n = 0; n < pos.size(); n++) {
                int up = parent.get(n);
                ok[n] = (up < 0 || ok[up]) && clean(world, n, pos, parent, ok, landing);
            }
            for (int n = 0; n < pos.size(); n++) {
                if (ok[n]) {
                    lay(world, pos.get(n), roots, radius.get(n), flags);
                }
            }
        }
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
                    && (ground(world, p.down()) || is(under, WU, "muddy_mangrove_roots") || is(under, WU, "mud"))) {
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
            if (climb && world.isAirBlock(level) && free(world, down) && ground(world, down.down())) {
                return down;
            }
            return null;
        }
        // Up a step onto the block in the way, with air over this root and over the step.
        BlockPos up = level.up();
        if (climb && ground(world, level) && world.isAirBlock(from.up()) && world.isAirBlock(up)) {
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
            if (!simulate(world, random, start, dir, trunk, arm, 0, true)) {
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
    private static boolean simulate(World world, Random random, BlockPos pos, EnumFacing dir, BlockPos trunk, List<BlockPos> arm, int depth,
            boolean plan) {
        if (depth == 15 || arm.size() > 15) {
            return false;
        }
        for (BlockPos next : next(pos, dir, random, trunk)) {
            if (plan ? canPlan(world, next) : canPlace(world, next)) {
                arm.add(next);
                if (!simulate(world, random, next, dir, trunk, arm, depth + 1, plan)) {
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
        return (MangroveRoots.block != null && block == MangroveRoots.block) || (surfaceRoots != null && block == surfaceRoots) || is(block, WU, "mud") || is(block, WU, "muddy_mangrove_roots") || is(block, WU, "mangrove_roots")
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
        if (holdsWater(world, pos, state)) {
            Waterlogging.placeWithWater(world, pos, root, flags);
        } else {
            world.setBlockState(pos, root, flags);
        }
        return full;
    }
}
