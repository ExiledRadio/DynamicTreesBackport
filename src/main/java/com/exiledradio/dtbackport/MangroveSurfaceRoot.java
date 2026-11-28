package com.exiledradio.dtbackport;

import com.exiledradio.backportcore.waterlog.Waterloggable;
import com.ferreusveritas.dynamictrees.blocks.BlockSurfaceRoot;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

/**
 * The mangrove's surface roots ({@code dtbackport:mangrovesurfaceroot}): Dynamic Trees' dark oak roots, in the mangrove
 * root's colors, running along the ground from where a prop root lands ({@link MangroveRoots#surface}). A prop root
 * beside one holds it as a trunk holds the dark oak's, so it stays while that prop root stands. With Fluidlogged API it
 * holds the water it lies in.
 */
final class MangroveSurfaceRoot extends BlockSurfaceRoot implements Waterloggable {

    /** The thickness a prop root counts as: more than any surface root, so the one beside it stays. */
    static final int PROP_ROOT = 8;

    MangroveSurfaceRoot(String name) {
        super(Material.WOOD, name);
    }

    @Override
    protected RootConnection getSideConnectionRadius(IBlockAccess world, BlockPos pos, int radius, EnumFacing side) {
        RootConnection connection = super.getSideConnectionRadius(world, pos, radius, side);
        if (connection == null && side.getAxis().isHorizontal() && isPropRoot(world.getBlockState(pos.offset(side)).getBlock())) {
            return new RootConnection(ConnectionLevel.MID, PROP_ROOT);
        }
        return connection;
    }

    /** A prop root above the ground: a growing one or a whole mangrove roots block (muddy roots are in the ground). */
    static boolean isPropRoot(Block b) {
        if (MangroveRoots.block != null && b == MangroveRoots.block) {
            return true;
        }
        Block whole = Trees.block("wildupdatebackport", "mangrove_roots");
        return whole != null && b == whole;
    }
}
