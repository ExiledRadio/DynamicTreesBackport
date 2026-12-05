package com.exiledradio.dtbackport;

import com.ferreusveritas.dynamictrees.blocks.BlockRooty;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

import java.util.Random;

/**
 * A huge fungus's soil: Nether Update Backport's nylium with Dynamic Trees' roots in it. Dynamic Trees' own rooty dirt
 * only copies grass- and dirt-like blocks and goes back to dirt, so it cannot be nylium. This one looks like the
 * wood's nylium, mines as nylium (netherrack without silk touch, as vanilla's) and goes back to that nylium when the
 * fungus is gone. {@code dtbackport:rootycrimsonnylium}, {@code dtbackport:rootywarpednylium}.
 */
final class RootyNylium extends BlockRooty {

    private final Block nylium;

    /** @param species the tile entity variant, for a family's other species (the thick fungus), as Dynamic Trees' rootydirtspecies */
    RootyNylium(String family, Block nylium, boolean species) {
        super(DynamicTreesBackport.MOD_ID + ":rooty" + family + "nylium" + (species ? "species" : ""), Material.ROCK, species);
        this.nylium = nylium;
        setSoundType(nylium.getSoundType());
        setHarvestLevel("pickaxe", 0);
    }

    @Override
    public IBlockState getMimic(IBlockAccess access, BlockPos pos) {
        return this.nylium.getDefaultState();
    }

    @Override
    public IBlockState getDecayBlockState(IBlockAccess access, BlockPos pos) {
        return this.nylium.getDefaultState();
    }

    @Override
    public Item getItemDropped(IBlockState state, Random rand, int fortune) {
        return Item.getItemFromBlock(Blocks.NETHERRACK);
    }

    @Override
    public boolean canRenderInLayer(IBlockState state, BlockRenderLayer layer) {
        return layer == BlockRenderLayer.CUTOUT_MIPPED;
    }

    @Override
    public SoundType getSoundType(IBlockState state, net.minecraft.world.World world, BlockPos pos, net.minecraft.entity.Entity entity) {
        return this.nylium.getSoundType(this.nylium.getDefaultState(), world, pos, entity);
    }
}
