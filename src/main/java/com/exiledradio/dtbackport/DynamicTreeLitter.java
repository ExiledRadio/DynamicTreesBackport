package com.exiledradio.dtbackport;

import java.lang.reflect.Method;
import java.util.Collection;
import java.util.Collections;
import java.util.Random;
import javax.annotation.Nullable;
import net.minecraft.block.Block;
import net.minecraft.block.BlockLeaves;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraftforge.fml.common.IWorldGenerator;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.registry.GameRegistry;

/**
 * 1.21.5's leaf litter under forest and dark forest trees (Tricky Trials Backport's {@code FallenTrees.leafLitter}, by
 * name) for Dynamic Trees' oaks, birches and dark oaks. Tricky Trials finds the trees as the chunk is decorated, before
 * Dynamic Trees grows its own (its generator, weight 20), so its pass finds none of them: this one runs after, finds
 * each Dynamic Trees trunk on its rooty soil, and asks Tricky Trials' biome rule whether it drops litter.
 */
final class DynamicTreeLitter implements IWorldGenerator {

    /** After Dynamic Trees' {@code WorldGeneratorTrees} (20), with Buzzy Bees' nests (1000). */
    private static final int WEIGHT = 1001;
    private static final String[] TRUNKS = {"oakbranch", "birchbranch", "darkoakbranch"};

    private final Method litter;
    private final Method hasLitterTrees;

    private DynamicTreeLitter(Method litter, Method hasLitterTrees) {
        this.litter = litter;
        this.hasLitterTrees = hasLitterTrees;
    }

    static void init() {
        if (!Loader.isModLoaded("trickytrialsbackport")) {
            return;
        }
        try {
            Method litter = Class.forName("com.exiledradio.trickytrialsbackport.flora.FallenTrees")
                    .getMethod("leafLitter", World.class, Random.class, Collection.class);
            Method biomes = Class.forName("com.exiledradio.trickytrialsbackport.flora.FloraBiomes")
                    .getDeclaredMethod("hasLitterTrees", Biome.class);
            biomes.setAccessible(true);
            GameRegistry.registerWorldGenerator(new DynamicTreeLitter(litter, biomes), WEIGHT);
        } catch (ReflectiveOperationException | RuntimeException e) {
            DynamicTreesBackport.LOGGER.warn("Tricky Trials Backport's leaf litter was not found; no litter under Dynamic Trees' trees", e);
        }
    }

    /** The trunks' blocks, found once: the pass asks this of every block down every column. */
    private static java.util.Set<Block> trunks;

    private static boolean trunk(Block block) {
        if (trunks == null) {
            java.util.Set<Block> set = new java.util.HashSet<Block>();
            for (String t : TRUNKS) {
                Block b = net.minecraftforge.fml.common.registry.ForgeRegistries.BLOCKS.getValue(new ResourceLocation("dynamictrees", t));
                if (b != null && b != net.minecraft.init.Blocks.AIR) {
                    set.add(b);
                }
            }
            trunks = set;
        }
        return trunks.contains(block);
    }

    /** Tricky Trials' biome rule, asked once per biome. */
    private final java.util.Map<Biome, Boolean> litterBiomes = new java.util.IdentityHashMap<Biome, Boolean>();

    private boolean litterBiome(Biome biome) throws ReflectiveOperationException {
        Boolean known = this.litterBiomes.get(biome);
        if (known == null) {
            known = (Boolean) this.hasLitterTrees.invoke(null, biome);
            this.litterBiomes.put(biome, known);
        }
        return known;
    }

    private static boolean rooty(Block block) {
        ResourceLocation id = block.getRegistryName();
        return id != null && id.getNamespace().startsWith("dynamictrees") && id.getPath().startsWith("rooty");
    }

    /** The lowest log of a Dynamic Trees oak, birch or dark oak trunk in this column, standing on its rooty soil. */
    @Nullable
    private static BlockPos base(World world, int x, int z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, world.getHeight(x, z), z);
        int bottom = Math.max(1, p.getY() - 48);
        while (p.getY() > bottom) {
            p.setY(p.getY() - 1);
            IBlockState s = world.getBlockState(p);
            if (trunk(s.getBlock())) {
                break;
            }
            if (!(s.getBlock() instanceof BlockLeaves) && !world.isAirBlock(p) && !s.getBlock().isReplaceable(world, p)) {
                return null;
            }
        }
        if (!trunk(world.getBlockState(p).getBlock())) {
            return null;
        }
        while (p.getY() > bottom && trunk(world.getBlockState(p.down()).getBlock())) {
            p.setY(p.getY() - 1);
        }
        return rooty(world.getBlockState(p.down()).getBlock()) ? p.toImmutable() : null;
    }

    @Override
    public void generate(Random random, int chunkX, int chunkZ, World world, IChunkGenerator generator, IChunkProvider provider) {
        if (world.isRemote || world.provider.getDimension() != 0) {
            return;
        }
        Random rand = new Random(world.getSeed() ^ (chunkX * 341873128712L + chunkZ * 132897987541L) ^ 0x6c6974L);
        int x0 = chunkX * 16 + 8;
        int z0 = chunkZ * 16 + 8;
        BlockPos.MutableBlockPos column = new BlockPos.MutableBlockPos();
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                try {
                    // The biome first: a column whose biome drops no litter is not walked down at all.
                    if (!litterBiome(world.getBiome(column.setPos(x0 + dx, 64, z0 + dz)))) {
                        continue;
                    }
                    BlockPos base = base(world, x0 + dx, z0 + dz);
                    if (base != null && litterBiome(world.getBiome(base))) {
                        this.litter.invoke(null, world, rand, Collections.singletonList(base));
                    }
                } catch (ReflectiveOperationException e) {
                    DynamicTreesBackport.LOGGER.debug("Leaf litter failed near {}", column, e);
                    return;
                }
            }
        }
    }
}
