package com.exiledradio.dtbackport;

import com.ferreusveritas.dynamictrees.api.TreeHelper;
import com.ferreusveritas.dynamictrees.api.treedata.ITreePart;
import com.ferreusveritas.dynamictrees.blocks.BlockDynamicLeaves;
import com.ferreusveritas.dynamictrees.blocks.BlockRooty;
import com.ferreusveritas.dynamictrees.trees.Species;
import com.ferreusveritas.dynamictrees.util.SafeChunkBounds;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;

import java.util.Random;

/**
 * A huge crimson or warped fungus ({@code dtbackport:crimson}, {@code dtbackport:warped}). It grows as vanilla's does,
 * whole and at once ({@link HugeFungusPlacer}, the same draws as Nether Update Backport's static fungus): in a forest's
 * decoration, and from a fungus on its own nylium with bone meal, through Backport Core's {@code DynamicTrees.grow}.
 * Its stem is Dynamic Trees' branch on rooty nylium, its hat dynamic wart blocks; it then stands as a Dynamic Trees
 * tree (felled whole, its soil going back to nylium when it is gone) and grows no further, as a vanilla fungus.
 *
 * <p>A generated fungus with a thick (3x3) stem, 6% of them in vanilla, is dynamic too: its stem blocks are the
 * family's mega branch ({@link FungusBranch#mega}), joined sideways into one tree; vanilla never plants one.
 */
final class FungusSpecies extends Species {

    private final Fungi.Wood wood;

    FungusSpecies(FungusFamily family, Fungi.Wood wood) {
        super(new ResourceLocation(DynamicTreesBackport.MOD_ID, wood.name), family, wood.leaves);
        this.wood = wood;
        // A straight stem, no taper (whole stem blocks), no growth of its own.
        setBasicGrowingParameters(0.0F, 14.0F, 0, 0, 1.0F);
    }

    @Override
    protected void setStandardSoils() {
        addAcceptableSoils(((FungusFamily) this.treeFamily).wood.soil);
    }

    /** As vanilla's {@code HugeFungusConfiguration.validBaseState}: crimson on crimson nylium, warped on warped. */
    @Override
    public boolean isAcceptableSoilForWorldgen(World world, BlockPos pos, IBlockState soil) {
        return soil.getBlock() == this.wood.nylium || soil.getBlock() == this.wood.rooty;
    }

    /** Placed by vanilla's feature, never from Dynamic Trees' recorded shapes: no JoCode file to look for. */
    @Override
    public void addJoCodes() {
    }

    @Override
    public BlockRooty getRootyBlock(World world, BlockPos rootPos) {
        return this.wood.rooty;
    }

    @Override
    public boolean isThick() {
        return false;
    }

    /**
     * A fungus grows here. Bone meal grows with the world's own random ({@code ItemDye.applyBonemeal} hands
     * {@code world.rand} to the fungus); a forest's decoration with the chunk's. With the world's random it is a planted
     * fungus, as vanilla's {@code HugeFungusConfiguration.planted}: no height limit, never thick, through what is in its
     * way.
     *
     * @return false only where the soil is not this fungus's nylium (nothing drawn); true where vanilla's would have
     * been placed or refused for its height, so a static one never goes in its place
     */
    @Override
    public boolean generate(World world, BlockPos rootPos, Biome biome, Random random, int radius, SafeChunkBounds bounds) {
        // A forest's placement can pick a fungus's own spot again; vanilla then grows a second fungus over the first
        // (its nylium is still there), so this one grows over a dynamic fungus's rooty nylium too: the same draws,
        // its new stem blocks static ones over the first's branch.
        Block soil = world.getBlockState(rootPos).getBlock();
        if (soil != this.wood.nylium && soil != this.wood.rooty) {
            return false;
        }
        boolean planted = random == world.rand;
        Sink sink = new Sink(planted);
        HugeFungusPlacer.Result result = HugeFungusPlacer.place(world, random, rootPos.up(), this.wood.crimson, planted, sink);
        if (result.placed && TreeHelper.isBranch(world.getBlockState(rootPos.up()))) {
            // Without block updates in generation, as the rest of the fungus: an update at a chunk's edge reaches into
            // the next chunk, which loads (and generates) it out of turn, and the forest after it comes out differently.
            world.setBlockState(rootPos, this.wood.rooty.getDefaultState().withProperty(BlockRooty.LIFE, 15), planted ? 3 : 2);
        }
        return true;
    }

    /** A fungus stands as it grew, as vanilla's: no growth, rot or drops of its own; it lives while its stem does. */
    @Override
    public boolean update(World world, BlockRooty rootyDirt, BlockPos rootPos, int soilLife, ITreePart treeBase, BlockPos treePos,
            Random random, boolean natural) {
        return TreeHelper.isBranch(world.getBlockState(treePos));
    }

    /** The blocks: a dynamic stem (the mega branch for a thick one) and a dynamic hat. */
    private final class Sink implements HugeFungusPlacer.Sink {
        private final boolean planted;
        private final int flags;
        /** The next stem block up while the stem is unbroken (a branch must join its root). */
        private int nextStem;
        private boolean thick;

        Sink(boolean planted) {
            this.planted = planted;
            this.flags = planted ? 3 : 2;
        }

        @Override
        public void begin(boolean thick) {
            this.thick = thick;
        }

        /** Vanilla's clearing of the spot, except a dynamic fungus's own branch there (setting it to air would fell it). */
        @Override
        public void clearSpot(World world, BlockPos pos) {
            if (!TreeHelper.isBranch(world.getBlockState(pos))) {
                world.setBlockState(pos, net.minecraft.init.Blocks.AIR.getDefaultState(), 4);
            }
        }

        /**
         * A Dynamic Trees branch while the stem is unbroken from its root; above something in its way (a neighbor's
         * hat), Nether Update Backport's static stem, as vanilla's stem goes on above it. The blocks are then vanilla's
         * exactly, so what generates after the fungus sees the world it would have.
         */
        @Override
        public void stem(World world, BlockPos pos, int y, boolean planted) {
            if (y == this.nextStem) {
                this.nextStem++;
                getFamily().getDynamicBranch().setRadius(world, pos, 8, null, this.flags);
            } else {
                world.setBlockState(pos, FungusSpecies.this.wood.stem.getDefaultState(), this.flags);
            }
        }

        /** A thick stem's block: the mega branch, whole (vanilla never plants a thick fungus, so this is always generation). */
        @Override
        public void thickStem(World world, BlockPos pos, boolean planted) {
            FungusSpecies.this.wood.mega.setRadius(world, pos, 8, null, planted ? 3 : 2);
        }

        @Override
        public void hat(World world, BlockPos pos) {
            world.setBlockState(pos, FungusSpecies.this.wood.leavesState(), 2);
        }

        @Override
        public boolean isHat(IBlockState state) {
            Fungi.Wood w = FungusSpecies.this.wood;
            return state.getBlock() == w.hat
                    || state.getBlock() instanceof WartLeaves && ((BlockDynamicLeaves) state.getBlock()).getProperties(state) == w.leaves;
        }

        @Override
        public void decoration(World world, BlockPos pos) {
            world.setBlockState(pos, FungusSpecies.this.wood.shroomlight.getDefaultState(), 2);
        }

        @Override
        public void vineBody(World world, BlockPos pos) {
            world.setBlockState(pos, FungusSpecies.this.wood.vinesPlant.getDefaultState(), 2);
        }

        @Override
        public void vineTip(World world, BlockPos pos, int age25) {
            world.setBlockState(pos, FungusSpecies.this.wood.vineTip(age25), 2);
        }
    }
}
