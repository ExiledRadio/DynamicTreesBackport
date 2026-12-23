package com.exiledradio.dtbackport.check;

import com.ferreusveritas.dynamictrees.api.TreeHelper;
import com.ferreusveritas.dynamictrees.api.TreeRegistry;
import com.ferreusveritas.dynamictrees.api.cells.CellNull;
import com.ferreusveritas.dynamictrees.api.cells.ICell;
import com.ferreusveritas.dynamictrees.api.cells.ICellKit;
import com.ferreusveritas.dynamictrees.blocks.BlockBranch;
import com.ferreusveritas.dynamictrees.blocks.BlockDynamicLeaves;
import com.ferreusveritas.dynamictrees.blocks.BlockRooty;
import com.ferreusveritas.dynamictrees.entities.EntityFallingTree;
import com.ferreusveritas.dynamictrees.trees.Species;
import com.ferreusveritas.dynamictrees.util.SafeChunkBounds;
import com.mojang.authlib.GameProfile;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLServerStartedEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.io.File;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Trees chopped by a (fake) player on a real server, and what is left counted block by block: with {@code dtb-fell.txt}
 * in the server folder, writes {@code dtb-fell-result.txt}, then stops the server. Runs against a released jar too, for
 * the "before". Lines:
 * <ul>
 *   <li>{@code chop <crimson|warped> <max>}: the generated fungi of a forest, felled at the base one after another;</li>
 *   <li>{@code grown <crimson|warped> <n>}: bone-mealed fungi grown on in five kinds of place, then felled;</li>
 *   <li>{@code thick <crimson|warped> <n>}: thick fungi, generated and grown, in the same places: their stems' radii;</li>
 *   <li>{@code placed}: wart and shroomlights a player put by a fungus, through growth and felling;</li>
 *   <li>{@code trees <n>}: the other species, generated and grown, in the same places, felled.</li>
 * </ul>
 */
@Mod(modid = "dtbackportfellcheck", name = "Dynamic Trees - Backport felling check", version = "1",
        dependencies = "required-after:dynamictrees;required-after:backportcore;after:dtbackport;after:netherupdatebackport")
public final class FellCheck {

    private static final String NU = "netherupdatebackport:";
    private static final int R = 13;
    private static final int UP = 40;
    private static final String[] PLACES = {"open", "low roof", "slot", "beside another", "steps"};
    private static final String[] TREES = {"cherry", "mangrove", "tallmangrove", "azalea", "paleoak", "redpoplar", "orangepoplar", "yellowpoplar"};

    private PrintWriter out;
    private final ArrayDeque<String> lines = new ArrayDeque<String>();
    private final ArrayDeque<Job> jobs = new ArrayDeque<Job>();
    private final Map<String, int[]> sums = new java.util.TreeMap<String, int[]>();
    private int wait = -1;
    private Runnable then;
    private WorldServer world;
    /** Blocks the clients were told of since the last cut (a change set quietly is not here). */
    private final Set<BlockPos> sent = new HashSet<BlockPos>();
    private final Set<WorldServer> listened = new HashSet<WorldServer>();

    /** A tree to fell: where its base is, how it came there, and what builds it. */
    private static final class Job {
        final BlockPos at;
        final String kind;
        final Runnable build;

        Job(BlockPos at, String kind, Runnable build) {
            this.at = at;
            this.kind = kind;
            this.build = build;
        }
    }

    @Mod.EventHandler
    public void started(FMLServerStartedEvent event) {
        if (new File("dtb-fell.txt").isFile()) {
            this.wait = 40;
            this.then = this::begin;
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(this);
        }
    }

    /**
     * For pictures, from a client's chat: {@code /dtbfell place <wood> <thick> <grow> <seed> <place...>} builds a site with a
     * fungus on it at the sender's dimension and the fixed spot, {@code /dtbfell cut x y z} fells one as a player does.
     */
    @Mod.EventHandler
    public void starting(net.minecraftforge.fml.common.event.FMLServerStartingEvent event) {
        event.registerServerCommand(new net.minecraft.command.CommandBase() {
            @Override
            public String getName() {
                return "dtbfell";
            }

            @Override
            public String getUsage(net.minecraft.command.ICommandSender sender) {
                return "/dtbfell place x y z wood thick grow seed place | cut x y z";
            }

            @Override
            public void execute(net.minecraft.server.MinecraftServer server, net.minecraft.command.ICommandSender sender, String[] a) {
                FellCheck.this.world = server.getWorld(-1);
                BlockPos at = new BlockPos(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]));
                load(at);
                if (a[0].equals("cut")) {
                    cut(at);
                } else {
                    String place = String.join(" ", Arrays.copyOfRange(a, 8, a.length));
                    if (!place.equals("as is")) {
                        fungusSite(at, a[4], place);
                    }
                    if (Boolean.parseBoolean(a[6])) {
                        plant(at, a[4], 500, Boolean.parseBoolean(a[5]));
                    } else {
                        generate((Boolean.parseBoolean(a[5]) ? "mega" : "") + a[4], at, Integer.parseInt(a[7]));
                    }
                }
                sender.sendMessage(new net.minecraft.util.text.TextComponentString(Arrays.toString(radii(at))));
            }
        });
    }

    private void generate(String name, BlockPos at, int seed) {
        com.exiledradio.dtbackport.FungusForests.FOREST.set(Boolean.TRUE);
        try {
            TreeRegistry.findSpecies(new ResourceLocation("dtbackport", name)).generate(this.world, at.down(), this.world.getBiome(at),
                    new Random(seed), 8, SafeChunkBounds.ANY);
        } finally {
            com.exiledradio.dtbackport.FungusForests.FOREST.remove();
        }
    }

    /** A player with a diamond axe breaks the block, as by hand. */
    private void cut(BlockPos at) {
        FakePlayer player = FakePlayerFactory.get(this.world, new GameProfile(UUID.nameUUIDFromBytes("dtbfell".getBytes()), "dtbfell"));
        if (player.connection == null) { // Forge answers a broken block through it
            new net.minecraft.network.NetHandlerPlayServer(this.world.getMinecraftServer(),
                    new net.minecraft.network.NetworkManager(net.minecraft.network.EnumPacketDirection.SERVERBOUND), player);
        }
        player.setPosition(at.getX() + 2.5, at.getY(), at.getZ() + 0.5);
        player.rotationYaw = 90;
        player.setHeldItem(net.minecraft.util.EnumHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
        player.interactionManager.setGameType(net.minecraft.world.GameType.SURVIVAL);
        int waiting = com.ferreusveritas.dynamictrees.event.FutureBreak.futureBreaks.size();
        boolean broke = player.interactionManager.tryHarvestBlock(at);
        if (com.ferreusveritas.dynamictrees.event.FutureBreak.futureBreaks.size() == waiting) {
            System.out.println("[dtbfell] nothing to fell at " + at + ": " + broke + " " + this.world.getBlockState(at));
        }
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || this.wait < 0 || this.wait-- > 0) {
            return;
        }
        Runnable now = this.then;
        this.then = null;
        try {
            now.run();
        } catch (Throwable t) {
            this.out.println("FAIL step threw " + t);
            t.printStackTrace(this.out);
            next(1);
        }
        this.out.flush();
    }

    private void next(int ticks) {
        this.wait = ticks;
        this.then = this::step;
    }

    private void begin() {
        try {
            this.out = new PrintWriter(Files.newBufferedWriter(new File("dtb-fell-result.txt").toPath(), StandardCharsets.UTF_8));
            for (String l : Files.readAllLines(new File("dtb-fell.txt").toPath(), StandardCharsets.UTF_8)) {
                if (!l.trim().isEmpty() && !l.startsWith("#")) {
                    this.lines.add(l.trim());
                }
            }
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
        DimensionManager.keepDimensionLoaded(-1, true);
        next(1);
    }

    // --- static trees standing in dynamic ones ------------------------------------------------------------------------

    /** Biome: columns, trunks of Dynamic Trees', static trunks, of them within 4 of a dynamic one; the same for cacti; mushroom stems, fungus stems. */
    private final Map<String, int[]> stack = new java.util.TreeMap<String, int[]>();
    private int stackLeft;
    private int stackAt;

    /** Patches of 6 by 6 chunks, 700 blocks apart, the inner 4 by 4 of each counted. */
    private void stackPatch() {
        int px = (this.stackAt % 8) * 44 - 176, pz = (this.stackAt / 8) * 44 - 176;
        this.stackAt++;
        for (int x = 0; x < 7; x++) {
            for (int z = 0; z < 7; z++) {
                this.world.getChunk(px + x, pz + z);
            }
        }
        List<BlockPos> dynamic = new ArrayList<BlockPos>();
        List<BlockPos> still = new ArrayList<BlockPos>();
        int low = this.world.provider.getDimension() == -1 ? 1 : 50;
        int high = Math.min(this.world.getActualHeight(), 250) - 1;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = (px + 1) * 16; x < (px + 5) * 16; x++) {
            for (int z = (pz + 1) * 16; z < (pz + 5) * 16; z++) {
                int[] s = this.stack.computeIfAbsent(String.valueOf(this.world.getBiome(m.setPos(x, 64, z)).getRegistryName()), k -> new int[9]);
                s[0]++;
                for (int y = low; y < high; y++) {
                    IBlockState is = this.world.getBlockState(m.setPos(x, y, z));
                    if (is.getMaterial() == net.minecraft.block.material.Material.AIR) {
                        continue;
                    }
                    IBlockState under = this.world.getBlockState(m.setPos(x, y - 1, z));
                    String on = String.valueOf(under.getBlock().getRegistryName());
                    boolean soil = under.getMaterial() == net.minecraft.block.material.Material.GRASS || under.getMaterial() == net.minecraft.block.material.Material.GROUND
                            || under.getMaterial() == net.minecraft.block.material.Material.SAND || on.contains("nylium") && !on.contains("wart") || on.contains("mud") || on.contains("rooty");
                    if (is.getBlock() == net.minecraft.init.Blocks.NETHER_WART_BLOCK || String.valueOf(is.getBlock().getRegistryName()).equals(NU + "warped_wart_block")) {
                        s[8]++;
                    }
                    if (!soil || on.contains("wart")) {
                        continue;
                    }
                    String name = String.valueOf(is.getBlock().getRegistryName());
                    boolean cactus = name.contains("cactus");
                    if (TreeHelper.isBranch(is)) {
                        s[cactus ? 4 : 1]++;
                        dynamic.add(new BlockPos(x, y, z));
                    } else if (is.getBlock() instanceof net.minecraft.block.BlockLog && this.world.getBlockState(m.setPos(x, y + 2, z)).getBlock() instanceof net.minecraft.block.BlockLog) {
                        s[2]++;
                        still.add(new BlockPos(x, y, z));
                    } else if (cactus) {
                        s[5]++;
                    } else if (name.contains("mushroom_block")) {
                        s[6]++;
                    } else if (name.endsWith("_stem") && name.startsWith(NU)) {
                        s[7]++;
                        this.out.println("  STEM " + m.setPos(x, y, z) + " on " + on);
                    }
                }
            }
        }
        for (BlockPos p : still) {
            for (BlockPos d : dynamic) {
                if (p.distanceSq(d) <= 16) {
                    this.stack.get(String.valueOf(this.world.getBiome(m.setPos(p.getX(), 64, p.getZ())).getRegistryName()))[3]++;
                    break;
                }
            }
        }
    }

    private void step() {
        if (this.stackLeft > 0) {
            stackPatch();
            if (--this.stackLeft == 0) {
                int[] all = new int[9];
                for (Map.Entry<String, int[]> e : this.stack.entrySet()) {
                    this.out.println("STACK " + e.getKey() + " " + Arrays.toString(e.getValue()));
                    for (int i = 0; i < 9; i++) {
                        all[i] += e.getValue()[i];
                    }
                }
                this.out.println("STACK ALL [columns, dynamic trunks, static trunks, of them within 4 of a dynamic one, dynamic cacti, static cacti, mushroom stems, fungus stems, static wart] " + Arrays.toString(all));
                this.stackAt = 0;
            }
            next(1);
            return;
        }
        if (!this.jobs.isEmpty()) {
            fell(this.jobs.poll());
            return;
        }
        for (Map.Entry<String, int[]> e : this.sums.entrySet()) {
            this.out.println("SUM " + e.getKey() + ": [trees, with leftovers, floating, of them lights, unheld, stem left, neighbor's taken, drops wrong, ghosts on the client, of them lights] "
                    + Arrays.toString(e.getValue()));
        }
        this.sums.clear();
        if (this.lines.isEmpty()) {
            this.out.println("DONE");
            this.out.close();
            this.wait = -1;
            net.minecraftforge.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance().initiateShutdown();
            return;
        }
        String line = this.lines.poll();
        this.out.println("== " + line);
        String[] p = line.split("\\s+");
        this.world = net.minecraftforge.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance().getWorld(p[0].equals("trees") ? 0 : -1);
        switch (p[0]) {
            case "chop":
                chop(p[1], Integer.parseInt(p[2]));
                break;
            case "grown":
                grown(p[1], Integer.parseInt(p[2]));
                break;
            case "thick":
                thick(p[1], Integer.parseInt(p[2]));
                break;
            case "placed":
                placed();
                break;
            case "trees":
                trees(Integer.parseInt(p[1]));
                break;
            case "stack":
                this.world = net.minecraftforge.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance().getWorld(Integer.parseInt(p[1]));
                this.stackLeft = Integer.parseInt(p[2]);
                this.stack.clear();
                break;
            default:
                this.out.println("FAIL unknown line");
        }
        next(2);
    }

    // --- one felling --------------------------------------------------------------------------------------------------

    private void fell(Job job) {
        load(job.at);
        if (job.build != null) {
            job.build.run();
        }
        final BlockPos at = job.at;
        if (!TreeHelper.isBranch(this.world.getBlockState(at))) {
            this.sums.computeIfAbsent("(no tree) " + job.kind, k -> new int[10])[0]++;
            next(1);
            return;
        }
        for (EntityFallingTree e : falling(at)) {
            e.setDead();
        }
        final Map<BlockPos, IBlockState> before = snapshot(at);
        final Set<BlockPos> own = own(before, at);
        final Species species = TreeHelper.getExactSpecies(this.world, at);
        final String radii = Arrays.toString(radii(at));
        final boolean mega = String.valueOf(species.getRegistryName()).contains("mega");
        final String kind = (mega ? "thick " : "") + job.kind + (job.build == null ? (tight(at, own) ? " tight" : " open") : "");
        if (this.listened.add(this.world)) {
            this.world.addEventListener(new net.minecraft.pathfinding.PathWorldListener() {
                @Override
                public void notifyBlockUpdate(net.minecraft.world.World w, BlockPos pos, IBlockState was, IBlockState is, int flags) {
                    FellCheck.this.sent.add(pos.toImmutable());
                }
            });
        }
        this.sent.clear();
        for (net.minecraft.entity.item.EntityItem e : items(at)) {
            e.setDead();
        }
        cut(at);
        this.wait = 4;
        this.then = () -> {
            IBlockState stump = this.world.getBlockState(at);
            if (TreeHelper.isBranch(stump)) {
                this.out.println("  NOT FELLED " + at + " " + stump + ", breaks waiting " + com.ferreusveritas.dynamictrees.event.FutureBreak.futureBreaks.size()
                        + ", root " + this.world.getBlockState(at.down()) + ": cut again");
                cut(at);
                this.wait = 4;
                this.then = () -> {
                    count(at, kind, before, own, species, radii);
                    next(1);
                };
                return;
            }
            count(at, kind, before, own, species, radii);
            next(1);
        };
    }

    private List<net.minecraft.entity.item.EntityItem> items(BlockPos at) {
        return this.world.getEntitiesWithinAABB(net.minecraft.entity.item.EntityItem.class, new AxisAlignedBB(at).grow(50));
    }

    /** Falling trees as they come into the world: one that lands before the count is still counted. */
    private final List<EntityFallingTree> joined = new ArrayList<EntityFallingTree>();

    @SubscribeEvent
    public void joins(net.minecraftforge.event.entity.EntityJoinWorldEvent event) {
        if (!event.getWorld().isRemote && event.getEntity() instanceof EntityFallingTree) {
            this.joined.add((EntityFallingTree) event.getEntity());
        }
    }

    private List<EntityFallingTree> falling(BlockPos at) {
        List<EntityFallingTree> all = new ArrayList<EntityFallingTree>(this.world.getEntitiesWithinAABB(EntityFallingTree.class, new AxisAlignedBB(at).grow(40)));
        for (EntityFallingTree e : this.joined) {
            if (!all.contains(e) && e.world == this.world && e.getDistanceSq(at) < 1600) {
                all.add(e);
                this.out.println("    LANDED before the count, dead " + e.isDead + " at " + e.getPosition());
            }
        }
        this.joined.clear();
        return all;
    }

    private void count(BlockPos at, String kind, Map<BlockPos, IBlockState> before, Set<BlockPos> own, Species species, String radii) {
        Map<BlockPos, IBlockState> after = snapshot(at);
        Block light = block(NU + "shroomlight");
        int stem = 0;
        int roots = 0;
        for (BlockPos p : own) {
            IBlockState s = after.get(p);
            stem += s != null && TreeHelper.isBranch(s) ? 1 : 0;
            IBlockState below = before.get(p.down());
            roots += below != null && below.getBlock() instanceof BlockRooty ? 1 : 0;
        }
        // Leaves and shroomlights joined to standing wood; the rest floats.
        Set<BlockPos> held = new HashSet<BlockPos>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<BlockPos>();
        for (Map.Entry<BlockPos, IBlockState> e : after.entrySet()) {
            if (TreeHelper.isBranch(e.getValue()) || isLog(e.getValue())) {
                queue.add(e.getKey());
            }
        }
        while (!queue.isEmpty()) {
            BlockPos q = queue.poll();
            for (EnumFacing f : EnumFacing.VALUES) {
                BlockPos n = q.offset(f);
                IBlockState s = after.get(n);
                if (s != null && (leaf(s) || s.getBlock() == light) && held.add(n)) {
                    queue.add(n);
                }
            }
        }
        Map<BlockPos, IBlockState> ownOnly = new HashMap<BlockPos, IBlockState>(before);
        ownOnly.entrySet().removeIf(e -> TreeHelper.isBranch(e.getValue()) && !own.contains(e.getKey()));
        Map<BlockPos, IBlockState> othersOnly = new HashMap<BlockPos, IBlockState>(before);
        othersOnly.keySet().removeAll(own);
        Map<BlockPos, Integer> mine = hydrate(ownOnly, species);
        Map<BlockPos, Integer> others = hydrate(othersOnly, species);
        int floating = 0, floatingLights = 0, unheld = 0;
        for (Map.Entry<BlockPos, IBlockState> e : after.entrySet()) {
            BlockPos p = e.getKey();
            boolean l = leaf(e.getValue());
            if (!l && e.getValue().getBlock() != light || !near(own, p, 5) || edge(at, p)) {
                continue;
            }
            if (!held.contains(p)) {
                floating++;
                floatingLights += l ? 0 : 1;
                StringBuilder around = new StringBuilder();
                for (EnumFacing f : EnumFacing.VALUES) {
                    around.append(' ').append(f.getName()).append('=').append(this.world.getBlockState(p.offset(f)).getBlock().getRegistryName());
                }
                this.out.println("    FLOATS " + p + " " + e.getValue().getBlock().getRegistryName() + (before.containsKey(p) ? " (was there before)" : " (new)") + around);
            } else if (others.getOrDefault(p, 0) == 0 && mine.getOrDefault(p, 0) > 0) {
                unheld++; // hangs on a neighbor's hat, but only the felled tree's wood ever held it
            }
        }
        int stolen = 0, gone = 0, goneLights = 0;
        for (Map.Entry<BlockPos, IBlockState> e : before.entrySet()) {
            boolean l = leaf(e.getValue());
            if ((l || e.getValue().getBlock() == light) && !after.containsKey(e.getKey())) {
                gone += l ? 1 : 0;
                goneLights += l ? 0 : 1;
                stolen += others.getOrDefault(e.getKey(), 0) > mine.getOrDefault(e.getKey(), 0) ? 1 : 0;
            }
        }
        int wartDrops = 0, lightDrops = 0, logs = 0;
        // Gone on the server, but neither sent nor among what the falling tree clears on the client: ghost blocks.
        Set<BlockPos> cleared = new HashSet<BlockPos>(this.sent);
        // The falling tree sheds its leaves' drops at once, the logs when it lands.
        for (net.minecraft.entity.item.EntityItem e : items(at)) {
            String n = String.valueOf(e.getItem().getItem().getRegistryName());
            wartDrops += n.contains("wart_block") ? e.getItem().getCount() : 0;
            lightDrops += n.contains("shroomlight") ? e.getItem().getCount() : 0;
            e.setDead();
        }
        for (EntityFallingTree e : falling(at)) {
            for (com.ferreusveritas.dynamictrees.util.BranchDestructionData.PosType t : new com.ferreusveritas.dynamictrees.util.BranchDestructionData.PosType[] {
                    com.ferreusveritas.dynamictrees.util.BranchDestructionData.PosType.BRANCHES,
                    com.ferreusveritas.dynamictrees.util.BranchDestructionData.PosType.LEAVES}) {
                for (BlockPos p : e.getDestroyData().getPositions(t)) {
                    cleared.add(p.toImmutable());
                }
            }
            for (ItemStack s : e.getPayload()) {
                logs += s.getCount();
            }
            // Leaves' drops wait in the falling tree with the logs and land with them.
            for (com.ferreusveritas.dynamictrees.blocks.BlockBranch.BlockItemStack b : e.getDestroyData().leavesDrops) {
                String n = String.valueOf(b.stack.getItem().getRegistryName());
                wartDrops += n.contains("wart_block") ? b.stack.getCount() : 0;
                lightDrops += n.contains("shroomlight") ? b.stack.getCount() : 0;
            }
            e.setDead();
        }
        // Any wart, Dynamic Trees' or plain, left about the stump.
        for (BlockPos p : BlockPos.getAllInBox(at.add(-3, -2, -3), at.add(3, 3, 3))) {
            IBlockState s = this.world.getBlockState(p);
            String n = String.valueOf(s.getBlock().getRegistryName());
            if (n.contains("wart_block") || s.getBlock() == net.minecraft.init.Blocks.NETHER_WART_BLOCK || leaf(s)) {
                this.out.println("    BASE WART " + p + " " + n + (leaf(s) ? " dynamic" : " plain") + (held.contains(p) ? " held" : "")
                        + (before.containsKey(p) ? " (was there before)" : ""));
            }
        }
        int ghosts = 0, ghostLights = 0;
        for (Map.Entry<BlockPos, IBlockState> e : before.entrySet()) {
            if (!after.containsKey(e.getKey()) && !cleared.contains(e.getKey())) {
                ghosts++;
                ghostLights += e.getValue().getBlock() == light ? 1 : 0;
            }
        }
        boolean fungus = String.valueOf(species.getRegistryName()).matches(".*(crimson|warped)");
        int wrong = fungus && (wartDrops != gone || lightDrops != goneLights || logs == 0) ? 1 : 0;
        int[] add = {1, floating + unheld > 0 ? 1 : 0, floating, floatingLights, unheld, stem, stolen, wrong, ghosts, ghostLights};
        int[] k = this.sums.computeIfAbsent(kind, x -> new int[10]);
        int[] all = this.sums.computeIfAbsent("ALL", x -> new int[10]);
        for (int i = 0; i < add.length; i++) {
            k[i] += add[i];
            all[i] += add[i];
        }
        this.out.println("  " + species.getRegistryName() + " " + at.getX() + " " + at.getY() + " " + at.getZ() + " " + kind + " r" + radii + (roots > 1 ? " JOINED " + roots : "")
                + " took " + gone + "+" + goneLights + " drops " + wartDrops + "+" + lightDrops + " logs " + logs + "; floating " + floating + " (lights "
                + floatingLights + "), unheld " + unheld + ", stem " + stem + ", neighbor's " + stolen + ", ghosts " + ghosts + " (lights " + ghostLights + ")");
    }

    /** The leaves' water by the species' own cell kit, from the wood in the map, through its leaves and lights. */
    private static Map<BlockPos, Integer> hydrate(Map<BlockPos, IBlockState> map, Species species) {
        ICellKit kit = species.getLeavesProperties().getCellKit();
        Block light = block(NU + "shroomlight");
        Map<BlockPos, Integer> water = new HashMap<BlockPos, Integer>();
        List<BlockPos> cells = new ArrayList<BlockPos>();
        Map<BlockPos, ICell> wood = new HashMap<BlockPos, ICell>();
        for (Map.Entry<BlockPos, IBlockState> e : map.entrySet()) {
            IBlockState s = e.getValue();
            if (TreeHelper.isBranch(s)) {
                wood.put(e.getKey(), kit.getCellForBranch(TreeHelper.getBranch(s).getRadius(s), 0));
            } else if (leaf(s) || s.getBlock() == light) {
                cells.add(e.getKey());
            }
        }
        for (int pass = 0; pass < 8; pass++) {
            boolean changed = false;
            for (BlockPos p : cells) {
                ICell[] around = new ICell[6];
                for (EnumFacing f : EnumFacing.VALUES) {
                    BlockPos n = p.offset(f);
                    ICell c = wood.get(n);
                    if (c == null) {
                        Integer w = water.get(n);
                        c = w == null ? CellNull.NULLCELL : kit.getCellForLeaves(w);
                    }
                    around[f.ordinal()] = c;
                }
                int v = kit.getCellSolver().solve(around);
                if (v != water.getOrDefault(p, 0)) {
                    water.put(p, v);
                    changed = true;
                }
            }
            if (!changed) {
                break;
            }
        }
        return water;
    }

    // --- what is there ------------------------------------------------------------------------------------------------

    private static Block block(String name) {
        Block b = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(name));
        return b == Blocks.AIR ? null : b;
    }

    private static boolean leaf(IBlockState s) {
        return s.getBlock() instanceof BlockDynamicLeaves;
    }

    private static boolean isLog(IBlockState s) {
        return s.getBlock() instanceof net.minecraft.block.BlockLog;
    }

    private static boolean edge(BlockPos at, BlockPos p) {
        return Math.abs(p.getX() - at.getX()) >= R || Math.abs(p.getZ() - at.getZ()) >= R;
    }

    private void load(BlockPos at) {
        for (int cx = (at.getX() >> 4) - 2; cx <= (at.getX() >> 4) + 2; cx++) {
            for (int cz = (at.getZ() >> 4) - 2; cz <= (at.getZ() >> 4) + 2; cz++) {
                this.world.getChunk(cx, cz).onTick(true); // as one a player sees: else no change in it is sent
            }
        }
    }

    /** Wood, leaves, shroomlights and rooty soil round a tree. */
    private Map<BlockPos, IBlockState> snapshot(BlockPos at) {
        Block light = block(NU + "shroomlight");
        Map<BlockPos, IBlockState> map = new HashMap<BlockPos, IBlockState>();
        for (BlockPos p : BlockPos.getAllInBox(at.add(-R, -14, -R), at.add(R, UP, R))) {
            IBlockState s = this.world.getBlockState(p);
            if (leaf(s) || s.getBlock() == light || TreeHelper.isBranch(s) || isLog(s) || s.getBlock() instanceof BlockRooty) {
                map.put(p.toImmutable(), s);
            }
        }
        return map;
    }

    /** The wood joined to this base. */
    private static Set<BlockPos> own(Map<BlockPos, IBlockState> map, BlockPos at) {
        Set<BlockPos> seen = new HashSet<BlockPos>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<BlockPos>();
        seen.add(at);
        queue.add(at);
        Object family = TreeHelper.getBranch(map.get(at)).getFamily();
        while (!queue.isEmpty()) {
            BlockPos q = queue.poll();
            for (EnumFacing f : EnumFacing.VALUES) {
                BlockPos n = q.offset(f);
                IBlockState s = map.get(n);
                if (s != null && TreeHelper.isBranch(s) && TreeHelper.getBranch(s).getFamily() == family && seen.add(n)) {
                    queue.add(n);
                }
            }
        }
        return seen;
    }

    private static boolean near(Set<BlockPos> wood, BlockPos p, int r) {
        for (BlockPos w : wood) {
            if (Math.abs(w.getX() - p.getX()) <= r && Math.abs(w.getY() - p.getY()) <= r && Math.abs(w.getZ() - p.getZ()) <= r) {
                return true;
            }
        }
        return false;
    }

    /** Ground within 2 of its wood, above its base: a tight place. */
    private boolean tight(BlockPos at, Set<BlockPos> own) {
        int n = 0;
        for (BlockPos w : own) {
            if (w.getY() < at.getY() + 2) {
                continue;
            }
            for (BlockPos p : BlockPos.getAllInBox(w.add(-2, -1, -2), w.add(2, 2, 2))) {
                IBlockState s = this.world.getBlockState(p);
                if (s.isNormalCube() && !leaf(s) && s.getBlock() != block(NU + "shroomlight") && ++n >= 4) {
                    return true;
                }
            }
        }
        return false;
    }

    private int[] radii(BlockPos at) {
        List<Integer> r = new ArrayList<Integer>();
        for (BlockPos p = at; TreeHelper.isBranch(this.world.getBlockState(p)) && r.size() < 40; p = p.up()) {
            r.add(TreeHelper.getRadius(this.world, p));
        }
        return r.stream().mapToInt(Integer::intValue).toArray();
    }

    /** A log at least 2 thicker than the one under it. */
    private static boolean pinched(int[] r) {
        for (int i = 1; i < r.length; i++) {
            if (r[i] >= r[i - 1] + 2) {
                return true;
            }
        }
        return false;
    }

    // --- fungi --------------------------------------------------------------------------------------------------------

    /** The fungi of the nearest forest of this kind, in its 9x9 chunks. */
    private List<BlockPos> forest(String wood) {
        String biome = NU + wood + "_forest";
        BlockPos center = null;
        search:
        for (int ring = 0; ring <= 60; ring++) {
            for (int i = -ring; i <= ring; i++) {
                for (int j = -ring; j <= ring; j++) {
                    if (Math.max(Math.abs(i), Math.abs(j)) != ring) {
                        continue;
                    }
                    BlockPos p = new BlockPos(i * 64, 64, j * 64);
                    boolean all = true;
                    for (int dx = -40; dx <= 40 && all; dx += 40) {
                        for (int dz = -40; dz <= 40 && all; dz += 40) {
                            net.minecraft.world.biome.Biome b = this.world.getBiomeProvider().getBiome(p.add(dx, 0, dz));
                            all = b.getRegistryName() != null && b.getRegistryName().toString().equals(biome);
                        }
                    }
                    if (all) {
                        center = p;
                        break search;
                    }
                }
            }
        }
        List<BlockPos> found = new ArrayList<BlockPos>();
        if (center == null) {
            this.out.println("FAIL no " + wood + " forest");
            return found;
        }
        int c = 4;
        for (int cx = (center.getX() >> 4) - c - 2; cx <= (center.getX() >> 4) + c + 2; cx++) {
            for (int cz = (center.getZ() >> 4) - c - 2; cz <= (center.getZ() >> 4) + c + 2; cz++) {
                this.world.getChunk(cx, cz);
            }
        }
        int x0 = ((center.getX() >> 4) - c) * 16, z0 = ((center.getZ() >> 4) - c) * 16;
        for (int x = x0; x < x0 + (2 * c + 1) * 16; x++) {
            for (int z = z0; z < z0 + (2 * c + 1) * 16; z++) {
                for (int y = 2; y < 126; y++) {
                    BlockPos p = new BlockPos(x, y, z);
                    if (TreeHelper.isBranch(this.world.getBlockState(p)) && this.world.getBlockState(p.down()).getBlock() instanceof BlockRooty) {
                        found.add(p);
                    }
                }
            }
        }
        this.out.println("  " + wood + " forest at " + center + ": " + found.size() + " fungi");
        return found;
    }

    private void chop(String wood, int max) {
        List<BlockPos> all = forest(wood);
        int thick = 0, pinched = 0;
        StringBuilder ex = new StringBuilder();
        for (BlockPos p : all) {
            int[] r = radii(p);
            thick += String.valueOf(TreeHelper.getExactSpecies(this.world, p).getRegistryName()).contains("mega") ? 1 : 0;
            if (pinched(r)) {
                pinched++;
                ex.append("\n    ").append(Arrays.toString(r)).append(" @ ").append(p.getX()).append(' ').append(p.getY()).append(' ').append(p.getZ());
            }
        }
        this.out.println("STEMS " + wood + ": " + all.size() + " fungi, thick species " + thick + ", thicker above than below " + pinched + ex);
        java.util.Collections.shuffle(all, new Random(7));
        for (BlockPos p : all.subList(0, Math.min(max, all.size()))) {
            this.jobs.add(new Job(p, "generated", null));
        }
    }

    /** Ground, and what makes the place tight, round a spot. */
    private void site(BlockPos at, IBlockState top, IBlockState rock, String place) {
        load(at);
        for (BlockPos p : BlockPos.getAllInBox(at.add(-13, -4, -13), at.add(20, UP, 13))) {
            int dy = p.getY() - at.getY();
            int dx = p.getX() - at.getX(), dz = p.getZ() - at.getZ();
            IBlockState s = dy < -1 ? rock : dy == -1 ? top : Blocks.AIR.getDefaultState();
            if (place.equals("low roof") && dy >= 8 && dy <= 9) {
                s = rock;
            } else if (place.equals("slot") && dy >= 0 && dy < 2 && dx != 0) {
                s = dy == 1 ? top : rock; // a trench one wide and two deep, open above
            } else if (place.equals("steps") && dy >= 0 && dy < dx) {
                s = dy == dx - 1 ? top : rock; // steps rising to the east from beside it
            }
            this.world.setBlockState(p, s, 2);
        }
    }

    private void fungusSite(BlockPos at, String wood, String place) {
        site(at, block(NU + wood + "_nylium").getDefaultState(), Blocks.NETHERRACK.getDefaultState(), place);
    }

    private void plant(BlockPos at, String wood, int pulses, boolean four) {
        Block fungus = block(NU + wood + "_fungus");
        for (BlockPos p : four ? new BlockPos[] {at, at.east(), at.south(), at.south().east()} : new BlockPos[] {at}) {
            this.world.setBlockState(p.down(), block(NU + wood + "_nylium").getDefaultState(), 2);
            this.world.setBlockState(p, fungus.getDefaultState(), 2);
        }
        ((net.minecraft.block.IGrowable) fungus).grow(this.world, this.world.rand, at, this.world.getBlockState(at));
        pulse(at, pulses);
    }

    private void pulse(BlockPos at, int pulses) {
        for (int i = 0; i < pulses; i++) {
            if (i % 40 == 0) {
                new com.ferreusveritas.dynamictrees.systems.substances.SubstanceFertilize().setAmount(15).apply(this.world, at.down(), at);
            }
            TreeHelper.growPulse(this.world, at.down());
        }
        // Random ticks on the leaves round it, as a world that has been played in gives them.
        for (int i = 0; i < 40; i++) {
            for (BlockPos p : BlockPos.getAllInBox(at.add(-8, 0, -8), at.add(8, 32, 8))) {
                IBlockState s = this.world.getBlockState(p);
                if (leaf(s)) {
                    s.getBlock().randomTick(this.world, p.toImmutable(), s, this.world.rand);
                }
            }
        }
    }

    private void grown(String wood, int n) {
        int x = wood.equals("crimson") ? 30000 : 34000;
        for (int i = 0; i < n; i++) {
            final BlockPos at = new BlockPos(x + i * 48, 40, 20000);
            final String place = PLACES[i % PLACES.length];
            this.jobs.add(new Job(at, "grown " + place, () -> {
                fungusSite(at, wood, place);
                if (place.equals("beside another")) {
                    plant(at.add(4, 0, 0), wood, 300, false);
                }
                plant(at, wood, 400, false);
            }));
        }
    }

    private void thick(String wood, int n) {
        int x = wood.equals("crimson") ? 40000 : 44000;
        for (int g = 0; g < 2; g++) {
            final boolean grow = g == 1;
            for (int i = 0; i < n; i++) {
                final BlockPos at = new BlockPos(x + i * 48, 40, grow ? 23000 : 24000);
                final String place = PLACES[i % PLACES.length];
                final int run = i;
                this.jobs.add(new Job(at, (grow ? "grown " : "made ") + place, () -> {
                    fungusSite(at, wood, place);
                    if (grow) {
                        plant(at, wood, 800, true);
                    } else {
                        generate("mega" + wood, at, run * 31 + 5);
                    }
                    int[] r = radii(at);
                    this.out.println("THICK " + wood + (grow ? " grown " : " made ") + place + (pinched(r) ? " PINCHED " : " even ") + Arrays.toString(r));
                }));
            }
        }
    }

    /** Blocks a player put by a fungus: a lamp and wart on the ground, wart under the hat, a lamp on its top. */
    private void placed() {
        for (String wood : new String[] {"crimson", "warped"}) {
            final BlockPos at = new BlockPos(wood.equals("crimson") ? 50000 : 54000, 40, 20000);
            fungusSite(at, wood, "open");
            plant(at, wood, 500, false);
            IBlockState wart = block(wood.equals("crimson") ? "minecraft:nether_wart_block" : NU + "warped_wart_block").getDefaultState();
            IBlockState light = block(NU + "shroomlight").getDefaultState();
            Map<BlockPos, IBlockState> put = new HashMap<BlockPos, IBlockState>();
            put.put(at.add(3, 0, 0), light);
            put.put(at.add(0, 0, 3), wart);
            BlockPos under = null, over = null;
            for (BlockPos p : BlockPos.getAllInBox(at.add(-4, 1, -4), at.add(4, 30, 4))) {
                if (!leaf(this.world.getBlockState(p))) {
                    continue;
                }
                if (under == null && this.world.isAirBlock(p.down()) && this.world.isAirBlock(p.down(2))) {
                    under = p.down().toImmutable();
                }
                if (this.world.isAirBlock(p.up())) {
                    over = p.up().toImmutable();
                }
            }
            if (under != null) {
                put.put(under, wart);
                put.put(under.down(), light);
            }
            if (over != null) {
                put.put(over, light);
            }
            for (Map.Entry<BlockPos, IBlockState> e : put.entrySet()) {
                this.world.setBlockState(e.getKey(), e.getValue(), 3);
            }
            pulse(at, 40);
            String grown = lost(put, at);
            TreeHelper.getBranch(this.world.getBlockState(at)).destroyBranchFromNode(this.world, at, EnumFacing.DOWN, false);
            this.out.println("PLACED " + wood + ": " + put.size() + " put; gone after growing on:" + grown + "; gone after felling:" + lost(put, at));
        }
    }

    private String lost(Map<BlockPos, IBlockState> put, BlockPos at) {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<BlockPos, IBlockState> e : put.entrySet()) {
            if (this.world.getBlockState(e.getKey()) != e.getValue()) {
                b.append(' ').append(e.getKey().subtract(at)).append(e.getValue().getBlock().getRegistryName());
            }
        }
        return b.length() == 0 ? " none" : b.toString();
    }

    // --- the other species --------------------------------------------------------------------------------------------

    private void trees(int n) {
        int row = 0;
        for (String name : TREES) {
            final Species species = TreeRegistry.findSpecies(new ResourceLocation("dtbackport", name));
            if (species == null || !species.isValid()) {
                this.out.println("  no species " + name);
                continue;
            }
            row++;
            for (int i = 0; i < n; i++) {
                final BlockPos at = new BlockPos(30000 + i * 64, 100, 30000 + row * 64);
                final String place = PLACES[i % PLACES.length];
                final boolean grow = i / PLACES.length % 2 == 1;
                final int run = i;
                this.jobs.add(new Job(at, name + (grow ? " grown " : " made ") + place, () -> {
                    site(at, Blocks.GRASS.getDefaultState(), Blocks.DIRT.getDefaultState(), place);
                    if (place.equals("beside another")) {
                        tree(species, at.add(7, 0, 0), grow, run + 100);
                    }
                    tree(species, at, grow, run);
                    int[] r = radii(at);
                    if (pinched(r)) {
                        this.out.println("PINCHED " + name + (grow ? " grown " : " made ") + place + " " + Arrays.toString(r));
                    }
                }));
            }
        }
    }

    private void tree(Species species, BlockPos at, boolean grow, int run) {
        if (grow) {
            species.transitionToTree(this.world, at);
            pulse(at, 500);
        } else {
            species.generate(this.world, at.down(), this.world.getBiome(at), new Random(run * 31L + 5), 8, SafeChunkBounds.ANY);
        }
    }
}
