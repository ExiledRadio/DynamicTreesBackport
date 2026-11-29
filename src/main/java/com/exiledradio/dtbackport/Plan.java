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
    /**
     * The vanilla foliage placer's leaves around each attachment ({@link #ends}), relative to the root: the leaves a
     * species with {@link VanillaFoliageKit} has. Empty for the others (Dynamic Trees grows their leaves).
     */
    final Map<BlockPos, Set<BlockPos>> foliage = new LinkedHashMap<BlockPos, Set<BlockPos>>();
    /** The planned leaves that are a species' second leaves (an azalea's flowering ones). */
    final Set<BlockPos> flowering = new LinkedHashSet<BlockPos>();

    /** Adds an attachment's leaves (logs win: no leaf where the plan has a log). */
    void leaves(BlockPos end, Set<BlockPos> leaves) {
        Set<BlockPos> set = this.foliage.get(end);
        if (set == null) {
            set = new LinkedHashSet<BlockPos>();
            this.foliage.put(end, set);
        }
        set.addAll(leaves);
    }

    /**
     * Makes every planned leaf live: a leaf here needs wood within {@link Canopy#HOLD} leaves, as vanilla's. Where
     * a vanilla canopy reaches farther from its branch, a thin twig grows into the canopy toward it (as Dynamic Trees'
     * own wide trees have), hidden among the leaves; a leaf no twig can reach is left out.
     */
    void reach() {
        for (int round = 0; round < 64; round++) {
            Set<BlockPos> all = allLeaves();
            Map<BlockPos, Integer> dist = new java.util.HashMap<BlockPos, Integer>();
            java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<BlockPos>();
            for (BlockPos log : this.children.keySet()) {
                if (log.equals(BlockPos.ORIGIN)) {
                    continue;
                }
                for (EnumFacing f : EnumFacing.VALUES) {
                    BlockPos n = log.offset(f);
                    if (all.contains(n) && !dist.containsKey(n)) {
                        dist.put(n, 1);
                        queue.add(n);
                    }
                }
            }
            while (!queue.isEmpty()) {
                BlockPos p = queue.poll();
                int d = dist.get(p);
                for (EnumFacing f : EnumFacing.VALUES) {
                    BlockPos n = p.offset(f);
                    if (all.contains(n) && !dist.containsKey(n)) {
                        dist.put(n, d + 1);
                        queue.add(n);
                    }
                }
            }
            // The farthest leaf out of reach, and the twig toward it from the nearest log.
            BlockPos worst = null;
            int worstD = 0;
            for (BlockPos p : all) {
                Integer d = dist.get(p);
                int dd = d == null ? 99 : d;
                if (dd > Canopy.HOLD && dd > worstD) {
                    worst = p;
                    worstD = dd;
                }
            }
            if (worst == null) {
                return;
            }
            BlockPos from = null;
            int best = Integer.MAX_VALUE;
            for (BlockPos log : this.children.keySet()) {
                if (log.equals(BlockPos.ORIGIN) || log.getY() < 2) {
                    continue;
                }
                int m = manhattan(log, worst);
                if (m < best) {
                    best = m;
                    from = log;
                }
            }
            // Stop the twig two short of the leaf: it then hangs two leaves from wood. Up first, then across: the twig
            // climbs into the canopy before it spreads, never running bare beneath it.
            BlockPos target = from;
            int steps = Math.max(0, best - 2);
            BlockPos cur = from;
            for (int i = 0; i < steps; i++) {
                int dx = Integer.signum(worst.getX() - cur.getX());
                int dy = Integer.signum(worst.getY() - cur.getY());
                int dz = Integer.signum(worst.getZ() - cur.getZ());
                cur = dy > 0 ? cur.add(0, 1, 0)
                        : dx != 0 && Math.abs(worst.getX() - cur.getX()) >= Math.abs(worst.getZ() - cur.getZ()) ? cur.add(dx, 0, 0)
                        : dz != 0 ? cur.add(0, 0, dz) : cur.add(0, dy, 0);
                target = cur;
            }
            BlockPos reached = target == null || target.equals(from) ? null : to(from, target, true);
            if (reached == null || !reached.equals(target)) {
                // No room for a twig: the leaf goes.
                for (Set<BlockPos> set : this.foliage.values()) {
                    set.remove(worst);
                }
            }
            for (Set<BlockPos> set : this.foliage.values()) {
                set.removeAll(this.children.keySet());
            }
        }
    }

    Set<BlockPos> allLeaves() {
        Set<BlockPos> all = new LinkedHashSet<BlockPos>();
        for (Set<BlockPos> set : this.foliage.values()) {
            all.addAll(set);
        }
        all.removeAll(this.children.keySet());
        return all;
    }

    private static int manhattan(BlockPos a, BlockPos b) {
        return Math.abs(a.getX() - b.getX()) + Math.abs(a.getY() - b.getY()) + Math.abs(a.getZ() - b.getZ());
    }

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

    /**
     * A whole path from a planned log, or nothing: every new log must fit as {@link #step} requires (and touch no
     * other log of the path but the one before it), else none is laid. A limb that cannot finish leaves no stub.
     *
     * @return the path's last log, null if it was not laid
     */
    BlockPos path(BlockPos from, EnumFacing... dirs) {
        if (from == null || !this.children.containsKey(from)) {
            return null;
        }
        Set<BlockPos> mine = new java.util.HashSet<BlockPos>();
        BlockPos at = from;
        for (EnumFacing d : dirs) {
            BlockPos next = at.offset(d);
            if (mine.contains(next) || crowded(next, at)) {
                return null;
            }
            for (EnumFacing f : EnumFacing.VALUES) {
                BlockPos n = next.offset(f);
                if (!n.equals(at) && mine.contains(n)) {
                    return null;
                }
            }
            mine.add(next);
            at = next;
        }
        at = from;
        for (EnumFacing d : dirs) {
            at = step(at, d);
        }
        return at;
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

    /**
     * Dynamic Trees' many small branches: short twigs off the limbs and the upper trunk, inside the vanilla canopy and
     * never touching another log. Dynamic Trees' leaves grow around thin branches, so the twigs carry the canopy while
     * the limbs taper under them.
     *
     * @param chance    the share of logs in the crown that get one
     * @param maxLength their longest length
     */
    void limbTwigs(Random random, float chance, int maxLength) {
        Set<BlockPos> leaves = allLeaves();
        if (leaves.isEmpty()) {
            return;
        }
        int low = Integer.MAX_VALUE;
        for (BlockPos p : leaves) {
            low = Math.min(low, p.getY());
        }
        // A twig may reach a block past the vanilla canopy sideways or up: Dynamic Trees' leaves around it fill that out.
        Set<BlockPos> canopy = new LinkedHashSet<BlockPos>(leaves);
        for (BlockPos p : leaves) {
            for (EnumFacing f : new EnumFacing[] {EnumFacing.NORTH, EnumFacing.EAST, EnumFacing.SOUTH, EnumFacing.WEST, EnumFacing.UP}) {
                canopy.add(p.offset(f));
            }
        }
        // Which way each log was reached: a twig leaves only a straight stretch of limb, never a bend or a fork, so no
        // stub sticks out of a corner.
        Map<BlockPos, EnumFacing> in = new java.util.HashMap<BlockPos, EnumFacing>();
        for (Map.Entry<BlockPos, List<EnumFacing>> e : this.children.entrySet()) {
            for (EnumFacing f : e.getValue()) {
                in.put(e.getKey().offset(f), f);
            }
        }
        List<BlockPos> starts = new ArrayList<BlockPos>();
        // Never off the trunk: it grows thick, and a twig there is a sliver stuck on its side.
        Set<BlockPos> trunk = new java.util.HashSet<BlockPos>(trunk());
        for (BlockPos log : new ArrayList<BlockPos>(this.children.keySet())) {
            List<EnumFacing> out = this.children.get(log);
            EnumFacing came = in.get(log);
            if (trunk.contains(log) || log.getY() < low || came == null || out.size() != 1 || out.get(0) != came || random.nextFloat() >= chance) {
                continue;
            }
            boolean near = false;
            for (BlockPos s : starts) {
                near |= manhattan(s, log) < 3;
            }
            if (near) {
                continue;
            }
            // Sideways to the limb; from a sideways limb, up as well.
            List<EnumFacing> ways = new ArrayList<EnumFacing>(5);
            for (EnumFacing f : EnumFacing.HORIZONTALS) {
                if (f.getAxis() != came.getAxis()) {
                    ways.add(f);
                }
            }
            if (came.getAxis().isHorizontal()) {
                ways.add(EnumFacing.UP);
            }
            EnumFacing dir = ways.get(random.nextInt(ways.size()));
            int length = 2 + random.nextInt(Math.max(1, maxLength - 1));
            // The whole twig is checked before any of it is laid: inside the canopy, touching no other log.
            List<EnumFacing> path = new ArrayList<EnumFacing>(length);
            BlockPos at = log;
            boolean ok = true;
            for (int i = 0; i < length && ok; i++) {
                // A longer twig turns up for its last block, as Dynamic Trees' do.
                EnumFacing d = i == length - 1 && length >= 3 && dir != EnumFacing.UP ? EnumFacing.UP : dir;
                BlockPos next = at.offset(d);
                ok = canopy.contains(next) && !crowded(next, at);
                path.add(d);
                at = next;
            }
            if (!ok) {
                continue;
            }
            at = log;
            for (EnumFacing d : path) {
                at = step(at, d);
            }
            starts.add(log);
        }
    }

    /**
     * Twigs where a limb runs bare: on a straight stretch of limb (never the trunk) more than 3 from any tip and from the
     * crown, a twig of 1 to 3 blocks every 3 or more blocks along it, sideways or up and turning up at its end, so it
     * ends in a leaf cluster as every twig does. A bare limb right under the crown stays as it is.
     */
    void bareLimbTwigs(Random random) {
        Set<BlockPos> trunk = new java.util.HashSet<BlockPos>(trunk());
        Set<BlockPos> crown = allLeaves();
        Map<BlockPos, EnumFacing> in = new java.util.HashMap<BlockPos, EnumFacing>();
        List<BlockPos> tips = new ArrayList<BlockPos>();
        for (Map.Entry<BlockPos, List<EnumFacing>> e : this.children.entrySet()) {
            for (EnumFacing f : e.getValue()) {
                in.put(e.getKey().offset(f), f);
            }
            if (e.getValue().isEmpty()) {
                tips.add(e.getKey());
            }
        }
        List<BlockPos> starts = new ArrayList<BlockPos>();
        for (BlockPos log : new ArrayList<BlockPos>(this.children.keySet())) {
            List<EnumFacing> out = this.children.get(log);
            EnumFacing came = in.get(log);
            if (trunk.contains(log) || came == null || out.size() != 1 || out.get(0) != came || log.getY() < 2) {
                continue;
            }
            if (within(tips, log, 3) || within(crown, log, 3) || within(starts, log, 3)) {
                continue;
            }
            List<EnumFacing> ways = new ArrayList<EnumFacing>(5);
            for (EnumFacing f : EnumFacing.HORIZONTALS) {
                if (f.getAxis() != came.getAxis()) {
                    ways.add(f);
                }
            }
            if (came.getAxis().isHorizontal()) {
                ways.add(EnumFacing.UP);
            }
            EnumFacing dir = ways.get(random.nextInt(ways.size()));
            int length = 1 + random.nextInt(3);
            List<EnumFacing> path = new ArrayList<EnumFacing>(length);
            BlockPos at = log;
            boolean ok = true;
            for (int i = 0; i < length && ok; i++) {
                EnumFacing d = i == length - 1 && length >= 2 && dir != EnumFacing.UP ? EnumFacing.UP : dir;
                BlockPos next = at.offset(d);
                ok = !crowded(next, at) && !trunk.contains(next);
                path.add(d);
                at = next;
            }
            if (!ok) {
                continue;
            }
            at = log;
            for (EnumFacing d : path) {
                at = step(at, d);
                if (at == null) {
                    break;
                }
            }
            starts.add(log);
            tips.add(at == null ? log : at);
        }
    }

    private static boolean within(java.util.Collection<BlockPos> set, BlockPos p, int d) {
        for (BlockPos q : set) {
            if (manhattan(q, p) <= d) {
                return true;
            }
        }
        return false;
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

    /** Each log's distance from the root along the plan (the root is 0): how many pulses a tip takes to reach it. */
    Map<BlockPos, Integer> depths() {
        Map<BlockPos, Integer> out = new java.util.HashMap<BlockPos, Integer>();
        java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<BlockPos>();
        out.put(BlockPos.ORIGIN, 0);
        queue.add(BlockPos.ORIGIN);
        while (!queue.isEmpty()) {
            BlockPos p = queue.poll();
            for (EnumFacing f : this.children.get(p)) {
                BlockPos c = p.offset(f);
                out.put(c, out.get(p) + 1);
                queue.add(c);
            }
        }
        return out;
    }

    /**
     * The plan as far as a tree grown {@code share} of its logs would have it: every log within the depth that holds
     * that share, as a tree grows its tips out together. Its foliage and roots stay the whole plan's.
     */
    Plan grownTo(float share) {
        Map<BlockPos, Integer> depth = depths();
        List<Integer> sorted = new ArrayList<Integer>(depth.values());
        java.util.Collections.sort(sorted);
        int want = Math.max(2, Math.round(sorted.size() * share));
        int limit = sorted.get(Math.min(sorted.size() - 1, want - 1));
        Plan out = new Plan();
        out.rootOffset = this.rootOffset;
        java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<BlockPos>();
        queue.add(BlockPos.ORIGIN);
        while (!queue.isEmpty()) {
            BlockPos p = queue.poll();
            for (EnumFacing f : this.children.get(p)) {
                BlockPos c = p.offset(f);
                if (depth.get(c) <= limit) {
                    out.children.get(p).add(f);
                    out.children.put(c, new ArrayList<EnumFacing>(2));
                    queue.add(c);
                }
            }
        }
        return out;
    }
}
