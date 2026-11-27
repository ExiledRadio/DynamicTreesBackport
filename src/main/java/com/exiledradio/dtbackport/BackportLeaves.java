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
        if (properties.getCellKit() instanceof VanillaFoliageKit) {
            return false;
        }
        if (super.isLocationSuitableForNewLeaves(world, properties, pos)) {
            return true;
        }
        // Dynamic Trees grows a leaf only into air: under a pale garden's canopy its hanging moss and moss carpets (and
        // any plant vanilla trees grow through) stopped the leaves, and with them the branches. They give way here.
        IBlockState here = world.getBlockState(pos);
        IBlockState below = world.getBlockState(pos.down());
        return !world.isAirBlock(pos) && Canopy.replaceableByTrees(world, pos, here) && here.getMaterial() != net.minecraft.block.material.Material.LEAVES
                && !(below.getBlock() instanceof net.minecraft.block.BlockLiquid) && hasAdequateLight(here, world, properties, pos);
    }

    /**
     * Vanilla-shaped leaves live by vanilla's rule ({@link Canopy}): while wood is within six leaves, any tree's, and they
     * never spread. Others age as Dynamic Trees' do.
     */
    @Override
    public int age(World world, BlockPos pos, IBlockState state, Random rand, com.ferreusveritas.dynamictrees.util.SafeChunkBounds safeBounds) {
        com.ferreusveritas.dynamictrees.api.treedata.ILeavesProperties properties = getProperties(state);
        if (!(properties.getCellKit() instanceof VanillaFoliageKit)) {
            return super.age(world, pos, state, rand, safeBounds);
        }
        int distance = Canopy.distance(world, pos);
        if (distance == 0) {
            world.setBlockToAir(pos);
            return -1;
        }
        int hydro = Canopy.hydro(distance);
        if (state.getValue(HYDRO) != hydro) {
            world.setBlockState(pos, properties.getDynamicLeavesState(hydro), properties.appearanceChangesWithHydro() ? 2 : 4);
        }
        return hydro;
    }

    /**
     * Another tree's leaves get no hydration from ours. Dynamic Trees reads any neighboring dynamic leaf as its own kind,
     * so a Dynamic Trees oak touching a cherry would live off the cherry's canopy and spread over it; our branches already
     * hold only their own family's leaves.
     */
    @Override
    public com.ferreusveritas.dynamictrees.api.cells.ICell getHydrationCell(net.minecraft.world.IBlockAccess world, BlockPos pos,
            IBlockState state, net.minecraft.util.EnumFacing dir, com.ferreusveritas.dynamictrees.api.treedata.ILeavesProperties asking) {
        if (asking.getTree() != getProperties(state).getTree()) {
            return com.ferreusveritas.dynamictrees.api.cells.CellNull.NULLCELL;
        }
        return super.getHydrationCell(world, pos, state, dir, asking);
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
