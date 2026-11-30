package com.exiledradio.dtbackport;

import com.ferreusveritas.dynamictrees.systems.featuregen.FeatureGenRoots;

import net.minecraft.block.BlockDoublePlant;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Dynamic Trees' surface roots, laid through ground vegetation as a vanilla tree grows through {@code
 * #replaceable_by_trees}. Dynamic Trees lays them only into air and blocks marked replaceable, so pale moss carpets,
 * pale hanging moss, flowers, eyeblossoms and bushes, all placed by the biome before its trees, cut the pale oak's roots
 * short. Leaves and liquids still stop a root.
 */
final class VegetationRoots extends FeatureGenRoots {

    VegetationRoots(int levelLimit) {
        super(levelLimit);
    }

    @Override
    protected boolean isReplaceableWithRoots(World world, IBlockState state, BlockPos pos) {
        if (super.isReplaceableWithRoots(world, state, pos)) {
            clearUpperHalf(world, state, pos);
            return true;
        }
        if (state.getMaterial() == Material.LEAVES || !Canopy.replaceableByTrees(world, pos, state)) {
            return false;
        }
        clearUpperHalf(world, state, pos);
        return true;
    }

    /**
     * A root in a two-block plant's lower half, or under a pale moss carpet's top piece, would leave the top floating
     * (and dropping on the next update): the top goes too, silently.
     */
    private static void clearUpperHalf(World world, IBlockState state, BlockPos pos) {
        boolean doublePlant = state.getBlock() instanceof BlockDoublePlant
                && state.getValue(BlockDoublePlant.HALF) == BlockDoublePlant.EnumBlockHalf.LOWER;
        boolean carpet = state.getBlock().getRegistryName() != null
                && "trickytrialsbackport:pale_moss_carpet".equals(state.getBlock().getRegistryName().toString());
        if ((doublePlant || carpet) && world.getBlockState(pos.up()).getBlock() == state.getBlock()) {
            world.setBlockState(pos.up(), Blocks.AIR.getDefaultState(), 2);
        }
    }
}
