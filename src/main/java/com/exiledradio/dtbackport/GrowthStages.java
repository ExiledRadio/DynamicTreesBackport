package com.exiledradio.dtbackport;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.Random;

/**
 * How grown a generated tree is, as Dynamic Trees sizes its own by the circle it stands in (radius 2 to 8): a tree in
 * a large circle is grown; in a smaller one it may be younger, so a forest mixes young trees with old. Drawn from the
 * world seed and the tree's place, never from the worldgen random, so what else generates stays as it was.
 */
public final class GrowthStages {

    /** The last stage drawn on this thread, for the server check. */
    public static final ThreadLocal<Float> LAST = new ThreadLocal<Float>();
    /** For the server check: the leaf and moss tidy after growth pulses off (timing). */
    public static boolean tidyOnGrowth = true;
    /** For the server check: the tidy as it was (the whole area, every pulse), to time against. */
    public static boolean tidyEveryPulse = false;

    /** For the server check: the light requirement every backport tree's leaves take instead of their own (T3). */
    public static Integer lightRequirement;

    /** For the server check: a stage every tree on this thread takes instead (timing). */
    public static final ThreadLocal<Float> FORCE = new ThreadLocal<Float>();

    private GrowthStages() {
    }

    /** @return 1 for a grown tree, else the share of its logs a younger one has (about a fifth to three quarters) */
    static float stage(World world, BlockPos rootPos, int radius, BackportSpecies species) {
        float stage = FORCE.get() != null ? FORCE.get() : draw(world, rootPos, radius, species);
        LAST.set(stage);
        return stage;
    }

    private static float draw(World world, BlockPos rootPos, int radius, BackportSpecies species) {
        // A creaking heart needs its grown trunk: those trees are always grown.
        if (species.getRegistryName() != null && species.getRegistryName().getPath().equals("creakingpaleoak")) {
            return 1.0F;
        }
        Random r = new Random(world.getSeed() ^ rootPos.toLong() * 0x2545F4914F6CDD1DL ^ 0x73746167L);
        // A nether forest is mostly grown fungi, stems near a whole block (the user's play-test): a thick one always,
        // otherwise four in five grown and the rest well on.
        if (species.isFungus()) {
            if (species.mega() || r.nextFloat() < 0.8F) {
                return 1.0F;
            }
            return 0.6F + r.nextFloat() * 0.25F;
        }
        float grownChance = radius >= 7 ? 0.95F : radius >= 5 ? 0.75F : radius >= 4 ? 0.55F : 0.35F;
        if (r.nextFloat() < grownChance) {
            return 1.0F;
        }
        // Half grown or young: mid trees from the middling circles, young ones from the smallest.
        boolean mid = r.nextFloat() < (radius >= 4 ? 0.7F : 0.45F);
        return mid ? 0.5F + r.nextFloat() * 0.25F : 0.2F + r.nextFloat() * 0.25F;
    }
}
