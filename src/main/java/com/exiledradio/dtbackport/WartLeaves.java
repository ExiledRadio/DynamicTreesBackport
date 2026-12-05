package com.exiledradio.dtbackport;

import com.ferreusveritas.dynamictrees.api.TreeHelper;
import com.ferreusveritas.dynamictrees.api.cells.CellNull;
import com.ferreusveritas.dynamictrees.api.cells.ICell;
import com.ferreusveritas.dynamictrees.api.treedata.ILeavesProperties;
import com.ferreusveritas.dynamictrees.blocks.BlockDynamicLeaves;
import com.ferreusveritas.dynamictrees.blocks.LeavesProperties;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * A huge fungus's hat as Dynamic Trees leaves that are otherwise a wart block: solid, opaque, the wart block's
 * hardness, sound, tool and drop, never burning, needing no light. They grow, hang ({@link FungusKit}) and fall with
 * their fungus as Dynamic Trees' leaves do.
 */
final class WartLeaves extends BlockDynamicLeaves {


    /** A wood's wart block as dynamic leaves, grown by {@link FungusKit}: no light needed, never burning. */
    static final class Properties extends BackportLeavesProperties {
        Properties(IBlockState wart) {
            super(wart, FungusKit.INSTANCE, 0, 0);
        }

        @Override
        public ItemStack getPrimitiveLeavesItemStack() {
            return new ItemStack(getPrimitiveLeaves().getBlock());
        }

        @Override
        public int getFlammability() {
            return 0;
        }

        @Override
        public int getFireSpreadSpeed() {
            return 0;
        }
    }

    WartLeaves() {
        setLightOpacity(255);
    }

    private IBlockState primitive(IBlockState state) {
        IBlockState p = getProperties(state).getPrimitiveLeaves();
        return p.getBlock() == net.minecraft.init.Blocks.AIR ? net.minecraft.init.Blocks.NETHER_WART_BLOCK.getDefaultState() : p;
    }

    @Override
    @SuppressWarnings("deprecation")
    public Material getMaterial(IBlockState state) {
        return primitive(state).getMaterial();
    }

    @Override
    public SoundType getSoundType(IBlockState state, World world, BlockPos pos, @Nullable Entity entity) {
        return primitive(state).getBlock().getSoundType(primitive(state), world, pos, entity);
    }

    @Override
    @SuppressWarnings("deprecation")
    public float getBlockHardness(IBlockState state, World world, BlockPos pos) {
        return primitive(state).getBlockHardness(world, pos);
    }

    @Override
    public float getExplosionResistance(World world, BlockPos pos, @Nullable Entity exploder, net.minecraft.world.Explosion explosion) {
        IBlockState p = primitive(world.getBlockState(pos));
        return p.getBlock().getExplosionResistance(world, pos, exploder, explosion);
    }

    @Override
    @Nullable
    public String getHarvestTool(IBlockState state) {
        return primitive(state).getBlock().getHarvestTool(primitive(state));
    }

    @Override
    public boolean isToolEffective(String type, IBlockState state) {
        return primitive(state).getBlock().isToolEffective(type, primitive(state));
    }

    // --- a solid block ------------------------------------------------------------------------------------------------

    @Override
    @SuppressWarnings("deprecation")
    public boolean isOpaqueCube(IBlockState state) {
        return true;
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean isFullCube(IBlockState state) {
        return true;
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getLightOpacity(IBlockState state) {
        return 255;
    }

    @Override
    public BlockRenderLayer getRenderLayer() {
        return BlockRenderLayer.SOLID;
    }

    @Override
    @SideOnly(Side.CLIENT)
    @SuppressWarnings("deprecation")
    public boolean shouldSideBeRendered(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
        BlockPos n = pos.offset(side);
        return !world.getBlockState(n).doesSideBlockRendering(world, n, side.getOpposite());
    }

    @Override
    public void addCollisionBoxToList(IBlockState state, World world, BlockPos pos, AxisAlignedBB entityBox, List<AxisAlignedBB> boxes,
            @Nullable Entity entity, boolean actual) {
        addCollisionBoxToList(pos, entityBox, boxes, FULL_BLOCK_AABB);
    }

    @Override
    public void onEntityCollision(World world, BlockPos pos, IBlockState state, Entity entity) {
    }

    @Override
    public void onFallenUpon(World world, BlockPos pos, Entity entity, float fallDistance) {
        entity.fall(fallDistance, 1.0F);
    }

    @Override
    public boolean isPassable(IBlockAccess world, BlockPos pos) {
        return false;
    }

    // --- drops: the wart block, as vanilla's ---------------------------------------------------------------------------

    @Override
    public List<ItemStack> getDrops(IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
        List<ItemStack> out = new ArrayList<ItemStack>();
        out.add(new ItemStack(primitive(state).getBlock()));
        return out;
    }

    @Override
    public void getDrops(NonNullList<ItemStack> drops, IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
        drops.add(new ItemStack(primitive(state).getBlock()));
    }

    @Override
    public boolean isShearable(ItemStack item, IBlockAccess world, BlockPos pos) {
        return false;
    }

    @Override
    public ItemStack getPickBlock(IBlockState state, net.minecraft.util.math.RayTraceResult target, World world, BlockPos pos, EntityPlayer player) {
        return new ItemStack(primitive(state).getBlock());
    }

    @Override
    public boolean canSilkHarvest(World world, BlockPos pos, IBlockState state, EntityPlayer player) {
        return false;
    }

    // --- life: Dynamic Trees' leaves, needing no light ------------------------------------------------------------------

    /** No light needed: the Nether has no sky light, and vanilla's hats grow in the dark. */
    @Override
    public boolean hasAdequateLight(IBlockState state, World world, ILeavesProperties properties, BlockPos pos) {
        return true;
    }

    /** Set while a wart block's random tick runs: wart it grows then is regrowth, not the fungus growing. */
    private static final ThreadLocal<Boolean> TICKING = new ThreadLocal<Boolean>();

    @Override
    protected void doTick(World world, BlockPos pos, IBlockState state, Random rand) {
        TICKING.set(Boolean.TRUE);
        try {
            super.doTick(world, pos, state, rand);
        } finally {
            TICKING.remove();
        }
    }

    /**
     * Vanilla's hats never regrow wart. Dynamic Trees' leaves refill a gap on almost any random tick of a neighbor; a
     * wart block's random tick refills one only 1 time in 16, so a broken hat comes back slowly. Wart the fungus grows
     * as its stem grows (a growth pulse) is not slowed. Decay is not slowed either.
     */
    @Override
    public boolean growLeavesIfLocationIsSuitable(World world, ILeavesProperties properties, BlockPos pos, int hydro) {
        if (TICKING.get() != null && world.rand.nextInt(16) != 0) {
            return false;
        }
        return super.growLeavesIfLocationIsSuitable(world, properties, pos, hydro);
    }

    /** Another family's leaves get no hydration from ours (as {@link BackportLeaves}). */
    @Override
    public ICell getHydrationCell(IBlockAccess world, BlockPos pos, IBlockState state, EnumFacing dir, ILeavesProperties asking) {
        if (asking.getTree() != getProperties(state).getTree()) {
            return CellNull.NULLCELL;
        }
        return super.getHydrationCell(world, pos, state, dir, asking);
    }

    @Override
    public Item getItemDropped(IBlockState state, Random rand, int fortune) {
        return Item.getItemFromBlock(primitive(state).getBlock());
    }

    @Override
    public int quantityDropped(Random random) {
        return 1;
    }

    @Override
    public boolean isLeaves(IBlockState state, IBlockAccess world, BlockPos pos) {
        return true;
    }

    /** Unused by Dynamic Trees for these; kept so {@link Block} subclasses agree. */
    @Override
    public boolean isFoliage(IBlockAccess world, BlockPos pos) {
        return false;
    }
}
