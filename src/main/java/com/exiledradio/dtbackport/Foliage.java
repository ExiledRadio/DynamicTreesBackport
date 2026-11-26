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
