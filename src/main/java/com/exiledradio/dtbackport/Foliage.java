package com.exiledradio.dtbackport;

import java.util.LinkedHashSet;
import java.util.Random;
import java.util.Set;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

/**
 * The vanilla foliage placers as leaf positions (relative to the tree's root), each the same draws in the same order
 * as its backport's static tree, so a generated tree's leaves are the static tree's. Every placer here takes the leaves
 * of the whole tree so far ({@code tree}), as vanilla's placers see the leaves already placed.
 */
final class Foliage {

    private Foliage() {
    }

    // --- random_spread_foliage_placer (radius 3, height 2): mangrove (70 tries), azalea (50) -------------------------

    /**
     * Tries around {@code at} within two blocks across and one up or down (each offset the difference of two draws);
     * an azalea's tries each pick flowering one time in four ({@code flowering}, null for none).
     */
    static Set<BlockPos> randomSpread(Random rand, BlockPos at, int attempts, Set<BlockPos> tree, Set<BlockPos> flowering, Plan plan) {
        Set<BlockPos> out = new LinkedHashSet<BlockPos>();
        for (int i = 0; i < attempts; i++) {
            BlockPos p = at.add(rand.nextInt(3) - rand.nextInt(3), rand.nextInt(2) - rand.nextInt(2), rand.nextInt(3) - rand.nextInt(3));
            // tryPlaceLeaf: never into a log; a leaf already there is placed again (an azalea's kind drawn again).
            if (plan.has(p)) {
                continue;
            }
            out.add(p);
            tree.add(p);
            if (flowering != null) {
                // WeightedStateProvider(azalea 3, flowering 1): the last of the four.
                if (rand.nextInt(4) == 3) {
                    flowering.add(p);
                } else {
                    flowering.remove(p);
                }
            }
        }
        return out;
    }

    // --- dark_oak_foliage_placer at radius 0 (pale oak), Tricky Trials Backport's PaleGardenFeatures ------------------

    /** Around the trunk's top (2x2 in vanilla: {@code doubleTrunk}), or a limb's end. */
    static Set<BlockPos> darkOak(Random rand, BlockPos pos, boolean doubleTrunk, Set<BlockPos> tree) {
        Set<BlockPos> out = new LinkedHashSet<BlockPos>();
        if (doubleTrunk) {
            darkOakRow(pos, 2, -1, true, out);
            darkOakRow(pos, 3, 0, true, out);
            darkOakRow(pos, 2, 1, true, out);
            if (rand.nextBoolean()) {
                darkOakRow(pos, 0, 2, true, out);
            }
        } else {
            darkOakRow(pos, 2, -1, false, out);
            darkOakRow(pos, 1, 0, false, out);
        }
        tree.addAll(out);
        return out;
    }

    private static void darkOakRow(BlockPos center, int range, int dy, boolean doubleTrunk, Set<BlockPos> out) {
        int extra = doubleTrunk ? 1 : 0;
        for (int dx = -range; dx <= range + extra; dx++) {
            for (int dz = -range; dz <= range + extra; dz++) {
                if (!darkOakSkip(dx, dy, dz, range, doubleTrunk)) {
                    out.add(center.add(dx, dy, dz));
                }
            }
        }
    }

    private static boolean darkOakSkip(int dx, int dy, int dz, int range, boolean doubleTrunk) {
        if (dy == 0 && doubleTrunk && (dx == -range || dx >= range) && (dz == -range || dz >= range)) {
            return true;
        }
        int ax = doubleTrunk ? Math.min(Math.abs(dx), Math.abs(dx - 1)) : Math.abs(dx);
        int az = doubleTrunk ? Math.min(Math.abs(dz), Math.abs(dz - 1)) : Math.abs(dz);
        if (dy == -1 && !doubleTrunk) {
            return ax == range && az == range;
        }
        return dy == 1 && ax + az > range * 2 - 2;
    }

    // --- poplar_foliage_placer (offset 0, single trunk), Game Drops Backport's PoplarFeatures --------------------------

    private static final float POPLAR_SIDE_HOLE = 0.15F;

    /** A round crown around a branch end, as Dynamic Trees' oak leaves grow: wide sideways, flatter up and down. */
    static Set<BlockPos> blob(BlockPos center, double across, double high) {
        Set<BlockPos> out = new java.util.LinkedHashSet<BlockPos>();
        int r = (int) Math.ceil(across);
        int h = (int) Math.ceil(high);
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                for (int dy = -h + 1; dy <= h; dy++) {
                    double d = (dx * dx + dz * dz) / (across * across) + (dy * dy) / (high * high);
                    if (d <= 1.0D) {
                        out.add(center.add(dx, dy, dz));
                    }
                }
            }
        }
        return out;
    }

    /** The rhombus layers around the attachment; the rows' draws in vanilla's order. Logs it sets inside are returned in {@code logs}. */
    static Set<BlockPos> poplar(Random rand, BlockPos at, int foliageHeight, int leafRadius, Set<BlockPos> tree, Set<BlockPos> logs) {
        Set<BlockPos> out = new LinkedHashSet<BlockPos>();
        int r = leafRadius - 1;
        boolean flip = rand.nextBoolean();
        int h = foliageHeight;
        poplarRow(rand, at, r - 2, h - 1, h, flip, out);
        poplarRow(rand, at, r - 1, h - 2, h, flip, out);
        poplarRow(rand, at, r - 1, h - 3, h, flip, out);
        for (int y = h - 4; y >= 1; y--) {
            poplarRow(rand, at, r, y, h, flip, out);
        }
        // replaceLeavesWithLog: the long rows' leaves on the axes far from the trunk become logs (sideways branches).
        int y = h - 4;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                int az = Math.abs(dz);
                int ax = Math.abs(dx);
                if (poplarRhombus(r, ax, az, poplarCut(dx, dz, r, poplarPartial(h, y), flip), 2)
                        && (az == 0 && r - ax >= 4 || ax == 0 && r - az >= 4)) {
                    BlockPos p = at.add(dx, y, dz);
                    if (out.remove(p)) {
                        logs.add(p);
                    }
                }
            }
        }
        poplarRow(rand, at, r - 1, 0, h, flip, out);
        poplarRow(rand, at, Math.max(1, Math.min(2, r - 2)), -1, h, flip, out);
        tree.addAll(out);
        return out;
    }

    private static void poplarRow(Random rand, BlockPos origin, int r, int y, int h, boolean flip, Set<BlockPos> out) {
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                boolean partial = poplarPartial(h, y);
                int cut = poplarCut(dx, dz, r, partial, flip);
                int ax = Math.abs(dx);
                int az = Math.abs(dz);
                if (partial && (ax == r || az == r)) {
                    continue;
                }
                int hole = rand.nextFloat() <= POPLAR_SIDE_HOLE ? 1 : 0;
                if (poplarRhombus(r, ax, az, cut, hole)) {
                    out.add(origin.add(dx, y, dz));
                }
            }
        }
    }

    private static int poplarCut(int dx, int dz, int r, boolean partial, boolean flip) {
        boolean small = flip ? (dx > 0 && dz > 0 || dz < 0 && dx < 0) : (dx > 0 && dz < 0 || dz > 0 && dx < 0);
        return small ? r - 1 : (partial ? r + 1 : r);
    }

    private static boolean poplarRhombus(int r, int ax, int az, int cut, int extra) {
        return ax + az <= r * 2 - (cut + extra);
    }

    private static boolean poplarPartial(int h, int y) {
        return h - 1 == y || h - 2 == y;
    }

    // --- cherry_foliage_placer (radius 4, height 5, offset 0), Trails & Tales Backport's CherryTree -------------------

    private static final int CHERRY_RADIUS = 4;
    private static final int CHERRY_HEIGHT = 5;
    private static final float WIDE_BOTTOM_HOLE = 0.25F;
    private static final float CORNER_HOLE = 0.25F;
    private static final float HANGING = 0.16666667F;
    private static final float HANGING_EXTENSION = 0.33333334F;

    /** Rows around {@code center} (one above a branch end) from 3 above down to 1 below, and hanging leaves. */
    static Set<BlockPos> cherry(Random rand, BlockPos center, Set<BlockPos> tree) {
        Set<BlockPos> out = new LinkedHashSet<BlockPos>();
        int r = CHERRY_RADIUS - 1;
        cherryRow(rand, center, r - 2, CHERRY_HEIGHT - 3, out, tree);
        cherryRow(rand, center, r - 1, CHERRY_HEIGHT - 4, out, tree);
        for (int y = CHERRY_HEIGHT - 5; y >= 0; y--) {
            cherryRow(rand, center, r, y, out, tree);
        }
        cherryHanging(rand, center, r, -1, out, tree);
        cherryHanging(rand, center, r - 1, -2, out, tree);
        return out;
    }

    private static void cherryRow(Random rand, BlockPos center, int range, int y, Set<BlockPos> out, Set<BlockPos> tree) {
        for (int dx = -range; dx <= range; dx++) {
            for (int dz = -range; dz <= range; dz++) {
                if (!cherrySkip(rand, Math.abs(dx), y, Math.abs(dz), range)) {
                    BlockPos p = center.add(dx, y, dz);
                    out.add(p);
                    tree.add(p);
                }
            }
        }
    }

    private static boolean cherrySkip(Random rand, int x, int y, int z, int range) {
        if (y == -1 && (x == range || z == range) && rand.nextFloat() < WIDE_BOTTOM_HOLE) {
            return true;
        }
        boolean corner = x == range && z == range;
        if (range > 2) {
            return corner || (x + z > range * 2 - 2 && rand.nextFloat() < CORNER_HOLE);
        }
        return corner && rand.nextFloat() < CORNER_HOLE;
    }

    private static void cherryHanging(Random rand, BlockPos center, int range, int y, Set<BlockPos> out, Set<BlockPos> tree) {
        cherryRow(rand, center, range, y, out, tree);
        BlockPos origin = center.down();
        for (EnumFacing dir : EnumFacing.Plane.HORIZONTAL) {
            EnumFacing side = dir.rotateY();
            BlockPos at = center.up(y - 1).offset(side, range).offset(dir, -range);
            for (int k = -range; k < range; k++) {
                if (tree.contains(at.up()) && extension(rand, HANGING, origin, at, out, tree)) {
                    extension(rand, HANGING_EXTENSION, origin, at.down(), out, tree);
                }
                at = at.offset(dir);
            }
        }
    }

    private static boolean extension(Random rand, float chance, BlockPos origin, BlockPos at, Set<BlockPos> out, Set<BlockPos> tree) {
        int manhattan = Math.abs(at.getX() - origin.getX()) + Math.abs(at.getY() - origin.getY()) + Math.abs(at.getZ() - origin.getZ());
        if (manhattan >= 7 || rand.nextFloat() > chance) {
            return false;
        }
        out.add(at);
        tree.add(at);
        return true;
    }
}
