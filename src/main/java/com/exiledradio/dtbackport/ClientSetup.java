package com.exiledradio.dtbackport;

import com.ferreusveritas.dynamictrees.api.client.ModelHelper;
import com.ferreusveritas.dynamictrees.blocks.BlockDynamicLeaves;
import com.ferreusveritas.dynamictrees.blocks.LeavesPaging;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.color.BlockColors;
import net.minecraft.item.Item;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Branch and seed models (the backports' log textures, the seeds' icons) and leaves tints (the backports' own leaves colors). */
@SideOnly(Side.CLIENT)
@Mod.EventBusSubscriber(modid = DynamicTreesBackport.MOD_ID, value = Side.CLIENT)
public final class ClientSetup {

    private ClientSetup() {
    }

    @SubscribeEvent
    public static void models(ModelRegistryEvent event) {
        for (Trees.Def def : Trees.DEFS) {
            if (def.treeFamily != null) {
                ModelHelper.regModel(def.treeFamily.getDynamicBranch());
                ModelHelper.regModel(def.treeFamily);
                if (def.family.equals("paleoak") && net.minecraftforge.fml.common.Loader.isModLoaded("trickytrialsbackport")) {
                    CreakingHearts.models();
                }
                Item seed = def.treeFamily.getCommonSpecies().getSeed();
                ModelLoader.setCustomModelResourceLocation(seed, 0, new ModelResourceLocation(seed.getRegistryName(), "inventory"));
            }
        }
        for (Fungi.Wood w : Fungi.WOODS) {
            if (w.family != null) {
                ModelHelper.regModel(w.family.getDynamicBranch());
                // The thick stem's block draws as the family's branch: Dynamic Trees maps only the family's own branch block,
                // so this one had no model (the missing texture).
                ModelHelper.setGenericStateMapper(w.mega, new ModelResourceLocation(new net.minecraft.util.ResourceLocation(
                        DynamicTreesBackport.MOD_ID, w.name + "branch"), (String) null));
                ModelHelper.regModel(w.family);
                // One model for every soil life, as Dynamic Trees maps its own rooty blocks (its "normal" variant).
                ModelLoader.setCustomStateMapper(w.rooty, new net.minecraft.client.renderer.block.statemap.StateMap.Builder()
                        .ignore(com.ferreusveritas.dynamictrees.blocks.BlockRooty.LIFE).build());
            }
        }
    }

    /** Rooty nylium is Dynamic Trees' roots over the nylium it copies, as its rooty dirt is over dirt. */
    @SubscribeEvent
    public static void bake(net.minecraftforge.client.event.ModelBakeEvent event) {
        for (Fungi.Wood w : Fungi.WOODS) {
            if (w.rooty == null) {
                continue;
            }
            ModelResourceLocation at = new ModelResourceLocation(w.rooty.getRegistryName(), "normal");
            net.minecraft.client.renderer.block.model.IBakedModel roots = event.getModelRegistry().getObject(at);
            if (roots != null) {
                event.getModelRegistry().putObject(at, new com.ferreusveritas.dynamictrees.models.bakedmodels.BakedModelBlockRooty(roots));
            }
        }
    }

    /** A dynamic leaf takes the tint its backport leaves would have there (mangrove's; untinted leaves stay white). */
    static void colors() {
        BlockColors colors = Minecraft.getMinecraft().getBlockColors();
        for (BlockDynamicLeaves leaves : LeavesPaging.getLeavesMapForModId(DynamicTreesBackport.MOD_ID).values()) {
            colors.registerBlockColorHandler((state, world, pos, tint) -> {
                if (!(state.getBlock() instanceof BlockDynamicLeaves)) {
                    return -1;
                }
                IBlockState primitive = ((BlockDynamicLeaves) state.getBlock()).getProperties(state).getPrimitiveLeaves();
                return primitive.getBlock() == state.getBlock() ? -1 : colors.colorMultiplier(primitive, world, pos, tint);
            }, leaves);
        }
        // The mangrove seed planted under water is our own sapling block, which Dynamic Trees' sapling tint does not
        // cover: tinted as Dynamic Trees tints its sapling (the species' leaves color), it is no longer grey.
        if (WetSapling.block != null) {
            colors.registerBlockColorHandler((state, world, pos, tint) -> {
                if (world == null || pos == null) {
                    return -1;
                }
                com.ferreusveritas.dynamictrees.trees.Species species = WetSapling.block.getSpecies(world, pos, state);
                return species == null ? -1 : species.saplingColorMultiplier(state, world, pos, tint);
            }, WetSapling.block);
        }
    }
}
