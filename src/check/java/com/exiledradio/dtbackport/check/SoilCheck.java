package com.exiledradio.dtbackport.check;

import com.exiledradio.backportcore.compat.DynamicTrees;
import com.ferreusveritas.dynamictrees.api.TreeHelper;
import com.ferreusveritas.dynamictrees.api.TreeRegistry;
import com.ferreusveritas.dynamictrees.trees.Species;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLServerStartedEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.io.File;
import java.io.PrintWriter;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

/**
 * Which grounds a backport species refuses at worldgen, where the backport's own vanilla rule accepts them (a refusal
 * gives the caller's static tree). With {@code dtb-soil-check.txt} in the server folder; results in
 * {@code dtb-soil-check-result.txt}. Lines:
 * <ul>
 *   <li>{@code soil <species> <ground[:meta]> [cover[:meta]|water]}: a floor of the ground (the cover in the tree's
 *       own block above it); Backport Core's grow there, and Caves & Cliffs' root system from a cave under it.</li>
 *   <li>{@code garden <radius> <step>}: the root system from under every step-th column of the nearest pale garden,
 *       as a lush cave under it grows them: dynamic, static or none, by the ground the tree found.</li>
 *   <li>{@code scan <radius>}: the azalea trees the world generated itself around the nearest pale garden: static
 *       ones (a block of Caves & Cliffs' azalea leaves on 1.12.2's oak log) and dynamic ones, by biome.</li>
 * </ul>
 */
@Mod(modid = "dtbackportsoilcheck", name = "Dynamic Trees - Backport soil check", version = "1",
        dependencies = "required-after:dtbackport")
public final class SoilCheck {

    private PrintWriter out;
    private int pass;
    private int fail;
    private int ticks = -1;

    @Mod.EventHandler
    public void started(FMLServerStartedEvent event) {
        if (new File("dtb-soil-check.txt").isFile()) {
            this.ticks = 0;
            MinecraftForge.EVENT_BUS.register(this);
        }
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) throws Exception {
        if (event.phase != TickEvent.Phase.END || this.ticks < 0 || ++this.ticks < 40) {
            return;
        }
        this.ticks = -1;
        WorldServer world = DimensionManager.getWorld(0);
        this.out = new PrintWriter(Files.newBufferedWriter(new File("dtb-soil-check-result.txt").toPath(), StandardCharsets.UTF_8));
        try {
            int i = 0;
            for (String line : Files.readAllLines(new File("dtb-soil-check.txt").toPath(), StandardCharsets.UTF_8)) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] p = line.split("\\s+");
                i++;
                if (p[0].equals("soil")) {
                    soil(world, p[1], p[2], p.length > 3 ? p[3] : null, new BlockPos(40000 + i * 32, 100, 40000));
                } else if (p[0].equals("garden")) {
                    garden(world, Integer.parseInt(p[1]), Integer.parseInt(p[2]));
                } else if (p[0].equals("scan")) {
                    scan(world, Integer.parseInt(p[1]));
                }
            }
        } catch (Throwable t) {
            this.fail++;
            t.printStackTrace(this.out);
        } finally {
            this.out.println("DONE pass=" + this.pass + " fail=" + this.fail);
            this.out.close();
            FMLCommonHandler.instance().getMinecraftServerInstance().initiateShutdown();
        }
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

    /** {@code modid:path[:meta]}, or null where the block is not installed. */
    @SuppressWarnings("deprecation")
    private static IBlockState state(String spec) {
        String name = spec;
        int meta = 0;
        int last = spec.lastIndexOf(':');
        if (last > spec.indexOf(':') && spec.substring(last + 1).matches("\\d+")) {
            name = spec.substring(0, last);
            meta = Integer.parseInt(spec.substring(last + 1));
        }
        Block b = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(name));
        return b == null || b == Blocks.AIR ? null : b.getStateFromMeta(meta);
    }

    private static Species species(String name) {
        Species s = TreeRegistry.findSpecies(new ResourceLocation(name.indexOf(':') >= 0 ? name : "dtbackport:" + name));
        return s == null || !s.isValid() ? null : s;
    }

    /** A cleared 13x13 box: stone, the ground on top at y - 1, the cover at y, air above. */
    private static void floor(WorldServer world, BlockPos at, IBlockState ground, IBlockState cover) {
        for (int cx = -2; cx <= 2; cx++) {
            for (int cz = -2; cz <= 2; cz++) {
                world.getChunk((at.getX() >> 4) + cx, (at.getZ() >> 4) + cz);
            }
        }
        for (BlockPos p : BlockPos.getAllInBoxMutable(at.add(-6, -14, -6), at.add(6, 24, 6))) {
            int dy = p.getY() - at.getY();
            world.setBlockState(p, dy < -1 ? Blocks.STONE.getDefaultState() : dy == -1 ? ground
                    : dy == 0 && cover != null ? cover : Blocks.AIR.getDefaultState(), 2);
        }
    }

    private static String name(IBlockState s) {
        return s.getBlock().getRegistryName() + (s.getBlock().getMetaFromState(s) != 0 ? ":" + s.getBlock().getMetaFromState(s) : "");
    }

    /** What stands at a tree's base: a dynamic tree, a static one (a log), or nothing. */
    private static String outcome(World world, BlockPos base) {
        IBlockState here = world.getBlockState(base);
        if (TreeHelper.isBranch(here)) {
            return TreeHelper.isRooty(world.getBlockState(base.down())) ? "dynamic" : "dynamic-no-root";
        }
        if (here.getMaterial() == Material.WOOD) {
            return "static";
        }
        return "none";
    }

    private void soil(WorldServer world, String name, String groundSpec, String coverSpec, BlockPos at) throws Exception {
        Species species = species(name);
        IBlockState ground = state(groundSpec);
        boolean water = "water".equals(coverSpec);
        IBlockState cover = water ? Blocks.WATER.getDefaultState() : coverSpec == null ? null : state(coverSpec);
        String label = name + " on " + groundSpec + (coverSpec == null ? "" : " under " + coverSpec);
        if (species == null || ground == null || (coverSpec != null && cover == null)) {
            this.out.println("SKIP " + label + " (not installed)");
            return;
        }
        // Backport Core's grow, as a backport's decoration calls it: the sapling's block, rooted in the one below.
        floor(world, at, ground, cover);
        boolean soilOk = species.isAcceptableSoilForWorldgen(world, at.down(), ground);
        boolean grew = DynamicTrees.grow(world, at, new Random(at.toLong()), "dtbackport:" + name);
        String direct = outcome(world, at);
        String cc = "-";
        if (name.equals("azalea")) {
            // Caves & Cliffs' 1.17 root system from a cave 10 below: it climbs to the first ground it takes.
            BlockPos at2 = at.add(0, 0, 16);
            floor(world, at2, ground, cover);
            BlockPos origin = at2.down(10);
            world.setBlockToAir(origin);
            boolean placed = rootedTree(world, new Random(at2.toLong()), origin, at2.getX() - 16, at2.getZ() - 16);
            cc = (placed ? "placed " : "refused ") + outcome(world, at2);
        }
        this.out.println("  " + label + ": soil " + soilOk + ", grow " + grew + " -> " + direct + "; C&C root system: " + cc);
        // A refusal is a static tree in the backports (the caller's fallback); never where C&C's own rule accepts.
        check(label + " never static through C&C", !cc.endsWith("static"), cc);
    }

    private static Method rooted;

    private static boolean rootedTree(World world, Random random, BlockPos origin, int minX, int minZ) throws Exception {
        if (rooted == null) {
            rooted = Class.forName("com.exiledradio.cavesandcliffsbackport.lush.LushCaveGenerator")
                    .getMethod("rootedTree", World.class, Random.class, BlockPos.class, int.class, int.class);
        }
        return (Boolean) rooted.invoke(null, world, random, origin, minX, minZ);
    }

    // --- the pale garden ------------------------------------------------------------------------------

    private void garden(WorldServer world, int r, int step) throws Exception {
        Biome pale = ForgeRegistries.BIOMES.getValue(new ResourceLocation("trickytrialsbackport:pale_garden"));
        BlockPos found = null;
        for (int range = 512; found == null && range <= 8192; range *= 2) {
            found = world.getBiomeProvider().findBiomePosition(0, 0, range, java.util.Collections.singletonList(pale), new Random(1));
        }
        this.out.println("  pale garden at " + found);
        if (found == null) {
            check("garden found", false, "none");
            return;
        }
        int x0 = found.getX(), z0 = found.getZ();
        for (int cx = (x0 - r - 32) >> 4; cx <= (x0 + r + 32) >> 4; cx++) {
            for (int cz = (z0 - r - 32) >> 4; cz <= (z0 + r + 32) >> 4; cz++) {
                world.getChunk(cx, cz);
            }
        }
        Species azalea = species("azalea");
        Map<String, Integer> tally = new TreeMap<String, Integer>();
        int statics = 0;
        for (int x = x0 - r; x <= x0 + r; x += step) {
            for (int z = z0 - r; z <= z0 + r; z += step) {
                BlockPos col = new BlockPos(x, 0, z);
                if (world.getBiome(col) != pale) {
                    continue;
                }
                int ground = groundY(world, x, z);
                if (ground < 12) {
                    continue;
                }
                BlockPos origin = new BlockPos(x, ground - 9, z);
                BlockPos base = base(world, origin);
                if (base == null) {
                    tally.merge("no base (ground " + name(world.getBlockState(new BlockPos(x, ground, z))) + ")", 1, Integer::sum);
                    continue;
                }
                IBlockState soil = world.getBlockState(base.down());
                IBlockState at = world.getBlockState(base);
                boolean soilOk = azalea != null && azalea.isAcceptableSoilForWorldgen(world, base.down(), soil);
                world.setBlockToAir(origin);
                boolean placed = rootedTree(world, new Random(origin.toLong()), origin, x - 16, z - 16);
                String o = placed ? outcome(world, base) : "refused";
                String key = o + " on " + name(soil) + " at " + name(at) + (soilOk ? "" : " (soil refused)")
                        + (base.getY() == ground + 1 ? "" : " (base " + (base.getY() - ground - 1) + " off the surface)");
                tally.merge(key, 1, Integer::sum);
                if (o.equals("static")) {
                    statics++;
                    this.out.println("  static azalea at " + base + " on " + name(soil) + " in " + name(at));
                }
            }
        }
        for (Map.Entry<String, Integer> e : tally.entrySet()) {
            this.out.println("  " + e.getValue() + "x " + e.getKey());
        }
        check("garden: no static azalea", statics == 0, statics);
    }

    /** The surface: the highest block that blocks motion, not leaves, wood or a tree's branch. */
    private static int groundY(World world, int x, int z) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int y = 200; y > 0; y--) {
            IBlockState s = world.getBlockState(m.setPos(x, y, z));
            Material mt = s.getMaterial();
            if (mt.blocksMovement() && mt != Material.LEAVES && mt != Material.WOOD && mt != Material.PLANTS
                    && !TreeHelper.isBranch(s) && !TreeHelper.isRooty(s)) {
                return y;
            }
        }
        return 0;
    }

    /** C&C's RootSystemFeature.placeDirtAndTree climb (its own private rules, copied): where it would try a tree. */
    private static BlockPos base(World world, BlockPos origin) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(origin);
        for (int i = 0; i < 100 && m.getY() < 240; i++) {
            m.move(net.minecraft.util.EnumFacing.UP);
            IBlockState s = world.getBlockState(m);
            if (!treePosition(s) || !azaleaGrowsOn(world.getBlockState(m.down())) || !space(world, m)) {
                continue;
            }
            return m.toImmutable();
        }
        return null;
    }

    private static boolean treePosition(IBlockState s) {
        Material mt = s.getMaterial();
        String path = s.getBlock().getRegistryName() == null ? "" : s.getBlock().getRegistryName().getPath();
        return s.getBlock() == Blocks.AIR || mt == Material.WATER || mt == Material.LEAVES || s.getBlock() == Blocks.TALLGRASS
                || s.getBlock() == Blocks.DEADBUSH || s.getBlock() == Blocks.VINE || s.getBlock() == Blocks.DOUBLE_PLANT
                || path.equals("hanging_roots") || path.equals("glow_lichen");
    }

    private static boolean azaleaGrowsOn(IBlockState s) {
        Block b = s.getBlock();
        String id = b.getRegistryName() == null ? "" : b.getRegistryName().toString();
        return b == Blocks.DIRT || b == Blocks.GRASS || b == Blocks.MYCELIUM || id.equals("cavesandcliffsbackport:rooted_dirt")
                || id.equals("cavesandcliffsbackport:moss_block") || b == Blocks.SAND || b == Blocks.HARDENED_CLAY
                || b == Blocks.STAINED_HARDENED_CLAY || b == Blocks.SNOW;
    }

    private static boolean space(World world, BlockPos pos) {
        for (int i = 1; i <= 3; i++) {
            IBlockState s = world.getBlockState(pos.up(i));
            if (!(s.getBlock() == Blocks.AIR || i + 1 <= 2 && s.getMaterial() == Material.WATER)) {
                return false;
            }
        }
        return true;
    }

    private void scan(WorldServer world, int r) {
        Biome pale = ForgeRegistries.BIOMES.getValue(new ResourceLocation("trickytrialsbackport:pale_garden"));
        BlockPos found = null;
        for (int range = 512; found == null && range <= 8192; range *= 2) {
            found = world.getBiomeProvider().findBiomePosition(0, 0, range, java.util.Collections.singletonList(pale), new Random(1));
        }
        BlockPos c = found == null ? BlockPos.ORIGIN : found;
        this.out.println("  scan around " + c + " (pale garden " + (found != null) + ")");
        for (int cx = (c.getX() - r - 16) >> 4; cx <= (c.getX() + r + 16) >> 4; cx++) {
            for (int cz = (c.getZ() - r - 16) >> 4; cz <= (c.getZ() + r + 16) >> 4; cz++) {
                world.getChunk(cx, cz);
            }
        }
        Map<String, Integer> tally = new TreeMap<String, Integer>();
        int statics = 0, staticPale = 0;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = c.getX() - r; x <= c.getX() + r; x++) {
            for (int z = c.getZ() - r; z <= c.getZ() + r; z++) {
                for (int y = 1; y < 255; y++) {
                    IBlockState s = world.getBlockState(m.setPos(x, y, z));
                    ResourceLocation id = s.getBlock().getRegistryName();
                    if (id == null) {
                        continue;
                    }
                    String biome = String.valueOf(world.getBiome(m).getRegistryName());
                    if (id.toString().equals("dtbackport:azaleabranch") && TreeHelper.isRooty(world.getBlockState(m.down()))) {
                        tally.merge("dynamic azalea in " + biome, 1, Integer::sum);
                    } else if (s.getBlock() == Blocks.LOG && azaleaLeavesNear(world, m)) {
                        // A static azalea tree's lowest log: oak log on the ground, azalea leaves above.
                        IBlockState below = world.getBlockState(m.down());
                        if (below.getBlock() != Blocks.LOG) {
                            statics++;
                            if (world.getBiome(m) == pale) {
                                staticPale++;
                                this.out.println("  static azalea at " + m + " on " + name(below));
                            }
                            tally.merge("static azalea in " + biome + " on " + name(below), 1, Integer::sum);
                        }
                    }
                }
            }
        }
        for (Map.Entry<String, Integer> e : tally.entrySet()) {
            this.out.println("  " + e.getValue() + "x " + e.getKey());
        }
        check("scan: no static azalea tree", statics == 0, statics + " (" + staticPale + " in the pale garden)");
    }

    private static boolean azaleaLeavesNear(World world, BlockPos log) {
        for (BlockPos p : BlockPos.getAllInBoxMutable(log.add(-3, 1, -3), log.add(3, 8, 3))) {
            ResourceLocation id = world.getBlockState(p).getBlock().getRegistryName();
            if (id != null && id.getNamespace().equals("cavesandcliffsbackport") && id.getPath().endsWith("azalea_leaves")) {
                return true;
            }
        }
        return false;
    }
}
