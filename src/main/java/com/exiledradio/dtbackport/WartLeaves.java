package com.exiledradio.dtbackport;

import com.ferreusveritas.dynamictrees.api.TreeHelper;
import com.ferreusveritas.dynamictrees.api.cells.CellNull;
import com.ferreusveritas.dynamictrees.api.cells.ICell;
import com.ferreusveritas.dynamictrees.api.treedata.ILeavesProperties;
import com.ferreusveritas.dynamictrees.blocks.BlockDynamicLeaves;
import com.ferreusveritas.dynamictrees.blocks.LeavesProperties;
import com.ferreusveritas.dynamictrees.util.SafeChunkBounds;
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
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * A huge fungus's hat as Dynamic Trees leaves that are otherwise a wart block: solid, opaque, the wart block's
 * hardness, sound, tool and drop, never burning, needing no light. Dynamic Trees fells them with their stem
 * ({@link FungusBranch}). A wart block cut off from every stem stays, as vanilla's do: it becomes the plain wart block.
 */
final class WartLeaves extends BlockDynamicLeaves {

    /**
     * How far through its hat a wart block looks for a stem before it counts as cut off: a hat's ring joins its stem at
     * few places, so a skirt block's way round the ring and up can be 20 blocks or more. A hat holds a few hundred
     * blocks at most, which bounds the search.
     */
    private static final int HOLD = 64;

    /** A wood's wart block as dynamic leaves: no light needed, never burning. */
    static final class Properties extends LeavesProperties {
        Properties(IBlockState wart) {
            super(wart, ItemStack.EMPTY, VanillaFoliageKit.INSTANCE);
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

        @Override
        public int getLightRequirement() {
            return 0;
        }

        @Override
        public int getSmotherLeavesMax() {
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

    // --- life: never spreads, never decays into nothing --------------------------------------------------------------

    @Override
    public boolean isLocationSuitableForNewLeaves(World world, ILeavesProperties properties, BlockPos pos) {
        return false;
    }

    @Override
    public boolean hasAdequateLight(IBlockState state, World world, ILeavesProperties properties, BlockPos pos) {
        return true;
    }

    @Override
    public void beginLeavesDecay(IBlockState state, World world, BlockPos pos) {
    }

    /**
     * Held while a stem of its fungus is reachable through the hat (its wart blocks and shroomlights, touching by a
     * face, an edge or a corner: vanilla's skirt often meets the cap above it only at an edge); cut off, it becomes the
     * plain wart block and stays, as vanilla's hats do.
     */
    @Override
    public int age(World world, BlockPos pos, IBlockState state, Random rand, SafeChunkBounds safeBounds) {
        if (held(world, pos, state)) {
            return state.getValue(HYDRO);
        }
        world.setBlockState(pos, primitive(state), 3);
        return -1;
    }

    private boolean held(World world, BlockPos start, IBlockState startState) {
        ILeavesProperties props = getProperties(startState);
        Set<BlockPos> seen = new HashSet<BlockPos>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<BlockPos>();
        java.util.Map<BlockPos, Integer> dist = new java.util.HashMap<BlockPos, Integer>();
        seen.add(start);
        queue.add(start);
        dist.put(start, 0);
        while (!queue.isEmpty()) {
            BlockPos p = queue.poll();
            int d = dist.get(p);
            for (BlockPos n : around(p)) {
                if (seen.contains(n) || !world.isBlockLoaded(n)) {
                    continue;
                }
                seen.add(n);
                IBlockState s = world.getBlockState(n);
                if (TreeHelper.isBranch(s) && TreeHelper.getBranch(s).getFamily() == props.getTree()) {
                    return true;
                }
                if (d + 1 < HOLD && (s.getBlock() instanceof WartLeaves && ((WartLeaves) s.getBlock()).getProperties(s) == props
                        || isShroomlight(s, props))) {
                    dist.put(n, d + 1);
                    queue.add(n);
                }
            }
        }
        return false;
    }

    /** The 26 blocks touching {@code p} by a face, an edge or a corner. */
    static BlockPos[] around(BlockPos p) {
        BlockPos[] out = new BlockPos[26];
        int i = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx != 0 || dy != 0 || dz != 0) {
                        out[i++] = p.add(dx, dy, dz);
                    }
                }
            }
        }
        return out;
    }

    private static boolean isShroomlight(IBlockState s, ILeavesProperties props) {
        for (Fungi.Wood w : Fungi.WOODS) {
            if (w.leaves == props) {
                return s.getBlock() == w.shroomlight;
            }
        }
        return false;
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
