package com.exiledradio.dtbackport;

import com.ferreusveritas.dynamictrees.api.IFullGenFeature;
import com.ferreusveritas.dynamictrees.api.IGenFeature;
import com.ferreusveritas.dynamictrees.api.IPostGrowFeature;
import com.ferreusveritas.dynamictrees.api.TreeHelper;
import com.ferreusveritas.dynamictrees.api.treedata.ILeavesProperties;
import com.ferreusveritas.dynamictrees.blocks.BlockDynamicLeaves;
import com.ferreusveritas.dynamictrees.items.Seed;
import com.ferreusveritas.dynamictrees.systems.DirtHelper;
import com.ferreusveritas.dynamictrees.systems.GrowSignal;
import com.ferreusveritas.dynamictrees.trees.Species;
import com.ferreusveritas.dynamictrees.util.SafeChunkBounds;
import com.ferreusveritas.dynamictrees.worldgen.JoCode;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * A backport tree's species. Its shape is a {@link Plan} from the vanilla trunk placer: generated trees are that plan
 * placed whole (as a JoCode); a growing tree's signals follow the plan for its root, one block a growth pulse, until
 * the skeleton and its twigs are complete. Its seed is the backport's own sapling.
 */
final class BackportSpecies extends Species {

    private static final boolean DEBUG = Boolean.getBoolean("dtb.debug");

    private final BackportFamily backportFamily;
    private final Trees.SpeciesDef def;
    private final Map<Long, Plan> plans = new LinkedHashMap<Long, Plan>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Plan> eldest) {
            return size() > 256;
        }
    };

    BackportSpecies(BackportFamily family, Trees.SpeciesDef def) {
        super(new ResourceLocation(DynamicTreesBackport.MOD_ID, def.name), family, Trees.leaves(family.def, def.leaves));
        this.backportFamily = family;
        this.def = def;
        for (Trees.LeavesDef l : family.def.leaves) {
            if (l.properties != getLeavesProperties()) {
                addValidLeavesBlocks(l.properties);
            }
        }
        setupStandardSeedDropping();
        if (family.def.darkOak) {
            darkOak();
            return;
        }
        // tapering, energy, up probability, lowest branch height, growth rate: the plan decides where to grow.
        setBasicGrowingParameters(family.def.tapering, 48.0F, 0, 0, family.def.growthRate);
        // Soil that lasts the whole plan: Dynamic Trees takes a point of soil life about once in this many growing
        // pulses, and a growth potion fills the soil once. At its default of 8 a mangrove spent its soil half grown.
        setSoilLongevity(family.def.family.equals("mangrove") ? 24 : 16);
        addGenFeature(new Generate(), IGenFeature.FULLGEN);
        addGenFeature(new Grown(), IGenFeature.POSTGROW);
    }

    /** The smallest Dynamic Trees circle a creaking pale oak generates as: its trunk then 12 or more thick. */
    private static final int CREAKING_RADIUS = 5;

    /** Whether this tree grows as Dynamic Trees' dark oak ({@link Trees.Def#darkOak}); asked from Species' constructor too. */
    boolean dark() {
        return ((BackportFamily) getFamily()).def.darkOak;
    }

    // --- Dynamic Trees' dark oak (TreeDarkOak.SpeciesDarkOak), the pale oak's growth ----------------------------------

    /** SpeciesDarkOak's constructor, less its apples and huge mushrooms (a pale oak has neither). */
    private void darkOak() {
        setBasicGrowingParameters(0.3F, 18.0F, 4, 6, 0.8F);
        setGrowthLogicKit(com.ferreusveritas.dynamictrees.api.TreeRegistry.findGrowthLogicKit("darkoak"));
        setSoilLongevity(14);
        envFactor(net.minecraftforge.common.BiomeDictionary.Type.COLD, 0.75F);
        envFactor(net.minecraftforge.common.BiomeDictionary.Type.HOT, 0.5F);
        envFactor(net.minecraftforge.common.BiomeDictionary.Type.DRY, 0.25F);
        envFactor(net.minecraftforge.common.BiomeDictionary.Type.MUSHROOM, 1.25F);
        addGenFeature(new com.ferreusveritas.dynamictrees.systems.featuregen.FeatureGenClearVolume(6));
        // After Dynamic Trees' clearing: the garden's hanging moss and vines where the crown goes.
        addGenFeature(new ClearVegetation());
        // First of the post-generation features, so the moss decorator never hangs moss under a leaf that is going.
        addGenFeature(new SettleLeaves(), IGenFeature.POSTGEN);
        addGenFeature(new com.ferreusveritas.dynamictrees.systems.featuregen.FeatureGenFlareBottom());
        addGenFeature(new com.ferreusveritas.dynamictrees.systems.featuregen.FeatureGenMound(5));
        addGenFeature(new VegetationRoots(13).setScaler((inRadius, trunkRadius) -> {
            float scale = net.minecraft.util.math.MathHelper.clamp(trunkRadius >= 13 ? trunkRadius / 24.0F : 0.0F, 0.0F, 1.0F);
            return (int) (inRadius * scale);
        }));
        addGenFeature(new DarkOakDecor(), IGenFeature.POSTGEN);
        addGenFeature(new DarkOakDecor(), IGenFeature.POSTGROW);
    }

    @Override
    public boolean isBiomePerfect(Biome biome) {
        return dark() ? biome.getRegistryName() != null && biome.getRegistryName().toString().equals("trickytrialsbackport:pale_garden")
                : super.isBiomePerfect(biome);
    }

    @Override
    public float getEnergy(World world, BlockPos pos) {
        return dark() ? super.getEnergy(world, pos) * biomeSuitability(world, pos) : super.getEnergy(world, pos);
    }

    @Override
    public float getGrowthRate(World world, BlockPos pos) {
        return dark() ? super.getGrowthRate(world, pos) * biomeSuitability(world, pos) : super.getGrowthRate(world, pos);
    }

    @Override
    public boolean isThick() {
        return dark() || mega() || super.isThick();
    }

    /** A huge crimson or warped fungus. */
    boolean isFungus() {
        return this.backportFamily.def.fungus;
    }

    /** A thick fungus (vanilla's 3x3 stem): Dynamic Trees' thick trunk. */
    boolean mega() {
        return this.def != null && this.def.name.startsWith("mega");
    }

    @Override
    public com.ferreusveritas.dynamictrees.blocks.BlockRooty getRootyBlock(World world, BlockPos rootPos) {
        Trees.Def d = ((BackportFamily) getFamily()).def;
        if (d.fungus && d.rooty != null) {
            return getRequiresTileEntity(world, rootPos) ? d.rootySpecies : d.rooty;
        }
        return super.getRootyBlock(world, rootPos);
    }

    /** As the dark oak rots: a thick dead stump in the shade becomes a red mushroom on podzol. */
    @Override
    public boolean rot(World world, BlockPos pos, int neighborCount, int radius, Random random, boolean rapid) {
        if (!super.rot(world, pos, neighborCount, radius, random, rapid)) {
            return false;
        }
        if (dark() && radius > 2 && TreeHelper.isRooty(world.getBlockState(pos.down()))
                && world.getLightFor(net.minecraft.world.EnumSkyBlock.SKY, pos) < 6) {
            world.setBlockState(pos, Blocks.RED_MUSHROOM.getDefaultState());
            world.setBlockState(pos.down(), Blocks.DIRT.getDefaultState().withProperty(net.minecraft.block.BlockDirt.VARIANT,
                    net.minecraft.block.BlockDirt.DirtType.PODZOL));
        }
        // Modern Dynamic Trees' azalea (its rot_soil feature): when the trunk's base rots away, an old azalea dead of
        // age, its soil is left as podzol, not dirt. Not vanilla's (DTBConfig.azalea.podzol).
        if (DTBConfig.azalea.podzol && this.backportFamily.def.family.equals("azalea") && TreeHelper.isRooty(world.getBlockState(pos.down()))) {
            world.setBlockState(pos.down(), Blocks.DIRT.getDefaultState().withProperty(net.minecraft.block.BlockDirt.VARIANT,
                    net.minecraft.block.BlockDirt.DirtType.PODZOL));
        }
        return true;
    }

    /**
     * Dynamic Trees places a generated tree's branches and leaves only where the block is replaceable: in a pale garden
     * the neighbors' hanging moss (and any vine) hangs where this crown goes and would cut it short. It gives way, as
     * vanilla trees grow through it; the ground's moss carpets and plants stay (the trunk's own spot Dynamic Trees clears).
     */
    private static final class ClearVegetation implements com.ferreusveritas.dynamictrees.api.IPreGenFeature {
        @Override
        public BlockPos preGeneration(World world, BlockPos rootPos, Species species, int radius, EnumFacing facing, SafeChunkBounds bounds,
                JoCode joCode) {
            int height = species.getWorldGenLeafMapHeight();
            for (BlockPos.MutableBlockPos p : BlockPos.getAllInBoxMutable(rootPos.add(-radius, 2, -radius), rootPos.add(radius, height, radius))) {
                if (!bounds.inBounds(p, true) || world.isAirBlock(p)) {
                    continue;
                }
                IBlockState s = world.getBlockState(p);
                if (s.getMaterial() != Material.LEAVES && !(s.getBlock() instanceof net.minecraft.block.BlockDoublePlant)
                        && !s.getBlock().isReplaceable(world, p) && Canopy.replaceableByTrees(world, p, s)
                        && !world.getBlockState(p.down()).isSideSolid(world, p.down(), EnumFacing.UP)) {
                    world.setBlockState(p, Blocks.AIR.getDefaultState(), 2);
                    // The strand's lower end, below the cleared box (or on a column cleared top down), would hang from
                    // nothing: a hanging strand goes whole, as vanilla's breaks block by block from the top.
                    for (BlockPos q = p.down(); world.getBlockState(q).getBlock() == s.getBlock(); q = q.down()) {
                        world.setBlockState(q, Blocks.AIR.getDefaultState(), 2);
                    }
                }
            }
            return rootPos;
        }
    }

    /**
     * Dynamic Trees' worldgen ages a new tree's leaves three times ({@code TreeHelper.ageVolume}), and a leaf that dies
     * there does not put its neighbors back in the queue: a neighbor already settled keeps the hydro the dead leaf gave
     * it. In a pale garden many cluster cells are taken (the slope, a neighbor's trunk or limb, its leaves), so leaves
     * die in those passes and leave 1-hydro leaves standing alone or in twos, cut off from every branch. Dynamic Trees
     * would only take them on a random tick, long after. Here the tree's leaves are settled to the end, as their random
     * ticks would: each leaf the dark oak's cell solver gives 0 goes, and its neighbors are asked again.
     */
    private final class SettleLeaves implements com.ferreusveritas.dynamictrees.api.IPostGenFeature {
        @Override
        public boolean postGeneration(World world, BlockPos rootPos, Species species, Biome biome, int radius, List<BlockPos> endPoints,
                SafeChunkBounds bounds, IBlockState initialDirtState) {
            if (endPoints.isEmpty()) {
                return false;
            }
            ILeavesProperties props = species.getLeavesProperties();
            int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE;
            int x1 = Integer.MIN_VALUE, y1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
            for (BlockPos e : endPoints) {
                x0 = Math.min(x0, e.getX());
                y0 = Math.min(y0, e.getY());
                z0 = Math.min(z0, e.getZ());
                x1 = Math.max(x1, e.getX());
                y1 = Math.max(y1, e.getY());
                z1 = Math.max(z1, e.getZ());
            }
            // The dark oak's leaf cluster reaches 3 out and 3 up from an end, 1 down; one more all round.
            java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<BlockPos>();
            java.util.Set<BlockPos> queued = new java.util.HashSet<BlockPos>();
            for (BlockPos p : BlockPos.getAllInBox(new BlockPos(x0 - 4, y0 - 2, z0 - 4), new BlockPos(x1 + 4, y1 + 4, z1 + 4))) {
                if (bounds.inBounds(p, false) && ours(world.getBlockState(p), props)) {
                    queue.add(p);
                    queued.add(p);
                }
            }
            int budget = queue.size() * 8;
            while (!queue.isEmpty() && budget-- > 0) {
                BlockPos p = queue.poll();
                queued.remove(p);
                IBlockState state = world.getBlockState(p);
                if (!ours(state, props)) {
                    continue;
                }
                int hydro = ((BlockDynamicLeaves) state.getBlock()).getHydrationLevelFromNeighbors(world, p, props);
                if (hydro == state.getValue(BlockDynamicLeaves.HYDRO)) {
                    continue;
                }
                // A leaf that goes tells its neighbors (flag 1): hanging moss under it falls, as when a leaf decays.
                world.setBlockState(p, hydro == 0 ? Blocks.AIR.getDefaultState() : props.getDynamicLeavesState(hydro), hydro == 0 ? 3 : 2);
                for (EnumFacing f : EnumFacing.VALUES) {
                    BlockPos n = p.offset(f);
                    if (bounds.inBounds(n, false) && !queued.contains(n) && ours(world.getBlockState(n), props)) {
                        queue.add(n);
                        queued.add(n);
                    }
                }
            }
            return true;
        }

        private boolean ours(IBlockState state, ILeavesProperties props) {
            return state.getBlock() instanceof BlockDynamicLeaves
                    && ((BlockDynamicLeaves) state.getBlock()).getProperties(state).getTree() == props.getTree();
        }
    }

    /**
     * The pale oak's own: the garden's pale moss on the tree (TT's {@code PaleMossDecorator}), on a generated tree now
     * and on a grown one once its trunk is thick; and a creaking pale oak's heart in its trunk.
     */
    private final class DarkOakDecor implements com.ferreusveritas.dynamictrees.api.IPostGenFeature, IPostGrowFeature {
        @Override
        public boolean postGeneration(World world, BlockPos rootPos, Species species, Biome biome, int radius, List<BlockPos> endPoints,
                SafeChunkBounds bounds, IBlockState initialDirtState) {
            List<BlockPos> logs = treeLogs(world, rootPos);
            Decorators.decorate(world, world.rand, BackportSpecies.this.backportFamily.def.family, rootPos, logs,
                    BackportSpecies.this.backportFamily.def.leaves, 2);
            if (BackportSpecies.this.def.name.equals("creakingpaleoak")) {
                CreakingHearts.place(world, world.rand, rootPos, trunk(world, rootPos));
            }
            tidy(world, rootPos, bounds, 2);
            return true;
        }

        @Override
        public boolean postGrow(World world, BlockPos rootPos, BlockPos treePos, Species species, int soilLife, boolean natural) {
            // Dynamic Trees grows the pale oak itself (no plan to tell a change by): a tidy every sixteenth pulse.
            if (GrowthStages.tidyOnGrowth && (GrowthStages.tidyEveryPulse || (BackportSpecies.this.pulses.merge(rootPos.toLong(), 1, Integer::sum) & 15) == 0)) {
                tidy(world, rootPos, SafeChunkBounds.ANY, 3, null);
            }
            IBlockState base = world.getBlockState(treePos);
            if (!(base.getBlock() instanceof com.ferreusveritas.dynamictrees.blocks.BlockBranch)
                    || ((com.ferreusveritas.dynamictrees.blocks.BlockBranch) base.getBlock()).getRadius(base) < GROWN_RADIUS
                    || !BackportSpecies.this.decorated.add(rootPos.toLong())) {
                return true;
            }
            List<BlockPos> logs = treeLogs(world, rootPos);
            String family = BackportSpecies.this.backportFamily.def.family;
            if (!Decorators.decorated(world, family, rootPos, logs, 3)) {
                Decorators.decorate(world, new Random(world.getSeed() ^ rootPos.toLong() ^ 0x64656372L), family, rootPos, logs,
                        BackportSpecies.this.backportFamily.def.leaves, 3);
            }
            return true;
        }
    }

    /** A grown pale oak's trunk is this thick at the base (a dark oak's grows to about 13-16). */
    private static final int GROWN_RADIUS = 11;

    /** The tree's branches (relative to its root): through its own family's branches, up from the root. */
    private List<BlockPos> treeLogs(World world, BlockPos rootPos) {
        List<BlockPos> out = new java.util.ArrayList<BlockPos>();
        java.util.Set<BlockPos> seen = new java.util.HashSet<BlockPos>();
        java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<BlockPos>();
        queue.add(rootPos.up());
        seen.add(rootPos.up());
        while (!queue.isEmpty() && out.size() < 4096) {
            BlockPos at = queue.poll();
            com.ferreusveritas.dynamictrees.blocks.BlockBranch branch = TreeHelper.getBranch(world.getBlockState(at));
            if (branch == null || branch.getFamily() != getFamily()) {
                continue;
            }
            out.add(at.subtract(rootPos));
            for (EnumFacing f : EnumFacing.VALUES) {
                BlockPos n = at.offset(f);
                if (n.getY() > rootPos.getY() && Math.abs(n.getX() - rootPos.getX()) <= 16 && Math.abs(n.getZ() - rootPos.getZ()) <= 16
                        && world.isBlockLoaded(n) && seen.add(n)) {
                    queue.add(n);
                }
            }
        }
        return out;
    }

    /** The trunk (relative to the root): straight up from the root while it is the tree's branch. */
    private List<BlockPos> trunk(World world, BlockPos rootPos) {
        List<BlockPos> out = new java.util.ArrayList<BlockPos>();
        for (BlockPos at = rootPos.up(); TreeHelper.isBranch(world.getBlockState(at)) && out.size() < 64; at = at.up()) {
            out.add(at.subtract(rootPos));
        }
        return out;
    }

    // --- Dynamic Trees' worldgen in water ----------------------------------------------------------------

    /**
     * Dynamic Trees' worldgen finds the ground at a water's surface. A mangrove stands on the floor under it, up to two
     * deep as the swamp's trees grow (vanilla's surface_water_depth_filter): the floor, or null where the water is
     * deeper; any other tree keeps the spot.
     */
    @Nullable
    private BlockPos floorUnderWater(World world, BlockPos pos) {
        if (!this.backportFamily.def.throughWater || !water(world, pos)) {
            return pos;
        }
        BlockPos p = pos;
        int depth = 0;
        while (water(world, p) && depth <= 2) {
            p = p.down();
            depth++;
        }
        return water(world, p) ? null : p;
    }

    @Override
    public boolean isAcceptableSoilForWorldgen(World world, BlockPos pos, IBlockState soil) {
        BlockPos floor = floorUnderWater(world, pos);
        if (floor == null) {
            return false;
        }
        IBlockState ground = floor == pos ? soil : world.getBlockState(floor);
        // A refused spot is a static tree where a backport grows this one (C&C's azalea on a pale garden's beach).
        return super.isAcceptableSoilForWorldgen(world, floor, ground)
                || DirtHelper.isSoilAcceptable(ground.getBlock(), DirtHelper.getSoilFlags(this.backportFamily.def.worldgenSoils));
    }

    @Override
    public boolean generate(World world, BlockPos rootPos, Biome biome, Random random, int radius, SafeChunkBounds bounds) {
        if (this.backportFamily.def.fungus) {
            return generateFungus(world, rootPos, biome, random, radius, bounds);
        }
        // A creaking heart sits in a grown pale oak's trunk: a creaking pale oak is never one of Dynamic Trees' small ones.
        if (dark() && this.def.name.equals("creakingpaleoak")) {
            radius = Math.max(radius, CREAKING_RADIUS);
        }
        BlockPos floor = floorUnderWater(world, rootPos);
        return floor != null && super.generate(world, floor, biome, random, radius, bounds);
    }

    /**
     * A fungus where Nether Update Backport puts one (Backport Core's {@code DynamicTrees.grow}). Bone meal hands over
     * the world's own random ({@code ItemDye.applyBonemeal}): then the fungus becomes a young one that grows on, as a
     * sapling does, the thick one where four fungi stand in a 2x2. A forest's (any other random) generates as Dynamic
     * Trees generates its trees, at a growth stage, thick at vanilla's 6%.
     */
    private boolean generateFungus(World world, BlockPos rootPos, Biome biome, Random random, int radius, SafeChunkBounds bounds) {
        Trees.Def d = this.backportFamily.def;
        BlockPos at = rootPos.up();
        BackportSpecies mega = d.species.get(1).species;
        if (random == world.rand) {
            Block fungus = Trees.block(d.owner, d.saplings.get(0));
            BlockPos corner = fungus == null ? null : fungusTwoByTwo(world, at, fungus);
            if (corner != null) {
                return mega.plant(world, corner, fungus);
            }
            return plant(world, at, null);
        }
        // Where the nether's forests are placed on Dynamic Trees' circles (FungusForests), Nether Update Backport's own
        // generated spots grow nothing: the spot counts as grown, so no static fungus goes in its place either.
        if (!FungusForests.placing() && FungusForests.places(world)) {
            return true;
        }
        if (FungusForests.STATIC && !FungusForests.placing()) {
            return false;
        }
        if (!mega() && new Random(world.getSeed() ^ rootPos.toLong() * 0x9E3779B97F4A7C15L ^ 0x6d656761L).nextFloat() < 0.06F
                && mega.footRoom(world, rootPos, bounds)) {
            return mega.generate(world, rootPos, biome, random, Math.max(radius, 6), bounds);
        }
        return super.generate(world, rootPos, biome, random, radius, bounds);
    }

    /** A thick fungus widens over its lowest logs: without room for those (a ledge, a slot, a wall) an ordinary one stands there. */
    private static final int FOOT = 4;

    private boolean footRoom(World world, BlockPos rootPos, SafeChunkBounds bounds) {
        for (int y = 1; y <= FOOT; y++) {
            BlockPos at = rootPos.up(y);
            if (bounds.inBounds(at.add(1, 0, 1), true) && bounds.inBounds(at.add(-1, 0, -1), true) && !shellRoom(world, at)) {
                return false;
            }
        }
        return true;
    }

    /** {@code TreeGrower}'s 2x2 search for four fungi: the north-west corner, or null. */
    @Nullable
    private static BlockPos fungusTwoByTwo(World world, BlockPos pos, Block fungus) {
        for (int i = 0; i >= -1; i--) {
            for (int j = 0; j >= -1; j--) {
                BlockPos c = pos.add(i, 0, j);
                if (world.getBlockState(c).getBlock() == fungus && world.getBlockState(c.east()).getBlock() == fungus
                        && world.getBlockState(c.south()).getBlock() == fungus && world.getBlockState(c.south().east()).getBlock() == fungus) {
                    return c;
                }
            }
        }
        return null;
    }

    // --- soil and seed ------------------------------------------------------------------------------

    @Override
    protected void setStandardSoils() {
        // A fungus grows on its own nylium only, as vanilla's (#nylium of its wood).
        if (((BackportFamily) this.treeFamily).def.fungus) {
            addAcceptableSoils(Trees.nyliumSoil(((BackportFamily) this.treeFamily).def));
            return;
        }
        // Mud, moss, rooted dirt and pale moss are dirt to every tree ({@link Trees#soils}); clay is the mangrove's own.
        addAcceptableSoils("dirtlike");
        if (((BackportFamily) this.treeFamily).def.throughWater) {
            addAcceptableSoils(Trees.MANGROVE_SOIL);
        }
        // An azalea grows where vanilla's does (#azalea_grows_on: sand, terracotta, snow), from a seed as from worldgen.
        if (((BackportFamily) this.treeFamily).def.worldgenSoils.length > 0) {
            addAcceptableSoils(((BackportFamily) this.treeFamily).def.worldgenSoils);
        }
    }

    @Override
    public void addJoCodes() {
        // The dark oak's recorded trees; others' shapes come from the vanilla trunk placers (Plan).
        if (dark()) {
            this.joCodeStore.addCodesFromFile(this, "assets/dynamictrees/trees/darkoak.txt");
        }
    }

    /** One seed per tree, the common species' ({@link BackportFamily}); the tall mangrove and the other poplars drop it too. */
    @Override
    public ItemStack getSeedStack(int qty) {
        Species common = getFamily().getCommonSpecies();
        return common == this ? super.getSeedStack(qty) : common.getSeedStack(qty);
    }

    @Override
    public Seed getSeed() {
        Species common = getFamily().getCommonSpecies();
        return common == this ? super.getSeed() : common.getSeed();
    }

    /**
     * The seed plants one of the tree's species, as the backport's sapling grows one: a mangrove is tall 85% of the
     * time, a poplar one of the three colors. Drawn from the spot, not the world's random, so the client (which plants
     * the seed too, as it predicts) and the server pick the same one and a sapling never changes color.
     */
    @Override
    public boolean plantSapling(World world, BlockPos pos) {
        BackportSpecies chosen = this;
        if (getFamily().getCommonSpecies() == this && this.backportFamily.def.species.size() > 1) {
            Random spot = new Random(pos.toLong() * 0x9E3779B97F4A7C15L ^ 0x7365656473L);
            chosen = this.backportFamily.def.species.get(Trees.speciesIndex(this.backportFamily.def, spot)).species;
        }
        return chosen.plantOwnSapling(world, pos);
    }

    private boolean plantOwnSapling(World world, BlockPos pos) {
        if (this.backportFamily.def.throughWater && water(world, pos)) {
            return plantPropagule(world, pos);
        }
        return super.plantSapling(world, pos);
    }

    /**
     * Under water a mangrove seed plants a dynamic sapling that holds the water ({@link WetSapling}), as vanilla's
     * propagule grows on the swamp's floor; Dynamic Trees' own sapling cannot stand in water. Without it, Wild Update
     * Backport's propagule, which grows into this tree ({@link Trees#sapling}).
     */
    private boolean plantPropagule(World world, BlockPos pos) {
        if (WetSapling.block != null) {
            return world.getBlockState(pos).getMaterial() == Material.WATER && WetSapling.block.plant(world, pos, this);
        }
        Block propagule = Trees.block(Trees.WU, "mangrove_propagule");
        BlockPos below = pos.down();
        if (propagule == null || !isAcceptableSoil(world, below, world.getBlockState(below))) {
            return false;
        }
        IBlockState state = propagule.getDefaultState();
        if (!propagule.canPlaceBlockAt(world, pos) && !(propagule instanceof net.minecraft.block.BlockBush
                && ((net.minecraft.block.BlockBush) propagule).canBlockStay(world, pos, state))) {
            return false;
        }
        boolean placed = com.exiledradio.backportcore.waterlog.Waterlogging.placeWithWater(world, pos, state, 3)
                || world.getBlockState(pos).getBlock() == propagule;
        if (placed) {
            SeededPropagules.add(world, pos);
        }
        return placed;
    }

    /** A dynamic sapling grows into this tree as the backport's sapling does ({@link #plant}). */
    @Override
    public boolean transitionToTree(World world, BlockPos pos) {
        // A fungus grows only with bone meal, as vanilla's (and modern Dynamic Trees' fungus saplings): never on a tick.
        if (this.backportFamily.def.fungus) {
            BlockPos meal = Trees.BONEMEAL.get();
            Trees.BONEMEAL.remove();
            if (meal == null || !meal.equals(pos)) {
                return false;
            }
        }
        if (dark()) {
            return super.transitionToTree(world, pos);
        }
        // A mangrove grows up through the water over it.
        return (world.isAirBlock(pos.up()) || this.backportFamily.def.throughWater && water(world, pos.up())) && plant(world, pos, null);
    }

    // --- growth ---------------------------------------------------------------------------------------

    @Override
    public int getLowestBranchHeight(World world, BlockPos pos) {
        return dark() ? (int) (super.getLowestBranchHeight(world, pos) * biomeSuitability(world, pos)) : 0;
    }

    /** The vanilla trunk placer's logs, then Dynamic Trees-style twigs off its limbs. */
    private Plan buildPlan(Random random) {
        Plan plan = this.def.shape.build(random);
        // A fungus is its stem and ribs only: no twigs off its stem.
        if (this.backportFamily.def.fungus) {
            return plan;
        }
        // Twigs, then twigs off those, twice: Dynamic Trees' branching is about three levels deep.
        plan.limbTwigs(random, this.backportFamily.def.twigChance, this.backportFamily.def.twigLength);
        plan.limbTwigs(random, this.backportFamily.def.twigChance * 0.8F, this.backportFamily.def.twigLength);
        plan.limbTwigs(random, this.backportFamily.def.twigChance * 0.6F, this.backportFamily.def.twigLength);
        // A long bare limb, away from the crown: short twigs off it, each ending in Dynamic Trees' leaves.
        plan.bareLimbTwigs(random);
        return plan;
    }

    /** The same plan every time for a tree: from the world seed and the tree's root. */
    Plan planFor(World world, BlockPos root) {
        long key = root.toLong();
        Plan plan = this.plans.get(key);
        if (plan == null) {
            long seed = world.getSeed() ^ key * 0x9E3779B97F4A7C15L ^ getRegistryName().hashCode();
            plan = buildPlan(new Random(seed));
            this.plans.put(key, plan);
        }
        return plan;
    }

    @Override
    protected int[] customDirectionManipulation(World world, BlockPos pos, int radius, GrowSignal signal, int[] probMap) {
        if (dark()) {
            return super.customDirectionManipulation(world, pos, radius, signal, probMap);
        }
        Plan plan = planFor(world, signal.rootPos);
        List<EnumFacing> next = plan.next(signal.delta);
        if (DEBUG) {
            DynamicTreesBackport.LOGGER.info("dtb {} at {} delta {} dir {} energy {} next {}", getRegistryName(), pos, signal.delta,
                    signal.dir, signal.energy, next);
        }
        Arrays.fill(probMap, 0);
        if (next != null && !next.isEmpty()) {
            // Never a new log touching wood other than the log it grows from: Dynamic Trees joins touching branches, and
            // a loop in the network overflows its analysis, which breaks a log (seen: a generated tree, built by
            // worldgen's draws, then grown on by this plan, lost its trunk's base). The plan itself never touches.
            List<EnumFacing> open = new java.util.ArrayList<EnumFacing>(next.size());
            for (EnumFacing f : next) {
                if (!touchesOtherWood(world, pos, pos.offset(f))) {
                    open.add(f);
                }
            }
            next = open;
        }
        if (next == null || next.isEmpty()) {
            // A tip (or off the plan): the signal goes back down and ends; the tree grows no further here.
            probMap[signal.dir.getOpposite().getIndex()] = 1;
            signal.energy = 0.0F;
            return probMap;
        }
        for (EnumFacing f : next) {
            probMap[f.getIndex()] = 1;
        }
        return probMap;
    }

    /** A new log at {@code to} (not wood yet) would touch a branch other than {@code from}, closing a loop. */
    static boolean touchesOtherWood(World world, BlockPos from, BlockPos to) {
        if (TreeHelper.isBranch(world.getBlockState(to))) {
            return false;
        }
        for (EnumFacing f : EnumFacing.VALUES) {
            BlockPos n = to.offset(f);
            if (!n.equals(from) && TreeHelper.isBranch(world.getBlockState(n))) {
                return true;
            }
        }
        return false;
    }

    /** One missing planned log beside its grown parent, nearest the root first, placed thin. */
    private void finishTwig(World world, BlockPos rootPos, Plan plan) {
        java.util.Map<BlockPos, Integer> depth = plan.depths();
        java.util.List<BlockPos> logs = new java.util.ArrayList<BlockPos>(plan.logs());
        logs.sort((a, b) -> depth.get(a) - depth.get(b));
        for (BlockPos rel : logs) {
            BlockPos at = rootPos.add(rel);
            if (TreeHelper.isBranch(world.getBlockState(at))) {
                continue;
            }
            for (EnumFacing f : EnumFacing.VALUES) {
                BlockPos parent = rel.offset(f);
                java.util.List<EnumFacing> next = plan.next(parent);
                if (next != null && next.contains(f.getOpposite()) && TreeHelper.isBranch(world.getBlockState(rootPos.add(parent)))) {
                    IBlockState here = world.getBlockState(at);
                    if ((placeable(world, at) || TreeHelper.isLeaves(here)) && !touchesOtherWood(world, rootPos.add(parent), at)) {
                        branchKeepingWater(world, at, 1, 3);
                        // In leaves, as a growing tip is.
                        IBlockState leaf = getLeavesProperties().getDynamicLeavesState();
                        for (EnumFacing g : EnumFacing.VALUES) {
                            if (g != f && world.isAirBlock(at.offset(g))) {
                                world.setBlockState(at.offset(g), leaf, 3);
                            }
                        }
                        return;
                    }
                }
            }
        }
    }

    /**
     * A sapling becomes this tree: a one-thick branch where it stood (and up through water, for a propagule), leaves
     * above, rooty soil below. The 2x2 of a pale oak gives up its other three saplings.
     */
    boolean plant(World world, BlockPos pos, @Nullable Block twoByTwo) {
        BlockPos root = pos.down();
        if (!isAcceptableSoil(world, root, world.getBlockState(root))) {
            return false;
        }
        if (twoByTwo != null) {
            for (BlockPos p : new BlockPos[] {pos.east(), pos.south(), pos.south().east()}) {
                if (world.getBlockState(p).getBlock() == twoByTwo) {
                    world.setBlockState(p, Blocks.AIR.getDefaultState(), 3);
                }
            }
        }
        int thickness = (int) getFamily().getPrimaryThickness();
        branchKeepingWater(world, pos, thickness, 3);
        BlockPos at = pos.up();
        Plan plan = planFor(world, root);
        if (this.backportFamily.def.throughWater) {
            while (water(world, at) && plan.has(at.subtract(root)) && at.getY() - pos.getY() < 12) {
                branchKeepingWater(world, at, thickness, 3);
                at = at.up();
            }
        }
        if (world.getBlockState(at).getBlock().isReplaceable(world, at) && !water(world, at)) {
            world.setBlockState(at, getLeavesProperties().getDynamicLeavesState());
        }
        placeRootyDirtBlock(world, root, 15);
        // A bone-mealed vanilla azalea turns the dirt under it to rooted dirt (AZALEA_TREE's forceDirt); here the rooty
        // soil is that block, so the dirt under it, as a generated one has. Hanging roots are worldgen's only (the root
        // system over a lush cave, Caves & Cliffs Backport's), never from bone meal.
        if (this.backportFamily.def.family.equals("azalea")) {
            Block rooted = Trees.block(Trees.CC, "rooted_dirt");
            IBlockState below = world.getBlockState(root.down());
            if (rooted != null && (below.getBlock() == Blocks.DIRT || below.getBlock() == Blocks.GRASS)) {
                world.setBlockState(root.down(), rooted.getDefaultState(), 3);
            }
        }
        return true;
    }

    /**
     * A branch here; the mangrove's keeps the water that was there (its branch block holds water, {@link Branches.Wet}),
     * as vanilla's mangrove logs stand waterlogged in the swamp.
     */
    void branchKeepingWater(World world, BlockPos pos, int radius, int flags) {
        boolean wet = this.backportFamily.def.throughWater
                && (water(world, pos) || com.exiledradio.backportcore.waterlog.Waterlogging.hasWater(world, pos));
        getFamily().getDynamicBranch().setRadius(world, pos, radius, null, flags);
        if (wet && TreeHelper.isBranch(world.getBlockState(pos))) {
            com.exiledradio.backportcore.waterlog.Waterlogging.setWater(world, pos, true, flags & 2);
        }
    }

    private static boolean water(World world, BlockPos pos) {
        return world.getBlockState(pos).getMaterial() == Material.WATER;
    }

    // --- world generation -----------------------------------------------------------------------------

    /** JoCode over instructions built from a plan. */
    private static final class PlanCode extends JoCode {
        PlanCode(byte[] instructions) {
            super("");
            this.instructions = instructions;
        }

        /** A limb stops before it would touch another tree's branch (which would join the two networks). */
        @Override
        protected boolean setBlockForGeneration(World world, Species species, BlockPos pos, EnumFacing dir, boolean careful) {
            if (DEBUG) {
                DynamicTreesBackport.LOGGER.info("dtb gen {} at {} dir {}: replaceable {} clear {} state {}", species.getRegistryName(), pos, dir,
                        world.getBlockState(pos).getBlock().isReplaceable(world, pos), isClearOfNearbyBranches(world, pos, dir.getOpposite()),
                        world.getBlockState(pos));
            }
            if (placeable(world, pos) && isClearOfNearbyBranches(world, pos, dir.getOpposite())) {
                ((BackportSpecies) species).branchKeepingWater(world, pos, (int) species.getFamily().getPrimaryThickness(), 2);
                return false;
            }
            return true;
        }
    }

    /**
     * Where a generated tree's wood may go: what a tree grows through, leaves included, any tree's (vanilla's trees
     * replace leaves: {@code TreeFeature.validTreePos}). In a crowded pale garden or grove a neighbor's canopy otherwise
     * stopped a tree's limbs, leaving a bare trunk.
     */
    static boolean placeable(World world, BlockPos pos) {
        IBlockState s = world.getBlockState(pos);
        Block b = s.getBlock();
        // What vanilla trees grow through (pale moss and its carpet, hanging moss, leaf litter, flowers, grass, vines)
        // never stops a tree.
        if (b.isReplaceable(world, pos) || s.getMaterial() == Material.LEAVES || b instanceof BlockDynamicLeaves
                || b instanceof net.minecraft.block.BlockLeaves || b == MangroveRoots.block || Canopy.replaceableByTrees(world, pos, s)) {
            return true;
        }
        // 1.19's #mangrove_logs_can_grow_through: a neighbor mangrove's arching roots, propagules and moss.
        ResourceLocation id = b.getRegistryName();
        if (id == null) {
            return false;
        }
        String path = id.getPath();
        return path.equals("mangrove_roots") || path.equals("muddy_mangrove_roots") || path.equals("mangrove_propagule")
                || path.equals("moss_carpet");
    }

    /**
     * Another tree's trunk within the family's {@link Trees.Def#minSpacing}: Dynamic Trees' circles meet closer at chunk
     * and biome edges, and two crowns that overlap grow into each other. Only where the world is already generated; of
     * two close trees the later one sees the first.
     */
    private boolean crowded(World world, BlockPos rootPos, SafeChunkBounds bounds) {
        int min = this.backportFamily.def.minSpacing;
        if (min <= 0) {
            return false;
        }
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int dx = -min; dx <= min; dx++) {
            for (int dz = -min; dz <= min; dz++) {
                if ((dx == 0 && dz == 0) || dx * dx + dz * dz > min * min) {
                    continue;
                }
                for (int dy = -16; dy <= 16; dy++) {
                    at.setPos(rootPos.getX() + dx, rootPos.getY() + dy, rootPos.getZ() + dz);
                    if (!bounds.inBounds(at, true)) {
                        break;
                    }
                    if (TreeHelper.isRooty(world.getBlockState(at)) && TreeHelper.isBranch(world.getBlockState(at.up()))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Every trunk log can go in: placeable, and beside no other tree's branch. */
    private static boolean trunkHasRoom(World world, BlockPos rootPos, Plan plan, SafeChunkBounds bounds) {
        for (BlockPos t : plan.trunk()) {
            BlockPos at = rootPos.add(t);
            if (!bounds.inBounds(at, true)) {
                continue;
            }
            if (!placeable(world, at) && !water(world, at)) {
                return false;
            }
            for (EnumFacing f : EnumFacing.VALUES) {
                if (TreeHelper.isBranch(world.getBlockState(at.offset(f)))) {
                    return false;
                }
            }
        }
        return true;
    }

    /** The plan's branches as they are, from the root up; a branch stops where its block is taken or out of bounds. */
    private boolean placePlan(World world, BlockPos rootPos, Plan plan, SafeChunkBounds bounds) {
        if (!TreeHelper.isRooty(world.getBlockState(rootPos)) && !placeRootyDirtBlock(world, rootPos, 0)) {
            return false;
        }
        Map<BlockPos, Integer> carried = new java.util.HashMap<BlockPos, Integer>();
        carried(plan, BlockPos.ORIGIN, carried);
        place(world, rootPos, plan, BlockPos.ORIGIN, carried, bounds);
        return TreeHelper.isBranch(world.getBlockState(rootPos.up()));
    }

    private static int carried(Plan plan, BlockPos node, Map<BlockPos, Integer> out) {
        int n = 1;
        List<EnumFacing> next = plan.next(node);
        if (next != null) {
            for (EnumFacing f : next) {
                n += carried(plan, node.offset(f), out);
            }
        }
        out.put(node, n);
        return n;
    }

    private void place(World world, BlockPos rootPos, Plan plan, BlockPos node, Map<BlockPos, Integer> carried, SafeChunkBounds bounds) {
        List<EnumFacing> next = plan.next(node);
        if (next == null) {
            return;
        }
        for (EnumFacing f : next) {
            BlockPos child = node.offset(f);
            BlockPos at = rootPos.add(child);
            IBlockState here = world.getBlockState(at);
            if (!bounds.inBounds(at, true) || !(placeable(world, at) || TreeHelper.isBranch(here))) {
                continue;
            }
            int radius = Math.max(1, Math.min(8, 1 + (int) Math.round(Math.sqrt(carried.get(child)))));
            branchKeepingWater(world, at, radius, 2);
            place(world, rootPos, plan, child, carried, bounds);
        }
    }

    private final class Generate implements IFullGenFeature {
        @Override
        public boolean generate(World world, BlockPos rootPos, Species species, Biome biome, Random random, int radius, SafeChunkBounds bounds) {
            if (BackportSpecies.this.backportFamily.def.family.equals("mangrove")) {
                Shapes.ROOTS.set((r, offset) -> MangroveRoots.worldgenArms(world, r, rootPos.up(1 + offset)));
            }
            Plan plan;
            try {
                plan = buildPlan(random);
            } finally {
                Shapes.ROOTS.remove();
            }
            // No room for the trunk (a neighbor's limb across its way, which a tree may not touch): no tree here, not a
            // stump. The spot counts as grown, so no static tree goes in its place either.
            if (!trunkHasRoom(world, rootPos, plan, bounds) || crowded(world, rootPos, bounds)) {
                return true;
            }
            // Dynamic Trees' smaller circles hold younger trees: such a tree is generated part grown, as a tree grown
            // from a seed to that point is, and grows on from there.
            float stage = GrowthStages.stage(world, rootPos, radius, BackportSpecies.this);
            // A tree whose crown would reach past the chunks being populated would be cut off there (limbs stopped short,
            // tips without their leaves): it is generated at the largest stage that fits instead, and grows on later.
            if (stage >= 1.0F && !fits(plan, rootPos, bounds)) {
                stage = largestFitting(planFor(world, rootPos), rootPos, bounds);
                if (stage <= 0.0F) {
                    return true; // not even a young one fits: no tree here (the spot counts as grown)
                }
            }
            // As the pale oak's (ClearVegetation): vines hanging or standing where the fungus goes give way, a whole strand
            // at a time, so the hat is not cut short and no strand is left hanging from nothing.
            if (BackportSpecies.this.backportFamily.def.fungus) {
                clearStrands(world, rootPos, plan, bounds);
            }
            if (stage < 1.0F && young(world, rootPos, biome, radius, bounds, stage)) {
                return true;
            }
            IBlockState before = world.getBlockState(rootPos.up());
            IBlockState soil = world.getBlockState(rootPos);
            new PlanCode(plan.instructions()).generate(world, species, rootPos, biome, EnumFacing.NORTH, radius, bounds);
            if (!TreeHelper.isBranch(world.getBlockState(rootPos.up()))) {
                if (DEBUG) {
                    DynamicTreesBackport.LOGGER.info("dtb no {} at {}: above root was {}, now {}, root now {}", getRegistryName(), rootPos,
                            before, world.getBlockState(rootPos.up()), world.getBlockState(rootPos));
                }
                // Dynamic Trees discards some generated trees in its viability pass even with every block placed (seen
                // with pale oaks): the plan is placed here instead, tapered by how much tree each branch carries.
                if (placePlan(world, rootPos, plan, bounds)) {
                    extras(world, rootPos, plan, random, true, bounds);
                    tidy(world, rootPos, bounds, 2);
                    return true;
                }
                // Dynamic Trees leaves its rooty soil behind when it discards a tree: the ground goes back as it was.
                if (TreeHelper.isRooty(world.getBlockState(rootPos))) {
                    world.setBlockState(rootPos, soil, 2);
                }
                if (world.isAirBlock(rootPos.up()) && !before.getBlock().isAir(before, world, rootPos.up())) {
                    world.setBlockState(rootPos.up(), before, 2);
                }
                return false;
            }
            extras(world, rootPos, plan, random, true, bounds);
            tidy(world, rootPos, bounds, 2);
            return true;
        }
    }

    /** Vines in the plan's box (its logs, and its hat 3 out and 2 down), whole strands, inside the population bounds. */
    private static void clearStrands(World world, BlockPos rootPos, Plan plan, SafeChunkBounds bounds) {
        if (plan.logs().isEmpty()) {
            return;
        }
        java.util.Set<Block> hanging = hanging();
        java.util.Set<Block> standing = standing();
        int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, y1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
        for (BlockPos p : plan.logs()) {
            x0 = Math.min(x0, p.getX());
            y0 = Math.min(y0, p.getY());
            z0 = Math.min(z0, p.getZ());
            x1 = Math.max(x1, p.getX());
            y1 = Math.max(y1, p.getY());
            z1 = Math.max(z1, p.getZ());
        }
        for (BlockPos p : BlockPos.getAllInBox(rootPos.add(x0 - 3, Math.max(1, y0), z0 - 3), rootPos.add(x1 + 3, y1 + 2, z1 + 3))) {
            if (!bounds.inBounds(p, true)) {
                continue;
            }
            Block b = world.getBlockState(p).getBlock();
            if (hanging.contains(b) || standing.contains(b)) {
                BlockPos q = p;
                while (hanging.contains(world.getBlockState(q.up()).getBlock()) || standing.contains(world.getBlockState(q.up()).getBlock())) {
                    q = q.up();
                }
                for (; hanging.contains(world.getBlockState(q).getBlock()) || standing.contains(world.getBlockState(q).getBlock()); q = q.down()) {
                    world.setBlockState(q, Blocks.AIR.getDefaultState(), 2);
                }
            }
        }
    }

    /** Every log of the plan, and the leaves 2 out from it, inside the population bounds. */
    private static boolean fits(Plan plan, BlockPos rootPos, SafeChunkBounds bounds) {
        for (BlockPos p : plan.logs()) {
            BlockPos at = rootPos.add(p);
            if (!bounds.inBounds(at.add(2, 0, 2), true) || !bounds.inBounds(at.add(-2, 0, -2), true) || !bounds.inBounds(at.add(2, 0, -2), true)
                    || !bounds.inBounds(at.add(-2, 0, 2), true)) {
                return false;
            }
        }
        return true;
    }

    /** The largest stage (a share of the plan's logs, as {@link Plan#grownTo}) that {@link #fits}, 0 for none. */
    private static float largestFitting(Plan plan, BlockPos rootPos, SafeChunkBounds bounds) {
        for (float stage = 0.9F; stage >= 0.2F; stage -= 0.1F) {
            if (fits(plan.grownTo(stage), rootPos, bounds)) {
                return stage;
            }
        }
        return 0.0F;
    }

    /**
     * A tree generated part grown: its own plan ({@link #planFor}, the one it grows on by) as far as {@code stage} of
     * its logs, placed by Dynamic Trees (its radii and leaves, as a small Dynamic Trees tree is), then this tree's
     * growing extras as a growing tree has them (leaves on the tips reached, a mangrove's roots grown out as far, thin
     * and whole by the trunk), its soil alive to grow on.
     */
    private boolean young(World world, BlockPos rootPos, Biome biome, int radius, SafeChunkBounds bounds, float stage) {
        Plan full = planFor(world, rootPos);
        Plan part = full.grownTo(stage);
        if (!trunkHasRoom(world, rootPos, part, bounds)) {
            return false;
        }
        IBlockState soil = world.getBlockState(rootPos);
        IBlockState before = world.getBlockState(rootPos.up());
        new PlanCode(part.instructions()).generate(world, this, rootPos, biome, EnumFacing.NORTH, radius, bounds);
        if (!TreeHelper.isBranch(world.getBlockState(rootPos.up())) && !placePlan(world, rootPos, part, bounds)) {
            if (TreeHelper.isRooty(world.getBlockState(rootPos))) {
                world.setBlockState(rootPos, soil, 2);
            }
            if (world.isAirBlock(rootPos.up()) && !before.getBlock().isAir(before, world, rootPos.up())) {
                world.setBlockState(rootPos.up(), before, 2);
            }
            return false;
        }
        placeRootyDirtBlock(world, rootPos, 15);
        MangroveRoots.GROW_BOUNDS.set(bounds);
        try {
            // A mangrove's roots grow a block further each pulse: as many pulses as its tips took to get here.
            int pulses = this.backportFamily.def.family.equals("mangrove") ? 24 : 1;
            for (int i = 0; i < pulses; i++) {
                extras(world, rootPos, full, world.rand, false, bounds, 15);
            }
        } finally {
            MangroveRoots.GROW_BOUNDS.remove();
        }
        settleYoung(world, rootPos, full, bounds);
        // A young poplar's shelf mushrooms: Game Drops Backport's sprouts where its trunk holds them (its one roll).
        if (this.backportFamily.def.family.equals("poplar")) {
            Decorators.shelfSprouts(world, rootPos, stage, 2);
        }
        // An azalea stands on rooted dirt at any age, as vanilla's does.
        if (this.backportFamily.def.family.equals("azalea")) {
            Block rooted = Trees.block(Trees.CC, "rooted_dirt");
            IBlockState below = world.getBlockState(rootPos.down());
            if (rooted != null && (below.getBlock() == Blocks.DIRT || below.getBlock() == Blocks.GRASS)) {
                world.setBlockState(rootPos.down(), rooted.getDefaultState(), 2);
            }
        }
        return true;
    }

    /**
     * No leaf left joined to no wood, and no hanging moss strand left with nothing above it, around a tree: Dynamic
     * Trees' leaf passes (its ageing at generation, a growing branch taking a leaf's place, a leaf that dies) can cut a
     * leaf or a strand's support off without a block update to take it. Leaves are held through leaves from any wood
     * within 16 blocks; only those within 10 of this tree go, so a neighbor's crown is never touched.
     */
    private void tidy(World world, BlockPos rootPos, SafeChunkBounds bounds, int flags) {
        tidy(world, rootPos, bounds, flags, null);
    }

    /**
     * @param plan the tree's plan: the tidy covers its box (leaves reach 6 past wood, so its leaves are within 6 of it,
     *             a neighbor's held from wood within 6 more); none: the whole 16-block area
     */
    private void tidy(World world, BlockPos rootPos, SafeChunkBounds bounds, int flags, @Nullable Plan plan) {
        int reach = 16;
        int keep = 10;
        BlockPos lo = rootPos.add(-reach, -2, -reach);
        BlockPos hi = rootPos.add(reach, 34, reach);
        BlockPos keepLo = rootPos.add(-keep, -2, -keep);
        BlockPos keepHi = rootPos.add(keep, 34, keep);
        if (plan != null && !plan.logs().isEmpty()) {
            int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, y1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
            for (BlockPos p : plan.logs()) {
                x0 = Math.min(x0, p.getX());
                y0 = Math.min(y0, p.getY());
                z0 = Math.min(z0, p.getZ());
                x1 = Math.max(x1, p.getX());
                y1 = Math.max(y1, p.getY());
                z1 = Math.max(z1, p.getZ());
            }
            keepLo = rootPos.add(x0 - 6, Math.max(-2, y0 - 6), z0 - 6);
            keepHi = rootPos.add(x1 + 6, y1 + 6, z1 + 6);
            lo = keepLo.add(-6, 0, -6);
            hi = keepHi.add(6, 0, 6);
        }
        Block moss = Trees.block(Trees.TT, "pale_hanging_moss");
        // A fungus's vines follow the hanging moss's rules: weeping vines hang, twisting vines stand.
        java.util.Set<Block> hanging = hanging();
        java.util.Set<Block> standing = standing();
        java.util.List<BlockPos> stands = new java.util.ArrayList<BlockPos>();
        java.util.Set<BlockPos> wood = new java.util.HashSet<BlockPos>();
        java.util.Set<BlockPos> leaves = new java.util.HashSet<BlockPos>();
        java.util.List<BlockPos> mosses = new java.util.ArrayList<BlockPos>();
        // A fungus's shroomlights sit in its hat as wart blocks do: the hat holds through them.
        Block light = this.backportFamily.def.fungus ? Trees.block(Trees.NU, "shroomlight") : null;
        java.util.Set<BlockPos> lights = new java.util.HashSet<BlockPos>();
        for (BlockPos q : BlockPos.getAllInBox(lo, hi)) {
            if (!bounds.inBounds(q, true)) {
                continue;
            }
            IBlockState st = world.getBlockState(q);
            if (TreeHelper.isBranch(st)) {
                wood.add(q.toImmutable());
            } else if (st.getBlock() instanceof net.minecraft.block.BlockLeaves || TreeHelper.isLeaves(st)) {
                leaves.add(q.toImmutable());
            } else if (hanging.contains(st.getBlock())) {
                mosses.add(q.toImmutable());
            } else if (standing.contains(st.getBlock())) {
                stands.add(q.toImmutable());
            } else if (light != null && st.getBlock() == light) {
                lights.add(q.toImmutable());
            }
        }
        java.util.Set<BlockPos> held = new java.util.HashSet<BlockPos>();
        java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<BlockPos>();
        for (BlockPos q : leaves) {
            for (EnumFacing f : EnumFacing.VALUES) {
                if (wood.contains(q.offset(f)) && held.add(q)) {
                    queue.add(q);
                }
            }
        }
        while (!queue.isEmpty()) {
            BlockPos q = queue.poll();
            for (EnumFacing f : EnumFacing.VALUES) {
                BlockPos n = q.offset(f);
                if ((leaves.contains(n) || lights.contains(n)) && held.add(n)) {
                    queue.add(n);
                }
            }
        }
        for (BlockPos q : leaves) {
            if (!held.contains(q) && inside(q, keepLo, keepHi)) {
                world.setBlockState(q, Blocks.AIR.getDefaultState(), flags);
            }
        }
        // At generation: a lone leaf block (at most one leaf beside it, not part of a cluster) goes, as a cube stuck on
        // a limb looks wrong. A growing tree's tip leaf is Dynamic Trees' own and stays.
        if (flags == 2) {
            for (BlockPos q : leaves) {
                if (!inside(q, keepLo, keepHi) || !TreeHelper.isLeaves(world.getBlockState(q)) && !(world.getBlockState(q).getBlock() instanceof net.minecraft.block.BlockLeaves)) {
                    continue;
                }
                int n = 0;
                for (EnumFacing f : EnumFacing.VALUES) {
                    n += (leaves.contains(q.offset(f)) || lights.contains(q.offset(f))) && !world.isAirBlock(q.offset(f)) ? 1 : 0;
                }
                if (n <= 1) {
                    world.setBlockState(q, Blocks.AIR.getDefaultState(), flags);
                }
            }
        }
        // A fungus's shroomlight sits in its hat, as vanilla's: one the hat no longer holds (no wart, shroomlight or stem
        // touching it, as Dynamic Trees' leaves come and go) goes.
        for (BlockPos q : lights) {
            if (inside(q, keepLo, keepHi) && world.getBlockState(q).getBlock() == light && !Decorators.attached(world, q, light)
                    && floats(world, q)) {
                world.setBlockState(q, Blocks.AIR.getDefaultState(), flags);
            }
        }
        // A strand hangs from a leaf, wood or a solid block: one with nothing above goes, all of it.
        mosses.sort((a, b) -> b.getY() - a.getY());
        for (BlockPos q : mosses) {
            if (!inside(q, keepLo, keepHi) || !hanging.contains(world.getBlockState(q).getBlock())) {
                continue;
            }
            if (holds(world, q.up(), EnumFacing.DOWN, hanging)) {
                continue;
            }
            for (BlockPos d = q; hanging.contains(world.getBlockState(d).getBlock()); d = d.down()) {
                world.setBlockState(d, Blocks.AIR.getDefaultState(), flags);
            }
        }
        // A twisting vine stands on something: one with nothing under it goes, all of it.
        stands.sort((a, b) -> a.getY() - b.getY());
        for (BlockPos q : stands) {
            if (!inside(q, keepLo, keepHi) || !standing.contains(world.getBlockState(q).getBlock())) {
                continue;
            }
            if (holds(world, q.down(), EnumFacing.UP, standing)) {
                continue;
            }
            for (BlockPos d = q; standing.contains(world.getBlockState(d).getBlock()); d = d.up()) {
                world.setBlockState(d, Blocks.AIR.getDefaultState(), flags);
            }
        }
    }

    /** Nothing but air round a block: a shroomlight like that was a hat's. One on the ground or a wall is a player's lamp. */
    private static boolean floats(World world, BlockPos q) {
        for (EnumFacing f : EnumFacing.VALUES) {
            if (!world.isAirBlock(q.offset(f))) {
                return false;
            }
        }
        return true;
    }

    /** Whether the block at {@code p} holds a strand on its {@code side}: the strand itself, a leaf, wood or a solid face. */
    private static boolean holds(World world, BlockPos p, EnumFacing side, java.util.Set<Block> strand) {
        IBlockState s = world.getBlockState(p);
        return strand.contains(s.getBlock()) || TreeHelper.isLeaves(s) || s.getBlock() instanceof net.minecraft.block.BlockLeaves
                || TreeHelper.isBranch(s) || s.isSideSolid(world, p, side);
    }

    /** What hangs from the block above it: pale hanging moss, weeping vines. */
    static java.util.Set<Block> hanging() {
        return blocks(Trees.block(Trees.TT, "pale_hanging_moss"), Trees.block(Trees.NU, "weeping_vines"), Trees.block(Trees.NU, "weeping_vines_plant"));
    }

    /** What stands on the block under it: twisting vines. */
    static java.util.Set<Block> standing() {
        return blocks(Trees.block(Trees.NU, "twisting_vines"), Trees.block(Trees.NU, "twisting_vines_plant"));
    }

    private static java.util.Set<Block> blocks(Block... all) {
        java.util.Set<Block> out = new java.util.HashSet<Block>();
        for (Block b : all) {
            if (b != null) {
                out.add(b);
            }
        }
        return out;
    }

    private static boolean inside(BlockPos q, BlockPos lo, BlockPos hi) {
        return q.getX() >= lo.getX() && q.getX() <= hi.getX() && q.getY() >= lo.getY() && q.getY() <= hi.getY() && q.getZ() >= lo.getZ()
                && q.getZ() <= hi.getZ();
    }

    /** Growth pulses per pale oak, for its tidy. */
    private final Map<Long, Integer> pulses = new LinkedHashMap<Long, Integer>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Integer> eldest) {
            return size() > 4096;
        }
    };

    /**
     * A young tree's crown as a growing one keeps it: a leaf on every tip its wood has reached, and no leaf left joined to
     * no wood (a part grown tree's leaves gathered from the whole plan's ends).
     */
    private void settleYoung(World world, BlockPos rootPos, Plan plan, SafeChunkBounds bounds) {
        int reach = 16;
        java.util.Set<BlockPos> wood = new java.util.HashSet<BlockPos>();
        java.util.Set<BlockPos> leaves = new java.util.HashSet<BlockPos>();
        for (BlockPos q : BlockPos.getAllInBox(rootPos.add(-reach, -4, -reach), rootPos.add(reach, 36, reach))) {
            if (!bounds.inBounds(q, true)) {
                continue;
            }
            IBlockState st = world.getBlockState(q);
            if (TreeHelper.isBranch(st)) {
                wood.add(q.toImmutable());
            } else if (st.getBlock() instanceof net.minecraft.block.BlockLeaves || TreeHelper.isLeaves(st)) {
                leaves.add(q.toImmutable());
            }
        }
        // Leaves joined to wood through leaves; any other goes.
        java.util.Set<BlockPos> held = new java.util.HashSet<BlockPos>();
        java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<BlockPos>();
        for (BlockPos q : leaves) {
            for (EnumFacing f : EnumFacing.VALUES) {
                if (wood.contains(q.offset(f)) && held.add(q)) {
                    queue.add(q);
                }
            }
        }
        while (!queue.isEmpty()) {
            BlockPos q = queue.poll();
            for (EnumFacing f : EnumFacing.VALUES) {
                BlockPos n = q.offset(f);
                if (leaves.contains(n) && held.add(n)) {
                    queue.add(n);
                }
            }
        }
        for (BlockPos q : leaves) {
            // Only near this tree: another's crown in the box is held by its own wood out of the box.
            if (!held.contains(q) && Math.abs(q.getX() - rootPos.getX()) <= reach - 3 && Math.abs(q.getZ() - rootPos.getZ()) <= reach - 3) {
                world.setBlockToAir(q);
            }
        }
        // A tip with no leaf: a leaf on it, as a growing tip has.
        IBlockState leaf = getLeavesProperties().getDynamicLeavesState();
        for (BlockPos q : plan.absolute(rootPos)) {
            if (!wood.contains(q) || q.getY() <= rootPos.getY() + 2) {
                continue;
            }
            int around = 0;
            boolean leafy = false;
            for (EnumFacing f : EnumFacing.VALUES) {
                around += wood.contains(q.offset(f)) ? 1 : 0;
                IBlockState n = world.getBlockState(q.offset(f));
                leafy |= n.getBlock() instanceof net.minecraft.block.BlockLeaves || TreeHelper.isLeaves(n);
            }
            if (around == 1 && !leafy) {
                for (EnumFacing f : new EnumFacing[] {EnumFacing.UP, EnumFacing.NORTH, EnumFacing.SOUTH, EnumFacing.EAST, EnumFacing.WEST}) {
                    BlockPos n = q.offset(f);
                    if (bounds.inBounds(n, true) && world.isAirBlock(n)) {
                        world.setBlockState(n, leaf, 2);
                    }
                }
            }
        }
    }

    private final class Grown implements IPostGrowFeature {
        @Override
        public boolean postGrow(World world, BlockPos rootPos, BlockPos treePos, Species species, int soilLife, boolean natural) {
            Plan plan = planFor(world, rootPos);
            extras(world, rootPos, plan, world.rand, false, SafeChunkBounds.ANY, soilLife);
            // Only on a pulse that grew a log, and only over the plan's own box: a grown tree that no longer changes
            // costs nothing here.
            float[] s = BackportSpecies.this.stalls.get(rootPos.toLong());
            if (GrowthStages.tidyOnGrowth && GrowthStages.tidyEveryPulse) {
                tidy(world, rootPos, SafeChunkBounds.ANY, 3, null);
            } else if (GrowthStages.tidyOnGrowth && s != null && s[1] == 0) {
                tidy(world, rootPos, SafeChunkBounds.ANY, 3, plan);
            }
            return true;
        }
    }

    /**
     * Dynamic Trees sizes a generated tree's branches by its growth rule with the tapering one and a half times over
     * (getWorldGenTaperingFactor), so a generated cherry's limbs came out whole-width beside a seed grown one's. A
     * planned tree generates as it grows: the same taper, so a generated tree, young or grown, is the tree a seed grows.
     */
    @Override
    public float getWorldGenTaperingFactor() {
        return dark() ? super.getWorldGenTaperingFactor() : 1.0F;
    }

    /** Planned branches never rot: a bare tip would only grow back, the plan's twigs being where the leaves grow. */
    @Override
    public float rotChance(World world, BlockPos pos, Random rand, int radius) {
        if (dark()) {
            return super.rotChance(world, pos, rand, radius);
        }
        return 0.0F;
    }

    /** Per growing tree: its progress last pulse and how many pulses in a row it has not changed. */
    private final Map<Long, float[]> stalls = new LinkedHashMap<Long, float[]>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, float[]> eldest) {
            return size() > 4096;
        }
    };

    /** Forty pulses without a new log: the tree may have grown all it will (it counts once past four fifths). */
    private boolean stalled(BlockPos rootPos, float progress) {
        float[] s = this.stalls.get(rootPos.toLong());
        if (s == null) {
            this.stalls.put(rootPos.toLong(), new float[] {progress, 0});
            return false;
        }
        if (Math.abs(s[0] - progress) < 1.0E-6F) {
            s[1]++;
        } else {
            s[0] = progress;
            s[1] = 0;
        }
        // A growing tree often goes some pulses without a new log (thickening, a tip waiting on its leaves): a tree
        // that has grown nothing for forty pulses has stopped.
        return s[1] >= 40;
    }

    /** Grown trees whose decorators have run (or that had them already). */
    private final java.util.Set<Long> decorated = java.util.Collections.newSetFromMap(new LinkedHashMap<Long, Boolean>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Boolean> eldest) {
            return size() > 4096;
        }
    });

    /** The leaf tufts on a growing tree's tips, by root, to take back once the tip has grown on. */
    private final Map<Long, java.util.Set<BlockPos>> tufts = new LinkedHashMap<Long, java.util.Set<BlockPos>>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, java.util.Set<BlockPos>> eldest) {
            return size() > 256;
        }
    };

    /**
     * The vanilla foliage placer's leaves ({@link Plan#foliage}): all of them on a generated tree; on a growing tree,
     * those of every branch end it has reached, out from the end as it grows, and a small tuft on each tip still
     * growing, so a young tree is never bare.
     */
    private void vanillaLeaves(World world, BlockPos rootPos, Plan plan, float progress, boolean worldgen) {
        int flags = worldgen ? 2 : 3;
        java.util.Set<BlockPos> want = new java.util.LinkedHashSet<BlockPos>();
        for (Map.Entry<BlockPos, java.util.Set<BlockPos>> e : plan.foliage.entrySet()) {
            BlockPos end = e.getKey();
            if (!worldgen && !woodNear(world, rootPos.add(end))) {
                continue;
            }
            BlockPos center = end.up();
            double max = 0;
            for (BlockPos p : e.getValue()) {
                max = Math.max(max, Math.sqrt(p.distanceSq(center)));
            }
            // Spreading out from the end as the tree grows; whole by nine tenths grown (a tree whose last planned twig
            // never grows still gets its whole canopy).
            double limit = worldgen || progress >= 0.9F ? Double.MAX_VALUE : 1.5D + max * Math.max(0.35F, progress / 0.9F);
            for (BlockPos p : e.getValue()) {
                if (Math.sqrt(p.distanceSq(center)) <= limit) {
                    want.add(rootPos.add(p));
                }
            }
        }
        java.util.Set<BlockPos> tuft = new java.util.LinkedHashSet<BlockPos>();
        if (!worldgen) {
            for (BlockPos log : plan.logs()) {
                List<EnumFacing> next = plan.next(log);
                BlockPos at = rootPos.add(log);
                if (next == null || next.isEmpty() || !TreeHelper.isBranch(world.getBlockState(at))) {
                    continue;
                }
                boolean growing = false;
                for (EnumFacing f : next) {
                    growing |= !TreeHelper.isBranch(world.getBlockState(at.offset(f)));
                }
                if (growing) {
                    // Dynamic Trees grows a branch into a leaf that has leaves around it: each planned next log gets a
                    // leaf and leaves on every side, and the tip a tuft.
                    for (EnumFacing f : next) {
                        BlockPos n = at.offset(f);
                        tuft.add(n);
                        for (EnumFacing g : EnumFacing.VALUES) {
                            if (!n.offset(g).equals(at)) {
                                tuft.add(n.offset(g));
                            }
                        }
                    }
                    for (EnumFacing f : new EnumFacing[] {EnumFacing.UP, EnumFacing.NORTH, EnumFacing.SOUTH, EnumFacing.EAST, EnumFacing.WEST}) {
                        tuft.add(at.offset(f));
                    }
                }
            }
        }
        IBlockState leaf = getLeavesProperties().getDynamicLeavesState(VanillaFoliageKit.REACH);
        List<Trees.LeavesDef> defs = this.backportFamily.def.leaves;
        IBlockState second = defs.size() > 1 ? defs.get(1).properties.getDynamicLeavesState(VanillaFoliageKit.REACH) : leaf;
        java.util.Set<BlockPos> secondary = new java.util.HashSet<BlockPos>();
        for (BlockPos f : plan.flowering) {
            secondary.add(rootPos.add(f));
        }
        java.util.Set<BlockPos> all = new java.util.LinkedHashSet<BlockPos>(want);
        all.addAll(tuft);
        for (BlockPos p : all) {
            IBlockState here = world.getBlockState(p);
            Block b = here.getBlock();
            if (b instanceof BlockDynamicLeaves) {
                continue;
            }
            IBlockState place = secondary.contains(p) ? second : leaf;
            if (b == Blocks.WATER || b == Blocks.FLOWING_WATER) {
                com.exiledradio.backportcore.waterlog.Waterlogging.placeKeepingWater(world, p, place, flags);
            } else if (b.isAir(here, world, p) || (b.isReplaceable(world, p) && !here.getMaterial().isLiquid())) {
                world.setBlockState(p, place, flags);
            }
        }
        if (!worldgen) {
            java.util.Set<BlockPos> old = this.tufts.put(rootPos.toLong(), tuft);
            if (old != null) {
                for (BlockPos p : old) {
                    if (!all.contains(p) && world.getBlockState(p).getBlock() instanceof BlockDynamicLeaves) {
                        world.setBlockToAir(p);
                    }
                }
            }
        }
    }

    /** Whether a foliage attachment has been reached: it, or a block around it, is the tree's wood (vanilla attaches
     * some foliage beside or above a log, not on it). */
    private static boolean woodNear(World world, BlockPos at) {
        for (BlockPos p : BlockPos.getAllInBoxMutable(at.add(-1, -1, -1), at.add(1, 1, 1))) {
            if (TreeHelper.isBranch(world.getBlockState(p))) {
                return true;
            }
        }
        return false;
    }

    /** What the vanilla tree adds besides logs and leaves: the mangrove's prop roots, flowering azalea leaves. */
    private void extras(World world, BlockPos rootPos, Plan plan, Random random, boolean worldgen, SafeChunkBounds bounds) {
        extras(world, rootPos, plan, random, worldgen, bounds, 15);
    }

    /** @param soilLife the tree's soil life this pulse: a tree whose soil is spent has grown all it will */
    private void extras(World world, BlockPos rootPos, Plan plan, Random random, boolean worldgen, SafeChunkBounds bounds, int soilLife) {
        // How grown the tree is. A tree whose growth has stopped (its soil spent, a planned twig it can never grow)
        // counts as grown only past four fifths of its shape: a young tree that stops stays young (a mangrove's roots
        // still growing, its trunk Dynamic Trees' own), and grows on when its soil is fed again.
        float grown = worldgen ? 1.0F : progress(world, rootPos, plan);
        boolean stopped = !worldgen && stalled(rootPos, grown);
        // A planned limb Dynamic Trees will not grow (its tip in the shade of the crown, where no leaf can start it): once
        // growth has stopped short of the plan, it grows a block a pulse from where it stands, thin.
        if (!worldgen && grown > 0.0F && grown < 1.0F && stopped) {
            finishTwig(world, rootPos, plan);
        }
        if (!worldgen && (grown >= 0.9F || grown >= 0.8F && (soilLife <= 1 || stopped))) {
            grown = 1.0F;
        }
        String family = this.backportFamily.def.family;
        if (!plan.foliage.isEmpty() && getLeavesProperties().getCellKit() instanceof VanillaFoliageKit) {
            vanillaLeaves(world, rootPos, plan, grown, worldgen);
            fill(world, rootPos, plan, grown);
        }
        // The static tree's decorators: on a generated tree now, on a growing one once nine tenths of its shape has
        // grown (a pale oak's thick trunk can keep a planned limb from ever growing).
        if (worldgen) {
            Decorators.decorate(world, random, family, rootPos, plan, this.backportFamily.def.leaves, 2);
        } else if (!this.decorated.contains(rootPos.toLong()) && grown >= 0.9F) {
            // A fungus's hat may still be filling in with wart when its stem is grown: it is asked again each pulse
            // until a shroomlight is in it.
            if (!this.backportFamily.def.fungus) {
                this.decorated.add(rootPos.toLong());
            }
            if (!Decorators.decorated(world, family, rootPos, plan)) {
                Decorators.decorate(world, new Random(world.getSeed() ^ rootPos.toLong() ^ 0x64656372L), family, rootPos, plan,
                        this.backportFamily.def.leaves, 3);
            }
            if (this.backportFamily.def.fungus && Decorators.decorated(world, family, rootPos, plan)) {
                this.decorated.add(rootPos.toLong());
            }
        }
        if (family.equals("mangrove")) {
            wholeTrunk(world, rootPos, plan, worldgen ? 1.0F : grown, worldgen ? 2 : 3);
            BlockPos trunk = rootPos.up(1 + plan.rootOffset);
            if (TreeHelper.isBranch(world.getBlockState(trunk)) && bounds.inBounds(trunk, true)) {
                if (worldgen) {
                    if (!MangroveRoots.placed(world, trunk)) {
                        MangroveRoots.place(world, random, trunk, true, bounds);
                    }
                } else if (TreeHelper.isBranch(world.getBlockState(trunk.up(3)))) {
                    // The roots grow down as the branches grow up, a little ahead of them; they start once the trunk is
                    // three logs past them, as they grow through the leaves there, which a growing tip needs.
                    MangroveRoots.grow(world, trunk, world.getSeed() ^ rootPos.toLong(), Math.min(1.0F, grown * 1.6F), grown);
                }
            }
        } else if (this.backportFamily.def.fungus) {
            fungusStem(world, rootPos, plan, grown);
            if (mega()) {
                fungusFooting(world, rootPos, worldgen ? 2 : 3, worldgen ? bounds : SafeChunkBounds.ANY);
            }
        } else if (family.equals("paleoak")) {
            thicken(world, rootPos, plan, grown);
            if (worldgen && this.def.name.equals("creakingpaleoak")) {
                CreakingHearts.place(world, random, rootPos, plan.trunk());
            }
        }
        if (!family.equals("mangrove")) {
            limbJoints(world, rootPos, plan, worldgen ? 2 : 3);
        }
        if (family.equals("azalea")) {
            // Planned vanilla leaves already carry their flowering share (Plan#flowering).
            // A growing azalea flowers once grown: Dynamic Trees grows new leaves like the leaf beside them, so a flowering
            // leaf by a growing tip spreads flowering, and the tree stops growing through them.
            if ((worldgen || grown >= 1.0F) && (plan.foliage.isEmpty() || !(getLeavesProperties().getCellKit() instanceof VanillaFoliageKit))) {
                flower(world, rootPos, random, worldgen ? 1.0F : 0.02F);
            }
            if (worldgen) {
                Block rooted = Trees.block(Trees.CC, "rooted_dirt");
                IBlockState below = world.getBlockState(rootPos.down());
                if (rooted != null && (below.getBlock() == Blocks.DIRT || below.getBlock() == Blocks.GRASS)) {
                    world.setBlockState(rootPos.down(), rooted.getDefaultState(), 2);
                }
            }
        }
    }

    /**
     * A limb leaves thick wood thick: where a branch carrying little (a limb with one or two tips, which Dynamic Trees'
     * pipe model keeps a block's sliver) leaves wood more than twice as thick, it starts at half the wood's thickness
     * and tapers a step a block. Its tip stays as it is, so the leaves it holds live. It never
     * makes a branch thinner.
     */
    private void limbJoints(World world, BlockPos rootPos, Plan plan, int flags) {
        for (BlockPos log : plan.logs()) {
            IBlockState ps = world.getBlockState(rootPos.add(log));
            List<EnumFacing> next = plan.next(log);
            if (!TreeHelper.isBranch(ps) || next == null || next.size() == 0) {
                continue;
            }
            int parent = TreeHelper.getTreePart(ps).getRadius(ps);
            if (parent < 4) {
                continue;
            }
            for (EnumFacing f : next) {
                List<BlockPos> chain = new java.util.ArrayList<BlockPos>();
                BlockPos cur = log.offset(f);
                boolean tip;
                while (true) {
                    chain.add(cur);
                    List<EnumFacing> on = plan.next(cur);
                    if (on == null || on.isEmpty()) {
                        tip = true;
                        break;
                    }
                    if (on.size() > 1) {
                        tip = false;
                        break;
                    }
                    cur = cur.offset(on.get(0));
                }
                for (int k = 0; k < chain.size(); k++) {
                    BlockPos at = rootPos.add(chain.get(k));
                    IBlockState st = world.getBlockState(at);
                    // A log of the limb stands beyond it: the tip (growing or planned) stays thin and keeps its leaves.
                    if (!TreeHelper.isBranch(st) || !grownAhead(world, rootPos, plan, chain.get(k), 1)) {
                        break;
                    }
                    // Never more than two thicker than the log after it: thinning a step at a time out to the tip.
                    int want = Math.min(Math.round(parent * 0.5F) - k, 1 + 2 * grownCount(world, rootPos, plan, chain.get(k), 3));
                    int have = TreeHelper.getTreePart(st).getRadius(st);
                    if (want <= have) {
                        break;
                    }
                    branchKeepingWater(world, at, want, flags);
                }
            }
        }
    }

    /** How many logs past a log (first way at a fork) have grown, up to {@code max}. */
    private static int grownCount(World world, BlockPos rootPos, Plan plan, BlockPos log, int max) {
        int n = 0;
        while (n < max && grownAhead(world, rootPos, plan, log, n + 1)) {
            n++;
        }
        return n;
    }

    /** Whether the plan goes on {@code steps} logs past a log (first way at a fork) and those logs have grown. */
    private static boolean grownAhead(World world, BlockPos rootPos, Plan plan, BlockPos log, int steps) {
        BlockPos at = log;
        for (int i = 0; i < steps; i++) {
            List<EnumFacing> on = plan.next(at);
            if (on == null || on.isEmpty()) {
                return false;
            }
            at = at.offset(on.get(0));
            if (!TreeHelper.isBranch(world.getBlockState(rootPos.add(at)))) {
                return false;
            }
        }
        return true;
    }

    /**
     * Vanilla's logs are whole blocks, limbs and all: every planned log thickens with the tree, from a twig when young to
     * a whole log when grown, instead of by the leaves each limb carries (which leaves a vanilla shape's long limbs
     * pencil-thin beside its trunk). It never makes a branch thinner.
     */
    private void fill(World world, BlockPos rootPos, Plan plan, float grown) {
        int want = Math.max(1, Math.min(8, Math.round(1.0F + 7.0F * grown)));
        com.ferreusveritas.dynamictrees.blocks.BlockBranch branch = getFamily().getDynamicBranch();
        for (BlockPos log : plan.logs()) {
            BlockPos at = rootPos.add(log);
            IBlockState state = world.getBlockState(at);
            if (state.getBlock() == branch && branch.getRadius(state) < want) {
                branch.setRadius(world, at, want, null);
            }
        }
    }

    /** How much of its plan a tree has grown: the share of planned logs that are branches now. */
    private static float progress(World world, BlockPos rootPos, Plan plan) {
        java.util.Collection<BlockPos> logs = plan.logs();
        if (logs.isEmpty()) {
            return 1.0F;
        }
        int n = 0;
        for (BlockPos p : logs) {
            if (TreeHelper.isBranch(world.getBlockState(rootPos.add(p)))) {
                n++;
            }
        }
        return n / (float) logs.size();
    }

    /**
     * The pale oak's trunk, a 2x2 in vanilla as dark oak's: Dynamic Trees thickens a trunk by the leaves it carries,
     * which a plan's few limbs never make 2x2, so it thickens with the tree's growth instead, to about two blocks
     * across at the base when grown, tapering to a full log under the crown. It never makes a branch thinner.
     */
    private void thicken(World world, BlockPos rootPos, Plan plan, float progress) {
        thicken(world, rootPos, plan, progress, MAX_EXTRA);
    }

    /** @param maxExtra how much thicker than a whole log the base grows (radius 8 + this) */
    private void thicken(World world, BlockPos rootPos, Plan plan, float progress, int maxExtra) {
        // Only the straight lower trunk, two logs short of the first bend or fork: a trunk thicker than a block wraps
        // itself in shell blocks, which would stand where the lean and the limbs grow. And only once the shape is half
        // grown, so a young tree's limbs are never in the way.
        List<BlockPos> trunk = plan.trunk();
        int straight = 1;
        // The straight trunk as it stands, not as planned: a crowded tree's trunk can end short, and thickening it to its
        // top left a bare stump.
        while (straight < trunk.size() && trunk.get(straight).equals(trunk.get(straight - 1).up())
                && TreeHelper.isBranch(world.getBlockState(rootPos.add(trunk.get(straight))))) {
            straight++;
        }
        trunk = trunk.subList(0, Math.max(0, straight - 2));
        int extra = Math.round(maxExtra * Math.max(0.0F, progress - 0.5F) * 2.0F);
        if (extra <= 0 || trunk.isEmpty()) {
            return;
        }
        for (int i = 0; i < trunk.size(); i++) {
            BlockPos at = rootPos.add(trunk.get(i));
            IBlockState state = world.getBlockState(at);
            // No room here for a trunk wider than a block: it stays one block wide from here up, not wide on a thin foot.
            if (!(state.getBlock() instanceof com.ferreusveritas.dynamictrees.blocks.BlockBranch) || !shellRoom(world, at)) {
                break;
            }
            int want = 8 + Math.round(extra * (1.0F - 0.6F * i / Math.max(1, trunk.size() - 1)));
            com.ferreusveritas.dynamictrees.blocks.BlockBranch here = (com.ferreusveritas.dynamictrees.blocks.BlockBranch) state.getBlock();
            if (here.getRadius(state) < want) {
                // The block that is there grows (the creaking heart stays the heart).
                here.setRadius(world, at, want, null);
            }
        }
    }

    /**
     * A fungus's stem is whole stem blocks in vanilla: as the fungus grows its stem thickens from the base, to a whole
     * block at the base when grown, tapering evenly to three quarters of one under the hat, never thinner than half one. A thick fungus's (vanilla's
     * 3x3 stem) widens to three blocks at the base and tapers evenly to a whole block under the hat. The logs in the hat
     * (from the lowest rib up) keep Dynamic Trees' own thickness: thin wood there waters the wart
     * ({@link FungusKit}). It never makes a branch thinner.
     */
    private void fungusStem(World world, BlockPos rootPos, Plan plan, float grown) {
        // The stem as it stands, up from the soil while it is wood, and its hat from the lowest rib (wood beside the
        // stem): read from the world, not the plan, as a crowded or part grown fungus differs from its plan.
        List<BlockPos> column = new java.util.ArrayList<BlockPos>();
        for (BlockPos c = rootPos.up(); TreeHelper.isBranch(world.getBlockState(c)) && column.size() < 64; c = c.up()) {
            column.add(c);
        }
        // No rib yet (a young fungus, or one a Potion of Gigas made thick, whose stem grows on to its new height): the
        // top two logs are the growing tip, which keeps Dynamic Trees' own thin wood, so the wart grows with it.
        int n = Math.max(0, column.size() - 2);
        for (int i = 0; i < column.size(); i++) {
            boolean rib = false;
            for (EnumFacing f : EnumFacing.HORIZONTALS) {
                rib |= TreeHelper.isBranch(world.getBlockState(column.get(i).offset(f)));
            }
            if (rib) {
                n = i;
                break;
            }
        }
        if (n <= 0) {
            return;
        }
        int base;
        int top;
        if (mega()) {
            // It thickens once the fungus is half grown.
            base = 8 + Math.round(16 * Math.max(0.0F, Math.min(1.0F, (grown - 0.5F) * 2.0F)));
            top = 8;
        } else {
            // Never as thin as the wood that waters wart (FungusKit.THIN): wart would creep down the stem.
            base = Math.max(FungusKit.THIN + 1, Math.min(8, Math.round(2.0F + 6.0F * grown)));
            top = Math.max(FungusKit.THIN + 1, base - 2);
        }
        int cap = base;
        for (int i = 0; i < n; i++) {
            BlockPos at = column.get(i);
            IBlockState state = world.getBlockState(at);
            if (!(state.getBlock() instanceof com.ferreusveritas.dynamictrees.blocks.BlockBranch)) {
                break;
            }
            int want = n == 1 ? base : Math.round(base - (base - top) * (float) i / (n - 1));
            com.ferreusveritas.dynamictrees.blocks.BlockBranch here = (com.ferreusveritas.dynamictrees.blocks.BlockBranch) state.getBlock();
            int has = here.getRadius(state);
            // Never wider than the stem under it: where the ground or a build leaves a log no room for a thick trunk's
            // shell it stays one block wide, and so does all of the stem above it. Each log sized alone stood three
            // blocks wide on a thin foot (the tester's fungus between two steps).
            if (mega()) {
                want = Math.min(want, cap);
                if (want > 8 && !shellRoom(world, at)) {
                    want = 8;
                }
                cap = Math.max(8, want);
            }
            // A thick trunk takes the even taper exactly: Dynamic Trees' own thickening by the hat's weight leaves
            // bulges and steps in it. Otherwise it never makes a branch thinner.
            if (has < want || mega() && has > 8 && has != want) {
                // A thick stem's shell takes the 8 blocks round it: wart grown there round the once thin tip gives way,
                // or the stem could not widen there and would step in.
                if (want > 8) {
                    for (EnumFacing f : EnumFacing.HORIZONTALS) {
                        for (BlockPos q : new BlockPos[] {at.offset(f), at.offset(f).offset(f.rotateY())}) {
                            if (world.getBlockState(q).getBlock() instanceof BlockDynamicLeaves) {
                                world.setBlockState(q, Blocks.AIR.getDefaultState(), 2);
                            }
                        }
                    }
                }
                here.setRadius(world, at, want, null);
            }
        }
    }

    /**
     * A thick fungus's 3x3 stem stands on ground: once its base is wider than a block, the 8 blocks around the rooty
     * block that are air, liquid or replaceable become the fungus's nylium, with netherrack under them down to solid
     * ground (at most 4 blocks), as the pale oak's mound fills under its thick trunk.
     */
    private void fungusFooting(World world, BlockPos rootPos, int flags, SafeChunkBounds bounds) {
        if (TreeHelper.getRadius(world, rootPos.up()) <= 8) {
            return;
        }
        Block nylium = Trees.block(this.backportFamily.def, this.backportFamily.def.nylium);
        if (nylium == null) {
            return;
        }
        for (EnumFacing f : EnumFacing.HORIZONTALS) {
            for (BlockPos p : new BlockPos[] {rootPos.offset(f), rootPos.offset(f).offset(f.rotateY())}) {
                if (!bounds.inBounds(p, false) || !footingSpace(world, p)) {
                    continue;
                }
                world.setBlockState(p, nylium.getDefaultState(), flags);
                BlockPos below = p.down();
                for (int i = 0; i < 4 && below.getY() > 0 && footingSpace(world, below); i++, below = below.down()) {
                    world.setBlockState(below, Blocks.NETHERRACK.getDefaultState(), flags);
                }
            }
        }
    }

    private static boolean footingSpace(World world, BlockPos p) {
        IBlockState state = world.getBlockState(p);
        return state.getMaterial().isLiquid() || state.getBlock().isReplaceable(world, p);
    }

    /**
     * Vanilla's mangrove trunk is whole logs: through its raised roots and two logs above them, a grown tree's trunk is a
     * whole log, so the roots stand around wood, not around a thin pole. It never makes a branch thinner; a waterlogged
     * log keeps its water.
     */
    private void wholeTrunk(World world, BlockPos rootPos, Plan plan, float grown, int flags) {
        // Only once grown: a growing tree keeps Dynamic Trees' own thickness, which reaches the base's whole log itself.
        if (grown < 0.9F) {
            return;
        }
        int top = 1 + plan.rootOffset + 2;
        if (plan.trunk().isEmpty()) {
            return;
        }
        // The straight column of wood up from the base, past the forks (a mangrove's branches leave it on the way up).
        List<BlockPos> column = new java.util.ArrayList<BlockPos>();
        for (BlockPos c = rootPos.add(plan.trunk().get(0)); TreeHelper.isBranch(world.getBlockState(c)); c = c.up()) {
            column.add(c);
        }
        // The top two logs (and the leaves they feed) stay as Dynamic Trees grew them; the lower of them sets how thick
        // the column under it may be.
        if (column.size() < 3) {
            return;
        }
        int kept = TreeHelper.getRadius(world, column.get(column.size() - 2));
        for (int i = 0; i < column.size() - 2; i++) {
            int below = column.size() - 2 - i; // logs between this one and the lower kept log, this one included
            BlockPos at = column.get(i);
            int y = at.getY() - rootPos.getY();
            // A whole log over the roots, then a block thinner each block up, and at most 2 thicker a block down from the
            // kept top: no whole logs straight under a thin pole (the user's R3). A short trunk is a little thinner at
            // its base instead.
            int want = Math.min(y <= top ? 8 : 8 - (y - top), kept + 2 * below);
            IBlockState state = world.getBlockState(at);
            if (state.getBlock() instanceof com.ferreusveritas.dynamictrees.blocks.BlockBranch
                    && ((com.ferreusveritas.dynamictrees.blocks.BlockBranch) state.getBlock()).getRadius(state) < want) {
                branchKeepingWater(world, at, want, flags);
            }
        }
    }

    /** Whether this family's thick trunk has room at a log to be wider than a block ({@link Branches.Thick#roomForShell}). */
    private boolean shellRoom(World world, BlockPos at) {
        com.ferreusveritas.dynamictrees.blocks.BlockBranch branch = getFamily().getDynamicBranch();
        return branch instanceof Branches.Thick && ((Branches.Thick) branch).roomForShell(world, at);
    }

    /** 8 + 7: radius 15 of 16 is just under two blocks across. */
    private static final int MAX_EXTRA = 7;

    /**
     * One azalea leaf in four flowers ({@code azalea_tree}'s leaves are azalea 3 : flowering 1), generated or grown from
     * a sapling. Which leaves is decided by each leaf's place and the world seed, not drawn again on every growth pulse:
     * a leaf grown since the last pulse gets its one-in-four, and asking again never flowers more of them.
     */
    private void flower(World world, BlockPos rootPos, Random random, float share) {
        List<Trees.LeavesDef> leaves = this.backportFamily.def.leaves;
        if (leaves.size() < 2) {
            return;
        }
        ILeavesProperties plain = leaves.get(0).properties;
        ILeavesProperties flowering = leaves.get(1).properties;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        long seed = world.getSeed() ^ 0x5DEECE66DL;
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                for (int dy = 1; dy <= 10; dy++) {
                    at.setPos(rootPos.getX() + dx, rootPos.getY() + dy, rootPos.getZ() + dz);
                    long h = ((long) at.getX() * 3129871L ^ (long) at.getZ() * 116129781L ^ (long) at.getY() * 0x9E3779B97F4A7C15L) ^ seed;
                    h ^= h >>> 29;
                    h *= 0xBF58476D1CE4E5B9L;
                    h ^= h >>> 32;
                    if ((h & 3L) == 0L) {
                        flowerAt(world, at, plain, flowering);
                    }
                }
            }
        }
    }

    private static void flowerAt(World world, BlockPos at, ILeavesProperties plain, ILeavesProperties flowering) {
        IBlockState state = world.getBlockState(at);
        if (state.getBlock() instanceof BlockDynamicLeaves
                && ((BlockDynamicLeaves) state.getBlock()).getProperties(state) == plain) {
            world.setBlockState(at, flowering.getDynamicLeavesState(state.getValue(BlockDynamicLeaves.HYDRO)), 2);
        }
    }
}
