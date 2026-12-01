package com.exiledradio.dtbackport;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

import java.util.Random;

/**
 * Vanilla 1.16's {@code HugeFungusFeature}, step for step and draw for draw, as Nether Update Backport's
 * {@code HugeFungus} ports it: the same random draws in the same order, against the same world checks, so a forest's
 * fungi (and everything its decoration places after them) land where they would with the static fungus. Only the
 * blocks differ: a {@link Sink} decides what the stem, the hat and its shroomlights are.
 */
final class HugeFungusPlacer {

    /** What the fungus is made of. */
    interface Sink {
        /** Before the first block: whether this fungus has a thick (3x3) stem. */
        void begin(boolean thick);

        /** Vanilla's {@code setBlockState(pos, AIR, 4)} on the fungus's spot before its stem. */
        void clearSpot(World world, BlockPos pos);

        /** A stem block of the 1-wide stem (the dynamic fungus's branch), {@code y} up from the fungus's spot. */
        void stem(World world, BlockPos pos, int y, boolean planted);

        /** A stem block of a thick (3x3) stem, which stays static. */
        void thickStem(World world, BlockPos pos, boolean planted);

        void hat(World world, BlockPos pos);

        /** Whether this block is the hat's own (vanilla's {@code placeWithOptionalVines} asks of the block below). */
        boolean isHat(IBlockState state);

        void decoration(World world, BlockPos pos);

        void vineBody(World world, BlockPos pos);

        void vineTip(World world, BlockPos pos, int age25);
    }

    /** What one fungus came out as. */
    static final class Result {
        /** False when vanilla would place nothing here (the soil, or a generated fungus too tall for the world). */
        boolean placed;
        boolean thick;
        int height;
    }

    private HugeFungusPlacer() {
    }

    /**
     * @param pos     the fungus's spot; the soil below it was checked by the caller
     * @param planted grown from a fungus (bone meal): no height limit, never thick, breaks what is in the way
     */
    static Result place(World world, Random rand, BlockPos pos, boolean crimson, boolean planted, Sink sink) {
        Result result = new Result();
        int height = MathHelper.getInt(rand, 4, 13);
        if (rand.nextInt(12) == 0) {
            height *= 2;
        }
        result.height = height;
        if (!planted && pos.getY() + height + 1 >= world.getActualHeight()) {
            return result;
        }
        boolean thick = !planted && rand.nextFloat() < 0.06F;
        result.thick = thick;
        result.placed = true;
        sink.begin(thick);
        sink.clearSpot(world, pos);
        placeStem(world, rand, pos, height, thick, planted, sink);
        placeHat(world, rand, pos, height, thick, planted, crimson, sink);
        return result;
    }

    static boolean replaceable(World world, BlockPos pos, boolean plantsToo) {
        Material m = world.getBlockState(pos).getMaterial();
        return m.isReplaceable() || plantsToo && m == Material.PLANTS;
    }

    private static void placeStem(World world, Random rand, BlockPos base, int height, boolean thick, boolean planted, Sink sink) {
        int r = thick ? 1 : 0;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                boolean corner = thick && Math.abs(dx) == r && Math.abs(dz) == r;
                for (int y = 0; y < height; y++) {
                    BlockPos p = base.add(dx, y, dz);
                    if (!replaceable(world, p, true)) {
                        continue;
                    }
                    if (planted) {
                        if (!world.isAirBlock(p.down())) {
                            world.destroyBlock(p, true);
                        }
                    } else if (corner && !(rand.nextFloat() < 0.1F)) {
                        continue;
                    }
                    if (thick) {
                        sink.thickStem(world, p, planted);
                    } else {
                        sink.stem(world, p, y, planted);
                    }
                }
            }
        }
    }

    private static void placeHat(World world, Random rand, BlockPos base, int height, boolean thick, boolean planted, boolean crimson, Sink sink) {
        int hatHeight = Math.min(rand.nextInt(1 + height / 3) + 5, height);
        int start = height - hatHeight;
        for (int y = start; y <= height; y++) {
            int r = y < height - rand.nextInt(3) ? 2 : 1;
            if (hatHeight > 8 && y < start + 4) {
                r = 3;
            }
            if (thick) {
                r++;
            }
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    boolean edgeX = dx == -r || dx == r;
                    boolean edgeZ = dz == -r || dz == r;
                    boolean inside = !edgeX && !edgeZ && y != height;
                    boolean corner = edgeX && edgeZ;
                    boolean lower = y < start + 3;
                    BlockPos p = base.add(dx, y, dz);
                    if (!replaceable(world, p, false)) {
                        continue;
                    }
                    if (planted && !world.isAirBlock(p.down())) {
                        world.destroyBlock(p, true);
                    }
                    if (lower) {
                        if (!inside) {
                            hatDrop(world, rand, p, crimson, sink);
                        }
                    } else if (inside) {
                        hatBlock(world, rand, p, 0.1F, 0.2F, crimson ? 0.1F : 0.0F, sink);
                    } else if (corner) {
                        hatBlock(world, rand, p, 0.01F, 0.7F, crimson ? 0.083F : 0.0F, sink);
                    } else {
                        hatBlock(world, rand, p, 5.0E-4F, 0.98F, crimson ? 0.07F : 0.0F, sink);
                    }
                }
            }
        }
    }

    private static void hatBlock(World world, Random rand, BlockPos p, float decorChance, float hatChance, float vineChance, Sink sink) {
        if (rand.nextFloat() < decorChance) {
            sink.decoration(world, p);
        } else if (rand.nextFloat() < hatChance) {
            sink.hat(world, p);
            if (rand.nextFloat() < vineChance) {
                weepingVines(world, rand, p, sink);
            }
        }
    }

    private static void hatDrop(World world, Random rand, BlockPos p, boolean crimson, Sink sink) {
        if (sink.isHat(world.getBlockState(p.down()))) {
            sink.hat(world, p);
        } else if (rand.nextFloat() < 0.15) {
            sink.hat(world, p);
            if (crimson && rand.nextInt(11) == 0) {
                weepingVines(world, rand, p, sink);
            }
        }
    }

    /** {@code WeepingVinesFeature.generateVineColumn} under a hat block, as Nether Update Backport's {@code weepingColumn}. */
    private static void weepingVines(World world, Random rand, BlockPos from, Sink sink) {
        BlockPos below = from.down();
        if (!world.isAirBlock(below)) {
            return;
        }
        int length = MathHelper.getInt(rand, 1, 5);
        if (rand.nextInt(7) == 0) {
            length *= 2;
        }
        BlockPos p = below;
        for (int i = 0; i <= length; i++) {
            if (world.isAirBlock(p)) {
                if (i == length || !world.isAirBlock(p.down())) {
                    sink.vineTip(world, p, MathHelper.getInt(rand, 23, 25));
                    break;
                }
                sink.vineBody(world, p);
            }
            p = p.down();
        }
    }
}
