package com.exiledradio.dtbackport;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.block.model.ItemOverrideList;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.ModelBakeEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * A creaking heart in a pale oak's trunk is Dynamic Trees' thick branch, which draws the flat ledge left around a
 * thinner branch above or below it with the bark texture: the heart's orange veins, lying flat. A pale oak shows
 * its grey bark there, so those up and down faces get Tricky Trials Backport's {@code pale_oak_log}; the sides keep the
 * heart's texture.
 */
@SideOnly(Side.CLIENT)
@Mod.EventBusSubscriber(modid = DynamicTreesBackport.MOD_ID, value = Side.CLIENT)
public final class HeartTopModels {

    private static final String TOP = "trickytrialsbackport:block/pale_oak_log";

    private HeartTopModels() {
    }

    @SubscribeEvent
    public static void bake(ModelBakeEvent event) {
        if (!Loader.isModLoaded("trickytrialsbackport")) {
            return;
        }
        TextureAtlasSprite top = Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(TOP);
        if (top == null || top == Minecraft.getMinecraft().getTextureMapBlocks().getMissingSprite()) {
            return;
        }
        // Only these two keys (VintageFix bakes lazily; never walk the registry's keys).
        for (String name : new String[] {"creakingheartbranch", "creakingheartawakebranch"}) {
            ModelResourceLocation key = new ModelResourceLocation(new ResourceLocation(DynamicTreesBackport.MOD_ID, name), "normal");
            IBakedModel model = event.getModelRegistry().getObject(key);
            if (model != null && !(model instanceof Wrapped)) {
                event.getModelRegistry().putObject(key, new Wrapped(model, top));
            }
        }
    }

    /** True for the heart's bark sprite (dormant or awake), the one the thick branch draws its ledges with. */
    static boolean heartBark(TextureAtlasSprite sprite) {
        String n = sprite.getIconName();
        return n.startsWith("trickytrialsbackport:") && n.contains("creaking_heart");
    }

    /** The same quad with {@code to} in place of its sprite, at the same place in the texture. */
    static BakedQuad retexture(BakedQuad quad, TextureAtlasSprite to) {
        TextureAtlasSprite from = quad.getSprite();
        VertexFormat format = quad.getFormat();
        int[] data = quad.getVertexData().clone();
        // Four vertices, however wide the data is (OptiFine's shaders hand out wider vertices than the format says).
        int stride = data.length / 4;
        if (stride < format.getIntegerSize() || data.length % 4 != 0) {
            return quad;
        }
        int uv = format.getUvOffsetById(0) / 4;
        for (int v = 0; v < 4; v++) {
            int i = v * stride + uv;
            float u = Float.intBitsToFloat(data[i]);
            float w = Float.intBitsToFloat(data[i + 1]);
            data[i] = Float.floatToRawIntBits(to.getInterpolatedU(from.getUnInterpolatedU(u)));
            data[i + 1] = Float.floatToRawIntBits(to.getInterpolatedV(from.getUnInterpolatedV(w)));
        }
        return new BakedQuad(data, quad.getTintIndex(), quad.getFace(), to, quad.shouldApplyDiffuseLighting(), format);
    }

    static final class Wrapped implements IBakedModel, com.ferreusveritas.dynamictrees.models.ICustomDamageModel {

        /** Dynamic Trees draws a branch's breaking cracks from these; the thick branch has its own. */
        @Override
        public List<BakedQuad> getCustomDamageQuads(IBlockState state, EnumFacing side, long rand) {
            return this.inner instanceof com.ferreusveritas.dynamictrees.models.ICustomDamageModel
                    ? ((com.ferreusveritas.dynamictrees.models.ICustomDamageModel) this.inner).getCustomDamageQuads(state, side, rand)
                    : this.inner.getQuads(state, side, rand);
        }

        private final IBakedModel inner;
        private final TextureAtlasSprite top;
        private final Map<BakedQuad, BakedQuad> swapped = new ConcurrentHashMap<>();

        Wrapped(IBakedModel inner, TextureAtlasSprite top) {
            this.inner = inner;
            this.top = top;
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable IBlockState state, @Nullable EnumFacing side, long rand) {
            List<BakedQuad> quads = this.inner.getQuads(state, side, rand);
            if (this.failed) {
                return quads;
            }
            try {
                return withPaleTops(quads);
            } catch (RuntimeException e) {
                // Never let the ledge texture swap take a chunk or a felled tree down: draw the plain heart instead.
                this.failed = true;
                DynamicTreesBackport.LOGGER.error("The creaking heart's pale oak ledges could not be drawn; drawing the plain heart.", e);
                return quads;
            }
        }

        private volatile boolean failed;

        private List<BakedQuad> withPaleTops(List<BakedQuad> quads) {
            List<BakedQuad> out = null;
            for (int i = 0; i < quads.size(); i++) {
                BakedQuad q = quads.get(i);
                if ((q.getFace() == EnumFacing.UP || q.getFace() == EnumFacing.DOWN) && heartBark(q.getSprite())) {
                    if (out == null) {
                        out = new ArrayList<>(quads);
                    }
                    out.set(i, this.swapped.computeIfAbsent(q, k -> retexture(k, this.top)));
                }
            }
            return out == null ? quads : out;
        }

        @Override
        public boolean isAmbientOcclusion() {
            return this.inner.isAmbientOcclusion();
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

        @SuppressWarnings("deprecation")
        @Override
        public ItemCameraTransforms getItemCameraTransforms() {
            return this.inner.getItemCameraTransforms();
        }

        @Override
        public ItemOverrideList getOverrides() {
            return this.inner.getOverrides();
        }
    }
}
