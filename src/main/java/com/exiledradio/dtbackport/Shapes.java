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
        EnumFacing dir = horizontal(r);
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
        p.reach();
        return p;
    }

    private static void cherryBranch(Plan p, Random r, int height, BlockPos o, EnumFacing dir, int offset, boolean middleUp) {
        BlockPos log = o.up(offset);
        int endY = height - 1 + between(r, -1, 0);
        boolean extend = middleUp || endY < offset;
        int distance = between(r, 2, 4) + (extend ? 1 : 0);
        BlockPos end = o.offset(dir, distance).up(endY);
        for (int i = 0; i < (extend ? 2 : 1) && log != null; i++) {
            log = p.step(log, dir);
        }
        if (log == null) {
            return;
        }
        EnumFacing vertical = end.getY() > log.getY() ? EnumFacing.UP : EnumFacing.DOWN;
        while (log != null) {
            int left = Math.abs(end.getX() - log.getX()) + Math.abs(end.getY() - log.getY()) + Math.abs(end.getZ() - log.getZ());
            if (left == 0) {
                p.ends.add(log);
                return;
            }
            float chance = (float) Math.abs(end.getY() - log.getY()) / (float) left;
            log = p.step(log, r.nextFloat() < chance ? vertical : dir);
        }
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
        int maxSteps = tall ? 6 : 4;
        BlockPos at = p.up(BlockPos.ORIGIN, 1 + p.rootOffset);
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
                BlockPos log = at;
                BlockPos last = null;
                int x = at.getX();
                int z = at.getZ();
                for (int j = start; j < height && steps > 0 && log != null; j++, steps--) {
                    if (j >= 1) {
                        x += dir.getXOffset();
                        z += dir.getZOffset();
                        log = p.to(log, new BlockPos(x, at.getY() + j, z), last == null);
                        if (log != null) {
                            last = log;
                        }
                    }
                }
                if (last != null) {
                    p.ends.add(last);
                }
            }
        }
        if (at != null) {
            p.ends.add(at);
        }
        p.twigs(r, 2, 1, 2);
        return p;
    }

    /**
     * {@code azalea_tree}: {@code BendingTrunkPlacer(4, 2, 0, leaves from 3 up, bend 1-2)},
     * {@code RandomSpreadFoliagePlacer(radius 3, height 2)}: a short trunk that kinks to one side at the top and ends
     * in a short sideways arm.
     */
    static Plan azalea(Random r) {
        Plan p = new Plan();
        EnumFacing dir = horizontal(r);
        int height = 4 + r.nextInt(3);
        int logHeight = height - 1;
        BlockPos cursor = Plan.base();
        BlockPos last = BlockPos.ORIGIN;
        for (int i = 0; i <= logHeight; i++) {
            if (i + 1 >= logHeight + r.nextInt(2)) {
                cursor = cursor.offset(dir);
            }
            BlockPos next = p.to(last, cursor, true);
            if (next == null) {
                break;
            }
            last = next;
            if (i >= 3) {
                p.ends.add(last);
            }
            cursor = cursor.up();
        }
        int bend = between(r, 1, 2);
        for (int i = 0; i <= bend; i++) {
            BlockPos next = p.to(last, cursor, true);
            if (next == null) {
                break;
            }
            last = next;
            p.ends.add(last);
            cursor = cursor.offset(dir);
        }
        p.twigs(r, 2, 1, 1);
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
        EnumFacing lean = horizontal(r);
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
                    if (limb != null) {
                        p.ends.add(limb);
                        p.to(limb, limb.down(length - 1), true);
                    }
                }
            }
        }
        p.twigs(r, 2, 1, 2);
        return p;
    }

    private static int ring(int o) {
        return o <= 0 ? o - 1 : o;
    }

    /**
     * 26.3's poplar ({@code red_poplar}, {@code orange_poplar}, {@code yellow_poplar}): {@code poplar_trunk_placer(7,
     * 4, 0; branches 1-4 four below the top)}, {@code poplar_foliage_placer} (a tall rhombus around the upper trunk).
     */
    static Plan poplar(Random r) {
        Plan p = new Plan();
        int height = 7 + r.nextInt(5);
        int branchY = height - 4;
        BlockPos top = p.up(BlockPos.ORIGIN, height);
        BlockPos at = new BlockPos(0, branchY, 0);
        List<EnumFacing> dirs = new ArrayList<EnumFacing>();
        Collections.addAll(dirs, EnumFacing.HORIZONTALS);
        Collections.shuffle(dirs, r);
        int branches = between(r, 1, 4);
        for (int i = 0; i < branches; i++) {
            BlockPos branch = p.step(at, dirs.get(i));
            if (branch != null) {
                p.ends.add(branch);
            }
        }
        for (int y = branchY + 2; y < height; y += 2) {
            p.ends.add(new BlockPos(0, y, 0));
        }
        p.ends.add(top);
        p.twigs(r, 1, 1, 2);
        return p;
    }
}
