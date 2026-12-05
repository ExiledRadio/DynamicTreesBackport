package com.exiledradio.dtbackport;

import com.exiledradio.backportcore.waterlog.Waterloggable;
import com.ferreusveritas.dynamictrees.blocks.BlockSurfaceRoot;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.common.property.ExtendedBlockState;
import net.minecraftforge.common.property.IExtendedBlockState;
import net.minecraftforge.common.property.IUnlistedProperty;
import net.minecraftforge.common.property.Properties;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The mangrove's surface roots ({@code dtbackport:mangrovesurfaceroot}): Dynamic Trees' dark oak roots, drawn as the
 * prop roots are (see-through strands over a dark core, {@link RootModels}), running along the ground from where a
 * prop root lands ({@link MangroveRoots#surface}). A prop root beside one holds it as a trunk holds the dark oak's, so
 * it stays while that prop root stands. With Fluidlogged API it holds the water it lies in.
 */
final class MangroveSurfaceRoot extends BlockSurfaceRoot implements Waterloggable {

    /** The thickness a prop root counts as: more than any surface root, so the one beside it stays. */
    static final int PROP_ROOT = 8;

    /**
     * For the model: the radius of the prop root on each side (by horizontal index), 0 for none. The root reaches into
     * that prop root's block as far as its foot, so the two join.
     */
    static final IUnlistedProperty<?>[] PROPS = new IUnlistedProperty<?>[4];

    static {
        for (EnumFacing f : EnumFacing.HORIZONTALS) {
            PROPS[f.getHorizontalIndex()] = Properties.toUnlisted(PropertyInteger.create("prop" + f.getName(), 0, 8));
        }
    }

    MangroveSurfaceRoot(String name) {
        super(Material.WOOD, name);
        // A random tick checks it still stands: ground can go from under it without a block update (a lake carved in
        // a neighbor chunk's population).
        setTickRandomly(true);
    }

    @Override
    public void updateTick(net.minecraft.world.World world, BlockPos pos, IBlockState state, java.util.Random rand) {
        dropIfLoose(world, pos, 3);
    }

    /** Removes this root if Dynamic Trees' rule no longer holds it (no solid ground under it, or no thicker root or prop
     * root beside it), keeping its water. @return true if it went */
    boolean dropIfLoose(net.minecraft.world.World world, BlockPos pos, int flags) {
        IBlockState state = world.getBlockState(pos);
        if (state.getBlock() != this || canBlockStay(world, pos, state)) {
            return false;
        }
        boolean wet = com.exiledradio.backportcore.waterlog.Waterlogging.hasWater(world, pos);
        world.setBlockState(pos, wet ? net.minecraft.init.Blocks.WATER.getDefaultState() : net.minecraft.init.Blocks.AIR.getDefaultState(), flags);
        return true;
    }

    @Override
    protected BlockStateContainer createBlockState() {
        IUnlistedProperty<?>[] unlisted = new IUnlistedProperty<?>[1 + CONNECTIONS.length + LEVELS.length + PROPS.length];
        int n = 0;
        unlisted[n++] = GROUNDED;
        for (IUnlistedProperty<?> p : CONNECTIONS) {
            unlisted[n++] = p;
        }
        for (IUnlistedProperty<?> p : LEVELS) {
            unlisted[n++] = p;
        }
        for (IUnlistedProperty<?> p : PROPS) {
            unlisted[n++] = p;
        }
        return new ExtendedBlockState(this, new IProperty<?>[] {RADIUS}, unlisted);
    }

    @Override
    @SuppressWarnings("unchecked")
    public IBlockState getExtendedState(IBlockState state, IBlockAccess world, BlockPos pos) {
        IBlockState out = super.getExtendedState(state, world, pos);
        if (out instanceof IExtendedBlockState) {
            IExtendedBlockState ext = (IExtendedBlockState) out;
            for (EnumFacing f : EnumFacing.HORIZONTALS) {
                IBlockState side = world.getBlockState(pos.offset(f));
                ext = ext.withProperty((IUnlistedProperty<Integer>) PROPS[f.getHorizontalIndex()], propRadius(side));
            }
            out = ext;
        }
        return out;
    }

    /** A prop root's radius: a growing one's, 8 for a whole mangrove roots block, 0 for anything else. */
    static int propRadius(IBlockState state) {
        Block b = state.getBlock();
        if (MangroveRoots.block != null && b == MangroveRoots.block) {
            return MangroveRootBlock.radius(state);
        }
        return isPropRoot(b) ? PROP_ROOT : 0;
    }

    @Override
    protected RootConnection getSideConnectionRadius(IBlockAccess world, BlockPos pos, int radius, EnumFacing side) {
        RootConnection connection = super.getSideConnectionRadius(world, pos, radius, side);
        if (connection == null && side.getAxis().isHorizontal() && isPropRoot(world.getBlockState(pos.offset(side)).getBlock())) {
            return new RootConnection(ConnectionLevel.MID, PROP_ROOT);
        }
        // Dynamic Trees joins a step up only under air and a step down only beside air: under water (with Fluidlogged
        // API) a run steps the same, so it joins there too.
        if (connection == null && side.getAxis().isHorizontal()) {
            BlockPos beside = pos.offset(side);
            IBlockState besideState = world.getBlockState(beside);
            BlockPos other = null;
            ConnectionLevel level = null;
            if (besideState.isNormalCube() && MangroveRoots.open(world, pos.up())) {
                other = beside.up();
                level = ConnectionLevel.HIGH;
            } else if (MangroveRoots.open(world, beside)) {
                other = beside.down();
                level = ConnectionLevel.LOW;
            }
            if (other != null) {
                IBlockState otherState = world.getBlockState(other);
                if (otherState.getBlock() == this) {
                    return new RootConnection(level, getRadius(otherState));
                }
            }
        }
        return connection;
    }

    /** Cutout, as the prop roots: the strands are see-through. */
    @Override
    @SideOnly(Side.CLIENT)
    public BlockRenderLayer getRenderLayer() {
        return BlockRenderLayer.CUTOUT;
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
