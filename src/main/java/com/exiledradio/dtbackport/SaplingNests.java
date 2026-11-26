package com.exiledradio.dtbackport;

import com.ferreusveritas.dynamictrees.api.IGenFeature;
import com.ferreusveritas.dynamictrees.api.IPostGrowFeature;
import com.ferreusveritas.dynamictrees.api.TreeHelper;
import com.ferreusveritas.dynamictrees.api.TreeRegistry;
import com.ferreusveritas.dynamictrees.trees.Species;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.Loader;

/**
 * 1.15.2's bee nest on an oak or birch grown from a sapling with flowers within two blocks (one in twenty; Buzzy Bees
 * Backport's {@code NestGenerator.decorate}, by name), for Dynamic Trees' oaks and birches: their saplings never fire
 * the sapling event Buzzy Bees listens for, and their trees grow over time. The draw is made once, while the tree is a
 * young trunk; a tree that wins it gets its nest once it is a tree (four logs, leaves).
 */
final class SaplingNests implements IPostGrowFeature {

    private static final float CHANCE = 0.05F;
    private static final int MIN_TRUNK = 4;

    private final Method decorate;
    private final Method flowers;
    private final Set<Long> drawn = Collections.newSetFromMap(new LinkedHashMap<Long, Boolean>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Boolean> eldest) {
            return size() > 4096;
        }
    });
    private final Set<Long> pending = Collections.newSetFromMap(new LinkedHashMap<Long, Boolean>());

    private SaplingNests(Method decorate, Method flowers) {
        this.decorate = decorate;
        this.flowers = flowers;
    }

    static void init() {
        if (!Loader.isModLoaded("buzzybeesbackport")) {
            return;
        }
        try {
            Class<?> nests = Class.forName("com.exiledradio.buzzybeesbackport.nestgen.NestGenerator");
            Method decorate = nests.getMethod("decorate", World.class, Random.class, BlockPos.class);
            Method flowers = nests.getDeclaredMethod("hasFlowersNear", World.class, BlockPos.class);
            flowers.setAccessible(true);
            SaplingNests feature = new SaplingNests(decorate, flowers);
            for (String name : new String[] {"oak", "birch"}) {
                Species species = TreeRegistry.findSpecies(new ResourceLocation("dynamictrees", name));
                if (species != null && species != Species.NULLSPECIES) {
                    species.addGenFeature(feature, IGenFeature.POSTGROW);
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            DynamicTreesBackport.LOGGER.warn("Buzzy Bees Backport's nests were not found; no nests on sapling-grown dynamic trees", e);
        }
    }

    @Override
    public boolean postGrow(World world, BlockPos rootPos, BlockPos treePos, Species species, int soilLife, boolean natural) {
        long key = treePos.toLong() ^ world.provider.getDimension() * 31L;
        int trunk = 0;
        while (trunk < MIN_TRUNK && TreeHelper.isBranch(world.getBlockState(treePos.up(trunk)))) {
            trunk++;
        }
        if (!this.drawn.contains(key) && trunk <= 2) {
            this.drawn.add(key);
            if (world.rand.nextFloat() < CHANCE && flowersNear(world, treePos)) {
                this.pending.add(key);
            }
        }
        if (this.pending.contains(key) && trunk >= MIN_TRUNK) {
            try {
                if ((Boolean) this.decorate.invoke(null, world, world.rand, treePos)) {
                    this.pending.remove(key);
                }
            } catch (ReflectiveOperationException e) {
                this.pending.remove(key);
            }
        }
        return true;
    }

    /** Buzzy Bees' {@code hasFlowersNear}: a flower (its {@code BeeFlowers}) in the 5x3x5 around the sapling. */
    private boolean flowersNear(World world, BlockPos pos) {
        try {
            return (Boolean) this.flowers.invoke(null, world, pos);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }
}
