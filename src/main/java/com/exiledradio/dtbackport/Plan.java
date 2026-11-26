package com.exiledradio.dtbackport;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * A tree's woody skeleton, laid out by the vanilla trunk placer it copies: every log one step from the one before it,
 * relative to the tree's root (the soil block Dynamic Trees makes rooty, at the origin; the trunk starts one above).
 * Worldgen turns it into a JoCode; a growing tree's signals follow it ({@link BackportSpecies}).
 */
final class Plan {

    private static final byte FORK = 6;
    private static final byte RETURN = 7;

    private final Map<BlockPos, List<EnumFacing>> children = new LinkedHashMap<BlockPos, List<EnumFacing>>();
    /** The foliage attachments: where the vanilla placer starts a leaf cluster. Twigs grow from them. */
    final Set<BlockPos> ends = new LinkedHashSet<BlockPos>();
    /** Mangroves: the height above the root where the trunk proper starts and the prop roots leave it. */
    int rootOffset;

    Plan() {
        this.children.put(BlockPos.ORIGIN, new ArrayList<EnumFacing>(1));
    }

    static BlockPos base() {
        return new BlockPos(0, 1, 0);
    }

    /** Every planned log, relative to the root (the root itself excluded). */
    java.util.Collection<BlockPos> logs() {
        java.util.List<BlockPos> out = new ArrayList<BlockPos>(this.children.keySet());
        out.remove(BlockPos.ORIGIN);
        return out;
    }

    /** The trunk: from the base, one log after another while there is a single way on, to the first fork or tip. */
    java.util.List<BlockPos> trunk() {
        java.util.List<BlockPos> out = new ArrayList<BlockPos>();
        BlockPos at = base();
        while (at != null && this.children.containsKey(at)) {
            out.add(at);
            List<EnumFacing> next = this.children.get(at);
            at = next.size() == 1 ? at.offset(next.get(0)) : null;
        }
        return out;
    }

    boolean has(BlockPos pos) {
        return this.children.containsKey(pos);
    }

    /** The planned directions out of a log, empty at a tip, null off the plan. */
    List<EnumFacing> next(BlockPos pos) {
        return this.children.get(pos);
    }

    /**
     * One step from a planned log; an already planned log is reused, never joined twice. Null (and the path ends) where
     * the new log would touch a planned log other than this one: Dynamic Trees joins touching branches, so the network
     * would loop (its worldgen discards such a tree, its growth never grows there).
     */
    BlockPos step(BlockPos from, EnumFacing dir) {
        if (from == null) {
            return null;
        }
        BlockPos to = from.offset(dir);
        if (!this.children.containsKey(to)) {
            if (crowded(to, from)) {
                return null;
            }
            List<EnumFacing> out = this.children.get(from);
            if (out == null) {
                throw new IllegalStateException("step from an unplanned log " + from);
            }
            out.add(dir);
            this.children.put(to, new ArrayList<EnumFacing>(2));
        }
        return to;
    }

    /** Straight up from a planned log. */
    BlockPos up(BlockPos from, int blocks) {
        BlockPos at = from;
        for (int i = 0; i < blocks && at != null; i++) {
            at = step(at, EnumFacing.UP);
        }
        return at;
    }

    /**
     * Axis by axis to a target, vertical first or last. Vanilla places diagonal neighbors; Dynamic Trees grows only
     * face to face and never beside another of its branches, so the order picks the side that stays clear.
     */
    BlockPos to(BlockPos from, BlockPos target, boolean verticalFirst) {
        BlockPos at = from;
        if (verticalFirst) {
            at = vertical(at, target);
        }
        while (at != null && at.getX() != target.getX()) {
            at = step(at, at.getX() < target.getX() ? EnumFacing.EAST : EnumFacing.WEST);
        }
        while (at != null && at.getZ() != target.getZ()) {
            at = step(at, at.getZ() < target.getZ() ? EnumFacing.SOUTH : EnumFacing.NORTH);
        }
        return vertical(at, target);
    }

    private BlockPos vertical(BlockPos at, BlockPos target) {
        while (at != null && at.getY() != target.getY()) {
            at = step(at, at.getY() < target.getY() ? EnumFacing.UP : EnumFacing.DOWN);
        }
        return at;
    }

    /**
     * Twigs from every foliage attachment: short horizontal arms, so Dynamic Trees' leaves (which grow around thin
     * branches) spread about as far as the vanilla foliage placer's radius.
     *
     * @param count how many of the four directions get one (at random)
     * @param max   their longest length
     */
    void twigs(Random random, int count, int min, int max) {
        for (BlockPos end : new ArrayList<BlockPos>(this.ends)) {
            List<EnumFacing> dirs = new ArrayList<EnumFacing>(4);
            for (EnumFacing f : EnumFacing.HORIZONTALS) {
                dirs.add(f);
            }
            java.util.Collections.shuffle(dirs, random);
            for (int i = 0; i < count && i < dirs.size(); i++) {
                BlockPos at = end;
                int length = min + random.nextInt(max - min + 1);
                for (int j = 0; j < length && at != null; j++) {
                    at = step(at, dirs.get(i));
                }
            }
        }
    }

    /** Whether a log here would touch a planned log other than the one it grows from. */
    private boolean crowded(BlockPos pos, BlockPos from) {
        if (this.children.containsKey(pos)) {
            return true;
        }
        for (EnumFacing f : EnumFacing.VALUES) {
            BlockPos n = pos.offset(f);
            if (!n.equals(from) && this.children.containsKey(n)) {
                return true;
            }
        }
        return false;
    }

    /** The plan as JoCode instructions (directions 0-5, fork 6, return 7), from the root up. */
    byte[] instructions() {
        List<Byte> out = new ArrayList<Byte>();
        encode(BlockPos.ORIGIN, out);
        byte[] bytes = new byte[out.size()];
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = out.get(i);
        }
        return bytes;
    }

    private void encode(BlockPos node, List<Byte> out) {
        List<EnumFacing> kids = this.children.get(node);
        for (int i = 0; i < kids.size(); i++) {
            EnumFacing dir = kids.get(i);
            boolean last = i == kids.size() - 1;
            if (!last) {
                out.add(FORK);
            }
            out.add((byte) dir.getIndex());
            encode(node.offset(dir), out);
            if (!last) {
                out.add(RETURN);
            }
        }
    }

    Set<BlockPos> absolute(BlockPos root) {
        Set<BlockPos> out = new LinkedHashSet<BlockPos>();
        for (BlockPos p : this.children.keySet()) {
            if (!p.equals(BlockPos.ORIGIN)) {
                out.add(root.add(p));
            }
        }
        return out;
    }

    int size() {
        return this.children.size() - 1;
    }
}
