package com.exiledradio.dtbackport;

import com.exiledradio.backportcore.waterlog.Waterloggable;
import com.exiledradio.backportcore.waterlog.Waterlogging;
import com.ferreusveritas.dynamictrees.api.TreeHelper;
import com.ferreusveritas.dynamictrees.api.substances.ISubstanceEffect;
import com.ferreusveritas.dynamictrees.api.substances.ISubstanceEffectProvider;
import com.ferreusveritas.dynamictrees.blocks.BlockDynamicSapling;
import com.ferreusveritas.dynamictrees.systems.substances.SubstanceGrowth;
import com.ferreusveritas.dynamictrees.trees.Species;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.Random;

/**
 * Dynamic Trees' sapling, holding water: a mangrove seed planted under water, as vanilla's propagule grows on the
 * swamp's floor. Dynamic Trees' own sapling needs air above it; this one stands and grows with water there too. It looks
 * like every dynamic sapling (Dynamic Trees' {@code sapling.smart} model) and grows into the dynamic mangrove.
 */
final class WetSapling extends BlockDynamicSapling implements Waterloggable {

    static WetSapling block;

    WetSapling() {
        super(DynamicTreesBackport.MOD_ID + ":mangrovewetsapling");
    }

    /** {@link BlockDynamicSapling#canSaplingStay}, with water allowed above it. */
    static boolean canStay(World world, Species species, BlockPos pos) {
        for (EnumFacing dir : EnumFacing.HORIZONTALS) {
            Block b = world.getBlockState(pos.offset(dir)).getBlock();
            if (TreeHelper.isBranch(b) || b instanceof BlockDynamicSapling) {
                return false;
            }
        }
        BlockPos up = pos.up();
        return (world.isAirBlock(up) || world.getBlockState(up).getMaterial() == Material.WATER)
                && species.isAcceptableSoil(world, pos.down(), world.getBlockState(pos.down()));
    }

    /** Plants the species here, keeping the water. @return true if it was planted */
    boolean plant(World world, BlockPos pos, Species species) {
        if (!canStay(world, species, pos)) {
            return false;
        }
        if (!Waterlogging.placeWithWater(world, pos, getDefaultState(), 3)) {
            world.setBlockState(pos, getDefaultState(), 3);
        }
        if (world.getBlockState(pos).getBlock() != this) {
            return false;
        }
        com.ferreusveritas.dynamictrees.tileentity.TileEntitySpecies tile = getTileEntity(world, pos);
        if (tile != null) {
            tile.setSpecies(species);
        }
        return true;
    }

    @Override
    public boolean canBlockStay(World world, BlockPos pos, IBlockState state) {
        return canStay(world, getSpecies(world, pos, state), pos);
    }

    @Override
    public void grow(World world, Random rand, BlockPos pos, IBlockState state) {
        Species species = getSpecies(world, pos, state);
        if (canBlockStay(world, pos, state)) {
            species.transitionToTree(world, pos);
        } else {
            dropBlock(world, species, state, pos);
        }
    }

    /** The growth potion, as on Dynamic Trees' sapling, with water above allowed. */
    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing facing,
            float hitX, float hitY, float hitZ) {
        ItemStack held = player.getHeldItem(hand);
        if (!held.isEmpty() && held.getItem() instanceof ISubstanceEffectProvider) {
            ISubstanceEffect effect = ((ISubstanceEffectProvider) held.getItem()).getSubstanceEffect(held);
            if (effect instanceof SubstanceGrowth) {
                Species species = getSpecies(world, pos, state);
                if (canStay(world, species, pos) && species.transitionToTree(world, pos)) {
                    return species.onTreeActivated(world, pos.down(), pos, state, player, hand, held, facing, hitX, hitY, hitZ);
                }
            }
        }
        return false;
    }
}
