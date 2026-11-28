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
        ModelResourceLocation pale = new ModelResourceLocation(new ResourceLocation(DynamicTreesBackport.MOD_ID, "paleoakroot"), "normal");
        IBakedModel model = event.getModelRegistry().getObject(pale);
        if (model != null && !(model instanceof NoOcclusion)) {
            event.getModelRegistry().putObject(pale, new NoOcclusion(model));
        }
        // The mangrove's trunk: the stub it reaches out to a growing prop root with is closed at the block's face.
        ModelResourceLocation trunk = new ModelResourceLocation(new ResourceLocation(DynamicTreesBackport.MOD_ID, "mangrovebranch"), "normal");
        IBakedModel branch = event.getModelRegistry().getObject(trunk);
        if (branch != null && !(branch instanceof CappedTrunk)) {
            TextureAtlasSprite bark = event.getModelManager().getTextureMap().getAtlasSprite("wildupdatebackport:block/mangrove_log");
            if (bark == event.getModelManager().getTextureMap().getMissingSprite()) {
                bark = branch.getParticleTexture();
            }
            event.getModelRegistry().putObject(trunk, new CappedTrunk(branch, bark));
        }
        // The mangrove's are drawn as its prop roots are, from their textures.
        ModelResourceLocation mangrove = new ModelResourceLocation(new ResourceLocation(DynamicTreesBackport.MOD_ID, "mangrovesurfaceroot"), "normal");
        model = event.getModelRegistry().getObject(mangrove);
        if (model != null && !(model instanceof MangroveSurfaceModel)) {
            net.minecraft.client.renderer.texture.TextureMap atlas = event.getModelManager().getTextureMap();
            event.getModelRegistry().putObject(mangrove, new MangroveSurfaceModel(model,
                    atlas.getAtlasSprite(DynamicTreesBackport.MOD_ID + ":blocks/mangrove_root_strands"),
                    atlas.getAtlasSprite(DynamicTreesBackport.MOD_ID + ":blocks/mangrove_root_strands_end"),
                    atlas.getAtlasSprite(DynamicTreesBackport.MOD_ID + ":blocks/mangrove_root_core")));
        }
    }

    /**
     * The mangrove's surface roots in the prop roots' look: Dynamic Trees' shape (a root {@code 2 * radius} pixels wide
     * and high, lying on the ground, a piece to each root beside it and a riser where the next one is a step up), built
     * as the prop roots' models are: an outer box of see-through strands ({@code mangrove_root_strands}, the grain along
     * the root, {@code mangrove_root_strands_end} on the ends) over a box of {@code mangrove_root_core} 1 pixel smaller.
     * Beside a growing prop root the root reaches on into that root's block to its foot, so the two are joined.
     */
    static final class MangroveSurfaceModel implements IBakedModel {

        private static final net.minecraft.client.renderer.block.model.FaceBakery BAKERY = new net.minecraft.client.renderer.block.model.FaceBakery();

        private final IBakedModel inner;
        private final TextureAtlasSprite side;
        private final TextureAtlasSprite end;
        private final TextureAtlasSprite core;
        private final java.util.Map<Long, List<BakedQuad>> cache = new java.util.concurrent.ConcurrentHashMap<>();

        MangroveSurfaceModel(IBakedModel inner, TextureAtlasSprite side, TextureAtlasSprite end, TextureAtlasSprite core) {
            this.inner = inner;
            this.side = side;
            this.end = end;
            this.core = core;
        }

        @Override
        @SuppressWarnings("unchecked")
        public List<BakedQuad> getQuads(@Nullable IBlockState state, @Nullable EnumFacing face, long rand) {
            if (face != null || state == null || !(state.getBlock() instanceof MangroveSurfaceRoot)) {
                return java.util.Collections.emptyList();
            }
            int radius = ((MangroveSurfaceRoot) state.getBlock()).getRadius(state);
            int[] conn = new int[4];
            int[] level = new int[4];
            int[] prop = new int[4];
            if (state instanceof net.minecraftforge.common.property.IExtendedBlockState) {
                net.minecraftforge.common.property.IExtendedBlockState ext = (net.minecraftforge.common.property.IExtendedBlockState) state;
                for (int h = 0; h < 4; h++) {
                    Integer c = (Integer) ext.getValue(com.ferreusveritas.dynamictrees.blocks.BlockSurfaceRoot.CONNECTIONS[h]);
                    Object l = ext.getValue(com.ferreusveritas.dynamictrees.blocks.BlockSurfaceRoot.LEVELS[h]);
                    Integer p = (Integer) ext.getValue((net.minecraftforge.common.property.IUnlistedProperty<Integer>) MangroveSurfaceRoot.PROPS[h]);
                    conn[h] = c == null ? 0 : net.minecraft.util.math.MathHelper.clamp(c, 0, 8);
                    level[h] = l == com.ferreusveritas.dynamictrees.blocks.BlockSurfaceRoot.ConnectionLevel.HIGH ? 2
                            : l == com.ferreusveritas.dynamictrees.blocks.BlockSurfaceRoot.ConnectionLevel.LOW ? 1 : 0;
                    prop[h] = p == null ? 0 : p;
                }
            }
            long key = radius;
            for (int h = 0; h < 4; h++) {
                key = key << 10 | (long) conn[h] << 6 | (long) level[h] << 4 | prop[h];
            }
            List<BakedQuad> quads = this.cache.get(key);
            if (quads == null) {
                quads = build(radius, conn, level, prop);
                this.cache.put(key, quads);
            }
            return quads;
        }

        private List<BakedQuad> build(int r, int[] conn, int[] level, int[] prop) {
            List<BakedQuad> q = new java.util.ArrayList<>();
            int h2 = 2 * r;
            // The core lies along the thickest root beside it, as Dynamic Trees' does.
            EnumFacing.Axis coreAxis = EnumFacing.Axis.X;
            int best = 0;
            java.util.EnumSet<EnumFacing> joined = java.util.EnumSet.noneOf(EnumFacing.class);
            for (EnumFacing f : EnumFacing.HORIZONTALS) {
                int c = Math.min(conn[f.getHorizontalIndex()], r);
                if (c > 0) {
                    joined.add(f);
                    if (conn[f.getHorizontalIndex()] > best) {
                        best = conn[f.getHorizontalIndex()];
                        coreAxis = f.getAxis();
                    }
                }
            }
            // The core's face toward a root as thick as it is hidden by that root; a thinner one leaves it showing.
            java.util.EnumSet<EnumFacing> skip = java.util.EnumSet.of(EnumFacing.DOWN);
            for (EnumFacing f : joined) {
                if (conn[f.getHorizontalIndex()] >= r) {
                    skip.add(f);
                }
            }
            root(q, new float[] {8 - r, 0, 8 - r}, new float[] {8 + r, h2, 8 + r}, coreAxis, skip);
            for (EnumFacing f : joined) {
                int h = f.getHorizontalIndex();
                int c = Math.min(conn[h], r);
                EnumFacing.Axis axis = f.getAxis();
                boolean pos = f.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE;
                // Along the root: from the core's face to the block's edge, short of a riser there.
                float near = pos ? 8 + r : 8 - r;
                float edge = pos ? 16 : 0;
                float riser = level[h] == 2 ? (pos ? Math.max(16 - 2 * c, 8 + r) : Math.min(2 * c, 8 - r)) : edge;
                java.util.EnumSet<EnumFacing> sleeveSkip = java.util.EnumSet.of(EnumFacing.DOWN, f, f.getOpposite());
                if (riser != near) {
                    root(q, span(axis, near, riser, c, 0, 2 * c), span(axis, near, riser, c, 0, 2 * c, true), axis, sleeveSkip);
                }
                if (level[h] == 2) {
                    // A step up: a riser at the edge, up to the root on the block above the step.
                    java.util.EnumSet<EnumFacing> riserSkip = java.util.EnumSet.of(EnumFacing.DOWN, f);
                    java.util.EnumSet<EnumFacing> lowSkip = java.util.EnumSet.of(EnumFacing.DOWN, EnumFacing.UP, f);
                    root(q, span(axis, riser, edge, c, 0, 16), span(axis, riser, edge, c, 0, 16, true), EnumFacing.Axis.Y, lowSkip);
                    root(q, span(axis, riser, edge, c, 16, 16 + 2 * c), span(axis, riser, edge, c, 16, 16 + 2 * c, true), EnumFacing.Axis.Y, riserSkip);
                } else if (prop[h] > 0 && prop[h] < 8) {
                    // On into the growing prop root's block, to its foot (a pixel into it, so no seam shows).
                    float reach = 8 - prop[h] + 1;
                    float far = pos ? 16 + reach : -reach;
                    root(q, span(axis, edge, far, c, 0, 2 * c), span(axis, edge, far, c, 0, 2 * c, true), axis, sleeveSkip);
                }
            }
            return java.util.Collections.unmodifiableList(q);
        }

        /** A box's corner: {@code a0..a1} along {@code axis}, {@code 8 +- c} across it, {@code y0..y1} high. */
        private static float[] span(EnumFacing.Axis axis, float a0, float a1, int c, float y0, float y1) {
            return span(axis, a0, a1, c, y0, y1, false);
        }

        private static float[] span(EnumFacing.Axis axis, float a0, float a1, int c, float y0, float y1, boolean max) {
            float lo = Math.min(a0, a1);
            float hi = Math.max(a0, a1);
            float a = max ? hi : lo;
            float across = max ? 8 + c : 8 - c;
            float y = max ? y1 : y0;
            return axis == EnumFacing.Axis.X ? new float[] {a, y, across} : new float[] {across, y, a};
        }

        /** One piece of root: the strands box, and the core box 1 pixel inside it where there is room. */
        private void root(List<BakedQuad> q, float[] from, float[] to, EnumFacing.Axis grain, java.util.Set<EnumFacing> skip) {
            box(q, from, to, grain, skip, this.side, this.end);
            float[] f2 = from.clone();
            float[] t2 = to.clone();
            boolean room = true;
            for (int i = 0; i < 3; i++) {
                EnumFacing.Axis axis = EnumFacing.Axis.values()[i];
                if (axis == grain) {
                    continue; // the core runs on along the root
                }
                if (i == 1) {
                    t2[1] -= 1; // on the ground: inset at the top only
                } else {
                    f2[i] += 1;
                    t2[i] -= 1;
                }
                room &= t2[i] > f2[i];
            }
            if (room) {
                box(q, f2, t2, grain, skip, this.core, this.core);
            }
        }

        private static void box(List<BakedQuad> q, float[] from, float[] to, EnumFacing.Axis grain, java.util.Set<EnumFacing> skip,
                TextureAtlasSprite sideSprite, TextureAtlasSprite endSprite) {
            org.lwjgl.util.vector.Vector3f vf = new org.lwjgl.util.vector.Vector3f(from[0], from[1], from[2]);
            org.lwjgl.util.vector.Vector3f vt = new org.lwjgl.util.vector.Vector3f(to[0], to[1], to[2]);
            for (EnumFacing f : EnumFacing.VALUES) {
                if (skip.contains(f)) {
                    continue;
                }
                // The face's own texture axes: u, then v.
                int u;
                int v;
                switch (f.getAxis()) {
                    case Y:
                        u = 0;
                        v = 2;
                        break;
                    case Z:
                        u = 0;
                        v = 1;
                        break;
                    default:
                        u = 2;
                        v = 1;
                        break;
                }
                int g = grain.ordinal();
                float[] uv;
                int rotation = 0;
                TextureAtlasSprite sprite;
                if (f.getAxis() == grain) {
                    sprite = endSprite;
                    uv = uv(from[u], to[u], from[v], to[v]);
                } else {
                    // The strands run along the root: across it is u, along it is v, turned when the face's u is along.
                    sprite = sideSprite;
                    int across = u == g ? v : u;
                    uv = uv(from[across], to[across], from[g], to[g]);
                    rotation = u == g ? 90 : 0;
                }
                net.minecraft.client.renderer.block.model.BlockPartFace part = new net.minecraft.client.renderer.block.model.BlockPartFace(null, -1, "",
                        new net.minecraft.client.renderer.block.model.BlockFaceUV(uv, rotation));
                q.add(BAKERY.makeBakedQuad(vf, vt, part, sprite, f, net.minecraft.client.renderer.block.model.ModelRotation.X0_Y0, null, false, true));
            }
        }

        /** Texture coordinates for a span, moved into the texture's 16 pixels (a piece reaching into the next block). */
        private static float[] uv(float u0, float u1, float v0, float v1) {
            float du = (float) Math.floor(Math.min(u0, u1) / 16.0F) * 16.0F;
            float dv = (float) Math.floor(Math.min(v0, v1) / 16.0F) * 16.0F;
            return new float[] {u0 - du, v0 - dv, u1 - du, v1 - dv};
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
            return false;
        }

        @Override
        public TextureAtlasSprite getParticleTexture() {
            return this.side;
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

    /**
     * The mangrove trunk as Dynamic Trees draws it, with each sideways stub closed by a bark face where it meets the next
     * block. The trunk reaches out to a growing prop root beside it as to a branch ({@link Branches.Wet}), and Dynamic
     * Trees leaves that stub open at the block's face for the next branch to cover; a prop root's see-through strands do
     * not, so the hollow trunk showed through. Between two branches the face is hidden inside the other's stub.
     */
    static final class CappedTrunk implements IBakedModel {

        private static final net.minecraft.client.renderer.block.model.FaceBakery BAKERY = new net.minecraft.client.renderer.block.model.FaceBakery();

        private final IBakedModel inner;
        private final TextureAtlasSprite bark;
        private final java.util.Map<Integer, BakedQuad> caps = new java.util.concurrent.ConcurrentHashMap<>();

        CappedTrunk(IBakedModel inner, TextureAtlasSprite bark) {
            this.inner = inner;
            this.bark = bark;
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable IBlockState state, @Nullable EnumFacing side, long rand) {
            List<BakedQuad> quads = this.inner.getQuads(state, side, rand);
            if (side != null || !(state instanceof net.minecraftforge.common.property.IExtendedBlockState)) {
                return quads;
            }
            net.minecraftforge.common.property.IExtendedBlockState ext = (net.minecraftforge.common.property.IExtendedBlockState) state;
            List<BakedQuad> out = null;
            for (EnumFacing f : EnumFacing.HORIZONTALS) {
                Object v = ext.getValue(com.ferreusveritas.dynamictrees.blocks.BlockBranch.CONNECTIONS[f.getIndex()]);
                int c = v instanceof Integer ? (Integer) v : 0;
                if (c <= 0 || c >= 8) {
                    continue; // none, or as wide as the block: the next block's own face meets it
                }
                if (out == null) {
                    out = new java.util.ArrayList<>(quads);
                }
                out.add(this.caps.computeIfAbsent(f.getIndex() * 16 + c, k -> cap(f, c)));
            }
            return out == null ? quads : out;
        }

        /** Just outside the block's face, so it never fights a face of the trunk's own there. */
        private static final float IN = 0.01F;
        private static final float OUT = 16 + IN;

        /** A bark face {@code 2c} square on the block's {@code f} face, facing out. */
        private BakedQuad cap(EnumFacing f, int c) {
            float lo = 8 - c;
            float hi = 8 + c;
            float x0 = f == EnumFacing.EAST ? OUT : f == EnumFacing.WEST ? -IN : lo;
            float x1 = f == EnumFacing.EAST ? OUT : f == EnumFacing.WEST ? -IN : hi;
            float z0 = f == EnumFacing.SOUTH ? OUT : f == EnumFacing.NORTH ? -IN : lo;
            float z1 = f == EnumFacing.SOUTH ? OUT : f == EnumFacing.NORTH ? -IN : hi;
            net.minecraft.client.renderer.block.model.BlockPartFace face = new net.minecraft.client.renderer.block.model.BlockPartFace(null, -1, "",
                    new net.minecraft.client.renderer.block.model.BlockFaceUV(new float[] {lo, lo, hi, hi}, 0));
            return BAKERY.makeBakedQuad(new org.lwjgl.util.vector.Vector3f(x0, lo, z0), new org.lwjgl.util.vector.Vector3f(x1, hi, z1), face,
                    this.bark, f, net.minecraft.client.renderer.block.model.ModelRotation.X0_Y0, null, false, true);
        }

        @Override
        public boolean isAmbientOcclusion() {
            return this.inner.isAmbientOcclusion();
        }

        @Override
        public boolean isAmbientOcclusion(IBlockState state) {
            return this.inner.isAmbientOcclusion(state);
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
