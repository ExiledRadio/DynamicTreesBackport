package com.exiledradio.dtbackport;

import com.exiledradio.trickytrialsbackport.palegarden.BlockCreakingHeart;
import com.exiledradio.trickytrialsbackport.palegarden.CreakingHeartHost;
import com.exiledradio.trickytrialsbackport.palegarden.TileCreakingHeart;
import com.ferreusveritas.dynamictrees.api.TreeHelper;
import com.ferreusveritas.dynamictrees.blocks.BlockBranch;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Random;

/**
 * The creaking heart in a dynamic pale oak's trunk (Tricky Trials Backport's {@code pale_oak_creaking}): one trunk
 * block is a heart, a pale oak branch that Tricky Trials treats as its creaking heart ({@link CreakingHeartHost}). It
 * carries the heart's tile, so it wakes at night, spawns its creaking and draws the creaking's trail back to this tree;
 * the night's heart and the day's are two blocks, swapped with the tile kept. Felled, it drops the heart with the wood.
 *
 * <p>Only made with Tricky Trials Backport installed (the pale oak needs it), so this class is the only one that names
 * Tricky Trials' classes.
 */
final class CreakingHearts {

    static Heart dormant;
    static Heart awake;

    private CreakingHearts() {
    }

    /** The two heart blocks, part of the pale oak family; their blocks go in {@code out} to be registered. */
    static void create(BackportFamily family, List<Block> out) {
        dormant = new Heart("creakingheartbranch", false);
        awake = new Heart("creakingheartawakebranch", true);
        for (Heart h : new Heart[] {dormant, awake}) {
            h.setFamily(family);
            family.addValidBranches(h);
            out.add(h);
            out.add(h.otherBlock);
        }
    }

    /**
     * Puts the heart in the trunk: a trunk log with the trunk going on above and below it, as vanilla's {@code
     * CreakingHeartDecorator} takes a log inside the trunk. @return true if it was placed
     */
    static boolean place(World world, Random random, BlockPos rootPos, List<BlockPos> trunk) {
        if (dormant == null || trunk.size() < 4) {
            return false;
        }
        // From the second log to the third from the top, so there is trunk above and below it; where the trunk is no
        // more than a block thick if it can (the heart is one block: a thicker trunk is Dynamic Trees' two-block pair).
        int span = Math.max(1, Math.min(4, trunk.size() - 3));
        int i = 1 + random.nextInt(span);
        for (int k = 1; k <= Math.max(span, trunk.size() - 3); k++) {
            IBlockState s = world.getBlockState(rootPos.add(trunk.get(k)));
            if (s.getBlock() instanceof BlockBranch && ((BlockBranch) s.getBlock()).getRadius(s) <= MAX_RADIUS) {
                i = k;
                break;
            }
        }
        BlockPos pos = rootPos.add(trunk.get(i));
        IBlockState here = world.getBlockState(pos);
        if (!(here.getBlock() instanceof BlockBranch) || !TreeHelper.isBranch(world.getBlockState(pos.up()))) {
            return false;
        }
        int radius = Math.min(MAX_RADIUS, ((BlockBranch) here.getBlock()).getRadius(here));
        Heart heart = BlockCreakingHeart.active(world) ? awake : dormant;
        world.setBlockState(pos, heart.getStateForRadius(radius), 2);
        TileEntity tile = world.getTileEntity(pos);
        if (tile instanceof TileCreakingHeart) {
            ((TileCreakingHeart) tile).setNatural(true);
        }
        return true;
    }

    /** The hearts' models: Dynamic Trees' thick branch with the heart's textures (the block and its pair, one model). */
    @net.minecraftforge.fml.relauncher.SideOnly(net.minecraftforge.fml.relauncher.Side.CLIENT)
    static void models() {
        for (Heart h : new Heart[] {dormant, awake}) {
            if (h != null) {
                net.minecraft.client.renderer.block.model.ModelResourceLocation model =
                        new net.minecraft.client.renderer.block.model.ModelResourceLocation(h.getRegistryName(), "normal");
                com.ferreusveritas.dynamictrees.api.client.ModelHelper.setGenericStateMapper(h, model);
                com.ferreusveritas.dynamictrees.api.client.ModelHelper.setGenericStateMapper(h.otherBlock, model);
            }
        }
    }

    /** The thickest a heart gets: past it Dynamic Trees' thick branch is its pair block, which is no heart. */
    static final int MAX_RADIUS = 16;

    /** Tricky Trials' creaking heart item, which a felled heart drops. */
    @Nullable
    static Item heartItem() {
        Block b = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("trickytrialsbackport", "creaking_heart"));
        return b == null ? null : Item.getItemFromBlock(b);
    }

    /** A heart: a pale oak trunk block with the creaking heart's look and tile. */
    static final class Heart extends Branches.Thick implements CreakingHeartHost {

        private final boolean isAwake;

        Heart(String name, boolean isAwake) {
            super(name);
            this.isAwake = isAwake;
        }

        /** Never thicker than {@link #MAX_RADIUS}, as the trunk thickens around it. */
        @Override
        public IBlockState getStateForRadius(int radius) {
            return super.getStateForRadius(Math.min(MAX_RADIUS, radius));
        }

        @Override
        public BlockCreakingHeart.State heartState(IBlockState state) {
            return this.isAwake ? BlockCreakingHeart.State.AWAKE : BlockCreakingHeart.State.DORMANT;
        }

        /** Awake by night, dormant otherwise; a heart in a living trunk is never uprooted-looking. */
        @Override
        public IBlockState withHeartState(IBlockState state, BlockCreakingHeart.State heart) {
            Heart to = heart == BlockCreakingHeart.State.AWAKE ? awake : dormant;
            return to == this ? state : to.getStateForRadius(getRadius(state));
        }

        /** The trunk goes on above it and below it (a branch, or the tree's rooty soil). */
        @Override
        public boolean hasRequiredLogs(IBlockState state, IBlockAccess world, BlockPos pos) {
            IBlockState below = world.getBlockState(pos.down());
            return TreeHelper.isBranch(world.getBlockState(pos.up())) && (TreeHelper.isBranch(below) || TreeHelper.isRooty(below));
        }

        @Override
        public boolean hasTileEntity(IBlockState state) {
            return true;
        }

        @Override
        public TileEntity createTileEntity(World world, IBlockState state) {
            return new TileCreakingHeart();
        }

        /**
         * Gone from the tree (felled, rotted, blown up): its creaking crumbles, as when vanilla's heart is broken, and
         * the heart drops. Turning from the night's heart to the day's is not this: the tile stays.
         */
        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            if (world.getBlockState(pos).getBlock() instanceof CreakingHeartHost) {
                return;
            }
            TileEntity tile = world.getTileEntity(pos);
            if (!world.isRemote) {
                if (tile instanceof TileCreakingHeart) {
                    ((TileCreakingHeart) tile).removed(null);
                }
                Item item = heartItem();
                if (item != null) {
                    spawnAsEntity(world, pos, new ItemStack(item));
                }
            }
            super.breakBlock(world, pos, state);
        }
    }
}
