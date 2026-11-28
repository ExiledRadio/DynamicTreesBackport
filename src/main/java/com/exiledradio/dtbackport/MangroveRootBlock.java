package com.exiledradio.dtbackport;

import com.exiledradio.backportcore.waterlog.Waterloggable;
import com.ferreusveritas.dynamictrees.blocks.BlockBranch;
import java.util.Random;
import javax.annotation.Nullable;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * A growing mangrove's prop root: the mangrove roots textures on a limb {@code 2 * radius} pixels thick, joined to the
 * roots beside it, the trunk it leaves and the mud it grows into. It thickens as the tree grows
 * ({@link MangroveRoots#grow}). A block of its own, not a Dynamic Trees branch: vanilla's roots are separate blocks
 * that stay when the tree is felled, and roots inside Dynamic Trees' branch network broke the trunk's growth. It holds
 * water as vanilla's roots do, and breaks into mangrove roots.
 */
final class MangroveRootBlock extends Block implements Waterloggable {

    static final PropertyInteger RADIUS = PropertyInteger.create("radius", 1, 8);
    /** The first block of an arm, beside the trunk log it grows from: the only one that joins the tree. */
    static final PropertyBool ORIGIN = PropertyBool.create("origin");
    private static final PropertyBool[] SIDES = new PropertyBool[6];

    static {
        for (EnumFacing f : EnumFacing.VALUES) {
            SIDES[f.getIndex()] = PropertyBool.create(f.getName());
        }
    }

    MangroveRootBlock() {
        super(Material.WOOD, MapColor.OBSIDIAN);
        setRegistryName(DynamicTreesBackport.MOD_ID, "mangroveroot");
        setTranslationKey(DynamicTreesBackport.MOD_ID + ".mangroveroot");
        setHardness(0.7F);
        setResistance(0.7F * 5.0F / 3.0F);
        setSoundType(SoundType.WOOD);
        setHarvestLevel("axe", 0);
        IBlockState s = this.blockState.getBaseState().withProperty(RADIUS, 1).withProperty(ORIGIN, false);
        for (PropertyBool p : SIDES) {
            s = s.withProperty(p, false);
        }
        setDefaultState(s);
    }

    @Override
    protected BlockStateContainer createBlockState() {
        IProperty<?>[] props = new IProperty<?>[8];
        props[0] = RADIUS;
        System.arraycopy(SIDES, 0, props, 1, 6);
        props[7] = ORIGIN;
        return new BlockStateContainer(this, props);
    }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return getDefaultState().withProperty(RADIUS, (meta & 7) + 1).withProperty(ORIGIN, (meta & 8) != 0);
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return state.getValue(RADIUS) - 1 | (state.getValue(ORIGIN) ? 8 : 0);
    }

    static boolean origin(IBlockState state) {
        return state.getValue(ORIGIN);
    }

    static int radius(IBlockState state) {
        return state.getValue(RADIUS);
    }

    /** Joined to other roots, to the tree's branches, and down (or sideways) into mud and muddy roots. */
    @Override
    @SuppressWarnings("deprecation")
    public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
        for (EnumFacing f : EnumFacing.VALUES) {
            state = state.withProperty(SIDES[f.getIndex()], joins(state, world, pos.offset(f), f));
        }
        return state;
    }

    private boolean joins(IBlockState state, IBlockAccess world, BlockPos at, EnumFacing side) {
        IBlockState s = world.getBlockState(at);
        Block b = s.getBlock();
        if (b == this) {
            return true;
        }
        // The tree only where the arm leaves its trunk: a root passing the trunk lower down stays apart from it.
        if (b instanceof BlockBranch) {
            return state.getValue(ORIGIN) && side.getAxis() != EnumFacing.Axis.Y;
        }
        String path = b.getRegistryName() == null ? "" : b.getRegistryName().getPath();
        if (path.equals("muddy_mangrove_roots") || path.equals("mud") || path.equals("mangrove_roots")) {
            return true;
        }
        // Down into whatever ground it stands on.
        return side == EnumFacing.DOWN && s.isFullCube() && s.getMaterial().isSolid();
    }

    private static AxisAlignedBB core(IBlockState state) {
        double r = state.getValue(RADIUS) / 16.0D;
        return new AxisAlignedBB(0.5D - r, 0.5D - r, 0.5D - r, 0.5D + r, 0.5D + r, 0.5D + r);
    }

    @Override
    @SuppressWarnings("deprecation")
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
        return core(state);
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean isOpaqueCube(IBlockState state) {
        return false;
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean isFullCube(IBlockState state) {
        return false;
    }

    @Override
    @SuppressWarnings("deprecation")
    public BlockFaceShape getBlockFaceShape(IBlockAccess world, IBlockState state, BlockPos pos, EnumFacing face) {
        return BlockFaceShape.UNDEFINED;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public BlockRenderLayer getRenderLayer() {
        // Cutout, as vanilla's mangrove roots: mipmapping thins a see-through lattice away to nothing at a distance.
        return BlockRenderLayer.CUTOUT;
    }

    private static Block roots() {
        return Trees.block("wildupdatebackport", "mangrove_roots");
    }

    @Override
    public Item getItemDropped(IBlockState state, Random rand, int fortune) {
        Block roots = roots();
        return roots == null ? net.minecraft.init.Items.AIR : Item.getItemFromBlock(roots);
    }

    @Override
    public int damageDropped(IBlockState state) {
        return 0;
    }

    @Override
    public ItemStack getPickBlock(IBlockState state, RayTraceResult target, World world, BlockPos pos, EntityPlayer player) {
        Block roots = roots();
        return roots == null ? ItemStack.EMPTY : new ItemStack(roots);
    }

    @Override
    public int getFlammability(IBlockAccess world, BlockPos pos, EnumFacing face) {
        return 5;
    }

    @Override
    public int getFireSpreadSpeed(IBlockAccess world, BlockPos pos, EnumFacing face) {
        return 5;
    }

    @Nullable
    @Override
    @SuppressWarnings("deprecation")
    public AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
        return core(state);
    }
}
