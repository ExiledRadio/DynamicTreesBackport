package com.exiledradio.dtbackport;

import com.ferreusveritas.dynamictrees.blocks.BlockDynamicLeaves;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.Random;

/** Dynamic leaves that show their backport leaves' particles: cherry petals, falling pale oak and poplar leaves. */
final class BackportLeaves extends BlockDynamicLeaves {

    /** Vanilla-shaped leaves never spread: this mod places each one where the vanilla foliage placer would. */
    @Override
    public boolean isLocationSuitableForNewLeaves(World world, com.ferreusveritas.dynamictrees.api.treedata.ILeavesProperties properties, BlockPos pos) {
        return !(properties.getCellKit() instanceof VanillaFoliageKit) && super.isLocationSuitableForNewLeaves(world, properties, pos);
    }

    /** Vanilla leaves stay in the dark middle of a dense canopy too. */
    @Override
    public boolean hasAdequateLight(IBlockState state, World world, com.ferreusveritas.dynamictrees.api.treedata.ILeavesProperties properties, BlockPos pos) {
        return properties.getCellKit() instanceof VanillaFoliageKit || super.hasAdequateLight(state, world, properties, pos);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void randomDisplayTick(IBlockState state, World world, BlockPos pos, Random rand) {
        super.randomDisplayTick(state, world, pos, rand);
        IBlockState primitive = getProperties(state).getPrimitiveLeaves();
        if (primitive.getBlock() != this) {
            try {
                primitive.getBlock().randomDisplayTick(primitive, world, pos, rand);
            } catch (RuntimeException e) {
                // A backport's particles that need its own block at the spot: none then.
            }
        }
    }
}
