package com.exiledradio.dtbackport;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * The vanilla trunk placers (decompiled 26.3, the same as 1.19-1.21 for these trees), laid out as {@link Plan}s: the
 * same random draws in the same order for the logs, then {@link Plan#twigs} standing in for the foliage placer.
 */
final class Shapes {

    interface Shape {
        Plan build(Random random);
    }

    private Shapes() {
    }

    private static int between(Random r, int min, int max) {
        return min + r.nextInt(max - min + 1);
    }

    /**
     * A huge fungus, 1.16's {@code HugeFungusFeature} proportions grown the Dynamic Trees way: a straight stem of
     * vanilla's height (4 to 13, doubled one time in twelve) and short ribs under the hat, one to two blocks out in each
     * direction, a second ring lower down for a deep hat (vanilla's hat is 5 to 9 deep). {@link FungusKit} grows the wart
     * round the ribs and the top and lets it hang.
     */
    static Plan fungus(Random r) {
        return fungus(r, false);
    }

    /** A thick fungus (vanilla's 3x3 stem, Dynamic Trees' thick trunk): the same stem, a wider and deeper hat. */
    static Plan megaFungus(Random r) {
        return fungus(r, true);
    }

    private static Plan fungus(Random r, boolean thick) {
        Plan p = new Plan();
        int height = between(r, 4, 13);
        if (r.nextInt(12) == 0) {
            height *= 2;
        }
        // A thick stem tapers from three blocks to one under its lowest ribs (3 under the top): it needs 5 blocks for
        // an even taper, so it is at least 8 tall (the user's "the 3x3 tree doesn't taper well").
        if (thick) {
            height = Math.max(height, 8);
        }
        BlockPos top = p.up(BlockPos.ORIGIN, height);
        if (top == null) {
            return p;
        }
        p.ends.add(top);
        int hat = Math.min(r.nextInt(1 + height / 3) + 5, height);
        int reach = (thick ? 2 : 1) + (hat > 8 ? 1 : 0);
        int[] rings = hat > 6 || thick ? new int[] {1, 3} : new int[] {1};
        for (int down : rings) {
            BlockPos from = top.down(down);
            if (from.getY() < 2) {
                continue;
            }
            for (EnumFacing dir : PLANE) {
                int len = down == 1 ? between(r, Math.max(1, reach - 1), reach) : between(r, 1, reach);
                EnumFacing[] path = new EnumFacing[len];
                java.util.Arrays.fill(path, dir);
                BlockPos end = p.path(from, path);
                if (end != null) {
                    p.ends.add(end);
                }
            }
        }
        return p;
    }

    /** {@code Direction.Plane.HORIZONTAL}'s order, as 1.12's {@code EnumFacing.Plane.HORIZONTAL.facings()}. */
    static final EnumFacing[] PLANE = {EnumFacing.NORTH, EnumFacing.EAST, EnumFacing.SOUTH, EnumFacing.WEST};

    /**
     * World generation's hook into a mangrove's plan: vanilla (Wild Update Backport's static tree) lays out the roots
     * after drawing the root offset and before the trunk, so a generated mangrove's draws line up with the static
     * tree's only if the roots are drawn there too. Set around a worldgen plan build, null otherwise.
     */
    static final ThreadLocal<java.util.function.BiConsumer<Random, Integer>> ROOTS = new ThreadLocal<java.util.function.BiConsumer<Random, Integer>>();

    private static EnumFacing horizontal(Random r) {
        return EnumFacing.HORIZONTALS[r.nextInt(4)];
    }

    /**
     * {@code cherry}: {@code CherryTrunkPlacer(7, 1, 0, branch count 1-3, horizontal length 2-4, start -4..-3 from the
     * top, end -1..0 from the top)}, {@code CherryFoliagePlacer(radius 4, height 5)}. One branch is the leaning cherry:
     * the trunk stops at the branch and the branch carries the crown off to one side.
     */
    static Plan cherry(Random r) {
        Plan p = new Plan();
        BlockPos o = Plan.base();
        int height = 7 + r.nextInt(2);
        int first = Math.max(0, height - 1 + between(r, -4, -3));
        int second = Math.max(0, height - 1 + between(r, -4, -3));
        if (second >= first) {
            second++;
        }
        int count = between(r, 1, 3);
        boolean middle = count == 3;
        boolean both = count >= 2;
        int trunk = middle ? height : both ? Math.max(first, second) + 1 : first + 1;
        BlockPos top = p.up(BlockPos.ORIGIN, trunk);
        if (middle && top != null) {
            p.ends.add(top);
        }
        // Direction.Plane.HORIZONTAL.getRandomDirection: north, east, south, west (Trails & Tales Backport's order).
        EnumFacing dir = PLANE[r.nextInt(4)];
        cherryBranch(p, r, height, o, dir, first, first < trunk - 1);
        if (both) {
            cherryBranch(p, r, height, o, dir.getOpposite(), second, second < trunk - 1);
        }
        // cherry_foliage_placer around each branch end (one above it), in vanilla's order, then twigs where it reaches
        // past what Dynamic Trees' leaves can.
        java.util.Set<BlockPos> tree = new java.util.HashSet<BlockPos>();
        for (BlockPos end : new java.util.ArrayList<BlockPos>(p.ends)) {
            p.leaves(end, Foliage.cherry(r, end.up(), tree));
        }
        // Dynamic Trees' leaves gather round thin tips, one cluster each: every branch end forks, and its forks fork
        // again, carrying clusters across the wide, flat cherry canopy. Drawn after the vanilla draws.
        for (BlockPos end : new java.util.ArrayList<BlockPos>(p.ends)) {
            cherryCrown(p, r, end);
        }
        return p;
    }

    /**
     * A branch end's crown, as Dynamic Trees' trees fork: two arms out to opposite sides, each splitting into two or
     * three short twigs that turn up. Wood thins a step at each fork (branch, arm, twig), never from a limb straight
     * to a twig.
     */
    private static void cherryCrown(Plan p, Random r, BlockPos end) {
        EnumFacing a = PLANE[r.nextInt(4)];
        for (EnumFacing d : new EnumFacing[] {a, a.getOpposite()}) {
            // One block out: with Dynamic Trees' leaves round the twigs the crown reaches about vanilla's four past the end.
            BlockPos arm = p.path(end, d);
            if (arm == null) {
                continue;
            }
            List<EnumFacing> ways = new ArrayList<EnumFacing>(3);
            Collections.addAll(ways, d.rotateY(), d.rotateYCCW(), d);
            Collections.shuffle(ways, r);
            int twigs = 2 + r.nextInt(2);
            for (int i = 0; i < twigs; i++) {
                p.path(arm, ways.get(i), EnumFacing.UP);
            }
        }
    }

    private static void cherryBranch(Plan p, Random r, int height, BlockPos o, EnumFacing dir, int offset, boolean middleUp) {
        BlockPos log = o.up(offset);
        int endY = height - 1 + between(r, -1, 0);
        boolean extend = middleUp || endY < offset;
        int distance = between(r, 2, 4) + (extend ? 1 : 0);
        BlockPos end = o.offset(dir, distance).up(endY);
        // Off the trunk whole or not at all: no one-block stub on its side.
        log = extend ? p.path(log, dir, dir) : p.path(log, dir);
        if (log == null) {
            return;
        }
        EnumFacing vertical = end.getY() > log.getY() ? EnumFacing.UP : EnumFacing.DOWN;
        BlockPos last = log;
        while (log != null) {
            int left = Math.abs(end.getX() - log.getX()) + Math.abs(end.getY() - log.getY()) + Math.abs(end.getZ() - log.getZ());
            if (left == 0) {
                break;
            }
            float chance = (float) Math.abs(end.getY() - log.getY()) / (float) left;
            last = log;
            log = p.step(log, r.nextFloat() < chance ? vertical : dir);
        }
        // Its end, or where it had to stop: either way the crown of leaves sits there, never a bare branch.
        p.ends.add(log != null ? log : last);
    }

    /**
     * {@code mangrove} / {@code tall_mangrove}: {@code UpwardsBranchingTrunkPlacer(2, 1, 4 | 4, 1, 9, extra branch steps
     * 1-4 | 1-6, 50% a level, branch length 0-1)} raised on {@code MangroveRootPlacer}'s trunk offset (1-3 | 3-7). The
     * raised part, prop roots in vanilla, is the dynamic trunk here; the arching roots go on from it
     * ({@link MangroveRoots}).
     */
    static Plan mangrove(Random r, boolean tall) {
        Plan p = new Plan();
        int height = (tall ? 4 : 2) + r.nextInt(2) + r.nextInt(tall ? 10 : 5);
        p.rootOffset = tall ? 3 + r.nextInt(5) : 1 + r.nextInt(3);
        java.util.function.BiConsumer<Random, Integer> roots = ROOTS.get();
        if (roots != null) {
            roots.accept(r, p.rootOffset);
        }
        int maxSteps = tall ? 6 : 4;
        // UpwardsBranchingTrunkPlacer's foliage attachments, in its order (Wild Update Backport's placeTrunk/placeBranch):
        // every branch log, a branch's end and two below it, and one above the trunk's top.
        List<BlockPos> attachments = new ArrayList<BlockPos>();
        BlockPos at = p.up(BlockPos.ORIGIN, 1 + p.rootOffset);
        // A branch climbs no higher than the crown's center, one above the trunk's top: vanilla's from near the top can stair-step 6 above it, where
        // Dynamic Trees' leaves make one small clump on a long bare arm.
        int crown = 1 + p.rootOffset + height - 1;
        for (int i = 0; i < height && at != null; i++) {
            if (i > 0) {
                BlockPos up = p.step(at, EnumFacing.UP);
                if (up == null) {
                    break;
                }
                at = up;
            }
            if (i < height - 1 && r.nextFloat() < 0.5F) {
                EnumFacing dir = horizontal(r);
                int length = r.nextInt(2);
                int start = Math.max(0, length - r.nextInt(2) - 1);
                int steps = 1 + r.nextInt(maxSteps);
                int y = at.getY();
                int top = y + start;
                BlockPos log = at;
                int x = at.getX();
                int z = at.getZ();
                for (int j = start; j < height && steps > 0 && y + j <= crown + 1; j++, steps--) {
                    if (j >= 1) {
                        x += dir.getXOffset();
                        z += dir.getZOffset();
                        BlockPos target = new BlockPos(x, y + j, z);
                        top = y + j;
                        BlockPos reached = log == null ? null : p.to(log, target, log == at);
                        if (reached != null && reached.equals(target)) {
                            log = reached;
                            top = y + j + 1;
                        } else {
                            log = null;
                        }
                        attachments.add(target);
                    }
                }
                if (top - y > 1) {
                    BlockPos end = new BlockPos(x, top, z);
                    attachments.add(end);
                    attachments.add(end.down(2));
                }
            }
            if (i == height - 1) {
                attachments.add(at.up());
            }
        }
        // random_spread_foliage_placer (70 tries) at every attachment, then twigs where it reaches past what Dynamic
        // Trees' leaves can.
        java.util.Set<BlockPos> tree = new java.util.HashSet<BlockPos>();
        for (BlockPos end : attachments) {
            p.ends.add(end);
            p.leaves(end, Foliage.randomSpread(r, end, 70, tree, null, p));
        }
        return p;
    }

    /**
     * {@code azalea_tree}: {@code BendingTrunkPlacer(4, 2, 0, leaves from 3 up, bend 1-2)},
     * {@code RandomSpreadFoliagePlacer(radius 3, height 2)}: a short straight trunk that bends once at the top into a
     * short sideways arm, under vanilla's loose leaves around each of its attachments.
     */
    static Plan azalea(Random r) {
        Plan p = new Plan();
        // 26.3's draws in order: the height (4 + [0, 2] + [0, 0]), then a direction in Direction.Plane.HORIZONTAL's order.
        int height = 4 + r.nextInt(3) + r.nextInt(1);
        EnumFacing dir = PLANE[r.nextInt(4)];
        // Grown as Dynamic Trees grows its trees: a thin trunk up to vanilla's bend, the bend's arm out to one side
        // and a shorter limb to another, each ending in a forked crown of twigs that the leaves gather round. Leaves
        // live on the thin ends, so every fork carries its own cluster and the crown stays full as it grows.
        BlockPos top = p.up(BlockPos.ORIGIN, height - 1);
        if (top == null) {
            return p;
        }
        int bend = between(r, 1, 2);
        EnumFacing[] arm = new EnumFacing[bend + 1];
        for (int i = 0; i < bend; i++) {
            arm[i] = dir;
        }
        arm[bend] = EnumFacing.UP;
        BlockPos a = p.path(top, arm);
        p.ends.add(a != null ? a : top);
        EnumFacing side = r.nextBoolean() ? dir.rotateY() : dir.rotateYCCW();
        BlockPos b = p.path(top.down(), side, side, EnumFacing.UP);
        if (b != null) {
            p.ends.add(b);
        }
        if (r.nextBoolean()) {
            // A tuft straight up from the top, as often as not.
            BlockPos c = p.path(top, EnumFacing.UP, EnumFacing.UP);
            if (c != null) {
                p.ends.add(c);
            }
        }
        // random_spread_foliage_placer's reach around each end (50 tries), the room the limb twigs may grow into.
        java.util.Set<BlockPos> tree = new java.util.HashSet<BlockPos>();
        for (BlockPos end : new ArrayList<BlockPos>(p.ends)) {
            p.leaves(end, Foliage.randomSpread(r, end, 50, tree, p.flowering, p));
        }
        for (BlockPos end : new ArrayList<BlockPos>(p.ends)) {
            cherryCrown(p, r, end);
        }
        return p;
    }

    /**
     * {@code pale_oak}: {@code DarkOakTrunkPlacer(6, 2, 1)}, {@code DarkOakFoliagePlacer(0, 0)}. Vanilla's 2x2 trunk
     * is Dynamic Trees' thick trunk on one column (it widens as the tree grows), leaning up to two blocks near the top;
     * the limbs vanilla hangs around the 2x2 hang from the crown around that column.
     */
    static Plan paleOak(Random r) {
        Plan p = new Plan();
        int height = 6 + r.nextInt(3) + r.nextInt(2);
        EnumFacing lean = PLANE[r.nextInt(4)];
        int leanHeight = height - r.nextInt(4);
        int leanSteps = 2 - r.nextInt(3);
        int tx = 0;
        int tz = 0;
        BlockPos last = BlockPos.ORIGIN;
        for (int dy = 0; dy < height; dy++) {
            if (dy >= leanHeight && leanSteps > 0) {
                tx += lean.getXOffset();
                tz += lean.getZOffset();
                leanSteps--;
            }
            BlockPos next = p.to(last, new BlockPos(tx, 1 + dy, tz), true);
            if (next == null) {
                break;
            }
            last = next;
        }
        BlockPos top = last;
        p.ends.add(top);
        int ey = top.getY();
        for (int ox = -1; ox <= 2; ox++) {
            for (int oz = -1; oz <= 2; oz++) {
                if ((ox < 0 || ox > 1 || oz < 0 || oz > 1) && r.nextInt(3) <= 0) {
                    int length = r.nextInt(3) + 2;
                    // Around the 2x2's corner block in vanilla, around the one column here.
                    BlockPos limb = p.to(top, new BlockPos(ring(ox), ey, ring(oz)), false);
                    // Vanilla's hanging logs stand against its 2x2 trunk and read as part of it; beside a one-column
                    // Dynamic Trees trunk (no branch may touch it) they would hang apart, a floating second trunk. The
                    // thick trunk stands in for that bulk: the limb keeps its crown attachment, not the hanging logs.
                    if (limb != null) {
                        p.ends.add(limb);
                    }
                }
            }
        }
        // dark_oak_foliage_placer: the trunk's top as vanilla's 2x2 (the first end), each limb's end as a single log.
        java.util.Set<BlockPos> tree = new java.util.HashSet<BlockPos>();
        boolean first = true;
        for (BlockPos end : new ArrayList<BlockPos>(p.ends)) {
            p.leaves(end, Foliage.darkOak(r, end, first, tree));
            first = false;
        }
        return p;
    }

    private static int ring(int o) {
        return o <= 0 ? o - 1 : o;
    }

    /**
     * The poplar, shaped as Dynamic Trees' oak: a short trunk, a leader on top and three or four limbs spreading out and
     * up from the top of the trunk, some forking, each ending in a round crown that Dynamic Trees' leaves fill around
     * the twigs.
     */
    static Plan poplar(Random r) {
        Plan p = new Plan();
        int trunk = between(r, 4, 6);
        BlockPos top = p.up(BlockPos.ORIGIN, trunk);
        if (top == null) {
            return p;
        }
        List<BlockPos> tips = new ArrayList<BlockPos>();
        BlockPos leader = p.up(top, between(r, 2, 3));
        tips.add(leader != null ? leader : top);
        List<EnumFacing> dirs = new ArrayList<EnumFacing>();
        Collections.addAll(dirs, PLANE);
        Collections.shuffle(dirs, r);
        int limbs = between(r, 3, 4);
        for (int i = 0; i < limbs; i++) {
            EnumFacing dir = dirs.get(i % 4);
            BlockPos from = i % 2 == 0 || trunk < 5 ? top : top.down();
            // Out, curving up, then out once more toward its crown: a smooth limb, not a staircase. Laid whole or not
            // at all (one block out, the climb would touch the leader: then it reaches a block farther first).
            BlockPos at = null;
            for (int out = between(r, 1, 2); at == null && out <= 3; out++) {
                EnumFacing[] way = new EnumFacing[out + 3];
                java.util.Arrays.fill(way, 0, out, dir);
                way[out] = EnumFacing.UP;
                way[out + 1] = EnumFacing.UP;
                way[out + 2] = dir;
                at = p.path(from, way);
            }
            if (at == null) {
                continue;
            }
            if (r.nextInt(2) == 0) {
                EnumFacing side = r.nextBoolean() ? dir.rotateY() : dir.rotateYCCW();
                BlockPos fork = p.path(at, side, EnumFacing.UP);
                if (fork != null) {
                    tips.add(fork);
                }
            }
            BlockPos end = p.path(at, EnumFacing.UP);
            tips.add(end != null ? end : at);
        }
        for (BlockPos tip : tips) {
            p.ends.add(tip);
            p.leaves(tip, Foliage.blob(tip, 3.2D, 2.4D));
        }
        return p;
    }
}
