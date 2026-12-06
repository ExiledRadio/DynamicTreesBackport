package com.exiledradio.dtbackport;

import com.ferreusveritas.dynamictrees.ModRecipes;
import com.ferreusveritas.dynamictrees.api.TreeRegistry;
import com.ferreusveritas.dynamictrees.blocks.BlockDynamicSapling;
import com.ferreusveritas.dynamictrees.blocks.BlockDynamicLeaves;
import com.ferreusveritas.dynamictrees.blocks.LeavesPaging;
import com.ferreusveritas.dynamictrees.blocks.LeavesProperties;
import com.ferreusveritas.dynamictrees.systems.DirtHelper;
import com.ferreusveritas.dynamictrees.trees.Species;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.event.terraingen.SaplingGrowTreeEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Every backport tree that gets a Dynamic Trees species, and their registration. A tree is made only when the
 * backport that owns it is installed, so its blocks and species exist only then.
 *
 * <p>Leaves block numbers are fixed per leaves type ({@link Def#leavesSeq}), never handed out in order, so a world's
 * block ids do not change when a backport is added or removed.
 */
public final class Trees {

    static final String TR = "trailsandtalesbackport";
    static final String WU = "wildupdatebackport";
    static final String CC = "cavesandcliffsbackport";
    static final String TT = "trickytrialsbackport";
    static final String GD = "gamedropsbackport";
    static final String NU = "netherupdatebackport";

    /** One leaves type of a tree: the backport's leaves block and its fixed sequence number. */
    static final class LeavesDef {
        final String path;
        final int seq;
        final String cellKit;
        final int smother;
        /** The sky light a new leaf needs where it cannot see the sky (Dynamic Trees' 13 unless set). */
        int light = 13;
        BackportLeavesProperties properties;

        LeavesDef(String path, int seq, String cellKit, int smother) {
            this.path = path;
            this.seq = seq;
            this.cellKit = cellKit;
            this.smother = smother;
        }
    }

    /** One species of a tree: its name, its shape and its leaves. */
    static final class SpeciesDef {
        final String name;
        final Shapes.Shape shape;
        final int leaves;
        BackportSpecies species;

        SpeciesDef(String name, Shapes.Shape shape, int leaves) {
            this.name = name;
            this.shape = shape;
            this.leaves = leaves;
        }
    }

    /** One tree family. */
    static final class Def {
        final String family;
        final String owner;
        final String log;
        final List<LeavesDef> leaves;
        final List<SpeciesDef> species;
        /** The backport's sapling blocks that grow this tree; the first one's item is the tree's seed. */
        final List<String> saplings;
        /** Extra soils besides dirt and grass ({@code modid:path}). */
        final List<String> soils;
        /**
         * Dynamic Trees soil types this tree also generates on, where its sapling is not planted: the azalea tree on
         * vanilla's {@code #azalea_grows_on} (sand, terracotta, snow blocks).
         */
        String[] worldgenSoils = new String[0];
        boolean thick;
        boolean twoByTwo;
        boolean throughWater;
        /**
         * Grows as Dynamic Trees' own dark oak, not from a vanilla plan: its growth logic, parameters, recorded shapes
         * (JoCodes), root flare and surface roots ({@link BackportSpecies}). The pale oak, a pale dark oak.
         */
        boolean darkOak;
        float tapering = 0.3F;
        /** Dynamic Trees-style twigs off the limbs ({@link Plan#limbTwigs}): the share of crown logs, their longest length. */
        float twigChance = 0.9F;
        int twigLength = 3;
        /** World generation: no tree of this family within this many blocks of another tree's trunk (0: Dynamic Trees' spacing alone). */
        int minSpacing;
        float growthRate = 1.0F;
        String[] logOwner;
        /**
         * A huge fungus ({@code crimson}, {@code warped}): wart-block leaves ({@link WartLeaves}, {@link FungusKit}),
         * its nylium the only soil ({@link #nylium}, made rooty as {@link RootyNylium}), fireproof stems.
         */
        boolean fungus;
        /** The fungus's nylium ({@code modid:path}). */
        String nylium;
        RootyNylium rooty;
        RootyNylium rootySpecies;
        BackportFamily treeFamily;

        Def(String family, String owner, String log, List<LeavesDef> leaves, List<SpeciesDef> species, List<String> saplings,
            List<String> soils) {
            this.family = family;
            this.owner = owner;
            this.log = log;
            this.leaves = leaves;
            this.species = species;
            this.saplings = saplings;
            this.soils = soils;
        }

        IBlockState logState() {
            String[] at = this.logOwner != null ? this.logOwner : new String[] {this.owner, this.log};
            Block b = block(at[0], at[1]);
            return b == null ? null : b.getDefaultState();
        }

        ItemStack sapling(int index) {
            Item item = Item.REGISTRY.getObject(new ResourceLocation(this.owner, this.saplings.get(index)));
            return item == null ? ItemStack.EMPTY : new ItemStack(item);
        }

        boolean present() {
            return Loader.isModLoaded(this.owner);
        }
    }

    static final List<Def> DEFS = new ArrayList<Def>();

    static {
        Def cherry = new Def("cherry", TR, "cherry_log",
                list(new LeavesDef("cherry_leaves", 0, "deciduous", 5)),
                list(new SpeciesDef("cherry", Shapes::cherry, 0)),
                list("cherry_sapling"), Collections.<String>emptyList());
        cherry.twigLength = 4;
        // Vanilla's leaves ignore light once placed: under a taller neighbor's shade a cherry grows its whole crown, as in
        // the open. At Dynamic Trees' 13 a shaded cherry grew almost none (about 4% of its open-air leaves); at 0 it grows
        // as one in the open, and one in the open is unchanged (T3 in docs/FUNGI_PLAN.md).
        cherry.leaves.get(0).light = 0;
        // A cherry's crown reaches about 7 from its trunk: two trunks 12 apart keep their crowns apart.
        cherry.minSpacing = 12;
        DEFS.add(cherry);

        Def mangrove = new Def("mangrove", WU, "mangrove_log",
                list(new LeavesDef("mangrove_leaves", 1, "deciduous", 4)),
                list(new SpeciesDef("mangrove", r -> Shapes.mangrove(r, false), 0),
                        new SpeciesDef("tallmangrove", r -> Shapes.mangrove(r, true), 0)),
                list("mangrove_propagule"), Collections.<String>emptyList());
        mangrove.throughWater = true;
        // A mangrove's prop roots reach 3-5 from its trunk and its surface roots run up to 7 past them: trunks 8 apart keep one tree's roots out of its neighbor's.
        mangrove.minSpacing = 8;
        DEFS.add(mangrove);

        // Vanilla's azalea tree is oak logs with azalea leaves, one in four flowering.
        Def azalea = new Def("azalea", CC, "azalea",
                list(new LeavesDef("azalea_leaves", 2, "deciduous", 3), new LeavesDef("flowering_azalea_leaves", 3, "deciduous", 3)),
                list(new SpeciesDef("azalea", Shapes::azalea, 0)),
                list("azalea", "flowering_azalea"), Collections.<String>emptyList());
        azalea.logOwner = new String[] {"minecraft", "log"};
        // Dynamic Trees-style: a thin, tapering trunk and limbs, leaves round the twigs of each forked end (Shapes#azalea).
        azalea.tapering = 0.15F;
        // 1.18's #azalea_grows_on: #dirt, #sand, #terracotta, snow_block, powder_snow (RootSystemFeature).
        azalea.worldgenSoils = new String[] {"sandlike", "hardclaylike", Trees.AZALEA_SNOW};
        // Two crowns' width apart (an azalea's reaches about 3 out), as vanilla's lone azaleas over lush caves stand.
        azalea.minSpacing = 6;
        DEFS.add(azalea);

        Def paleOak = new Def("paleoak", TT, "pale_oak_log",
                list(new LeavesDef("pale_oak_leaves", 4, "darkoak", 3)),
                list(new SpeciesDef("paleoak", Shapes::paleOak, 0), new SpeciesDef("creakingpaleoak", Shapes::paleOak, 0)),
                list("pale_oak_sapling"), Collections.<String>emptyList());
        paleOak.thick = true;
        paleOak.twoByTwo = true;
        paleOak.darkOak = true;
        DEFS.add(paleOak);

        Def poplar = new Def("poplar", GD, "poplar_log",
                list(new LeavesDef("red_poplar_leaves", 5, "deciduous", 4), new LeavesDef("orange_poplar_leaves", 6, "deciduous", 4),
                        new LeavesDef("yellow_poplar_leaves", 7, "deciduous", 4)),
                list(new SpeciesDef("redpoplar", Shapes::poplar, 0), new SpeciesDef("orangepoplar", Shapes::poplar, 1),
                        new SpeciesDef("yellowpoplar", Shapes::poplar, 2)),
                list("poplar_sapling"), Collections.<String>emptyList());
        poplar.twigLength = 4;
        // A dense forest as vanilla's dappled forest: trunks at least 7 apart, crowns (reaching 5-7) meeting as a canopy.
        poplar.minSpacing = 7;
        // Many short twigs off its limbs: at 0.3 a block their sum is a whole log up to the fork; 0.15 tapers it.
        poplar.tapering = 0.15F;
        DEFS.add(poplar);

        // Huge fungi (Nether Update Backport): a stem of vanilla's height with ribs under a hanging wart hat, the
        // thick one (vanilla's 3x3 stem) Dynamic Trees' thick trunk, grown from four fungi or 6% of generated ones.
        for (String wood : new String[] {"crimson", "warped"}) {
            String wart = wood.equals("crimson") ? "minecraft:nether_wart_block" : "warped_wart_block";
            Def fungus = new Def(wood, NU, wood + "_stem",
                    list(new LeavesDef(wart, wood.equals("crimson") ? 8 : 9, "fungus", 0)),
                    list(new SpeciesDef(wood, Shapes::fungus, 0), new SpeciesDef("mega" + wood, Shapes::megaFungus, 0)),
                    list(wood + "_fungus"), Collections.<String>emptyList());
            fungus.fungus = true;
            fungus.nylium = NU + ":" + wood + "_nylium";
            fungus.thick = true;
            fungus.twoByTwo = true;
            fungus.twigChance = 0.0F;
            fungus.tapering = 0.15F;
            DEFS.add(fungus);
        }
    }

    /** A leaves or other block name: {@code modid:path}, or a path of the def's own backport. */
    @Nullable
    static Block block(Def def, String name) {
        int colon = name.indexOf(':');
        return colon > 0 ? block(name.substring(0, colon), name.substring(colon + 1)) : block(def.owner, name);
    }

    /** Dynamic Trees' soil type of a fungus's nylium. */
    static String nyliumSoil(Def def) {
        return "dtb" + def.family + "nylium";
    }

    /** Set by bone meal on a fungus's dynamic sapling: vanilla's fungi grow only with bone meal, never on their own. */
    static final ThreadLocal<BlockPos> BONEMEAL = new ThreadLocal<BlockPos>();

    @SubscribeEvent
    public void bonemeal(net.minecraftforge.event.entity.player.BonemealEvent event) {
        BONEMEAL.set(event.getPos());
    }

    /** The Potion of Burgeoning on a fungus's dynamic sapling grows it, as bone meal does. */
    @SubscribeEvent
    public void growthPotion(net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock event) {
        ItemStack held = event.getItemStack();
        if (held.isEmpty() || !(held.getItem() instanceof com.ferreusveritas.dynamictrees.api.substances.ISubstanceEffectProvider)
                || !(event.getWorld().getBlockState(event.getPos()).getBlock() instanceof BlockDynamicSapling)) {
            return;
        }
        if (((com.ferreusveritas.dynamictrees.api.substances.ISubstanceEffectProvider) held.getItem()).getSubstanceEffect(held)
                instanceof com.ferreusveritas.dynamictrees.systems.substances.SubstanceGrowth) {
            BONEMEAL.set(event.getPos());
        }
    }

    @SafeVarargs
    private static <T> List<T> list(T... items) {
        return Collections.unmodifiableList(Arrays.asList(items));
    }

    private Trees() {
    }

    @Nullable
    static Block block(String modid, String path) {
        Block b = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(modid, path));
        return b == null || b == Blocks.AIR ? null : b;
    }

    /** Once every item exists: the logs felled trees drop. */
    static void init() {
        for (Def def : DEFS) {
            if (def.treeFamily != null) {
                def.treeFamily.resolveLogDrop();
                if (def.treeFamily.getPrimitiveLogItemStack(1).isEmpty()) {
                    DynamicTreesBackport.LOGGER.warn("No item for the {} log: felled {} trees drop no logs.", def.family, def.family);
                }
            }
        }
    }

    static void preInit() {
        Trees trees = new Trees();
        MinecraftForge.EVENT_BUS.register(trees);
        // TerrainGen posts the sapling event on the terrain bus.
        MinecraftForge.TERRAIN_GEN_BUS.register(trees);
    }

    /** The trees of the installed backports, made once their blocks are registered. */
    /** A soil only mangroves take: clay ({@code MangrovePropaguleBlock.mayPlaceOn}). */
    static final String MANGROVE_SOIL = "dtbmangroveclay";
    /** Snow blocks and powder snow, which only the azalea tree generates on ({@code #azalea_grows_on}). */
    static final String AZALEA_SNOW = "dtbazaleasnow";

    /**
     * Vanilla's {@code #dirt} tag holds mud, muddy mangrove roots, moss, rooted dirt and pale moss, so every sapling (and every Dynamic Trees
     * tree) takes them as soil; clay only the mangrove.
     */
    private static void soils() {
        String[][] dirt = {{WU, "mud"}, {WU, "muddy_mangrove_roots"}, {CC, "moss_block"}, {CC, "rooted_dirt"}, {TT, "pale_moss_block"}, {GD, "mud"}, {TR, "mud"}, {"biomesoplenty", "mud"}};
        for (String[] d : dirt) {
            Block b = block(d[0], d[1]);
            if (b != null) {
                DirtHelper.registerSoil(b, "dirtlike");
            }
        }
        // Dynamic Trees knows only its own soil types: a new one is made before a block is registered as it.
        for (String type : new String[] {MANGROVE_SOIL, AZALEA_SNOW}) {
            if (DirtHelper.getSoilFlags(type) == 0) {
                DirtHelper.createNewAdjective(type);
            }
        }
        DirtHelper.registerSoil(Blocks.CLAY, MANGROVE_SOIL);
        DirtHelper.registerSoil(Blocks.SNOW, AZALEA_SNOW);
        for (Def def : DEFS) {
            if (def.fungus && def.present()) {
                Block nylium = block(def, def.nylium);
                if (nylium != null) {
                    if (DirtHelper.getSoilFlags(nyliumSoil(def)) == 0) {
                        DirtHelper.createNewAdjective(nyliumSoil(def));
                    }
                    DirtHelper.registerSoil(nylium, nyliumSoil(def));
                }
            }
        }
        Block powderSnow = block(CC, "powder_snow");
        if (powderSnow != null) {
            DirtHelper.registerSoil(powderSnow, AZALEA_SNOW);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void blocks(RegistryEvent.Register<Block> event) {
        soils();
        for (Def def : DEFS) {
            if (!def.present()) {
                continue;
            }
            IBlockState log = def.logState();
            List<IBlockState> leaves = new ArrayList<IBlockState>();
            for (LeavesDef l : def.leaves) {
                Block b = block(def, l.path);
                leaves.add(b == null ? null : b.getDefaultState());
            }
            Block nylium = def.fungus ? block(def, def.nylium) : null;
            if (log == null || leaves.contains(null) || def.fungus && nylium == null) {
                DynamicTreesBackport.LOGGER.warn("{} is installed without its {} tree blocks: no dynamic {}.", def.owner, def.family, def.family);
                continue;
            }
            for (int i = 0; i < def.leaves.size(); i++) {
                LeavesDef l = def.leaves.get(i);
                if (def.fungus) {
                    l.properties = new WartLeaves.Properties(leaves.get(i));
                    LeavesPaging.getLeavesMapForModId(DynamicTreesBackport.MOD_ID).computeIfAbsent(l.seq / 4,
                            k -> (BlockDynamicLeaves) new WartLeaves().setDefaultNaming(DynamicTreesBackport.MOD_ID, "leaves" + k));
                } else {
                    l.properties = new BackportLeavesProperties(leaves.get(i), l.cellKit.equals("vanilla") ? VanillaFoliageKit.INSTANCE
                            : TreeRegistry.findCellKit(new ResourceLocation("dynamictrees", l.cellKit)), l.smother, l.light);
                    leavesBlock(l.seq);
                }
                LeavesPaging.getLeavesBlockForSequence(DynamicTreesBackport.MOD_ID, l.seq, l.properties);
            }
            def.treeFamily = BackportFamily.create(def, log);
            List<Block> blocks = new ArrayList<Block>();
            def.treeFamily.getRegisterableBlocks(blocks);
            if (def.fungus) {
                def.rooty = new RootyNylium(def.family, nylium, false);
                def.rootySpecies = new RootyNylium(def.family, nylium, true);
                blocks.add(def.rooty);
                blocks.add(def.rootySpecies);
            }
            if (def.family.equals("paleoak")) {
                CreakingHearts.create(def.treeFamily, blocks);
            }
            if (def.family.equals("mangrove")) {
                MangroveRoots.block = new MangroveRootBlock();
                blocks.add(MangroveRoots.block);
                WetSapling.block = new WetSapling();
                blocks.add(WetSapling.block);
            }
            event.getRegistry().registerAll(blocks.toArray(new Block[0]));
        }
        event.getRegistry().registerAll(LeavesPaging.getLeavesMapForModId(DynamicTreesBackport.MOD_ID).values().toArray(new Block[0]));
    }

    /** Our leaves blocks pass the backport leaves' particles on (cherry petals, falling pale oak leaves). */
    private static void leavesBlock(int seq) {
        int key = seq / 4;
        LeavesPaging.getLeavesMapForModId(DynamicTreesBackport.MOD_ID).computeIfAbsent(key,
                k -> (BlockDynamicLeaves) new BackportLeaves().setDefaultNaming(DynamicTreesBackport.MOD_ID, "leaves" + k));
    }

    @SubscribeEvent
    public void items(RegistryEvent.Register<Item> event) {
        for (Def def : DEFS) {
            if (def.treeFamily != null) {
                List<Item> items = new ArrayList<Item>();
                def.treeFamily.getRegisterableItems(items);
                event.getRegistry().registerAll(items.toArray(new Item[0]));
            }
        }
    }

    @SubscribeEvent
    public void species(RegistryEvent.Register<Species> event) {
        for (Def def : DEFS) {
            if (def.treeFamily != null) {
                for (SpeciesDef s : def.species) {
                    event.getRegistry().register(s.species);
                }
            }
        }
    }

    /**
     * Dynamic Trees' trade between sapling and seed, with a dirt bucket: each backport sapling gives the tree's seed,
     * and the seed gives the first sapling (the azalea bush, not the flowering one).
     */
    @SubscribeEvent
    public void recipes(RegistryEvent.Register<IRecipe> event) {
        for (Def def : DEFS) {
            if (def.treeFamily == null) {
                continue;
            }
            Species common = def.treeFamily.getCommonSpecies();
            ItemStack seed = common.getSeedStack(1);
            for (int i = 0; i < def.saplings.size(); i++) {
                ItemStack sapling = def.sapling(i);
                if (i == 0) {
                    ModRecipes.createDirtBucketExchangeRecipes(sapling, seed, true);
                } else {
                    ModRecipes.createSaplingToSeedWithDirtBucketRecipe(sapling, seed, "seed" + i, common.getRegistryName());
                }
            }
        }
    }

    /**
     * A placed backport sapling becomes Dynamic Trees' sapling of that tree at once, as Dynamic Trees does for vanilla
     * saplings. Where the dynamic sapling could not stand (under water, next to another sapling or a trunk), the
     * backport's sapling stays and grows as before ({@link #sapling}). On both sides, as Dynamic Trees does: the client
     * shows the dynamic sapling at once instead of the backport's sapling first, and both pick the same species.
     */
    /**
     * The mangrove's own fruit is Dynamic Trees' seed: a propagule hanging from the tree (and one a seed planted under
     * water) drops the dynamic mangrove's seed, broken by hand or fallen, as every other tree gives its seed.
     */
    @SubscribeEvent
    public void propaguleDrops(BlockEvent.HarvestDropsEvent event) {
        IBlockState state = event.getState();
        Block block = state.getBlock();
        ResourceLocation name = block.getRegistryName();
        if (name == null || !name.getNamespace().equals(WU) || !name.getPath().equals("mangrove_propagule") || event.getWorld().isRemote) {
            return;
        }
        boolean hanging = false;
        for (net.minecraft.block.properties.IProperty<?> p : state.getPropertyKeys()) {
            if (p.getName().equals("hanging")) {
                hanging = Boolean.TRUE.equals(state.getValue(p));
            }
        }
        boolean seeded = SeededPropagules.take(event.getWorld(), event.getPos());
        Def mangrove = null;
        for (Def def : DEFS) {
            if (def.family.equals("mangrove") && def.treeFamily != null) {
                mangrove = def;
            }
        }
        if (mangrove == null || !(hanging || seeded)) {
            return;
        }
        Item propagule = Item.getItemFromBlock(block);
        ItemStack seed = mangrove.treeFamily.getCommonSpecies().getSeedStack(1);
        List<ItemStack> drops = event.getDrops();
        for (int i = 0; i < drops.size(); i++) {
            ItemStack d = drops.get(i);
            if (d.getItem() == propagule) {
                ItemStack s = seed.copy();
                s.setCount(d.getCount());
                drops.set(i, s);
            }
        }
    }

    @SubscribeEvent
    public void placed(BlockEvent.PlaceEvent event) {
        if (!replacesSaplings()) {
            return;
        }
        World world = event.getWorld();
        IBlockState placed = event.getPlacedBlock();
        Def def = defForSapling(placed.getBlock());
        if (def == null) {
            return;
        }
        BlockPos pos = event.getPos();
        BackportSpecies common = def.species.get(0).species;
        if (!BlockDynamicSapling.canSaplingStay(world, common, pos)) {
            return;
        }
        world.setBlockToAir(pos);
        if (!common.plantSapling(world, pos)) {
            world.setBlockState(pos, placed);
        }
    }

    /** Dynamic Trees' {@code replaceVanillaSapling} (off by default): whether saplings become dynamic ones. */
    static boolean replacesSaplings() {
        return com.ferreusveritas.dynamictrees.ModConfigs.replaceVanillaSapling;
    }

    @Nullable
    private static Def defForSapling(Block block) {
        ResourceLocation name = block.getRegistryName();
        if (name == null) {
            return null;
        }
        for (Def def : DEFS) {
            if (def.treeFamily != null && def.owner.equals(name.getNamespace()) && def.saplings.contains(name.getPath())) {
                return def;
            }
        }
        return null;
    }

    /**
     * The backports' saplings fire Forge's sapling event before growing their static tree; with Dynamic Trees the
     * sapling becomes a dynamic tree instead (as Dynamic Trees does for vanilla saplings), which then grows on its own.
     */
    @SubscribeEvent
    public void sapling(SaplingGrowTreeEvent event) {
        World world = event.getWorld();
        BlockPos pos = event.getPos();
        if (world.isRemote || event.getResult() == Event.Result.DENY) {
            return;
        }
        Block block = world.getBlockState(pos).getBlock();
        ResourceLocation name = block.getRegistryName();
        // As Dynamic Trees does for vanilla's saplings: only with replaceVanillaSapling on does a backport's sapling
        // grow the dynamic tree; a propagule a mangrove seed planted under water always does (the seed is Dynamic Trees').
        if (name == null) {
            return;
        }
        boolean seeded = SeededPropagules.take(world, pos);
        if (!replacesSaplings() && !seeded) {
            return;
        }
        for (Def def : DEFS) {
            if (def.treeFamily == null || !def.owner.equals(name.getNamespace()) || !def.saplings.contains(name.getPath())) {
                continue;
            }
            Random random = event.getRand();
            BackportSpecies species = def.species.get(def.species.size() == 1 ? 0 : speciesIndex(def, random)).species;
            BlockPos at = pos;
            if (def.twoByTwo) {
                at = twoByTwo(world, pos, block);
                if (at == null) {
                    return; // a lone pale oak sapling does not grow, as in vanilla
                }
            }
            if (species.plant(world, at, def.twoByTwo ? block : null)) {
                event.setResult(Event.Result.DENY);
            }
            return;
        }
    }

    /**
     * Dynamic Trees' biome table for the backports' biomes it grows itself ({@code assets/dtbackport/worldgen/default.json}):
     * the pale garden, placed and spaced as Dynamic Trees' roofed forests.
     */
    @SubscribeEvent
    public void biomeTable(com.ferreusveritas.dynamictrees.api.WorldGenRegistry.BiomeDataBasePopulatorRegistryEvent event) {
        event.register(new com.ferreusveritas.dynamictrees.worldgen.BiomeDataBasePopulatorJson(
                new ResourceLocation(DynamicTreesBackport.MOD_ID, "worldgen/default.json")));
    }

    /** Mangrove: 85% tall, as the swamp's {@code mangrove_vegetation}; poplar: one of the three colors. */
    static int speciesIndex(Def def, Random random) {
        if (def.family.equals("mangrove")) {
            return random.nextFloat() < 0.85F ? 1 : 0;
        }
        if (def.family.equals("paleoak")) {
            return 0; // the creaking pale oak only generates (a pale garden's heart tree), as vanilla's
        }
        if (def.fungus) {
            return 0; // the thick fungus grows from four fungi, or 6% of generated ones (BackportSpecies)
        }
        return random.nextInt(def.species.size());
    }

    /** {@code TreeGrower}'s 2x2 search: the north-west corner of a square of four of this sapling, or null. */
    @Nullable
    private static BlockPos twoByTwo(World world, BlockPos pos, Block sapling) {
        for (int i = 0; i >= -1; i--) {
            for (int j = 0; j >= -1; j--) {
                BlockPos c = pos.add(i, 0, j);
                if (world.getBlockState(c).getBlock() == sapling && world.getBlockState(c.east()).getBlock() == sapling
                        && world.getBlockState(c.south()).getBlock() == sapling
                        && world.getBlockState(c.south().east()).getBlock() == sapling) {
                    return c;
                }
            }
        }
        return null;
    }

    /**
     * For the server check: the logs planned for a tree of one of these species with its root here (absolute
     * positions), or null for another species.
     */
    @Nullable
    public static java.util.Set<BlockPos> plannedLogs(World world, BlockPos root, Species species) {
        if (!(species instanceof BackportSpecies) || ((BackportSpecies) species).dark()) {
            return null;
        }
        return ((BackportSpecies) species).planFor(world, root).absolute(root);
    }

    /** The vanilla foliage placer's leaves for a tree (absolute), for the check; null for a dark oak. */
    public static java.util.Set<BlockPos> plannedLeaves(World world, BlockPos root, Species species) {
        if (!(species instanceof BackportSpecies) || ((BackportSpecies) species).dark()) {
            return null;
        }
        java.util.Set<BlockPos> out = new java.util.LinkedHashSet<BlockPos>();
        for (BlockPos p : ((BackportSpecies) species).planFor(world, root).allLeaves()) {
            out.add(root.add(p));
        }
        return out;
    }

    static LeavesProperties leaves(Def def, int index) {
        return def.leaves.get(index).properties;
    }
}
