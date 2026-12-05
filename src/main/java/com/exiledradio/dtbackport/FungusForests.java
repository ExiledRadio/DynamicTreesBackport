package com.exiledradio.dtbackport;

import com.ferreusveritas.dynamictrees.api.TreeRegistry;
import com.ferreusveritas.dynamictrees.systems.poissondisc.PoissonDisc;
import com.ferreusveritas.dynamictrees.trees.Species;
import com.ferreusveritas.dynamictrees.util.SafeChunkBounds;
import com.ferreusveritas.dynamictrees.worldgen.BiomeDataBase;
import com.ferreusveritas.dynamictrees.worldgen.TreeGenerator;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.DimensionType;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraftforge.fml.common.IWorldGenerator;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.registry.GameRegistry;

import java.util.List;
import java.util.Random;

/**
 * Crimson and warped forests placed as Dynamic Trees places its own trees: on its circles (its poisson discs, sized by
 * the biome's density in {@code worldgen/default.json}), so fungi stand evenly 4 to 8 apart and none is refused for
 * standing in another's stem. Dynamic Trees' own underground placement grows one tree per circle on a random floor;
 * a nether forest covers every floor, as vanilla's {@code CountMultilayerPlacement} does, so each circle gets a fungus
 * on every nylium floor in its column. Nether Update Backport's own generated spots are then skipped
 * ({@link BackportSpecies}); bone meal is unchanged.
 */
public final class FungusForests implements IWorldGenerator {

    /** After Dynamic Trees' {@code WorldGeneratorTrees} (20). */
    private static final int WEIGHT = 21;

    /** Set while this places a forest's fungus: the one generated fungus a nether forest grows. */
    public static final ThreadLocal<Boolean> FOREST = new ThreadLocal<Boolean>();

    private static boolean active;

    /** For the server check (-Ddtb.staticFungi=true): Nether Update Backport's static fungi in its own spots, to compare. */
    static final boolean STATIC = Boolean.getBoolean("dtb.staticFungi");

    /** For the server check: circles in a forest, floors tried, near a structure, fungi grown, and the circles' radii (2 to 8). */
    public static final int[] STATS = new int[4 + 9];

    private FungusForests() {
    }

    static void init() {
        if (!Loader.isModLoaded(Trees.NU) || Trees.block(Trees.NU, "crimson_nylium") == null) {
            return;
        }
        GameRegistry.registerWorldGenerator(new FungusForests(), WEIGHT);
        active = true;
    }

    /** Whether forests in this world are placed here, so Nether Update Backport's generated spots grow nothing. */
    static boolean places(World world) {
        return active && !STATIC && world.provider.getDimensionType() == DimensionType.NETHER
                && TreeGenerator.getTreeGenerator().getBiomeDataBase(world) != TreeGenerator.DIMENSIONBLACKLISTED;
    }

    static boolean placing() {
        return FOREST.get() != null;
    }

    @Override
    public void generate(Random random, int chunkX, int chunkZ, World world, IChunkGenerator generator, IChunkProvider provider) {
        if (!places(world)) {
            return;
        }
        BiomeDataBase db = TreeGenerator.getTreeGenerator().getBiomeDataBase(world);
        List<PoissonDisc> discs = TreeGenerator.getTreeGenerator().getCircleProvider().getPoissonDiscs(world, chunkX, 0, chunkZ);
        if (discs.isEmpty()) {
            return;
        }
        SafeChunkBounds bounds = new SafeChunkBounds(world, new ChunkPos(chunkX, chunkZ));
        // Kept as it was: a fungus grown here can load (and populate) a chunk, and a caller may have set it.
        Boolean before = FOREST.get();
        FOREST.set(Boolean.TRUE);
        try {
            for (PoissonDisc disc : discs) {
                BlockPos column = new BlockPos(disc.x, 0, disc.z);
                Biome biome = world.getBiome(column);
                String wood = wood(biome);
                if (wood == null || db == null) {
                    continue;
                }
                Species species = TreeRegistry.findSpecies(new ResourceLocation(DynamicTreesBackport.MOD_ID, wood));
                Block nylium = Trees.block(Trees.NU, wood + "_nylium");
                if (species == null || !species.isValid() || nylium == null) {
                    continue;
                }
                STATS[0]++;
                STATS[4 + Math.max(0, Math.min(8, disc.radius))]++;
                // Every floor of the column, top down: nylium under a free spot.
                for (int y = world.getActualHeight() - 2; y >= 2; y--) {
                    BlockPos at = new BlockPos(disc.x, y, disc.z);
                    if (world.getBlockState(at.down()).getBlock() != nylium || !free(world, at)) {
                        continue;
                    }
                    STATS[1]++;
                    if (nearStructure(world, at)) {
                        STATS[2]++;
                        y -= 3;
                        continue;
                    }
                    BlockPos root = at.down();
                    Random r = new Random(world.getSeed() ^ root.toLong() * 0x5DEECE66DL ^ 0x666f7265L);
                    species.generate(world, root, biome, r, disc.radius, bounds);
                    if (com.ferreusveritas.dynamictrees.api.TreeHelper.isBranch(world.getBlockState(at))) {
                        STATS[3]++;
                    }
                    y -= 3; // a fungus needs a few blocks of room; the next floor is lower down
                }
            }
        } finally {
            if (before == null) {
                FOREST.remove();
            } else {
                FOREST.set(before);
            }
        }
    }

    /**
     * A piece of a bastion (Nether Update Backport's, through Backport Core's structures) or a nether fortress within a
     * fungus's reach of this spot: 4 out, 16 up, so no stem or hat grows into a structure.
     */
    static boolean nearStructure(World world, BlockPos at) {
        net.minecraft.world.gen.structure.MapGenStructure bastions = null;
        try {
            bastions = com.exiledradio.backportcore.structure.ScatteredStructure.of(world,
                    com.exiledradio.backportcore.structure.Structures.BASTION_REMNANT);
        } catch (RuntimeException | LinkageError e) {
            // No bastions in this world.
        }
        net.minecraft.world.gen.ChunkProviderServer provider = world.getChunkProvider() instanceof net.minecraft.world.gen.ChunkProviderServer
                ? (net.minecraft.world.gen.ChunkProviderServer) world.getChunkProvider() : null;
        for (int dx = -4; dx <= 4; dx += 4) {
            for (int dz = -4; dz <= 4; dz += 4) {
                for (int dy = 0; dy <= 16; dy += 4) {
                    BlockPos p = at.add(dx, dy, dz);
                    if (bastions != null && bastions.isInsideStructure(p)
                            || provider != null && provider.isInsideStructure(world, "Fortress", p)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean free(World world, BlockPos at) {
        IBlockState s = world.getBlockState(at);
        return s.getBlock().isAir(s, world, at) || s.getBlock().isReplaceable(world, at) && !s.getMaterial().isLiquid();
    }

    /** {@code crimson} or {@code warped} for Nether Update Backport's forests, else null. */
    static String wood(Biome biome) {
        ResourceLocation id = biome.getRegistryName();
        if (id == null || !id.getNamespace().equals(Trees.NU)) {
            return null;
        }
        return id.getPath().equals("crimson_forest") ? "crimson" : id.getPath().equals("warped_forest") ? "warped" : null;
    }
}
