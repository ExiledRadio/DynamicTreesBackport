package com.exiledradio.dtbackport.check;

import com.exiledradio.backportcore.compat.DynamicTrees;
import com.ferreusveritas.dynamictrees.api.TreeHelper;
import com.ferreusveritas.dynamictrees.api.TreeRegistry;
import com.ferreusveritas.dynamictrees.blocks.BlockBranch;
import com.ferreusveritas.dynamictrees.blocks.BlockDynamicLeaves;
import com.ferreusveritas.dynamictrees.blocks.BlockDynamicSapling;
import com.ferreusveritas.dynamictrees.blocks.BlockRooty;
import com.ferreusveritas.dynamictrees.trees.Species;
import net.minecraft.block.Block;
import net.minecraft.block.IGrowable;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLServerStartedEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.io.File;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Random;

/**
 * The dynamic fungi on a real server, in the Nether: with {@code dtb-fungi.txt} in the server folder, writes
 * {@code dtb-fungi-result.txt}, then stops the server. Lines: {@code fungi <runs>} (each wood: generated fungi, the thick
 * share, a bone-mealed fungus growing on, four fungi in a 2x2, the sapling growing only with bone meal, the wrong nylium,
 * felling, the soil going back, fire), {@code survey <x> <z> <chunks>} (the fungi a generated area holds).
 */
@Mod(modid = "dtbackportfungicheck", name = "Dynamic Trees - Backport fungi check", version = "2",
        dependencies = "required-after:dynamictrees;required-after:backportcore;after:dtbackport;after:netherupdatebackport")
public final class FungusCheck {

    private static final String NU = "netherupdatebackport:";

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
        DimensionManager.keepDimensionLoaded(-1, true);
        WorldServer nether = net.minecraftforge.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance().getWorld(-1);
        this.out = new PrintWriter(Files.newBufferedWriter(new File("dtb-fungi-result.txt").toPath(), StandardCharsets.UTF_8));
        try {
            for (String line : Files.readAllLines(new File("dtb-fungi.txt").toPath(), StandardCharsets.UTF_8)) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] p = line.split("\\s+");
                try {
                    if (p[0].equals("fungi")) {
                        com.exiledradio.dtbackport.FungusForests.FOREST.set(Boolean.TRUE);
                        try {
                            for (String wood : new String[] {"crimson", "warped"}) {
                                fungi(nether, wood, Integer.parseInt(p[1]));
                            }
                        } finally {
                            com.exiledradio.dtbackport.FungusForests.FOREST.remove();
                        }
                    } else if (p[0].equals("forest")) {
                        for (String wood : new String[] {"crimson", "warped"}) {
                            forest(nether, wood, Integer.parseInt(p[1]));
                        }
                    } else if (p[0].equals("survey")) {
                        survey(nether, Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]));
                    }
                } catch (Throwable t) {
                    check("line '" + line + "' ran", false, t);
                    t.printStackTrace(this.out);
                }
            }
            this.out.println("TOTAL pass " + this.pass + " fail " + this.fail);
        } finally {
            this.out.close();
            net.minecraftforge.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance().initiateShutdown();
        }
    }

    // --- helpers ------------------------------------------------------------------------------------------------------

    private static Block block(String name) {
        Block b = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(name));
        return b == Blocks.AIR ? null : b;
    }

    /** Air over this wood's nylium, netherrack under it, the chunks around loaded. */
    private static void site(WorldServer world, BlockPos at, String floor) {
        for (int cx = (at.getX() >> 4) - 2; cx <= (at.getX() >> 4) + 2; cx++) {
            for (int cz = (at.getZ() >> 4) - 2; cz <= (at.getZ() >> 4) + 2; cz++) {
                world.getChunk(cx, cz);
            }
        }
        IBlockState nylium = block(NU + floor + "_nylium").getDefaultState();
        for (BlockPos p : BlockPos.getAllInBox(at.add(-10, -3, -10), at.add(10, 40, 10))) {
            int dy = p.getY() - at.getY();
            world.setBlockState(p, dy < -1 ? Blocks.NETHERRACK.getDefaultState() : dy == -1 ? nylium : Blocks.AIR.getDefaultState(), 2);
        }
    }

    private static int count(WorldServer world, BlockPos at, java.util.function.Predicate<IBlockState> test) {
        int n = 0;
        for (BlockPos p : BlockPos.getAllInBox(at.add(-10, -1, -10), at.add(10, 40, 10))) {
            if (test.test(world.getBlockState(p))) {
                n++;
            }
        }
        return n;
    }

    static final StringBuilder EXPOSED = new StringBuilder();

    /** Shroomlights with something other than wart, stem or shroomlight above them or on a side. */
    private static int exposed(WorldServer world, BlockPos at) {
        Block light = block(NU + "shroomlight");
        int n = 0;
        for (BlockPos p : BlockPos.getAllInBox(at.add(-10, -1, -10), at.add(10, 40, 10))) {
            if (world.getBlockState(p).getBlock() != light) {
                continue;
            }
            for (net.minecraft.util.EnumFacing f : new net.minecraft.util.EnumFacing[] {net.minecraft.util.EnumFacing.UP, net.minecraft.util.EnumFacing.NORTH,
                    net.minecraft.util.EnumFacing.SOUTH, net.minecraft.util.EnumFacing.EAST, net.minecraft.util.EnumFacing.WEST}) {
                IBlockState b = world.getBlockState(p.offset(f));
                if (!wart(b) && b.getBlock() != light && !TreeHelper.isBranch(b)) {
                    if (EXPOSED.length() < 400) {
                        EXPOSED.append(" [").append(p.subtract(at)).append(' ').append(f).append(' ').append(b).append(']');
                    }
                    n++;
                    break;
                }
            }
        }
        return n;
    }

    private static boolean wart(IBlockState s) {
        return s.getBlock() instanceof BlockDynamicLeaves;
    }

    private static boolean vine(IBlockState s) {
        return s.getBlock() == block(NU + "weeping_vines") || s.getBlock() == block(NU + "weeping_vines_plant");
    }

    /** The stem straight up from the fungus's spot: {height, base radius, top radius}. */
    private static int[] stem(WorldServer world, BlockPos at) {
        int h = 0, base = 0, top = 0;
        for (BlockPos p = at; TreeHelper.isBranch(world.getBlockState(p)) && h < 40; p = p.up()) {
            IBlockState s = world.getBlockState(p);
            int r = TreeHelper.getBranch(s).getRadius(s);
            if (h == 0) {
                base = r;
            }
            top = r;
            h++;
        }
        return new int[] {h, base, top};
    }

    /** The stem's radius up from the spot, while it is wood straight up. */
    private static int[] radii(WorldServer world, BlockPos at) {
        java.util.List<Integer> out = new java.util.ArrayList<Integer>();
        for (BlockPos p = at; TreeHelper.isBranch(world.getBlockState(p)) && out.size() < 40; p = p.up()) {
            IBlockState s = world.getBlockState(p);
            out.add(TreeHelper.getBranch(s).getRadius(s));
        }
        int[] r = new int[out.size()];
        for (int i = 0; i < r.length; i++) {
            r[i] = out.get(i);
        }
        return r;
    }

    /** The stem's radius just under the lowest wart beside it. */
    private static int underHat(WorldServer world, BlockPos at, int[] radii) {
        for (int i = 0; i < radii.length; i++) {
            BlockPos p = at.up(i);
            for (EnumFacing f : EnumFacing.HORIZONTALS) {
                if (wart(world.getBlockState(p.offset(f))) || TreeHelper.isBranch(world.getBlockState(p.offset(f)))) {
                    return i == 0 ? radii[0] : radii[i - 1];
                }
            }
        }
        return radii.length == 0 ? 0 : radii[radii.length - 1];
    }

    /** The first log where a thick trunk drops too fast (over 6, or below a whole block while thick), or -1. */
    private static int fault(int[] r) {
        if (r.length == 0 || r[0] <= 8) {
            return 0;
        }
        for (int i = 1; i < r.length; i++) {
            if (r[i - 1] > 8 && (r[i - 1] - r[i] > 6 || r[i] < 8)) {
                return i;
            }
        }
        return -1;
    }

    /** Whether something other than air or plants stands round this log, where a thick trunk's shell would go. */
    private static boolean blocked(WorldServer world, BlockPos log) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                BlockPos q = log.add(dx, 0, dz);
                IBlockState s = world.getBlockState(q);
                if ((dx != 0 || dz != 0) && !s.getBlock().isAir(s, world, q) && !s.getBlock().isReplaceable(world, q)
                        && !(s.getBlock() instanceof com.ferreusveritas.dynamictrees.blocks.BlockTrunkShell)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** A thick trunk: from its base down to a whole block, no drop over 6 a block, and none below 8 before the whole block. */
    private static boolean smooth(int[] r) {
        for (int i = 1; i < r.length; i++) {
            if (r[i - 1] > 8 && (r[i - 1] - r[i] > 6 || r[i] < 8)) {
                return false;
            }
        }
        return r.length > 0 && r[0] > 8;
    }

    /** This fungus's wood: branches joined to its stem, 6-connected, within 8 of it. */
    private static java.util.Set<BlockPos> own(WorldServer world, BlockPos at) {
        java.util.Set<BlockPos> seen = new java.util.HashSet<BlockPos>();
        java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<BlockPos>();
        seen.add(at);
        queue.add(at);
        while (!queue.isEmpty() && seen.size() < 2000) {
            BlockPos q = queue.poll();
            for (EnumFacing f : EnumFacing.VALUES) {
                BlockPos n = q.offset(f);
                if (Math.abs(n.getX() - at.getX()) > 8 || Math.abs(n.getZ() - at.getZ()) > 8 || n.getY() < at.getY() || seen.contains(n)) {
                    continue;
                }
                if (TreeHelper.isBranch(world.getBlockState(n))) {
                    seen.add(n);
                    queue.add(n);
                }
            }
        }
        return seen;
    }

    /** The ribs: this fungus's wood off the stem's column. */
    private static java.util.List<BlockPos> ribs(java.util.Set<BlockPos> own, BlockPos at) {
        java.util.List<BlockPos> out = new java.util.ArrayList<BlockPos>();
        for (BlockPos p : own) {
            if (p.getX() != at.getX() || p.getZ() != at.getZ()) {
                out.add(p);
            }
        }
        return out;
    }

    /**
     * Its hat even round the stem: the wart within 2 of its ribs and the stem's top, by quarter (east, west, south,
     * north of the stem); every quarter holds at least a third of the fullest.
     */
    private static boolean even(WorldServer world, BlockPos at, int height) {
        java.util.Set<BlockPos> own = own(world, at);
        java.util.List<BlockPos> ribs = ribs(own, at);
        int low = Integer.MAX_VALUE;
        for (BlockPos r : ribs) {
            low = Math.min(low, r.getY());
        }
        java.util.Set<BlockPos> hat = new java.util.HashSet<BlockPos>();
        for (BlockPos w : own) {
            if (w.getY() < low && !ribs.isEmpty()) {
                continue;
            }
            for (BlockPos p : BlockPos.getAllInBox(w.add(-2, -3, -2), w.add(2, 2, 2))) {
                if (wart(world.getBlockState(p))) {
                    hat.add(p.toImmutable());
                }
            }
        }
        int[] q = new int[4];
        for (BlockPos p : hat) {
            int dx = p.getX() - at.getX(), dz = p.getZ() - at.getZ();
            if (dx > 0) q[0]++;
            if (dx < 0) q[1]++;
            if (dz > 0) q[2]++;
            if (dz < 0) q[3]++;
        }
        int max = Math.max(Math.max(q[0], q[1]), Math.max(q[2], q[3]));
        int min = Math.min(Math.min(q[0], q[1]), Math.min(q[2], q[3]));
        if (min * 3 < max && EVEN.length() < 300) {
            EVEN.append(' ').append(java.util.Arrays.toString(q));
        }
        return max > 0 && min * 3 >= max;
    }

    static final StringBuilder EVEN = new StringBuilder();
    static final StringBuilder BARE = new StringBuilder();

    /** Its rib wood with no wart on any side. */
    private static int bareRibs(WorldServer world, BlockPos at, boolean mega) {
        int n = 0;
        for (BlockPos p : ribs(own(world, at), at)) {
            boolean any = false;
            for (EnumFacing f : EnumFacing.VALUES) {
                any |= wart(world.getBlockState(p.offset(f)));
            }
            if (!any) {
                n++;
                if (BARE.length() < 300) {
                    IBlockState s = world.getBlockState(p);
                    BARE.append(" [").append(p.subtract(at)).append(" r").append(TreeHelper.getBranch(s).getRadius(s)).append(']');
                }
            }
        }
        return n;
    }

    private static String speciesAt(WorldServer world, BlockPos at) {
        Species s = TreeHelper.getExactSpecies(world, at);
        return s == null ? "none" : String.valueOf(s.getRegistryName());
    }

    private static void pulses(WorldServer world, BlockPos at, int n) {
        for (int pulse = 0; pulse < n; pulse++) {
            if (pulse % 40 == 0) {
                new com.ferreusveritas.dynamictrees.systems.substances.SubstanceFertilize().setAmount(15).apply(world, at.down(), at);
            }
            TreeHelper.growPulse(world, at.down());
        }
    }

    // --- the fungi ----------------------------------------------------------------------------------------------------

    private void fungi(WorldServer world, String wood, int runs) throws Exception {
        for (String name : new String[] {wood, "mega" + wood}) {
            Species species = TreeRegistry.findSpecies(new ResourceLocation("dtbackport", name));
            check(name + " species exists", species != null && species.isValid(), species);
        }
        Species species = TreeRegistry.findSpecies(new ResourceLocation("dtbackport", wood));
        int x = wood.equals("crimson") ? 20000 : 24000;

        // Generated (a forest's random), grown: a tapering stem on rooty nylium under a hanging wart hat with shroomlights.
        int grown = 0, mega = 0, tapered = 0, lit = 0, hung = 0, vines = 0, made = 0, shown = 0;
        int even = 0, bare = 0, whole = 0, thin = 0, smooth = 0, megas = 0;
        StringBuilder steps = new StringBuilder();
        StringBuilder sample = new StringBuilder();
        com.exiledradio.dtbackport.GrowthStages.FORCE.set(1.0F);
        try {
            for (int run = 0; run < runs; run++) {
                BlockPos a = new BlockPos(x + run * 48, 40, 20000);
                site(world, a, wood);
                boolean ok = DynamicTrees.grow(world, a, new Random(run * 7919L + 13), "dtbackport:" + wood);
                if (!ok || !TreeHelper.isBranch(world.getBlockState(a))) {
                    continue;
                }
                made++;
                int[] st = stem(world, a);
                int hat = count(world, a, FungusCheck::wart);
                int lights = count(world, a, s -> s.getBlock() == block(NU + "shroomlight"));
                int vine = count(world, a, FungusCheck::vine);
                int below = 0;
                for (BlockPos p : BlockPos.getAllInBox(a.add(-10, 0, -10), a.add(10, Math.max(0, st[0] - 2), 10))) {
                    below += wart(world.getBlockState(p)) ? 1 : 0;
                }
                grown += hat >= 10 ? 1 : 0;
                mega += speciesAt(world, a).contains("mega") ? 1 : 0;
                tapered += st[1] > st[2] ? 1 : 0;
                lit += lights > 0 ? 1 : 0;
                hung += below > 0 ? 1 : 0;
                vines += vine > 0 ? 1 : 0;
                shown += exposed(world, a);
                boolean isMega = speciesAt(world, a).contains("mega");
                even += even(world, a, st[0]) ? 1 : 0;
                bare += bareRibs(world, a, isMega);
                int[] radii = radii(world, a);
                if (isMega) {
                    megas++;
                    smooth += smooth(radii) ? 1 : 0;
                    if (steps.length() < 300) {
                        steps.append(' ').append(java.util.Arrays.toString(radii));
                    }
                } else {
                    whole += radii.length > 0 && radii[0] >= 7 ? 1 : 0;
                    thin += underHat(world, a, radii) < 5 ? 1 : 0;
                }
                if (run < 4) {
                    sample.append(" [stem ").append(st[0]).append(" r").append(st[1]).append("->").append(st[2]).append(", hat ").append(hat)
                            .append(" (").append(below).append(" hanging), lights ").append(lights).append(", vines ").append(vine).append(", ")
                            .append(speciesAt(world, a)).append(']');
                }
                if (run == 0) {
                    fell(world, a, wood);
                }
            }
        } finally {
            com.exiledradio.dtbackport.GrowthStages.FORCE.remove();
        }
        check(wood + " generated: a fungus at every spot", made == runs, made + "/" + runs);
        check(wood + " generated grown: a hat of wart blocks", grown == made, grown + "/" + made + sample);
        check(wood + " generated: the stem tapers (base thicker than top)", tapered * 10 >= made * 9, tapered + "/" + made);
        check(wood + " generated: the hat hangs below the stem's top", hung * 10 >= made * 9, hung + "/" + made);
        check(wood + " generated: shroomlights in the hat", lit == made, lit + "/" + made);
        check(wood + " generated: wart on all four sides of the hat", even == made, even + "/" + made + EVEN);
        check(wood + " generated: no bare rib (rib wood with no wart beside it)", bare == 0, bare + " bare" + BARE);
        BARE.setLength(0);
        EVEN.setLength(0);
        check(wood + " generated grown: stem a whole block at the base", whole == made - megas, whole + "/" + (made - megas));
        check(wood + " generated grown: stem at least 5 thick under the hat", thin == 0, thin + " thinner");
        check(wood + " generated thick: the trunk tapers evenly (no drop over 6 a block, whole block before it thins)", smooth == megas,
                smooth + "/" + megas + steps);
        check(wood + " generated: shroomlights hidden in the hat (wart above and round them, as vanilla's)", shown == 0, shown + " showing" + EXPOSED);
        EXPOSED.setLength(0);
        if (wood.equals("crimson")) {
            check("crimson generated: weeping vines under some hats", vines > 0, vines + "/" + made);
        }
        // Vanilla's 6%: too few to count in a short run (the surveys count it over a forest).
        if (made >= 50) {
            check(wood + " generated: some are thick (vanilla's 6%)", mega > 0 && mega * 4 < made, mega + "/" + made);
        } else {
            this.out.println("  " + wood + " generated thick: " + mega + "/" + made);
        }

        // Bone meal on Nether Update Backport's fungus: a young dynamic fungus that grows on.
        BlockPos b = new BlockPos(x, 40, 23000);
        site(world, b, wood);
        Block fungus = block(NU + wood + "_fungus");
        world.setBlockState(b, fungus.getDefaultState(), 3);
        ((IGrowable) fungus).grow(world, world.rand, b, world.getBlockState(b));
        int[] young = stem(world, b);
        pulses(world, b, 400);
        int[] old = stem(world, b);
        int hatGrown = count(world, b, FungusCheck::wart);
        check(wood + " bone meal: a young dynamic fungus that grows on", young[0] >= 1 && young[0] <= 3 && old[0] > young[0] && hatGrown >= 10,
                "stem " + young[0] + " -> " + old[0] + " (r" + old[1] + "->" + old[2] + "), hat " + hatGrown + ", " + speciesAt(world, b));

        // Four fungi in a 2x2, bone meal: the thick fungus.
        BlockPos c = new BlockPos(x + 48, 40, 23000);
        site(world, c, wood);
        for (BlockPos p : new BlockPos[] {c, c.east(), c.south(), c.south().east()}) {
            world.setBlockState(p, fungus.getDefaultState(), 3);
        }
        ((IGrowable) fungus).grow(world, world.rand, c.south().east(), world.getBlockState(c.south().east()));
        String sp = speciesAt(world, c);
        int left = 0;
        for (BlockPos p : new BlockPos[] {c.east(), c.south(), c.south().east()}) {
            left += world.getBlockState(p).getBlock() == fungus ? 1 : 0;
        }
        pulses(world, c, 800);
        int[] thick = stem(world, c);
        check(wood + " four fungi in a 2x2 grow the thick fungus, a trunk wider than a block", sp.contains("mega") && left == 0 && thick[1] > 8,
                sp + ", fungi left " + left + ", stem " + thick[0] + " r" + thick[1] + "->" + thick[2] + ", hat " + count(world, c, FungusCheck::wart));

        // The sapling (a placed fungus with replaceVanillaSapling) grows with bone meal only, never on a tick.
        BlockPos d = new BlockPos(x + 96, 40, 23000);
        site(world, d, wood);
        boolean option = com.ferreusveritas.dynamictrees.ModConfigs.replaceVanillaSapling;
        com.ferreusveritas.dynamictrees.ModConfigs.replaceVanillaSapling = true;
        try {
            world.setBlockState(d, fungus.getDefaultState(), 3);
            net.minecraftforge.common.util.FakePlayer player = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(world);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.world.BlockEvent.PlaceEvent(
                    net.minecraftforge.common.util.BlockSnapshot.getBlockSnapshot(world, d), world.getBlockState(d.down()), player,
                    net.minecraft.util.EnumHand.MAIN_HAND));
        } finally {
            com.ferreusveritas.dynamictrees.ModConfigs.replaceVanillaSapling = option;
        }
        IBlockState sap = world.getBlockState(d);
        boolean isSapling = sap.getBlock() instanceof BlockDynamicSapling;
        for (int i = 0; i < 50 && world.getBlockState(d).getBlock() instanceof BlockDynamicSapling; i++) {
            world.getBlockState(d).getBlock().updateTick(world, d, world.getBlockState(d), world.rand);
        }
        boolean stayed = world.getBlockState(d).getBlock() instanceof BlockDynamicSapling;
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.player.BonemealEvent(
                net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(world), world, d, world.getBlockState(d),
                net.minecraft.util.EnumHand.MAIN_HAND, net.minecraft.item.ItemStack.EMPTY));
        if (world.getBlockState(d).getBlock() instanceof IGrowable) {
            ((IGrowable) world.getBlockState(d).getBlock()).grow(world, world.rand, d, world.getBlockState(d));
        }
        check(wood + " placed fungus: Dynamic Trees' sapling, no growth on ticks, a tree with bone meal",
                isSapling && stayed && TreeHelper.isBranch(world.getBlockState(d)),
                sap.getBlock().getRegistryName() + ", after ticks " + (stayed ? "sapling" : "grown") + ", after bone meal " + world.getBlockState(d));
        check(wood + " has its own seed", species.getSeedStack(1).getItem() instanceof com.ferreusveritas.dynamictrees.items.Seed,
                species.getSeedStack(1).getItem().getRegistryName());

        // The wrong nylium.
        BlockPos e = new BlockPos(x + 144, 40, 23000);
        String other = wood.equals("crimson") ? "warped" : "crimson";
        site(world, e, other);
        boolean grew = DynamicTrees.grow(world, e, new Random(5), "dtbackport:" + wood);
        check(wood + " refuses " + other + " nylium", !grew && !TreeHelper.isBranch(world.getBlockState(e)), "grown " + grew);
    }

    /** A grown fungus felled at its base: stem, hat, shroomlights and vines go; the soil goes back to nylium. */
    private void fell(WorldServer world, BlockPos a, String wood) {
        for (BlockPos p : BlockPos.getAllInBox(a.add(-10, 0, -10), a.add(10, 40, 10))) {
            IBlockState hs = world.getBlockState(p);
            if (wart(hs)) {
                check(wood + " hat: no fire, solid", hs.getBlock().getFlammability(world, p, EnumFacing.UP) == 0 && hs.isOpaqueCube()
                        && !world.getBlockState(a).getBlock().isFlammable(world, a, EnumFacing.UP),
                        "flammability " + hs.getBlock().getFlammability(world, p, EnumFacing.UP));
                break;
            }
        }
        BlockBranch branch = TreeHelper.getBranch(world.getBlockState(a));
        com.ferreusveritas.dynamictrees.util.BranchDestructionData data = branch.destroyBranchFromNode(world, a, EnumFacing.DOWN, true);
        int hat = count(world, a, FungusCheck::wart);
        int lights = count(world, a, s -> s.getBlock() == block(NU + "shroomlight"));
        int vines = count(world, a, FungusCheck::vine);
        int stem = count(world, a, s -> s.getBlock() instanceof BlockBranch);
        check(wood + " felled whole: stem, hat, shroomlights and vines go", hat == 0 && lights == 0 && vines == 0 && stem == 0,
                "left: hat " + hat + ", lights " + lights + ", vines " + vines + ", stem " + stem + "; drops " + data.leavesDrops.size());
        IBlockState rs = world.getBlockState(a.down());
        if (rs.getBlock() instanceof BlockRooty) {
            ((BlockRooty) rs.getBlock()).updateTree(rs, world, a.down(), world.rand, true);
        }
        check(wood + " soil back to nylium", world.getBlockState(a.down()).getBlock() == block(NU + wood + "_nylium"), world.getBlockState(a.down()));
    }

    // --- a generated area ---------------------------------------------------------------------------------------------

    private void survey(WorldServer world, int x, int z, int chunks) {
        int cx0 = (x >> 4) - chunks, cz0 = (z >> 4) - chunks, cx1 = (x >> 4) + chunks, cz1 = (z >> 4) + chunks;
        for (int cx = cx0 - 1; cx <= cx1 + 1; cx++) {
            for (int cz = cz0 - 1; cz <= cz1 + 1; cz++) {
                world.getChunkProvider().provideChunk(cx, cz);
            }
        }
        int dynamic = 0, thick = 0, statics = 0;
        for (int bx = cx0 * 16; bx < cx1 * 16 + 16; bx++) {
            for (int bz = cz0 * 16; bz < cz1 * 16 + 16; bz++) {
                for (int y = 1; y < 127; y++) {
                    BlockPos p = new BlockPos(bx, y, bz);
                    IBlockState below = world.getBlockState(p.down());
                    Block b = world.getBlockState(p).getBlock();
                    if (b instanceof BlockBranch && below.getBlock() instanceof BlockRooty) {
                        dynamic++;
                        thick += speciesAt(world, p).contains("mega") ? 1 : 0;
                    } else if ((b == block(NU + "crimson_stem") || b == block(NU + "warped_stem"))
                            && (below.getBlock() == block(NU + "crimson_nylium") || below.getBlock() == block(NU + "warped_nylium"))) {
                        statics++;
                    }
                }
            }
        }
        check("survey " + x + " " + z + " r" + chunks, true, "dynamic fungi " + dynamic + " (thick " + thick + "), static stem columns " + statics);
    }

    /**
     * A generated forest: the nearest crimson or warped forest to the origin, the 5x5 chunks round it. Every fungus is a
     * dynamic one placed on Dynamic Trees' circles: no static fungus, stems close to a block, hats even, no floating vine.
     */
    private void forest(WorldServer world, String wood, int chunks) {
        String biome = NU + wood + "_forest";
        BlockPos center = null;
        search:
        for (int ring = 0; ring <= 40; ring++) {
            for (int i = -ring; i <= ring; i++) {
                for (int j = -ring; j <= ring; j++) {
                    if (Math.max(Math.abs(i), Math.abs(j)) != ring) {
                        continue;
                    }
                    BlockPos p = new BlockPos(i * 64, 64, j * 64);
                    net.minecraft.world.biome.Biome b = world.getBiomeProvider().getBiome(p);
                    if (b.getRegistryName() != null && b.getRegistryName().toString().equals(biome)
                            && allBiome(world, p, biome)) {
                        center = p;
                        break search;
                    }
                }
            }
        }
        if (center == null) {
            check(wood + " forest found", false, "none within 2560");
            return;
        }
        int cx0 = (center.getX() >> 4) - chunks, cz0 = (center.getZ() >> 4) - chunks, cx1 = (center.getX() >> 4) + chunks, cz1 = (center.getZ() >> 4) + chunks;
        for (int cx = cx0 - 2; cx <= cx1 + 2; cx++) {
            for (int cz = cz0 - 2; cz <= cz1 + 2; cz++) {
                world.getChunkProvider().provideChunk(cx, cz);
            }
        }
        // Populating the middle chunks needs their neighbors generated; ask for them again so all are populated.
        for (int cx = cx0 - 1; cx <= cx1 + 1; cx++) {
            for (int cz = cz0 - 1; cz <= cz1 + 1; cz++) {
                world.getChunk(cx, cz);
            }
        }
        Block weeping = block(NU + "weeping_vines"), weepingPlant = block(NU + "weeping_vines_plant");
        Block twisting = block(NU + "twisting_vines"), twistingPlant = block(NU + "twisting_vines_plant");
        int dynamic = 0, thick = 0, statics = 0, floating = 0, near = 0, uneven = 0, bareRibs = 0, floors = 0, nylium = 0, smooth = 0;
        StringBuilder trunks = new StringBuilder();
        int blockedShells = 0;
        StringBuilder floatAt = new StringBuilder();
        EVEN.setLength(0);
        Block ny = block(NU + wood + "_nylium");
        for (int bx = cx0 * 16; bx < cx1 * 16 + 16; bx++) {
            for (int bz = cz0 * 16; bz < cz1 * 16 + 16; bz++) {
                for (int y = 1; y < 127; y++) {
                    BlockPos p = new BlockPos(bx, y, bz);
                    IBlockState here = world.getBlockState(p);
                    Block b = here.getBlock();
                    IBlockState below = world.getBlockState(p.down());
                    if (below.getBlock() == ny && world.isAirBlock(p)) {
                        nylium++;
                    }
                    if (b instanceof BlockBranch && below.getBlock() instanceof BlockRooty) {
                        dynamic++;
                        boolean mega = speciesAt(world, p).contains("mega");
                        thick += mega ? 1 : 0;
                        int[] r = radii(world, p);
                        if (!mega) {
                            near += r.length > 0 && r[0] >= 6 ? 1 : 0;
                        } else {
                            int fault = fault(r);
                            if (fault < 0) {
                                smooth++;
                            } else if (blocked(world, p.up(fault))) {
                                smooth++;
                                blockedShells++;
                            } else if (trunks.length() < 300) {
                                trunks.append(' ').append(java.util.Arrays.toString(r)).append('@').append(p);
                            }
                        }
                        uneven += even(world, p, r.length) ? 0 : 1;
                        bareRibs += bareRibs(world, p, mega) > 0 ? 1 : 0;
                    } else if ((b == block(NU + "crimson_stem") || b == block(NU + "warped_stem"))
                            && (below.getBlock() == block(NU + "crimson_nylium") || below.getBlock() == block(NU + "warped_nylium"))) {
                        statics++;
                    } else if (b == weeping || b == weepingPlant) {
                        IBlockState up = world.getBlockState(p.up());
                        if (up.getBlock() != weeping && up.getBlock() != weepingPlant && !wart(up) && !TreeHelper.isBranch(up)
                                && !up.isSideSolid(world, p.up(), EnumFacing.DOWN)) {
                            floating++;
                            if (floatAt.length() < 200) floatAt.append(' ').append(p).append(" under ").append(up.getBlock().getRegistryName());
                        }
                    } else if (b == twisting || b == twistingPlant) {
                        IBlockState down = below;
                        if (down.getBlock() != twisting && down.getBlock() != twistingPlant && !wart(down) && !TreeHelper.isBranch(down)
                                && !down.isSideSolid(world, p.down(), EnumFacing.UP)) {
                            floating++;
                            if (floatAt.length() < 200) floatAt.append(' ').append(p).append(" over ").append(down.getBlock().getRegistryName());
                        }
                    }
                }
            }
        }
        int area = (cx1 - cx0 + 1) * (cz1 - cz0 + 1);
        this.out.println("  " + wood + " circles placed so far: " + java.util.Arrays.toString(com.exiledradio.dtbackport.FungusForests.STATS)
                + " (circles, floors, near a structure, grown, radius 0-8)");
        java.util.Arrays.fill(com.exiledradio.dtbackport.FungusForests.STATS, 0);
        String at = " at " + center + ", " + area + " chunks";
        check(wood + " forest: fungi on Dynamic Trees' circles, no static ones", statics == 0 && dynamic > 0,
                "dynamic " + dynamic + " (" + String.format("%.1f", dynamic / (float) area) + " a chunk, thick " + thick + "), static " + statics
                        + ", open nylium " + nylium + at);
        // Vanilla's placement (Nether Update Backport's static fungi, -Ddtb.staticFungi=true, same seed and area): 4.1 a
        // chunk of open nylium floor in the crimson forest, 2.4 in the warped one (most of its 8 tries a floor land on
        // wart or in a hat). At least 3.5.
        float perFloor = dynamic * 256.0F / Math.max(1, nylium);
        check(wood + " forest: about as dense as vanilla's (3.5+ fungi for each chunk of open nylium floor)", perFloor >= 3.5F,
                String.format("%.1f", perFloor));
        check(wood + " forest: most stems close to a block (base 6 or more)", near * 10 >= (dynamic - thick) * 7, near + "/" + (dynamic - thick));
        check(wood + " forest: hats even (wart on all four sides)", uneven * 10 <= dynamic, uneven + "/" + dynamic + EVEN);
        check(wood + " forest: no bare ribs", bareRibs * 20 <= dynamic, bareRibs + "/" + dynamic + " with one" + BARE);
        BARE.setLength(0);
        check(wood + " forest: no floating vines", floating == 0, floating + floatAt.toString());
        check(wood + " forest: thick trunks taper evenly to a whole block (or step in only where the ground or a neighbor's hat leaves the shell no room)",
                smooth == thick, smooth + "/" + thick + " (" + blockedShells + " where the shell had no room)" + trunks);
    }

    private static boolean allBiome(WorldServer world, BlockPos p, String biome) {
        for (int dx = -40; dx <= 40; dx += 40) {
            for (int dz = -40; dz <= 40; dz += 40) {
                net.minecraft.world.biome.Biome b = world.getBiomeProvider().getBiome(p.add(dx, 0, dz));
                if (b.getRegistryName() == null || !b.getRegistryName().toString().equals(biome)) {
                    return false;
                }
            }
        }
        return true;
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
