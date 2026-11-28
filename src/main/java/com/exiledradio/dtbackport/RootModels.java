package com.exiledradio.dtbackport;

import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.block.model.ItemOverrideList;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.ModelBakeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Dynamic Trees' surface roots are thin pieces lying on the ground and climbing its steps. With smooth lighting, 1.12.2
 * shades them as if they were full blocks: a root rising beside the trunk takes the trunk's corner shadow, which shows
 * as dark pixels on pale oak's light bark. The pale oak's and the mangrove's surface roots are drawn without that ambient
 * occlusion, as other thin decorations are; their light is still their own block's.
 */
@SideOnly(Side.CLIENT)
@Mod.EventBusSubscriber(modid = DynamicTreesBackport.MOD_ID, value = Side.CLIENT)
public final class RootModels {

    private RootModels() {
    }

    @SubscribeEvent
    public static void bake(ModelBakeEvent event) {
        // Only these keys (VintageFix bakes lazily; never walk the registry's keys).
        for (String root : new String[] {"paleoakroot", "mangrovesurfaceroot"}) {
            ModelResourceLocation key = new ModelResourceLocation(new ResourceLocation(DynamicTreesBackport.MOD_ID, root), "normal");
            IBakedModel model = event.getModelRegistry().getObject(key);
            if (model != null && !(model instanceof NoOcclusion)) {
                event.getModelRegistry().putObject(key, new NoOcclusion(model));
            }
        }
    }

    /** The same model, without ambient occlusion. */
    static final class NoOcclusion implements IBakedModel {

        private final IBakedModel inner;

        NoOcclusion(IBakedModel inner) {
            this.inner = inner;
        }

        /**
         * Every face as a general face. Dynamic Trees files a root's faces under a side, and 1.12.2 lights a side's
         * faces from the neighbor on that side: a solid block there (light 0) blackened a root standing inside its own
         * block. A general face takes its own block's light unless it lies on the block's edge, as vanilla's own
         * thin parts do; it is no longer culled by that neighbor, a few hidden faces more.
         */
        @Override
        public List<BakedQuad> getQuads(@Nullable IBlockState state, @Nullable EnumFacing side, long rand) {
            if (side != null) {
                return java.util.Collections.emptyList();
            }
            List<BakedQuad> all = new java.util.ArrayList<>(this.inner.getQuads(state, null, rand));
            for (EnumFacing f : EnumFacing.VALUES) {
                all.addAll(this.inner.getQuads(state, f, rand));
            }
            return all;
        }

        @Override
        public boolean isAmbientOcclusion() {
            return false;
        }

        @Override
        public boolean isAmbientOcclusion(IBlockState state) {
            return false;
        }

        @Override
        public boolean isGui3d() {
            return this.inner.isGui3d();
        }

        @Override
        public boolean isBuiltInRenderer() {
            return this.inner.isBuiltInRenderer();
        }

        @Override
        public TextureAtlasSprite getParticleTexture() {
            return this.inner.getParticleTexture();
        }

        @Override
        @SuppressWarnings("deprecation")
        public ItemCameraTransforms getItemCameraTransforms() {
            return this.inner.getItemCameraTransforms();
        }

        @Override
        public ItemOverrideList getOverrides() {
            return this.inner.getOverrides();
        }
    }
}
