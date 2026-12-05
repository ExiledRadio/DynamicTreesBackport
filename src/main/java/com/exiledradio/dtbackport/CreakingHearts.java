package com.exiledradio.dtbackport;

import com.exiledradio.trickytrialsbackport.palegarden.BlockCreakingHeart;
import com.exiledradio.trickytrialsbackport.palegarden.CreakingHeartHost;
import com.exiledradio.trickytrialsbackport.palegarden.TileCreakingHeart;
import com.ferreusveritas.dynamictrees.api.TreeHelper;
import com.ferreusveritas.dynamictrees.blocks.BlockBranch;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Enchantments;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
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
 * the night's heart and the day's are two blocks, swapped with the tile kept.
 *
 * <p>Felled, it drops as vanilla's heart does when broken ({@code blocks/creaking_heart}): itself if the feller's tool
 * has Silk Touch, otherwise 1-3 resin clumps (more with Fortune, at most 9), and a heart a tree grew gives the feller
 * 20-24 experience either way; its creaking crumbles. Modern Dynamic Trees ({@code CreakingHeartBranchBlock}) does the
 * same. Dynamic Trees fells from the cut block, so {@link Branches.Thick#futureBreak} keeps who cut for the heart.
 *
 * <p>Awake, it gives off Tricky Trials' glow light ({@code paleGarden.creakingHeartGlow}, Tricky Trials 1.2.1); the
 * awake heart's model names Tricky Trials' {@code creaking_heart_awake} texture, so it throbs as Tricky Trials' does.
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
        try {
            // Tricky Trials Backport 1.3.0+: resin from the heart's creaking sits flat on this tree's bark.
            com.exiledradio.trickytrialsbackport.resin.BlockResinClump.registerBark(CreakingHearts::bark);
        } catch (LinkageError e) {
            // An older Tricky Trials: its creaking grows no resin on a dynamic tree.
        }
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

    /** Tricky Trials' resin clump, which a felled heart drops without Silk Touch (none with resin off). */
    @Nullable
    static Item resinItem() {
        return ForgeRegistries.ITEMS.getValue(new ResourceLocation("trickytrialsbackport", "resin_clump"));
    }

    /**
     * Vanilla's {@code blocks/creaking_heart} and the natural heart's experience ({@code playerWillDestroy}) for a heart
     * taken down by {@code by} (null: rotted, blown up, or anything with no feller).
     */
    static void dropHeart(World world, BlockPos pos, @Nullable TileEntity tile, @Nullable EntityLivingBase by) {
        EntityPlayer player = by instanceof EntityPlayer ? (EntityPlayer) by : null;
        if (player != null && player.capabilities.isCreativeMode) {
            return;
        }
        ItemStack tool = by != null ? by.getHeldItemMainhand() : ItemStack.EMPTY;
        if (EnchantmentHelper.getEnchantmentLevel(Enchantments.SILK_TOUCH, tool) > 0) {
            Item heart = heartItem();
            if (heart != null) {
                Block.spawnAsEntity(world, pos, new ItemStack(heart));
            }
        } else {
            Item resin = resinItem();
            if (resin != null) {
                int fortune = EnchantmentHelper.getEnchantmentLevel(Enchantments.FORTUNE, tool);
                int count = 1 + world.rand.nextInt(3);
                if (fortune > 0) {
                    count += world.rand.nextInt(fortune + 1);
                }
                Block.spawnAsEntity(world, pos, new ItemStack(resin, Math.min(count, 9)));
            }
        }
        if (player != null && !player.isSpectator() && tile instanceof TileCreakingHeart && ((TileCreakingHeart) tile).isNatural()) {
            int xp = MathHelper.getInt(world.rand, 20, 24);
            while (xp > 0) {
                int orb = EntityXPOrb.getXPSplit(xp);
                xp -= orb;
                world.spawnEntity(new EntityXPOrb(world, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, orb));
            }
        }
    }

    /** Tricky Trials' creaking heart item, which a felled heart drops with Silk Touch. */
    @Nullable
    static Item heartItem() {
        Block b = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("trickytrialsbackport", "creaking_heart"));
        return b == null ? null : Item.getItemFromBlock(b);
    }

    /** A heart: a pale oak trunk block with the creaking heart's look and tile. */
    /**
     * The branch this wood belongs to, if it is the family's: a branch itself, or the muse of a trunk shell block round
     * a thick trunk. Null for anything else.
     */
    @Nullable
    static com.ferreusveritas.dynamictrees.blocks.BlockBranch ownWood(IBlockAccess world, BlockPos pos, IBlockState state,
            com.ferreusveritas.dynamictrees.trees.TreeFamily family) {
        com.ferreusveritas.dynamictrees.blocks.BlockBranch branch = TreeHelper.getBranch(state);
        if (branch != null) {
            return branch.getFamily() == family ? branch : null;
        }
        if (state.getBlock() instanceof com.ferreusveritas.dynamictrees.blocks.BlockTrunkShell) {
            com.ferreusveritas.dynamictrees.blocks.BlockTrunkShell.ShellMuse muse =
                    ((com.ferreusveritas.dynamictrees.blocks.BlockTrunkShell) state.getBlock()).getMuse(world, state, pos);
            com.ferreusveritas.dynamictrees.blocks.BlockBranch museBranch = muse == null ? null : TreeHelper.getBranch(muse.state);
            return museBranch != null && museBranch.getFamily() == family ? museBranch : null;
        }
        return null;
    }

    /**
     * Where pale oak bark holds a resin clump, for Tricky Trials' {@code ResinBark}: a whole log (radius 8) on any side,
     * flush (0); a shell block straight beside a thick trunk's center, on its side away from the center, where the
     * bark stands 24 - radius pixels back from the block's edge. Thinner branches, the corner shells (round bark) and
     * the tops and bottoms of shells hold none.
     */
    @Nullable
    static Integer bark(IBlockAccess world, BlockPos wood, IBlockState state, net.minecraft.util.EnumFacing side) {
        if (dormant == null) {
            return null;
        }
        com.ferreusveritas.dynamictrees.blocks.BlockBranch branch = TreeHelper.getBranch(state);
        if (branch != null) {
            return branch.getFamily() == dormant.getFamily() && branch.getRadius(state) == 8 ? 0 : null;
        }
        if (!(state.getBlock() instanceof com.ferreusveritas.dynamictrees.blocks.BlockTrunkShell)
                || side.getAxis() == net.minecraft.util.EnumFacing.Axis.Y) {
            return null;
        }
        com.ferreusveritas.dynamictrees.blocks.BlockTrunkShell.ShellMuse muse =
                ((com.ferreusveritas.dynamictrees.blocks.BlockTrunkShell) state.getBlock()).getMuse(world, state, wood);
        if (muse == null || ownWood(world, wood, state, dormant.getFamily()) == null
                || !muse.pos.offset(side).equals(wood)) {
            return null;
        }
        int inset = 24 - muse.getRadius();
        return inset >= 0 && inset <= 15 ? inset : null;
    }

    static final class Heart extends Branches.Thick implements CreakingHeartHost {

        private final boolean isAwake;

        Heart(String name, boolean isAwake) {
            super(name);
            this.isAwake = isAwake;
        }

        /** Tricky Trials' glow: its light when awake with {@code paleGarden.creakingHeartGlow} on, else none. */
        @Override
        @SuppressWarnings("deprecation")
        public int getLightValue(IBlockState state) {
            return heartLight(state);
        }

        /**
         * The world's light engine sees the glow; chunk rendering (a ChunkCache, never a World) sees none. A block that
         * gives off light is drawn without smooth lighting, flat-lit beside the smooth-lit logs above and below it, a
         * seam at both joints; drawn smooth, it takes its glow from the light it put round itself, as the logs do.
         */
        @Override
        public int getLightValue(IBlockState state, IBlockAccess world, BlockPos pos) {
            return world instanceof World ? heartLight(state) : 0;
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

        /**
         * Resin from its hurt creaking (Tricky Trials Backport 1.3.0's {@code ResinSpread}) walks through this pale
         * oak's wood: its branches, the hearts in it, and the shell blocks round its thick trunk. Where it settles is
         * up to {@link #bark}: vanilla's depth of 2, on whole logs and on the thick trunk's sides, drawn flat on the bark.
         */
        @Override
        public boolean resinWood(IBlockAccess world, BlockPos pos, IBlockState state) {
            return ownWood(world, pos, state, getFamily()) != null;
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
         * it drops as vanilla's does ({@link #dropHeart}). Turning from the night's heart to the day's is not this: the
         * tile stays.
         */
        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            if (world.getBlockState(pos).getBlock() instanceof CreakingHeartHost) {
                return;
            }
            TileEntity tile = world.getTileEntity(pos);
            if (!world.isRemote) {
                EntityLivingBase by = Branches.FELLER.get();
                if (tile instanceof TileCreakingHeart) {
                    ((TileCreakingHeart) tile).removed(by);
                }
                dropHeart(world, pos, tile, by);
            }
            super.breakBlock(world, pos, state);
        }
    }
}
