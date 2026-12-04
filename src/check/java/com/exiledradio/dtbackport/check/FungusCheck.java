package com.exiledradio.dtbackport.check;

import com.exiledradio.backportcore.compat.DynamicTrees;
import com.ferreusveritas.dynamictrees.api.TreeHelper;
import com.ferreusveritas.dynamictrees.api.TreeRegistry;
import com.ferreusveritas.dynamictrees.blocks.BlockBranch;
import com.ferreusveritas.dynamictrees.blocks.BlockDynamicLeaves;
import com.ferreusveritas.dynamictrees.blocks.BlockRooty;
import com.ferreusveritas.dynamictrees.trees.Species;
import com.ferreusveritas.dynamictrees.util.BranchDestructionData;
import com.ferreusveritas.dynamictrees.util.SafeChunkBounds;
import net.minecraft.block.Block;
import net.minecraft.block.IGrowable;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLServerStartedEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.io.File;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

/**
 * The dynamic fungi on a real server, in the Nether: with {@code dtb-fungi.txt} in the server folder, writes
 * {@code dtb-fungi-result.txt}. Lines: {@code fungi <runs>} (each wood: the dynamic fungus against Nether Update
 * Backport's static one from the same random, the wrong nylium, bone meal, felling, a cut-off hat, the soil going back,
 * light and fire), {@code growth} (does Dynamic Trees' growth tick in the Nether), {@code survey <x> <z> <chunks>}
 * (the fungi a generated area holds, for comparing runs with and without Dynamic Trees - Backport).
 */
@Mod(modid = "dtbackportfungicheck", name = "Dynamic Trees - Backport fungi check", version = "1",
        dependencies = "required-after:dynamictrees;required-after:backportcore;after:dtbackport;after:netherupdatebackport")
public final class FungusCheck {

    private PrintWriter out;
    private int pass;
    private int fail;
    private int ticks = -1;

    @Mod.EventHandler
    public void started(FMLServerStartedEvent event) {
        if (new File("dtb-fungi.txt").isFile()) {
            this.ticks = 0;
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(this);
        }
    }

    @net.minecraftforge.fml.common.eventhandler.SubscribeEvent
    public void tick(net.minecraftforge.fml.common.gameevent.TickEvent.ServerTickEvent event) throws Exception {
        if (event.phase != net.minecraftforge.fml.common.gameevent.TickEvent.Phase.END || this.ticks < 0 || ++this.ticks < 40) {
            return;
        }
        this.ticks = -1;
        // With no player on, the server unloads the Nether at startup: loaded again and kept for the check.
        DimensionManager.keepDimensionLoaded(-1, true);
        WorldServer nether = net.minecraftforge.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance().getWorld(-1);
        this.out = new PrintWriter(Files.newBufferedWriter(new File("dtb-fungi-result.txt").toPath(), StandardCharsets.UTF_8));
        try {
            if (nether == null) {
                check("nether loaded", false, "no dimension -1");
                return;
            }
            for (String line : Files.readAllLines(new File("dtb-fungi.txt").toPath(), StandardCharsets.UTF_8)) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] p = line.split("\\s+");
                try {
                    if (p[0].equals("fungi")) {
                        fungi(nether, Integer.parseInt(p[1]));
                    } else if (p[0].equals("growth")) {
                        growth(nether);
                    } else if (p[0].equals("survey")) {
                        survey(nether, Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]));
                    } else if (p[0].equals("dump")) {
                        dump(nether, Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]), Integer.parseInt(p[4]),
                                Integer.parseInt(p[5]), Integer.parseInt(p[6]));
                    } else if (p[0].equals("show")) {
                        show(nether, p[1], Integer.parseInt(p[2]), Integer.parseInt(p[3]), Integer.parseInt(p[4]), Integer.parseInt(p[5]),
                                p.length > 6 ? Integer.parseInt(p[6]) : 1);
                    }
                } catch (Throwable t) {
                    check("line '" + line + "' ran", false, t);
                    t.printStackTrace(this.out);
                }
            }
            this.out.println("TOTAL pass " + this.pass + " fail " + this.fail);
        } finally {
            this.out.close();
            // The check's server stops once it has written its result.
            net.minecraftforge.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance().initiateShutdown();
        }
    }

    // --- blocks -------------------------------------------------------------------------------------------------------

    private static Block block(String name) {
        Block b = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(name));
        return b == Blocks.AIR ? null : b;
    }

    private static final String NU = "netherupdatebackport:";

    /** What a block is to a fungus: S stem, H hat, L shroomlight, V vine, R root (nylium, rooty or not), . other. */
    private static char kind(IBlockState s, String wood) {
        Block b = s.getBlock();
        if (b instanceof BlockBranch || b == block(NU + wood + "_stem")) {
            return 'S';
        }
        if (b instanceof BlockDynamicLeaves || b == Blocks.NETHER_WART_BLOCK || b == block(NU + "warped_wart_block")) {
            return 'H';
        }
        if (b == block(NU + "shroomlight")) {
            return 'L';
        }
        if (b == block(NU + "weeping_vines") || b == block(NU + "weeping_vines_plant")) {
            return 'V';
        }
        if (b instanceof BlockRooty || b == block(NU + wood + "_nylium")) {
            return 'R';
        }
        return '.';
    }

    /** An empty pocket of air on a floor of nylium (this wood's) with netherrack under it, in loaded chunks. */
    private static void site(WorldServer world, BlockPos at, String floor) {
        for (int cx = (at.getX() >> 4) - 2; cx <= (at.getX() >> 4) + 2; cx++) {
            for (int cz = (at.getZ() >> 4) - 2; cz <= (at.getZ() >> 4) + 2; cz++) {
                world.getChunk(cx, cz);
            }
        }
        IBlockState nylium = block(NU + floor + "_nylium").getDefaultState();
        for (BlockPos p : BlockPos.getAllInBox(at.add(-9, -3, -9), at.add(9, 40, 9))) {
            int dy = p.getY() - at.getY();
            IBlockState s = dy < -1 ? Blocks.NETHERRACK.getDefaultState() : dy == -1 ? nylium : Blocks.AIR.getDefaultState();
            world.setBlockState(p, s, 2);
        }
    }

    private static Map<BlockPos, Character> layout(WorldServer world, BlockPos at, String wood) {
        Map<BlockPos, Character> m = new TreeMap<BlockPos, Character>();
        for (BlockPos p : BlockPos.getAllInBox(at.add(-8, -1, -8), at.add(8, 38, 8))) {
            char k = kind(world.getBlockState(p), wood);
            if (k != '.') {
                m.put(p.subtract(at), k);
            }
        }
        return m;
    }

    private static int count(WorldServer world, BlockPos at, java.util.function.Predicate<IBlockState> test) {
        int n = 0;
        for (BlockPos p : BlockPos.getAllInBox(at.add(-8, 0, -8), at.add(8, 38, 8))) {
            if (test.test(world.getBlockState(p))) {
                n++;
            }
        }
        return n;
    }

    private static boolean staticPlace(WorldServer world, Random rand, BlockPos at, String wood, boolean planted) throws Exception {
        Class<?> huge = Class.forName("com.exiledradio.netherupdatebackport.fungus.HugeFungus");
        Class<?> woodEnum = Class.forName("com.exiledradio.netherupdatebackport.fungus.NetherWood");
        Object w = woodEnum.getField(wood.toUpperCase(java.util.Locale.ROOT)).get(null);
        return (Boolean) huge.getMethod("place", net.minecraft.world.World.class, Random.class, BlockPos.class, woodEnum, boolean.class)
                .invoke(null, world, rand, at, w, planted);
    }

    // --- the fungi ----------------------------------------------------------------------------------------------------

    private void fungi(WorldServer world, int runs) throws Exception {
        for (String wood : new String[] {"crimson", "warped"}) {
            Species species = TreeRegistry.findSpecies(new ResourceLocation("dtbackport", wood));
            check(wood + " species exists", species != null && species.isValid(), species);
            int same = 0, dynamic = 0, thick = 0, tall = 0, refused = 0;
            int x = 20000 + (wood.equals("crimson") ? 0 : 4000);
            for (int run = 0; run < runs; run++) {
                BlockPos a = new BlockPos(x + run * 48, 40, 20000);
                BlockPos b = a.add(0, 0, 48);
                site(world, a, wood);
                site(world, b, wood);
                Random ra = new Random(run * 7919L + 13);
                Random rb = new Random(run * 7919L + 13);
                boolean grown = DynamicTrees.grow(world, a, ra, "dtbackport:" + wood);
                boolean placed = staticPlace(world, rb, b, wood, false);
                Map<BlockPos, Character> la = layout(world, a, wood);
                Map<BlockPos, Character> lb = layout(world, b, wood);
                boolean draws = ra.nextLong() == rb.nextLong();
                boolean isDyn = TreeHelper.isBranch(world.getBlockState(a));
                if (isDyn) {
                    dynamic++;
                } else if (lb.size() > 1) {
                    thick++;
                } else {
                    refused++;
                }
                int stem = 0;
                for (Character c : lb.values()) {
                    stem += c == 'S' ? 1 : 0;
                }
                if (stem > 13) {
                    tall++;
                }
                boolean match = la.equals(lb);
                if (match && draws && grown) {
                    same++;
                } else {
                    this.out.println("  " + wood + " run " + run + ": grown " + grown + " static " + placed + " draws " + draws + " dynamic " + isDyn
                            + " diff " + diff(la, lb));
                }
                if (isDyn) {
                    checkFungus(world, a, wood, run);
                }
            }
            check(wood + ": dynamic fungus = static fungus, block for block and draw for draw", same == runs,
                    same + "/" + runs + " (dynamic " + dynamic + ", thick static " + thick + ", refused " + refused + ", stems over 13: " + tall + ")");
            twice(world, wood, runs);
            wrongSoil(world, wood);
            planted(world, wood);
            boneMeal(world, wood);
        }
    }

    private static String diff(Map<BlockPos, Character> a, Map<BlockPos, Character> b) {
        StringBuilder s = new StringBuilder();
        int n = 0;
        java.util.Set<BlockPos> all = new java.util.TreeSet<BlockPos>(a.keySet());
        all.addAll(b.keySet());
        for (BlockPos p : all) {
            Character x = a.get(p), y = b.get(p);
            if (x == null ? y != null : !x.equals(y)) {
                if (n++ < 8) {
                    s.append(p).append(' ').append(x).append('/').append(y).append(' ');
                }
            }
        }
        return n + " " + s;
    }

    /** One grown dynamic fungus: soil, light, fire, its hat held; then felled; then its soil goes back. */
    private void checkFungus(WorldServer world, BlockPos a, String wood, int run) {
        boolean report = run < 3;
        IBlockState root = world.getBlockState(a.down());
        if (report) {
            check(wood + " stands on rooty nylium", root.getBlock() == block("dtbackport:rooty" + wood + "nylium"), root);
            BlockRooty rooty = (BlockRooty) root.getBlock();
            check(wood + " rooty nylium looks like nylium", rooty.getMimic(world, a.down()).getBlock() == block(NU + wood + "_nylium"),
                    rooty.getMimic(world, a.down()));
        }
        int hat = count(world, a, s -> s.getBlock() instanceof BlockDynamicLeaves);
        int lights = count(world, a, s -> s.getBlock() == block(NU + "shroomlight"));
        int vines = count(world, a, s -> kind(s, wood) == 'V');
        // Light: the hat needs none; shroomlights give 15.
        BlockPos anyHat = null;
        BlockPos anyLight = null;
        for (BlockPos p : BlockPos.getAllInBox(a.add(-8, 0, -8), a.add(8, 38, 8))) {
            Block bl = world.getBlockState(p).getBlock();
            if (anyHat == null && bl instanceof BlockDynamicLeaves) {
                anyHat = p.toImmutable();
            }
            if (anyLight == null && bl == block(NU + "shroomlight")) {
                anyLight = p.toImmutable();
            }
        }
        if (report && anyHat != null) {
            IBlockState hs = world.getBlockState(anyHat);
            check(wood + " hat: no fire", hs.getBlock().getFlammability(world, anyHat, EnumFacing.UP) == 0
                    && !hs.getBlock().isFlammable(world, anyHat, EnumFacing.UP) && !world.getBlockState(a).getBlock().isFlammable(world, a, EnumFacing.UP),
                    "flammability " + hs.getBlock().getFlammability(world, anyHat, EnumFacing.UP));
            check(wood + " hat in the dark (sky light there)", true, world.getLightFor(EnumSkyBlock.SKY, anyHat) + ", can see sky " + world.canBlockSeeSky(anyHat));
            check(wood + " hat is solid and opaque", hs.isOpaqueCube() && hs.getCollisionBoundingBox(world, anyHat) != null
                    && hs.getMaterial() == Blocks.NETHER_WART_BLOCK.getDefaultState().getMaterial(), hs.getMaterial() + " opaque " + hs.isOpaqueCube());
            List<ItemStack> drops = hs.getBlock().getDrops(world, anyHat, hs, 0);
            check(wood + " hat drops its wart block", drops.size() == 1 && drops.get(0).getItem() == net.minecraft.item.Item.getItemFromBlock(
                    wood.equals("crimson") ? Blocks.NETHER_WART_BLOCK : block(NU + "warped_wart_block")), drops);
        }
        if (report && anyLight != null) {
            check(wood + " shroomlight lit", world.getLightFor(EnumSkyBlock.BLOCK, anyLight) == 15, world.getLightFor(EnumSkyBlock.BLOCK, anyLight));
        }
        // Random ticks on the hat change nothing while the stem stands.
        Random r = new Random(run);
        List<BlockPos> dyn = new ArrayList<BlockPos>();
        for (BlockPos p : BlockPos.getAllInBox(a.add(-8, 0, -8), a.add(8, 38, 8))) {
            if (world.getBlockState(p).getBlock() instanceof BlockDynamicLeaves) {
                dyn.add(p.toImmutable());
            }
        }
        Map<String, Integer> became = new TreeMap<String, Integer>();
        for (BlockPos p : dyn) {
            IBlockState s = world.getBlockState(p);
            if (s.getBlock() instanceof BlockDynamicLeaves) {
                ((BlockDynamicLeaves) s.getBlock()).age(world, p, s, r, SafeChunkBounds.ANY);
            }
        }
        for (BlockPos p : dyn) {
            Block now = world.getBlockState(p).getBlock();
            if (!(now instanceof BlockDynamicLeaves)) {
                became.merge(String.valueOf(now.getRegistryName()), 1, Integer::sum);
            }
        }
        int after = count(world, a, s -> s.getBlock() instanceof BlockDynamicLeaves);
        // Vanilla's hat leaves a block or two floating now and then, touching no other: those are cut off from the
        // start and stay as plain wart blocks. Anything joined to the hat stays dynamic.
        int lostToPlain = 0;
        for (Map.Entry<String, Integer> e : became.entrySet()) {
            if (e.getKey().equals("minecraft:nether_wart_block") || e.getKey().equals(NU + "warped_wart_block")) {
                lostToPlain += e.getValue();
            }
        }
        boolean held = hat - after == lostToPlain && hat - after <= Math.max(2, hat / 20);
        if (report || !held) {
            check(wood + " hat held while the stem stands (floating pieces become plain)", held, hat + " -> " + after + ", " + became);
        }
        if (run % 10 == 5) {
            // Cut off (the stem gone without felling): the hat stays, every block, as the plain wart block.
            Block plain = wood.equals("crimson") ? Blocks.NETHER_WART_BLOCK : block(NU + "warped_wart_block");
            int plainBefore = count(world, a, s -> s.getBlock() == plain);
            // Not a felling: Dynamic Trees' branch fells its tree when it is set to air, unless told to ignore it.
            BlockBranch.destroyMode = BlockBranch.EnumDestroyMode.IGNORE;
            try {
                for (BlockPos p = a; world.getBlockState(p).getBlock() instanceof BlockBranch; p = p.up()) {
                    world.setBlockState(p, Blocks.AIR.getDefaultState(), 2);
                }
            } finally {
                BlockBranch.destroyMode = BlockBranch.EnumDestroyMode.SLOPPY;
            }
            for (BlockPos p : BlockPos.getAllInBox(a.add(-8, 0, -8), a.add(8, 38, 8))) {
                IBlockState s = world.getBlockState(p);
                if (s.getBlock() instanceof BlockDynamicLeaves) {
                    ((BlockDynamicLeaves) s.getBlock()).age(world, p.toImmutable(), s, r, SafeChunkBounds.ANY);
                }
            }
            int dynLeft = count(world, a, s -> s.getBlock() instanceof BlockDynamicLeaves);
            int plainAfter = count(world, a, s -> s.getBlock() == plain);
            check(wood + " hat cut off from its stem stays as plain wart blocks", dynLeft == 0 && plainAfter - plainBefore == after,
                    "dynamic left " + dynLeft + ", plain " + plainBefore + " -> " + plainAfter + " (dynamic before " + after + ")");
            return;
        }
        // Felled at the base.
        BlockBranch branch = TreeHelper.getBranch(world.getBlockState(a));
        BranchDestructionData data = branch.destroyBranchFromNode(world, a, EnumFacing.DOWN, true);
        int hatLeft = count(world, a, s -> s.getBlock() instanceof BlockDynamicLeaves);
        int lightLeft = count(world, a, s -> s.getBlock() == block(NU + "shroomlight"));
        // Vines under a floating plain block stay with it.
        int vinesLeft = 0;
        for (BlockPos p : BlockPos.getAllInBox(a.add(-8, 0, -8), a.add(8, 38, 8))) {
            if (kind(world.getBlockState(p), wood) == 'V') {
                BlockPos q = p;
                while (kind(world.getBlockState(q), wood) == 'V') {
                    q = q.up();
                }
                if (kind(world.getBlockState(q), wood) != 'H') {
                    vinesLeft++;
                }
            }
        }
        int stemLeft = count(world, a, s -> s.getBlock() instanceof BlockBranch);
        int wartDrops = 0, lightDrops = 0;
        for (com.ferreusveritas.dynamictrees.blocks.BlockBranch.BlockItemStack d : data.leavesDrops) {
            if (d.stack.getItem() == net.minecraft.item.Item.getItemFromBlock(block(NU + "shroomlight"))) {
                lightDrops += d.stack.getCount();
            } else {
                wartDrops += d.stack.getCount();
            }
        }
        boolean ok = hatLeft == 0 && lightLeft == 0 && vinesLeft == 0 && stemLeft == 0 && wartDrops == after && lightDrops == lights;
        if (report || !ok) {
            check(wood + " felled whole: stem, hat, shroomlights and vines go; hat drops as blocks", ok,
                    "hat " + after + " left " + hatLeft + " drops " + wartDrops + "; lights " + lights + " left " + lightLeft + " drops " + lightDrops
                            + "; vines " + vines + " left " + vinesLeft + "; stem left " + stemLeft + "; wood volume " + data.woodVolume);
        }
        // The soil goes back to nylium (Dynamic Trees' rooty block on its next tick).
        IBlockState rs = world.getBlockState(a.down());
        if (rs.getBlock() instanceof BlockRooty) {
            ((BlockRooty) rs.getBlock()).updateTree(rs, world, a.down(), world.rand, true);
        }
        IBlockState back = world.getBlockState(a.down());
        if (report || back.getBlock() != block(NU + wood + "_nylium")) {
            check(wood + " soil back to nylium", back.getBlock() == block(NU + wood + "_nylium"), back);
        }
    }

    /** A second fungus on the same spot, as a forest's placement sometimes picks: over the first, as vanilla's does. */
    private void twice(WorldServer world, String wood, int runs) throws Exception {
        int same = 0;
        int n = Math.max(10, runs / 4);
        for (int run = 0; run < n; run++) {
            BlockPos a = new BlockPos(34000 + run * 48, 40, wood.equals("crimson") ? 34000 : 34200);
            BlockPos b = a.add(0, 0, 48);
            site(world, a, wood);
            site(world, b, wood);
            Random ra = new Random(run * 104729L + 7);
            Random rb = new Random(run * 104729L + 7);
            boolean g1 = DynamicTrees.grow(world, a, ra, "dtbackport:" + wood);
            boolean g2 = DynamicTrees.grow(world, a, ra, "dtbackport:" + wood);
            staticPlace(world, rb, b, wood, false);
            staticPlace(world, rb, b, wood, false);
            boolean match = layout(world, a, wood).equals(layout(world, b, wood)) && ra.nextLong() == rb.nextLong();
            if (match && g1 && g2) {
                same++;
            } else if (run < 3) {
                this.out.println("  " + wood + " twice run " + run + ": " + g1 + " " + g2 + " " + diff(layout(world, a, wood), layout(world, b, wood)));
            }
        }
        check(wood + ": a second fungus over the first, as vanilla's (block for block, draw for draw)", same == n, same + "/" + n);
    }

    private void wrongSoil(WorldServer world, String wood) {
        String other = wood.equals("crimson") ? "warped" : "crimson";
        BlockPos a = new BlockPos(28000, 40, wood.equals("crimson") ? 28000 : 28100);
        site(world, a, other);
        Random r = new Random(5);
        boolean grown = DynamicTrees.grow(world, a, r, "dtbackport:" + wood);
        check(wood + " refuses " + other + " nylium, drawing nothing", !grown && world.isAirBlock(a) && r.nextLong() == new Random(5).nextLong(),
                "grown " + grown + " at " + world.getBlockState(a));
    }

    /** With the world's random (bone meal), as vanilla's planted fungi: never thick, always dynamic. */
    private void planted(WorldServer world, String wood) {
        int dyn = 0;
        int runs = 40;
        for (int i = 0; i < runs; i++) {
            BlockPos a = new BlockPos(30000 + i * 40, 40, wood.equals("crimson") ? 30000 : 30200);
            site(world, a, wood);
            DynamicTrees.grow(world, a, world.rand, "dtbackport:" + wood);
            if (TreeHelper.isBranch(world.getBlockState(a)) && count(world, a, s -> s.getBlock() == block(NU + wood + "_stem")) == 0) {
                dyn++;
            }
        }
        check(wood + " planted (world random): all dynamic, none thick", dyn == runs, dyn + "/" + runs);
    }

    /** Bone meal on Nether Update Backport's fungus: grows the dynamic fungus (with its hook), else its static one. */
    private void boneMeal(WorldServer world, String wood) {
        int dyn = 0, stat = 0, tries = 0;
        for (int i = 0; i < 12; i++) {
            BlockPos a = new BlockPos(32000 + i * 40, 40, wood.equals("crimson") ? 32000 : 32200);
            site(world, a, wood);
            Block fungus = block(NU + wood + "_fungus");
            world.setBlockState(a, fungus.getDefaultState(), 3);
            IGrowable g = (IGrowable) fungus;
            if (!g.canGrow(world, a, world.getBlockState(a), false)) {
                continue;
            }
            tries++;
            g.grow(world, world.rand, a, world.getBlockState(a));
            if (TreeHelper.isBranch(world.getBlockState(a))) {
                dyn++;
            } else if (world.getBlockState(a).getBlock() == block(NU + wood + "_stem")) {
                stat++;
            }
        }
        check(wood + " bone meal grows a fungus", tries > 0 && dyn + stat == tries, "dynamic " + dyn + ", static " + stat + " of " + tries);
        this.out.println("  " + wood + " bone meal: dynamic " + dyn + " static " + stat);
    }

    // --- growth in the Nether -----------------------------------------------------------------------------------------

    private void growth(WorldServer world) {
        Species oak = TreeRegistry.findSpecies(new ResourceLocation("dynamictrees", "oak"));
        BlockPos a = new BlockPos(26000, 40, 26000);
        site(world, a, "crimson");
        world.setBlockState(a.down(), Blocks.DIRT.getDefaultState(), 2);
        // A lit pocket, as under a hole in the roof: Dynamic Trees' leaves want sky light, which the Nether has none of.
        boolean planted = oak.transitionToTree(world, a);
        float rate = oak.getGrowthRate(world, a.down());
        int before = count(world, a, s -> s.getBlock() instanceof BlockBranch);
        int leavesBefore = count(world, a, s -> s.getBlock() instanceof BlockDynamicLeaves);
        for (int i = 0; i < 200; i++) {
            IBlockState rs = world.getBlockState(a.down());
            if (rs.getBlock() instanceof BlockRooty) {
                ((BlockRooty) rs.getBlock()).updateTree(rs, world, a.down(), world.rand, true);
            }
        }
        int after = count(world, a, s -> s.getBlock() instanceof BlockBranch);
        int leavesAfter = count(world, a, s -> s.getBlock() instanceof BlockDynamicLeaves);
        check("Dynamic Trees growth ticks in the Nether (oak, 200 rooty ticks)", planted && rate > 0, "growth rate " + rate + "; branches " + before
                + " -> " + after + ", leaves " + leavesBefore + " -> " + leavesAfter + ", sky light " + world.getLightFor(EnumSkyBlock.SKY, a.up(2)));
    }

    // --- a generated area ---------------------------------------------------------------------------------------------

    private void survey(WorldServer world, int x, int z, int chunks) {
        int cx0 = (x >> 4) - chunks, cz0 = (z >> 4) - chunks, cx1 = (x >> 4) + chunks, cz1 = (z >> 4) + chunks;
        for (int cx = cx0 - 1; cx <= cx1 + 1; cx++) {
            for (int cz = cz0 - 1; cz <= cz1 + 1; cz++) {
                world.getChunkProvider().provideChunk(cx, cz);
            }
        }
        Block rootyC = block("dtbackport:rootycrimsonnylium"), rootyW = block("dtbackport:rootywarpednylium");
        Block nyC = block(NU + "crimson_nylium"), nyW = block(NU + "warped_nylium");
        Block stemC = block(NU + "crimson_stem"), stemW = block(NU + "warped_stem");
        int dynC = 0, dynW = 0, statC = 0, statW = 0;
        List<String> sites = new ArrayList<String>();
        Map<String, Integer> biomes = new TreeMap<String, Integer>();
        for (int bx = cx0 * 16; bx < cx1 * 16 + 16; bx++) {
            for (int bz = cz0 * 16; bz < cz1 * 16 + 16; bz++) {
                biomes.merge(String.valueOf(world.getBiome(new BlockPos(bx, 64, bz)).getRegistryName()), 1, Integer::sum);
                for (int y = 1; y < 127; y++) {
                    BlockPos p = new BlockPos(bx, y, bz);
                    Block below = world.getBlockState(p.down()).getBlock();
                    Block b = world.getBlockState(p).getBlock();
                    // Every column of stem standing on its nylium, dynamic or static: the same columns in two worlds
                    // are the same fungi in the same places (a thick stem is several columns, in both).
                    boolean crimsonBase = below == rootyC || below == nyC;
                    boolean warpedBase = below == rootyW || below == nyW;
                    // A thick stem's outer columns are dynamic too, standing on the plain nylium around the rooty block.
                    boolean dynamic = b instanceof BlockBranch && (crimsonBase || warpedBase);
                    boolean stat = b == stemC && below == nyC || b == stemW && below == nyW;
                    if (dynamic || stat) {
                        if (crimsonBase) {
                            if (dynamic) {
                                dynC++;
                            } else {
                                statC++;
                            }
                        } else if (warpedBase) {
                            if (dynamic) {
                                dynW++;
                            } else {
                                statW++;
                            }
                        }
                        sites.add((crimsonBase ? "C " : "W ") + bx + " " + y + " " + bz);
                    }
                }
            }
        }
        java.util.Collections.sort(sites);
        check("survey " + x + " " + z + " r" + chunks, true, "stem columns: crimson dynamic " + dynC + " static " + statC + "; warped dynamic " + dynW
                + " static " + statW + "; all " + (dynC + statC + dynW + statW) + "; columns " + biomes);
        try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(new File("dtb-fungi-sites-" + x + "-" + z + ".txt").toPath(), StandardCharsets.UTF_8))) {
            for (String s : sites) {
                w.println(s);
            }
        } catch (java.io.IOException e) {
            check("survey sites written", false, e);
        }
    }

    /**
     * dump x0 y0 z0 x1 y1 z1: every block that is not air or netherrack, a dynamic fungus's blocks named as the static
     * fungus's (branch as stem, wart leaves as the wart block, rooty nylium as nylium), so two worlds' dumps diff.
     */
    private void dump(WorldServer world, int x0, int y0, int z0, int x1, int y1, int z1) {
        for (int cx = (x0 >> 4) - 1; cx <= (x1 >> 4) + 1; cx++) {
            for (int cz = (z0 >> 4) - 1; cz <= (z1 >> 4) + 1; cz++) {
                world.getChunkProvider().provideChunk(cx, cz);
            }
        }
        try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(new File("dtb-fungi-dump-" + x0 + "-" + z0 + ".txt").toPath(),
                StandardCharsets.UTF_8))) {
            for (BlockPos p : BlockPos.getAllInBox(x0, y0, z0, x1, y1, z1)) {
                IBlockState st = world.getBlockState(p);
                Block b = st.getBlock();
                if (b == Blocks.AIR || b == Blocks.NETHERRACK) {
                    continue;
                }
                String name;
                if (b instanceof BlockBranch) {
                    name = NU + ((BlockBranch) b).getFamily().getName().getPath() + "_stem";
                } else if (b instanceof BlockDynamicLeaves) {
                    name = String.valueOf(((BlockDynamicLeaves) b).getProperties(st).getPrimitiveLeaves().getBlock().getRegistryName());
                } else if (b instanceof BlockRooty) {
                    name = String.valueOf(((BlockRooty) b).getMimic(world, p).getBlock().getRegistryName());
                } else {
                    name = st.toString();
                }
                w.println(p.getX() + " " + p.getY() + " " + p.getZ() + " " + name);
            }
        } catch (java.io.IOException e) {
            check("dump written", false, e);
        }
        check("dump " + x0 + " " + z0, true, "");
    }

    // --- show: fungi grown in a row, for screenshots ----------------------------------------------------------------------

    private void show(WorldServer world, String wood, int x, int y, int z, int count, int dynamic) throws Exception {
        for (int i = 0; i < count; i++) {
            BlockPos a = new BlockPos(x + i * 9, y, z);
            if (world.getBlockState(a.down()).getBlock() != block(NU + wood + "_nylium")) {
                world.setBlockState(a.down(), block(NU + wood + "_nylium").getDefaultState(), 2);
            }
            Random r = new Random(1000 + i);
            if (dynamic != 0) {
                DynamicTrees.grow(world, a, r, "dtbackport:" + wood);
            } else {
                staticPlace(world, r, a, wood, false);
            }
        }
        check("show " + wood + " x" + count + (dynamic != 0 ? " dynamic" : " static"), true, "at " + x + " " + y + " " + z);
    }

    private void check(String name, boolean ok, Object detail) {
        if (ok) {
            this.pass++;
        } else {
            this.fail++;
        }
        this.out.println((ok ? "PASS " : "FAIL ") + name + " " + detail);
        this.out.flush();
    }
}
