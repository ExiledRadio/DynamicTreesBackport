package com.exiledradio.dtbackport;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

/**
 * Bee nests on the dynamic cherries and mangroves (Buzzy Bees Backport, by name). The static trees get theirs from
 * their backports (cherry groves through Buzzy Bees' table, 1 in 20 trees; Wild Update's mangrove tree itself, 1 in
 * 100); Dynamic Trees grows these trees instead, so their trunks become nest trees here and Buzzy Bees' Dynamic Trees
 * pass hangs the nests, making the trunk a full log up to each one so it sits against it.
 */
final class BeeNestTrees {

    private static final String BEE_NESTS = "com.exiledradio.buzzybeesbackport.api.BeeNests";
    /** 1.19's {@code mangrove} tree: {@code BeehiveDecorator(0.01)}. */
    private static final float MANGROVE_CHANCE = 0.01F;

    private BeeNestTrees() {
    }

    static void init() {
        if (!Loader.isModLoaded("buzzybeesbackport")) {
            return;
        }
        Set<Block> trunks = new HashSet<Block>();
        for (String family : new String[] {"cherry", "mangrove"}) {
            Block b = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(DynamicTreesBackport.MOD_ID, family + "branch"));
            if (b != null && b.getRegistryName() != null && b.getRegistryName().getNamespace().equals(DynamicTreesBackport.MOD_ID)) {
                trunks.add(b);
            }
        }
        if (trunks.isEmpty()) {
            return;
        }
        try {
            Class<?> nests = Class.forName(BEE_NESTS);
            nests.getMethod("addTree", Predicate.class).invoke(null, (Predicate<IBlockState>) s -> trunks.contains(s.getBlock()));
            Biome swamp = ForgeRegistries.BIOMES.getValue(new ResourceLocation("wildupdatebackport", "mangrove_swamp"));
            if (swamp != null && (Float) nests.getMethod("chance", Biome.class, boolean.class).invoke(null, swamp, false) <= 0.0F) {
                nests.getMethod("setBiomeChance", Biome.class, float.class).invoke(null, swamp, MANGROVE_CHANCE);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            DynamicTreesBackport.LOGGER.warn("Buzzy Bees Backport's nest table was not found; dynamic trees get no bee nests", e);
        }
    }
}
