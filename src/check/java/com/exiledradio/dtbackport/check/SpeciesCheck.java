package com.exiledradio.dtbackport.check;

import com.exiledradio.backportcore.compat.DynamicTrees;
import com.exiledradio.dtbackport.Trees;
import com.ferreusveritas.dynamictrees.api.TreeHelper;
import com.ferreusveritas.dynamictrees.api.TreeRegistry;
import com.ferreusveritas.dynamictrees.blocks.BlockRooty;
import com.ferreusveritas.dynamictrees.trees.Species;
import net.minecraft.block.Block;
import net.minecraft.block.IGrowable;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLServerStartedEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.io.File;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Dynamic Trees - Backport on a real server (Forge 2859+): with {@code dtb-check.txt} in the server folder, each
 * species grows from its backport sapling (growth pulses until it stops) and generates once through Backport Core's
 * {@code DynamicTrees.grow}; {@code dtb-check-result.txt} reports how much of the vanilla plan each tree holds, its
 * lean and the mangrove roots, and {@code dtb-trees.txt} holds every tree's blocks for rendering.
 */
@Mod(modid = "dtbackportcheck", name = "Dynamic Trees - Backport check", version = "1",
        dependencies = "required-after:dtbackport")
public final class SpeciesCheck {

    private PrintWriter out;
    private PrintWriter dump;
    private int pass;
    private int fail;

    /** A {@code stay} line: the server stays up after the check, for a client to look at what it built. */
    private boolean stay;

    private boolean trunkLog;

    private int ticks = -1;

    @Mod.EventHandler
    public void started(FMLServerStartedEvent event) {
        if (new File("dtb-check.txt").isFile()) {
            // Dynamic Trees' season context gives a growth rate of 0 until the world has ticked.
            this.ticks = 0;
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(this);
        }
    }

    @net.minecraftforge.fml.common.eventhandler.SubscribeEvent
    public void tick(net.minecraftforge.fml.common.gameevent.TickEvent.ServerTickEvent event) throws Exception {
        if (event.phase != net.minecraftforge.fml.common.gameevent.TickEvent.Phase.END) {
            return;
        }
        if (this.potionTick >= 0) {
            potionTick();
            return;
        }
        if (this.ticks >= 0 && new File("dtb-wait-player").isFile()) {
            // Client repro: wait for a real player, then park them in creative near the creaking pale oak's site.
            MinecraftServer srv = FMLCommonHandler.instance().getMinecraftServerInstance();
            net.minecraft.entity.player.EntityPlayerMP real = null;
            for (net.minecraft.entity.player.EntityPlayerMP pl : srv.getPlayerList().getPlayers()) {
                if (!(pl instanceof net.minecraftforge.common.util.FakePlayer)) {
                    real = pl;
                }
            }
            if (real == null) {
                return;
            }
            if (this.ticks == 0) {
                real.setGameType(net.minecraft.world.GameType.CREATIVE);
                real.capabilities.isFlying = true;
                real.sendPlayerAbilities();
            }
            if (this.ticks < 40) {
                real.connection.setPlayerLocation(30052.5, 106, 30240.5, 90F, 15F);
            }
        }
        if (this.ticks < 0 || ++this.ticks < 40) {
            return;
        }
        this.ticks = -1;
        run();
    }

    private void run() throws Exception {
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        WorldServer world = DimensionManager.getWorld(0);
        this.out = new PrintWriter(Files.newBufferedWriter(new File("dtb-check-result.txt").toPath(), StandardCharsets.UTF_8));
        this.dump = new PrintWriter(Files.newBufferedWriter(new File("dtb-trees.txt").toPath(), StandardCharsets.UTF_8));
        try {
            int i = 0;
            for (String line : Files.readAllLines(new File("dtb-check.txt").toPath(), StandardCharsets.UTF_8)) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                // <species> <sapling modid:path|-> <soil modid:path> <water depth> <runs>
                String[] p = line.split("\\s+");
                if (p[0].equals("survey")) {
                    // survey <x> <z> <radius>: the generated pale oaks in an area (a generated biome): trees, their size,
                    // stubs, and trunks closer than 4 blocks.
                    if (p[1].equals("find")) {
                        // survey find <radius> [biome]: around the nearest pale garden (or the biome named)
                        String id = p.length > 3 ? p[3] : "trickytrialsbackport:pale_garden";
                        net.minecraft.world.biome.Biome pale = ForgeRegistries.BIOMES.getValue(new ResourceLocation(id));
                        BlockPos found = null;
                        for (int range = 512; found == null && range <= 8192; range *= 2) {
                            found = world.getBiomeProvider().findBiomePosition(p.length > 5 ? Integer.parseInt(p[4]) : 0, p.length > 5 ? Integer.parseInt(p[5]) : 0, range, java.util.Collections.singletonList(pale), new Random(1));
                        }
                        this.out.println("  " + id + " at " + found);
                        if (found != null) {
                            spacing(world, found.getX(), found.getZ(), Integer.parseInt(p[2]), pale);
                            if (id.endsWith("pale_garden")) {
                                survey(world, found.getX(), found.getZ(), Integer.parseInt(p[2]));
                            }
                        } else {
                            check("survey finds " + id, false, "none within 8192");
                        }
                        continue;
                    }
                    survey(world, Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]));
                    continue;
                }
                if (p[0].equals("grove")) {
                    // grove <species> <soil> <spacing>: a 5x5 grove generated tree by tree, as a dense biome does;
                    // each tree's height and branches, and how many end in a bare trunk stub.
                    i++;
                    grove(world, p[1], p[2], Integer.parseInt(p[3]), new BlockPos(30000 + i * 60, 100, 30300));
                    continue;
                }
                if (p[0].equals("stay")) {
                    this.stay = true;
                    continue;
                }
                if (p[0].equals("resin")) {
                    // resin <runs>: a hurt creaking grows resin on its dynamic pale oak (whole logs and the thick trunk's sides), and on a
                    // vanilla heart's pale oak logs as before
                    for (int r = 0; r < Integer.parseInt(p[1]); r++) {
                        i++;
                        resin(world, new BlockPos(30000 + i * 40, 100, 30240), r);
                    }
                    vanillaResin(world, new BlockPos(30000 + (++i) * 40, 100, 30240));
                    continue;
                }
                if (p[0].equals("creaking")) {
                    // creaking: a creaking pale oak with its heart; at night with a player near, its creaking (ticked)
                    // creaking cut: the tree is felled at its heart, as a player cutting the heart does
                    i++;
                    this.cutAtHeart = p.length > 1 && p[1].equals("cut");
                    creakingSetup(world, new BlockPos(30000 + i * 40, 100, 30240));
                    continue;
                }
                if (p[0].equals("canopy")) {
                    // canopy <species> <soil> <runs>: generated trees and seed-grown ones (at 60, 150 pulses and grown):
                    // tips without leaves, bare thin wood, thin branches stuck on thick wood
                    for (int run = 0; run < Integer.parseInt(p[3]); run++) {
                        i++;
                        canopy(world, p[1], p[2], new BlockPos(30000 + i * 40, 100, 30600), run);
                    }
                    continue;
                }
                if (p[0].equals("groundroots")) {
                    // groundroots <runs>: mangroves on ground past vanilla's mud: their arms grow into it as muddy
                    // mangrove roots, as deep as the config's groundDepth, never into stone; off with the config
                    for (int run = 0; run < Integer.parseInt(p[1]); run++) {
                        i++;
                        groundRoots(world, new BlockPos(30000 + i * 40, 100, 31440), run);
                    }
                    continue;
                }
                if (p[0].equals("bopmudroots")) {
                    // bopmudroots <water> <runs>: generated and seed-grown mangroves on Biomes O' Plenty mud: the prop
                    // roots reaching the mud turn it into muddy mangrove roots; on stone (mud only under the trunk), none
                    for (int run = 0; run < Integer.parseInt(p[2]); run++) {
                        i++;
                        bopMudRoots(world, new BlockPos(30000 + i * 40, 100, 31600), Integer.parseInt(p[1]), run);
                    }
                    continue;
                }
                if (p[0].equals("grownon")) {
                    // grownon <species> <soil> <water> <runs>: a generated tree (worldgen's draws) fertilized and grown
                    // on: its wood never closes a loop, and its trunk's base stays
                    for (int run = 0; run < Integer.parseInt(p[4]); run++) {
                        i++;
                        grownOn(world, p[1], p[2], Integer.parseInt(p[3]), new BlockPos(30000 + i * 40, 100, 31800), run);
                    }
                    continue;
                }
                if (p[0].equals("trunklog")) {
                    // trunklog: nostrayroots logs the trunk column at each pulse it changes
                    this.trunkLog = true;
                    continue;
                }
                if (p[0].equals("nostrayroots")) {
                    // nostrayroots <water> <runs> [grown]: a generated mangrove, its in-memory arms dropped, grown on:
                    // no new root block outside the ones it generated with
                    for (int run = 0; run < Integer.parseInt(p[2]); run++) {
                        i++;
                        noStrayRoots(world, new BlockPos(30000 + i * 40, 100, 31700), Integer.parseInt(p[1]), run,
                                p.length > 3 && p[3].equals("grown"));
                    }
                    continue;
                }
                if (p[0].equals("azaleapodzol")) {
                    // azaleapodzol: an azalea whose trunk base rots away leaves podzol (config azalea.podzol); off, rooty soil
                    i++;
                    azaleaPodzol(world, new BlockPos(30000 + i * 40, 100, 31560));
                    continue;
                }
                if (p[0].equals("azaleadirt")) {
                    // azaleadirt: an azalea seed on grass grown into a tree: rooted dirt under its rooty soil, as a
                    // bone-mealed vanilla azalea has under its trunk (T5)
                    i++;
                    azaleaDirt(world, new BlockPos(30000 + i * 40, 100, 31320));
                    continue;
                }
                if (p[0].equals("shade")) {
                    // shade <species> <soil> <runs> <light requirement>...: grown from a seed in the open and under a
                    // roof (a shaded grove), each light requirement in turn: final leaves and canopy fill
                    for (int k = 4; k < p.length; k++) {
                        for (int run = 0; run < Integer.parseInt(p[3]); run++) {
                            i++;
                            shade(world, p[1], p[2], Integer.parseInt(p[k]), new BlockPos(30000 + i * 40, 100, 31200), run);
                        }
                    }
                    continue;
                }
                if (p[0].equals("crown")) {
                    // crown <species> <soil> <runs>: generated trees and seed-grown ones stage by stage, leaves aged
                    // as random ticks would: leaf count, upper wood without leaves near, canopy fill, a side view
                    for (int run = 0; run < Integer.parseInt(p[3]); run++) {
                        i++;
                        crown(world, p[1], p[2], new BlockPos(30000 + i * 40, 100, 30660), run);
                    }
                    continue;
                }
                if (p[0].equals("young")) {
                    // young <species> <soil>: a seed grown pulse by pulse; leaves and trunk thickness at each stage
                    i++;
                    this.potionOnce = p.length > 3 && p[3].equals("potion");
                    young(world, p[1], p[2], new BlockPos(30000 + i * 40, 100, 30540), p.length > 3 && !this.potionOnce ? Integer.parseInt(p[3]) : 0);
                    continue;
                }
                if (p[0].equals("fellroots")) {
                    // fellroots: a mangrove grown until its prop roots are growing (not whole), felled at the base
                    i++;
                    // fellroots surface: grown on until its prop roots have surface roots, still growing roots
                    fellRoots(world, new BlockPos(30000 + i * 40, 100, 30480), p.length > 1 && p[1].equals("surface"));
                    continue;
                }
                if (p[0].equals("breakroots")) {
                    // breakroots [whole]: a mangrove grown until it has surface roots (with "whole", until a root by
                    // the trunk is a whole block); the root by the trunk broken by a player: no growing prop root or
                    // surface root is left that no longer reaches the trunk
                    i++;
                    breakRoots(world, new BlockPos(30000 + i * 40, 100, 30720), p.length > 1 && p[1].equals("whole"));
                    continue;
                }
                if (p[0].equals("diagroots")) {
                    // diagroots <water> <runs>: mangroves on a floor stepping down a block (generated and seed grown):
                    // no surface root or growing prop root joined only across an edge
                    for (int run = 0; run < Integer.parseInt(p[2]); run++) {
                        i++;
                        diagRoots(world, new BlockPos(30000 + i * 40, 100, 30780), Integer.parseInt(p[1]), run, false);
                        i++;
                        diagRoots(world, new BlockPos(30000 + i * 40, 100, 30780), Integer.parseInt(p[1]), run, true);
                    }
                    continue;
                }
                if (p[0].equals("relogroots")) {
                    // relogroots <water> <pulses>: a mangrove grown that far, its roots' in-memory arms dropped as a
                    // relog drops them, grown on: the same arms, no root outside them
                    i++;
                    relogRoots(world, new BlockPos(30000 + i * 40, 100, 30840), Integer.parseInt(p[1]), Integer.parseInt(p[2]),
                            p.length > 3 && p[3].equals("plant"));
                    continue;
                }
                if (p[0].equals("paleplantroots")) {
                    // paleplantroots <runs>: the same generated pale oaks on bare pale moss and on pale moss under
                    // carpets, flowers and tall grass: the roots run as far through the plants as over bare ground
                    int bare = 0;
                    int planted = 0;
                    int floating = 0;
                    for (int run = 0; run < Integer.parseInt(p[1]); run++) {
                        i++;
                        bare += paleRoots(world, new BlockPos(30000 + i * 40, 100, 31020), run, false)[0];
                        i++;
                        int[] r = paleRoots(world, new BlockPos(30000 + i * 40, 100, 31020), run, true);
                        planted += r[0];
                        floating += r[1];
                    }
                    String d = "roots on bare ground " + bare + ", through plants " + planted + ", plant tops left floating " + floating;
                    check("pale oak roots grow through pale moss carpets and plants", bare > 0 && planted >= bare * 9 / 10, d);
                    check("pale oak roots leave no floating plant tops", floating == 0, d);
                    continue;
                }
                if (p[0].equals("plantroots")) {
                    // plantroots <water>: seagrass (or grass) over the floor and kelp (or a cobweb) here and there; a
                    // generated and a seed grown mangrove: roots take the seagrass' place keeping its water, never kelp's
                    i++;
                    plantRoots(world, new BlockPos(30000 + i * 40, 100, 30900), Integer.parseInt(p[1]), false);
                    i++;
                    plantRoots(world, new BlockPos(30000 + i * 40, 100, 30900), Integer.parseInt(p[1]), true);
                    continue;
                }
                if (p[0].equals("rootruns")) {
                    // rootruns <water> <runs>: generated and seed grown mangroves on flat mud: surface root runs (blocks
                    // per run, radii along each) and the step from each prop root to its first surface root
                    for (int run = 0; run < Integer.parseInt(p[2]); run++) {
                        i++;
                        rootRuns(world, new BlockPos(30000 + i * 40, 100, 30960), Integer.parseInt(p[1]), run, false, p.length > 3 ? p[3] : "wildupdatebackport:mud");
                        i++;
                        rootRuns(world, new BlockPos(30000 + i * 40, 100, 30960), Integer.parseInt(p[1]), run, true, p.length > 3 ? p[3] : "wildupdatebackport:mud");
                    }
                    continue;
                }
                if (p[0].equals("rootcurve")) {
                    // rootcurve <water> <runs>: a seed grown mangrove pulse by pulse: growing and whole prop roots
                    for (int run = 0; run < Integer.parseInt(p[2]); run++) {
                        i++;
                        rootCurve(world, new BlockPos(30000 + i * 40, 100, 31020), Integer.parseInt(p[1]), run);
                    }
                    continue;
                }
                if (p[0].equals("regrow")) {
                    // regrow <water> <origin|mid|last>: a growing arm cut there by a player: nothing left past the cut,
                    // then the arm grows back from the cut one block a pulse, each new block starting at radius 1
                    i++;
                    regrow(world, new BlockPos(30000 + i * 40, 100, 31080), Integer.parseInt(p[1]), p[2]);
                    continue;
                }
                if (p[0].equals("ledgeroots")) {
                    // ledgeroots <water> <runs>: mangroves on a bank whose ground ends at a cliff 2-6 blocks out
                    // (generated and seed grown): no surface root without solid ground under it; then the ground
                    // under some carved away later (as a lake in a neighbor's population does): they go
                    for (int run = 0; run < Integer.parseInt(p[2]); run++) {
                        i++;
                        ledgeRoots(world, new BlockPos(30000 + i * 40, 100, 31140), Integer.parseInt(p[1]), run, false);
                        i++;
                        ledgeRoots(world, new BlockPos(30000 + i * 40, 100, 31140), Integer.parseInt(p[1]), run, true);
                    }
                    continue;
                }
                if (p[0].equals("swamp")) {
                    // swamp <water> <spacing>: nine mangroves generated on a grid that far apart: no roots meeting
                    i++;
                    swamp(world, new BlockPos(30000 + i * 60, 100, 31200), Integer.parseInt(p[1]), Integer.parseInt(p[2]));
                    continue;
                }
                if (p[0].equals("stages")) {
                    // stages <species> <soil> <water> <trees>: generated through Dynamic Trees' generate with circle
                    // radii 2-8 in turn: grown / mid / young counts; each young or mid tree checked (wood, leaves on
                    // its tips, no leaf off its wood, roots), then grown on to its plan
                    this.stageCounts = new int[3];
                    for (int k = 0; k < Integer.parseInt(p[4]); k++) {
                        i++;
                        stage(world, p[1], p[2], Integer.parseInt(p[3]), new BlockPos(30000 + i * 40, 100, 31260), k);
                    }
                    String dist = p[1] + ": grown " + this.stageCounts[0] + ", mid " + this.stageCounts[1] + ", young " + this.stageCounts[2];
                    this.out.println("  stages " + dist);
                    int total = this.stageCounts[0] + this.stageCounts[1] + this.stageCounts[2];
                    if (total > 0) {
                        check(p[1] + " generated trees mix grown and younger (most grown)", this.stageCounts[0] * 2 > total && this.stageCounts[0] < total, dist);
                    }
                    continue;
                }
                if (p[0].equals("stagetime")) {
                    // stagetime <species> <soil> <water> <trees> <grown|mid|young|natural>: generation time per tree
                    String force = p[5];
                    com.exiledradio.dtbackport.GrowthStages.FORCE.set(force.equals("grown") ? Float.valueOf(1.0F)
                            : force.equals("mid") ? Float.valueOf(0.6F) : force.equals("young") ? Float.valueOf(0.3F) : null);
                    long total = 0;
                    int made = 0;
                    Species sp = TreeRegistry.findSpecies(new ResourceLocation("dtbackport", p[1]));
                    for (int k = 0; k < Integer.parseInt(p[4]); k++) {
                        i++;
                        BlockPos at = new BlockPos(30000 + i * 40, 100, 31320);
                        floor(world, at, p[2], Integer.parseInt(p[3]));
                        long t0 = System.nanoTime();
                        if (sp.generate(world, at.down(), world.getBiome(at), new Random(k * 31L), 2 + k % 7, com.ferreusveritas.dynamictrees.util.SafeChunkBounds.ANY)) {
                            made++;
                        }
                        total += System.nanoTime() - t0;
                    }
                    com.exiledradio.dtbackport.GrowthStages.FORCE.remove();
                    this.out.println(String.format("  stagetime %s %s: %d trees, %.2f ms a tree", p[1], force, made, total / 1.0E6 / Math.max(1, made)));
                    continue;
                }
                if (p[0].equals("audit")) {
                    // audit <species> <soil> <water>: the foundations for one species, generated (grown) and seed grown:
                    // leaves held by wood (and moss strands whole) at generation, after leaf ageing and when grown; no
                    // whole-block limbs; growth gradual and how fast; the plan the same after its cache is dropped; a
                    // limb cut takes all beyond it and regrows thin from the cut; azalea flowering share
                    i++;
                    audit(world, p[1], p[2], Integer.parseInt(p[3]), new BlockPos(30000 + i * 40, 100, 31380));
                    continue;
                }
                if (p[0].equals("tidytime")) {
                    // tidytime: 50 grown trees of mixed species and 10 growing ones; growth pulses and random ticks
                    // over their chunks, timed with the leaf and moss tidy on and off
                    tidyTime(world, new BlockPos(30000, 100, 31500));
                    continue;
                }
                if (p[0].equals("look")) {
                    // look <biome> <radius> <family> <static log id>: around the nearest such biome: static logs left
                    // against the family's dynamic wood, and each dynamic tree's stage and look (leaf clumps, wood far
                    // from leaves, whole-width wood off the trunk)
                    net.minecraft.world.biome.Biome b = ForgeRegistries.BIOMES.getValue(new ResourceLocation(p[1]));
                    BlockPos found = null;
                    for (int range = 512; found == null && b != null && range <= 8192; range *= 2) {
                        found = world.getBiomeProvider().findBiomePosition(0, 0, range, java.util.Collections.singletonList(b), new Random(1));
                    }
                    this.out.println("  " + p[1] + " at " + found);
                    if (found == null) {
                        check("look finds " + p[1], false, "none within 8192");
                    } else {
                        look(world, found.getX(), found.getZ(), Integer.parseInt(p[2]), p[3], p[4]);
                    }
                    continue;
                }
                if (p[0].equals("trunktaper")) {
                    // trunktaper <water> <runs>: generated (grown) and seed grown mangroves: the trunk's radius up its
                    // column never drops more than 2 a block (R3: no whole logs straight under a thin pole)
                    for (int run = 0; run < Integer.parseInt(p[2]); run++) {
                        i++;
                        trunkTaper(world, new BlockPos(30000 + i * 40, 100, 31620), Integer.parseInt(p[1]), run);
                    }
                    continue;
                }
                if (p[0].equals("radii")) {
                    // radii <species> <soil> <water>: radii up the trunk and off it, generated at each stage and seed grown
                    // to the same number of logs
                    i++;
                    radiiCompare(world, p[1], p[2], Integer.parseInt(p[3]), new BlockPos(30000 + i * 40, 100, 31560));
                    continue;
                }
                if (p[0].equals("propagule")) {
                    // propagule: a grown hanging propagule broken drops Dynamic Trees' mangrove seed
                    i++;
                    propagule(world, new BlockPos(30000 + i * 40, 100, 30420));
                    continue;
                }
                if (p[0].equals("summon")) {
                    // summon <entity id>: builds and spawns one (another mod's entity whose class setup can fail)
                    net.minecraft.entity.Entity e = net.minecraft.entity.EntityList.createEntityByIDFromName(new ResourceLocation(p[1]), world);
                    if (e != null) {
                        e.setPosition(0.5, 120, 0.5);
                        world.spawnEntity(e);
                    }
                    check("summons " + p[1], e != null, e);
                    continue;
                }
                if (p[0].equals("potion")) {
                    // potion <species> <soil>: a seed grown by the Burgeoning potion's pulses, leaves counted by type
                    i++;
                    potion(world, p[1], p[2], new BlockPos(30000 + i * 40, 100, 30180), p.length > 3 && p[3].equals("oak"));
                    continue;
                }
                if (p[0].equals("seeds")) {
                    // seeds <species> <sapling> <soil> <water depth>
                    i++;
                    seeds(world, p[1], p[2], p[3], Integer.parseInt(p[4]), new BlockPos(30000 + i * 40, 100, 30120));
                    continue;
                }
                int runs = p.length > 4 ? Integer.parseInt(p[4]) : 1;
                for (int run = 0; run < runs; run++) {
                    i++;
                    int x = 30000 + i * 40;
                    if (!p[1].equals("-")) {
                        sapling(world, p[0], p[1], p[2], Integer.parseInt(p[3]), new BlockPos(x, 100, 30000), run);
                    }
                    generated(world, p[0], p[2], Integer.parseInt(p[3]), new BlockPos(x, 100, 30060), run);
                }
            }
        } catch (Throwable t) {
            this.fail++;
            t.printStackTrace(this.out);
        } finally {
            if ((!this.potions.isEmpty() || this.heart != null) && this.potionTick < 0) {
                this.potionTick = 0;
                return;
            }
            this.out.println("DONE pass=" + this.pass + " fail=" + this.fail);
            this.out.close();
            this.dump.close();
            if (!this.stay) {
                server.initiateShutdown();
            }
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

    private static Block block(String name) {
        return ForgeRegistries.BLOCKS.getValue(new ResourceLocation(name));
    }

    /** A 21x21 floor of soil at y - 1 (with water above it, depth blocks deep) in a cleared box. */
    private static void floor(WorldServer world, BlockPos at, String soil, int water) {
        // Generate and populate the area first, so a neighbor's population never lands on the test floor.
        for (int cx = -3; cx <= 3; cx++) {
            for (int cz = -3; cz <= 3; cz++) {
                world.getChunk((at.getX() >> 4) + cx, (at.getZ() >> 4) + cz);
            }
        }
        IBlockState soilState = block(soil).getDefaultState();
        for (BlockPos p : BlockPos.getAllInBoxMutable(at.add(-12, -3, -12), at.add(12, 40, 12))) {
            int dy = p.getY() - at.getY();
            world.setBlockState(p, dy < -1 ? Blocks.STONE.getDefaultState() : dy == -1 ? soilState
                    : dy < water ? Blocks.WATER.getDefaultState() : Blocks.AIR.getDefaultState(), 2);
        }
    }

    private void sapling(WorldServer world, String name, String sapling, String soil, int water, BlockPos at, int run) {
        boolean option = com.ferreusveritas.dynamictrees.ModConfigs.replaceVanillaSapling;
        com.ferreusveritas.dynamictrees.ModConfigs.replaceVanillaSapling = true;
        try {
            saplingGrows(world, name, sapling, soil, water, at, run);
        } finally {
            com.ferreusveritas.dynamictrees.ModConfigs.replaceVanillaSapling = option;
        }
    }

    private void saplingGrows(WorldServer world, String name, String sapling, String soil, int water, BlockPos at, int run) {
        Species species = TreeRegistry.findSpecies(new ResourceLocation("dtbackport", name));
        floor(world, at, soil, water);
        this.water = water;
        Block block = block(sapling);
        boolean twoByTwo = name.equals("paleoak");
        for (BlockPos p : twoByTwo ? new BlockPos[] {at, at.east(), at.south(), at.south().east()} : new BlockPos[] {at}) {
            world.setBlockState(p, block.getDefaultState(), 2);
        }
        Random rand = new Random(run * 31 + name.hashCode());
        for (int i = 0; i < 6 && world.getBlockState(at).getBlock() == block; i++) {
            ((IGrowable) block).grow(world, rand, at, world.getBlockState(at));
        }
        BlockPos root = at.down();
        boolean planted = TreeHelper.isRooty(world.getBlockState(root)) && TreeHelper.isBranch(world.getBlockState(at));
        check(name + " sapling becomes a dynamic tree (run " + run + ")", planted, world.getBlockState(at));
        if (planted && water > 0) {
            check(name + " trunk keeps the water it grew in (run " + run + ")",
                    com.exiledradio.backportcore.waterlog.Waterlogging.hasWater(world, at), world.getBlockState(at));
        }
        if (!planted) {
            return;
        }
        Species exact = TreeHelper.getExactSpecies(world, at);
        int pulses = 0;
        while (pulses < 1500 && TreeHelper.isRooty(world.getBlockState(root))
                && world.getBlockState(root).getValue(BlockRooty.LIFE) > 0) {
            TreeHelper.growPulse(world, root);
            pulses++;
        }
        report(world, name + " grown", exact, root, "pulses " + pulses + ", species " + exact.getRegistryName());
    }

    /**
     * The seed: registered, traded for the sapling with a dirt bucket, planted as Dynamic Trees' sapling of the tree;
     * a placed backport sapling becomes that sapling at once (unless it stands in water), which grows into the tree.
     */
    private void seeds(WorldServer world, String name, String sapling, String soil, int water, BlockPos at) {
        Species species = TreeRegistry.findSpecies(new ResourceLocation("dtbackport", name));
        net.minecraft.item.ItemStack seed = species.getSeedStack(1);
        check(name + " has a seed", seed.getItem() instanceof com.ferreusveritas.dynamictrees.items.Seed, seed.getItem().getRegistryName());
        check(name + " seed is in Dynamic Trees' creative tab", com.ferreusveritas.dynamictrees.ModTabs.dynamicTreesTab == net.minecraftforge.fml.common.ObfuscationReflectionHelper.getPrivateValue(net.minecraft.item.Item.class, seed.getItem(), "field_77701_a"), "");
        java.util.List<net.minecraft.item.ItemStack> logs = species.getLogsDrops(world, at, new java.util.ArrayList<net.minecraft.item.ItemStack>(), 5.5F);
        check(name + " felled tree drops its logs", !logs.isEmpty() && logs.get(0).getItem() == net.minecraft.item.Item.getItemFromBlock(
                species.getFamily().getPrimitiveLog().getBlock()) && logs.get(0).getItem() != net.minecraft.init.Items.AIR, logs);
        check(name + " seed has a dirt bucket recipe", net.minecraft.item.crafting.CraftingManager.REGISTRY
                .containsKey(new ResourceLocation("dtbackport", name + "seed")), name + "seed");
        floor(world, at, soil, water);
        Block block = block(sapling);
        net.minecraftforge.common.util.FakePlayer player = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(world);
        boolean option = com.ferreusveritas.dynamictrees.ModConfigs.replaceVanillaSapling;
        // Dynamic Trees' default (replaceVanillaSapling off): the backport's sapling stays itself, as vanilla's do.
        com.ferreusveritas.dynamictrees.ModConfigs.replaceVanillaSapling = false;
        BlockPos dry = at.west(6);
        world.setBlockState(dry, block.getDefaultState(), 3);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.world.BlockEvent.PlaceEvent(
                net.minecraftforge.common.util.BlockSnapshot.getBlockSnapshot(world, dry), world.getBlockState(dry.down()), player,
                net.minecraft.util.EnumHand.MAIN_HAND));
        if (water == 0) {
            check(name + " placed sapling stays the backport's with replaceVanillaSapling off", world.getBlockState(dry).getBlock() == block,
                    world.getBlockState(dry));
        }
        com.ferreusveritas.dynamictrees.ModConfigs.replaceVanillaSapling = true;
        world.setBlockState(at, block.getDefaultState(), 3);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.world.BlockEvent.PlaceEvent(
                net.minecraftforge.common.util.BlockSnapshot.getBlockSnapshot(world, at), world.getBlockState(at.down()), player,
                net.minecraft.util.EnumHand.MAIN_HAND));
        com.ferreusveritas.dynamictrees.ModConfigs.replaceVanillaSapling = option;
        IBlockState placed = world.getBlockState(at);
        if (water > 0) {
            check(name + " sapling placed in water stays the backport's", placed.getBlock() == block, placed);
            BlockPos wet = at.east(6);
            boolean sown = ((com.ferreusveritas.dynamictrees.items.Seed) seed.getItem()).doPlanting(world, wet, player, seed);
            IBlockState w = world.getBlockState(wet);
            Block wetSapling = block("dtbackport:mangrovewetsapling");
            check(name + " seed in water plants a dynamic sapling holding the water", sown && w.getBlock() == wetSapling
                    && com.exiledradio.backportcore.waterlog.Waterlogging.hasWater(world, wet), w + " water "
                    + com.exiledradio.backportcore.waterlog.Waterlogging.hasWater(world, wet));
            // The seed's sapling grows the dynamic mangrove even with replaceVanillaSapling off, by random ticks.
            com.ferreusveritas.dynamictrees.ModConfigs.replaceVanillaSapling = false;
            Random rand = new Random(7);
            for (int i = 0; i < 12 && world.getBlockState(wet).getBlock() == wetSapling; i++) {
                wetSapling.updateTick(world, wet, world.getBlockState(wet), rand);
            }
            com.ferreusveritas.dynamictrees.ModConfigs.replaceVanillaSapling = option;
            check(name + " seeded propagule grows the dynamic tree with replaceVanillaSapling off",
                    TreeHelper.isBranch(world.getBlockState(wet)), world.getBlockState(wet));
            return;
        }
        boolean dynamic = placed.getBlock() instanceof com.ferreusveritas.dynamictrees.blocks.BlockDynamicSapling;
        Species planted = dynamic ? com.ferreusveritas.dynamictrees.ModBlocks.blockDynamicSapling.getSpecies(world, at, placed) : null;
        check(name + " placed sapling becomes a dynamic sapling", dynamic && planted.getFamily() == species.getFamily(),
                placed + " " + (planted == null ? null : planted.getRegistryName()));
        if (dynamic) {
            ((IGrowable) placed.getBlock()).grow(world, new Random(1), at, placed);
            check(name + " dynamic sapling grows into the tree", TreeHelper.isBranch(world.getBlockState(at))
                    && TreeHelper.isRooty(world.getBlockState(at.down())), world.getBlockState(at));
        }
        BlockPos at2 = at.east(6);
        boolean sown = ((com.ferreusveritas.dynamictrees.items.Seed) seed.getItem()).doPlanting(world, at2, player, seed);
        IBlockState s2 = world.getBlockState(at2);
        check(name + " seed plants a dynamic sapling", sown && s2.getBlock() instanceof com.ferreusveritas.dynamictrees.blocks.BlockDynamicSapling
                && com.ferreusveritas.dynamictrees.ModBlocks.blockDynamicSapling.getSpecies(world, at2, s2).getFamily() == species.getFamily(),
                s2 + " " + com.ferreusveritas.dynamictrees.ModBlocks.blockDynamicSapling.getSpecies(world, at2, s2).getRegistryName());
        net.minecraft.util.NonNullList<net.minecraft.item.ItemStack> drops = net.minecraft.util.NonNullList.create();
        s2.getBlock().getDrops(drops, world, at2, s2, 0);
        drops.removeIf(net.minecraft.item.ItemStack::isEmpty);
        check(name + " dynamic sapling drops the seed", drops.size() == 1 && drops.get(0).getItem() == seed.getItem(), drops);
    }

    /** Trees under the Burgeoning potion: {root, name, last census}. */
    private final java.util.List<Object[]> potions = new java.util.ArrayList<Object[]>();
    private int potionTick = -1;

    private void potion(WorldServer world, String name, String soil, BlockPos at, boolean oak) {
        Species species = TreeRegistry.findSpecies(new ResourceLocation("dtbackport", name));
        floor(world, at, soil, 0);
        net.minecraft.item.ItemStack seed = species.getSeedStack(1);
        ((com.ferreusveritas.dynamictrees.items.Seed) seed.getItem()).doPlanting(world, at, null, seed);
        IBlockState sap = world.getBlockState(at);
        ((IGrowable) sap.getBlock()).grow(world, new Random(3), at, sap);
        BlockPos root = at.down();
        new com.ferreusveritas.dynamictrees.systems.substances.SubstanceFertilize().setAmount(15).apply(world, root, at);
        this.potions.add(new Object[] {root, name + (oak ? " beside oak leaves" : ""), "", oak});
    }

    /** As the potion's lingering effect: a growth pulse every 24 ticks while the soil has life; three bottles. */
    /**
     * Every dynamic tree generated in the biome within r of (x0, z0): how many, by species, trees per 32x32, and the
     * distance from each to its nearest neighbor (Dynamic Trees' spacing).
     */
    private void spacing(WorldServer world, int x0, int z0, int r, net.minecraft.world.biome.Biome biome) {
        for (int cx = (x0 - r) >> 4; cx <= (x0 + r) >> 4; cx++) {
            for (int cz = (z0 - r) >> 4; cz <= (z0 + r) >> 4; cz++) {
                world.getChunk(cx, cz);
                world.getChunk(cx + 1, cz);
                world.getChunk(cx, cz + 1);
                world.getChunk(cx + 1, cz + 1);
            }
        }
        List<BlockPos> roots = new java.util.ArrayList<BlockPos>();
        java.util.Map<String, Integer> kinds = new java.util.TreeMap<String, Integer>();
        int columns = 0;
        for (int x = x0 - r; x <= x0 + r; x++) {
            for (int z = z0 - r; z <= z0 + r; z++) {
                if (world.getBiome(new BlockPos(x, 64, z)) != biome) {
                    // Outside the biome: only static logs of the biome's own trees spilled over its edge.
                    for (int y = 30; y < 160; y++) {
                        Block here = world.getBlockState(new BlockPos(x, y, z)).getBlock();
                        String hp = here.getRegistryName() == null ? "" : here.getRegistryName().getPath();
                        if (hp.equals("pale_oak_log") || hp.equals("poplar_log") || hp.equals("cherry_log") || hp.equals("mangrove_log")) {
                            kinds.merge("outside static " + here.getRegistryName(), 1, Integer::sum);
                        }
                    }
                    continue;
                }
                columns++;
                for (int y = 30; y < 160; y++) {
                    BlockPos q = new BlockPos(x, y, z);
                    Block here = world.getBlockState(q).getBlock();
                    String hp = here.getRegistryName() == null ? "" : here.getRegistryName().getPath();
                    if (hp.endsWith("_log") || hp.equals("brown_mushroom") || hp.contains("shrub") || hp.contains("leaf_litter")) {
                        kinds.merge("static " + here.getRegistryName(), 1, Integer::sum);
                    }
                    if (TreeHelper.isRooty(world.getBlockState(q)) && TreeHelper.isBranch(world.getBlockState(q.up()))) {
                        roots.add(q);
                        Block b = world.getBlockState(q.up()).getBlock();
                        kinds.merge(b.getRegistryName() == null ? "?" : b.getRegistryName().toString(), 1, Integer::sum);
                    }
                }
            }
        }
        List<Double> nearest = new java.util.ArrayList<Double>();
        for (BlockPos a : roots) {
            double best = Double.MAX_VALUE;
            for (BlockPos b : roots) {
                if (a != b) {
                    best = Math.min(best, Math.sqrt(Math.pow(a.getX() - b.getX(), 2) + Math.pow(a.getZ() - b.getZ(), 2)));
                }
            }
            if (best < Double.MAX_VALUE) {
                nearest.add(best);
            }
        }
        java.util.Collections.sort(nearest);
        double mean = 0;
        for (double d : nearest) {
            mean += d;
        }
        mean = nearest.isEmpty() ? 0 : mean / nearest.size();
        String dist = nearest.isEmpty() ? "-" : String.format("min %.1f, 10%% %.1f, median %.1f, mean %.1f, 90%% %.1f", nearest.get(0),
                nearest.get(nearest.size() / 10), nearest.get(nearest.size() / 2), mean, nearest.get(nearest.size() * 9 / 10));
        double per = columns == 0 ? 0 : roots.size() * 1024.0 / columns;
        this.out.println(String.format("  spacing %s: %d trees in %d columns (%.1f per 32x32), nearest neighbor %s; %s",
                biome.getRegistryName(), roots.size(), columns, per, dist, kinds));
        check("spacing " + biome.getRegistryName() + ": dynamic trees generated", roots.size() > 0, roots.size());
        if (String.valueOf(biome.getRegistryName()).endsWith("dappled_forest")) {
            // 26.3's _leaf_litter poplars: shelf mushrooms on 40% of trunks, leaf litter around their feet.
            int poplars = 0, mushroomed = 0, littered = 0, younger = 0, youngShelved = 0, sprouts = 0, thinBehind = 0, mushroomThin = 0;
            for (BlockPos root : roots) {
                Block trunk = world.getBlockState(root.up()).getBlock();
                if (trunk.getRegistryName() == null || !trunk.getRegistryName().getPath().contains("poplar")) {
                    continue;
                }
                poplars++;
                boolean shelf = false, litter = false;
                IBlockState rs = world.getBlockState(root);
                boolean young = rs.getBlock() instanceof BlockRooty && ((BlockRooty) rs.getBlock()).getSoilLife(rs, world, root) > 0;
                younger += young ? 1 : 0;
                for (BlockPos q : BlockPos.getAllInBox(root.add(-1, 1, -1), root.add(1, 6, 1))) {
                    IBlockState qs = world.getBlockState(q);
                    Block b = qs.getBlock();
                    String path = b.getRegistryName() == null ? "" : b.getRegistryName().getPath();
                    boolean mush = path.equals("shelf_mushroom");
                    boolean spr = path.equals("shelf_mushroom_sprout");
                    shelf |= mush || spr;
                    if (mush || spr) {
                        // What it stands against: the block its facing points away from.
                        net.minecraft.util.EnumFacing facing = net.minecraft.util.EnumFacing.NORTH;
                        for (net.minecraft.block.properties.IProperty<?> pp : qs.getPropertyKeys()) {
                            if (pp.getName().equals("facing")) {
                                facing = (net.minecraft.util.EnumFacing) qs.getValue(pp);
                            }
                        }
                        BlockPos behind = q.offset(facing.getOpposite());
                        int behindR = TreeHelper.isBranch(world.getBlockState(behind)) ? TreeHelper.getRadius(world, behind) : 8;
                        if (spr) {
                            sprouts++;
                            thinBehind += behindR < 4 ? 1 : 0;
                        } else {
                            mushroomThin += behindR < 8 ? 1 : 0;
                        }
                    }
                }
                youngShelved += young && shelf ? 1 : 0;
                for (BlockPos q : BlockPos.getAllInBox(root.add(-4, -2, -4), root.add(4, 3, 4))) {
                    Block b = world.getBlockState(q).getBlock();
                    litter |= b.getRegistryName() != null && b.getRegistryName().getPath().equals("leaf_litter");
                }
                mushroomed += shelf ? 1 : 0;
                littered += litter ? 1 : 0;
            }
            this.out.println(String.format("  dappled forest poplars: %d, with shelf mushrooms or sprouts %d (%.0f%%), with leaf litter %d; "
                    + "young or mid %d, of them with mushrooms or sprouts %d; sprouts %d (beside a branch under radius 4: %d), mushrooms beside a branch under 8: %d",
                    poplars, mushroomed, poplars == 0 ? 0.0 : mushroomed * 100.0 / poplars, littered, younger, youngShelved, sprouts, thinBehind, mushroomThin));
            check("dappled forest: no sprout beside a branch thinner than radius 4, no mushroom beside one under 8", thinBehind == 0 && mushroomThin == 0,
                    thinBehind + " sprouts, " + mushroomThin + " mushrooms");
            check("dappled forest poplars get shelf mushrooms (about 40%)",
                    poplars > 0 && mushroomed * 100 >= poplars * 30 && mushroomed * 100 <= poplars * 50, mushroomed + "/" + poplars);
            check("dappled forest poplars get leaf litter", poplars > 0 && littered * 2 >= poplars, littered + "/" + poplars);
        }
    }

    private void survey(WorldServer world, int x0, int z0, int r) {
        for (int cx = (x0 - r) >> 4; cx <= (x0 + r) >> 4; cx++) {
            for (int cz = (z0 - r) >> 4; cz <= (z0 + r) >> 4; cz++) {
                world.getChunk(cx, cz);
                world.getChunk(cx + 1, cz);
                world.getChunk(cx, cz + 1);
                world.getChunk(cx + 1, cz + 1);
            }
        }
        List<BlockPos> roots = new java.util.ArrayList<BlockPos>();
        for (int x = x0 - r; x <= x0 + r; x++) {
            for (int z = z0 - r; z <= z0 + r; z++) {
                for (int y = 40; y < 140; y++) {
                    BlockPos p = new BlockPos(x, y, z);
                    IBlockState s = world.getBlockState(p);
                    if (TreeHelper.isRooty(s)) {
                        IBlockState up = world.getBlockState(p.up());
                        String path = up.getBlock().getRegistryName() == null ? "" : up.getBlock().getRegistryName().getPath();
                        if (path.startsWith("paleoakbranch") || path.startsWith("creakingheart")) {
                            roots.add(p);
                        }
                    }
                }
            }
        }
        java.util.Map<String, Integer> kinds = new java.util.TreeMap<String, Integer>();
        for (int x = x0 - r; x <= x0 + r; x += 2) {
            for (int z = z0 - r; z <= z0 + r; z += 2) {
                for (int y = 50; y < 120; y++) {
                    Block b = world.getBlockState(new BlockPos(x, y, z)).getBlock();
                    String n = b.getRegistryName() == null ? "" : b.getRegistryName().toString();
                    if (n.contains("pale") || n.contains("rooty") || n.contains("dark") || n.contains("log")) {
                        kinds.merge(n, 1, Integer::sum);
                    }
                }
            }
        }
        this.out.println("  survey blocks " + kinds + " biome " + world.getBiome(new BlockPos(x0, 64, z0)).getRegistryName());
        int stubs = 0;
        int close = 0;
        int hearts = 0;
        java.util.Map<Integer, Integer> tops = new java.util.TreeMap<Integer, Integer>();
        for (BlockPos root : roots) {
            BlockPos up = root.up();
            while (TreeHelper.isBranch(world.getBlockState(up.up()))) {
                up = up.up();
            }
            int top = up.getY() - root.getY();
            tops.merge(top, 1, Integer::sum);
            int around = 0;
            for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.HORIZONTALS) {
                around += TreeHelper.isBranch(world.getBlockState(up.offset(f))) ? 1 : 0;
            }
            IBlockState ts = world.getBlockState(up);
            if (around == 0 && TreeHelper.getTreePart(ts).getRadius(ts) >= 6) {
                stubs++;
            }
            for (BlockPos o : roots) {
                if (o != root && Math.abs(o.getX() - root.getX()) + Math.abs(o.getZ() - root.getZ()) < 4) {
                    close++;
                }
            }
            for (BlockPos p : BlockPos.getAllInBox(root, root.up(12))) {
                if (world.getBlockState(p).getBlock().getRegistryName().getPath().startsWith("creakingheart")) {
                    hearts++;
                }
            }
        }
        this.out.println("  survey " + x0 + "," + z0 + " r" + r + ": " + roots.size() + " pale oaks, trunk heights " + tops + ", hearts " + hearts
                + ", trunks closer than 4 (pairs) " + close / 2);
        check("survey " + x0 + "," + z0 + ": pale oaks generated", roots.size() > 0, roots.size());
        check("survey " + x0 + "," + z0 + ": no trunk ends as a thick stub", stubs == 0, stubs + " of " + roots.size());
    }

    private void canopy(WorldServer world, String name, String soil, BlockPos at, int run) {
        String id = "dtbackport:" + name;
        floor(world, at, soil, 0);
        if (DynamicTrees.grow(world, at, new Random(run * 17 + name.hashCode()), id)) {
            this.out.println("  canopy " + name + " generated run " + run + ": " + census(world, at.down()) + cover(world, at.down(), id));
        }
        BlockPos seedAt = at.add(0, 0, 40);
        floor(world, seedAt, soil, 0);
        Species species = TreeRegistry.findSpecies(new ResourceLocation(id));
        net.minecraft.item.ItemStack seed = species.getSeedStack(1);
        ((com.ferreusveritas.dynamictrees.items.Seed) seed.getItem()).doPlanting(world, seedAt, null, seed);
        IBlockState sap = world.getBlockState(seedAt);
        ((IGrowable) sap.getBlock()).grow(world, new Random(3 + run), seedAt, sap);
        BlockPos root = seedAt.down();
        for (int pulse = 1; pulse <= 600; pulse++) {
            if (pulse % 40 == 1) {
                new com.ferreusveritas.dynamictrees.systems.substances.SubstanceFertilize().setAmount(15).apply(world, root, seedAt);
            }
            TreeHelper.growPulse(world, root);
            if (pulse == 60 || pulse == 150 || pulse == 600) {
                this.out.println("  canopy " + name + " seed run " + run + " pulse " + pulse + ": " + census(world, root) + cover(world, root, String.valueOf(TreeHelper.getExactSpecies(world, root.up()).getRegistryName())));
            }
        }
    }

    /** How much of the vanilla foliage placer's canopy the tree's leaves fill, and how many leaves lie outside it. */
    private String cover(WorldServer world, BlockPos root, String id) {
        Set<BlockPos> planned = Trees.plannedLeaves(world, root, TreeRegistry.findSpecies(new ResourceLocation(id)));
        if (planned == null || planned.isEmpty()) {
            return "";
        }
        int have = 0;
        for (BlockPos p : planned) {
            if (TreeHelper.isLeaves(world.getBlockState(p))) {
                have++;
            }
        }
        int outside = 0;
        for (BlockPos o : BlockPos.getAllInBox(root.add(-10, 1, -10), root.add(10, 30, 10))) {
            if (!planned.contains(o) && TreeHelper.isLeaves(world.getBlockState(o))) {
                outside++;
            }
        }
        Set<BlockPos> logs = Trees.plannedLogs(world, root, TreeRegistry.findSpecies(new ResourceLocation(id)));
        StringBuilder miss = new StringBuilder();
        int missing = 0;
        for (BlockPos p : logs) {
            if (!TreeHelper.isBranch(world.getBlockState(p))) {
                missing++;
                if (missing <= 6) {
                    miss.append(' ').append(p.getX() - root.getX()).append(',').append(p.getY() - root.getY()).append(',').append(p.getZ() - root.getZ());
                }
            }
        }
        return "; planned logs " + logs.size() + " missing " + missing + miss + "; vanilla canopy " + planned.size() + ", filled " + (100 * have / planned.size()) + "%, leaves outside it " + outside;
    }

    /**
     * A tree's crown as it grows: generated, then from seed with its leaves aged (as random ticks would) after every
     * stage. Leaves, the upper wood (top four layers) with no leaf within two blocks, and how much of the leaves' box
     * they fill (vanilla's random spread is loose: about half).
     */
    private void crown(WorldServer world, String name, String soil, BlockPos at, int run) {
        String id = "dtbackport:" + name;
        floor(world, at, soil, 0);
        if (DynamicTrees.grow(world, at, new Random(run * 17 + name.hashCode()), id)) {
            age(world, at.down(), 3);
            int[] c = crownStats(world, at.down());
            this.out.println("  crown " + name + " generated run " + run + ": " + crownLine(c));
            check("crown " + name + " generated run " + run + " upper wood has leaves near", c[3] == 0, c[3] + " of " + c[2]);
            check("crown " + name + " generated run " + run + " canopy is loose (fill under 85%)", c[4] < 85, c[4] + "%");
            if (run == 0) {
                sideView(world, at.down());
            }
        }
        BlockPos seedAt = at.add(0, 0, 20);
        floor(world, seedAt, soil, 0);
        Species species = TreeRegistry.findSpecies(new ResourceLocation(id));
        net.minecraft.item.ItemStack seed = species.getSeedStack(1);
        ((com.ferreusveritas.dynamictrees.items.Seed) seed.getItem()).doPlanting(world, seedAt, null, seed);
        IBlockState sap = world.getBlockState(seedAt);
        ((IGrowable) sap.getBlock()).grow(world, new Random(3 + run), seedAt, sap);
        BlockPos root = seedAt.down();
        StringBuilder sb = new StringBuilder();
        int peak = 0;
        int last = 0;
        int bareStages = 0;
        int[] c = null;
        for (int pulse = 1; pulse <= 600; pulse++) {
            if (pulse % 40 == 1) {
                new com.ferreusveritas.dynamictrees.systems.substances.SubstanceFertilize().setAmount(15).apply(world, root, seedAt);
            }
            TreeHelper.growPulse(world, root);
            if (pulse % 2 == 0) {
                age(world, root, 2);
            }
            if (pulse <= 60 ? pulse % 4 == 0 : pulse % 100 == 0) {
                c = crownStats(world, root);
                peak = Math.max(peak, c[1]);
                last = c[1];
                if (c[0] > 0 && c[3] > 0) {
                    bareStages++;
                }
                sb.append("\n    pulse ").append(pulse).append(": ").append(crownLine(c));
            }
        }
        this.out.println("  crown " + name + " seed run " + run + sb);
        check("crown " + name + " seed run " + run + " keeps its leaves (final >= 80% of peak)", last * 5 >= peak * 4, last + " of peak " + peak);
        check("crown " + name + " seed run " + run + " upper wood always has leaves near", bareStages == 0, bareStages + " stages with bare upper wood");
        if (c != null) {
            check("crown " + name + " seed run " + run + " canopy is loose (fill under 85%)", c[4] < 85, c[4] + "%");
        }
        if (run == 0) {
            sideView(world, root);
        }
    }

    /** Muddy mangrove roots per layer below the floor's top (y -1, -2, -3) around a tree. */
    private static int[] muddyLayers(WorldServer world, BlockPos at) {
        Block muddy = block("wildupdatebackport:muddy_mangrove_roots");
        int[] n = new int[3];
        for (BlockPos q : BlockPos.getAllInBox(at.add(-10, -3, -10), at.add(10, -1, 10))) {
            if (world.getBlockState(q).getBlock() == muddy) {
                n[at.getY() - 1 - q.getY()]++;
            }
        }
        return n;
    }

    private void groundRoots(WorldServer world, BlockPos at, int run) {
        String[] list = com.exiledradio.dtbackport.DTBConfig.mangrove.growThrough;
        int depth = com.exiledradio.dtbackport.DTBConfig.mangrove.groundDepth;
        com.exiledradio.dtbackport.GrowthStages.FORCE.set(1.0F);
        try {
            // Grass over two of dirt: the arms grow into the grass and the dirt under it, two deep (groundDepth 2).
            BlockPos a = at;
            floor(world, a, "minecraft:grass", 0);
            for (BlockPos q : BlockPos.getAllInBox(a.add(-12, -3, -12), a.add(12, -2, 12))) {
                world.setBlockState(q, Blocks.DIRT.getDefaultState(), 2);
            }
            DynamicTrees.grow(world, a, new Random(run * 7 + 1), "dtbackport:mangrove");
            int[] ga = muddyLayers(world, a);
            check("mangrove on dirt: arms grow into it as muddy roots, " + depth + " deep (run " + run + ")",
                    ga[0] > 0 && (depth < 2 || ga[1] > 0) && ga[2] == 0, "muddy roots at y-1/-2/-3: " + ga[0] + "/" + ga[1] + "/" + ga[2]);
            // Grass over stone: into the grass, never the stone.
            BlockPos b = at.add(0, 0, 20);
            floor(world, b, "minecraft:grass", 0);
            DynamicTrees.grow(world, b, new Random(run * 7 + 1), "dtbackport:mangrove");
            int[] gb = muddyLayers(world, b);
            int stone = 0;
            for (BlockPos q : BlockPos.getAllInBox(b.add(-12, -3, -12), b.add(12, -2, 12))) {
                stone += world.getBlockState(q).getBlock() == Blocks.STONE ? 1 : 0;
            }
            check("mangrove on grass over stone: roots in the grass, none in the stone (run " + run + ")",
                    gb[0] > 0 && gb[1] == 0 && gb[2] == 0 && stone == 25 * 25 * 2, "muddy " + gb[0] + "/" + gb[1] + "/" + gb[2] + ", stone " + stone);
            // The config off (no ground listed): vanilla's rule, the grass stays grass.
            com.exiledradio.dtbackport.DTBConfig.mangrove.growThrough = new String[0];
            com.exiledradio.dtbackport.DTBConfig.reload();
            BlockPos c = at.add(0, 0, 40);
            floor(world, c, "minecraft:grass", 0);
            DynamicTrees.grow(world, c, new Random(run * 7 + 1), "dtbackport:mangrove");
            int[] gc = muddyLayers(world, c);
            check("growThrough empty: no roots in the ground (run " + run + ")", gc[0] + gc[1] + gc[2] == 0, gc[0] + "/" + gc[1] + "/" + gc[2]);
        } finally {
            com.exiledradio.dtbackport.DTBConfig.mangrove.growThrough = list;
            com.exiledradio.dtbackport.DTBConfig.reload();
            com.exiledradio.dtbackport.GrowthStages.FORCE.remove();
        }
        // Grown from a seed on grass over dirt, pulse by pulse: the arms reach into the ground the same way.
        BlockPos d = at.add(0, 0, 60);
        floor(world, d, "minecraft:grass", 0);
        for (BlockPos q : BlockPos.getAllInBox(d.add(-12, -3, -12), d.add(12, -2, 12))) {
            world.setBlockState(q, Blocks.DIRT.getDefaultState(), 2);
        }
        Species species = TreeRegistry.findSpecies(new ResourceLocation("dtbackport:mangrove"));
        net.minecraft.item.ItemStack seed = species.getSeedStack(1);
        ((com.ferreusveritas.dynamictrees.items.Seed) seed.getItem()).doPlanting(world, d, null, seed);
        IBlockState sap = world.getBlockState(d);
        if (sap.getBlock() instanceof IGrowable) {
            ((IGrowable) sap.getBlock()).grow(world, new Random(3 + run), d, sap);
        }
        BlockPos root = d.down();
        for (int pulse = 1; pulse <= 400; pulse++) {
            if (pulse % 40 == 1) {
                new com.ferreusveritas.dynamictrees.systems.substances.SubstanceFertilize().setAmount(15).apply(world, root, d);
            }
            TreeHelper.growPulse(world, root);
        }
        int[] gd = muddyLayers(world, d);
        check("seed-grown mangrove on dirt: arms grow into it (run " + run + ")", gd[0] > 0 && gd[2] == 0,
                "muddy " + gd[0] + "/" + gd[1] + "/" + gd[2] + ", trunk " + world.getBlockState(d));
    }

    /** Muddy mangrove roots in the floor layer (y - 1) and the two under it, outside the 3x3 under the trunk. */
    private static int[] muddyAround(WorldServer world, BlockPos at) {
        Block muddy = block("wildupdatebackport:muddy_mangrove_roots");
        int[] n = new int[3];
        for (BlockPos q : BlockPos.getAllInBox(at.add(-12, -3, -12), at.add(12, -1, 12))) {
            if (Math.abs(q.getX() - at.getX()) <= 1 && Math.abs(q.getZ() - at.getZ()) <= 1) {
                continue;
            }
            if (world.getBlockState(q).getBlock() == muddy) {
                n[at.getY() - 1 - q.getY()]++;
            }
        }
        return n;
    }

    /** Grown from a seed pulse by pulse, fertilized as the other seed checks do. */
    private static void seedGrow(WorldServer world, BlockPos at, int run, int pulses) {
        Species species = TreeRegistry.findSpecies(new ResourceLocation("dtbackport:mangrove"));
        net.minecraft.item.ItemStack seed = species.getSeedStack(1);
        ((com.ferreusveritas.dynamictrees.items.Seed) seed.getItem()).doPlanting(world, at, null, seed);
        IBlockState sap = world.getBlockState(at);
        if (sap.getBlock() instanceof IGrowable) {
            ((IGrowable) sap.getBlock()).grow(world, new Random(3 + run), at, sap);
        }
        BlockPos root = at.down();
        for (int pulse = 1; pulse <= pulses; pulse++) {
            if (pulse % 40 == 1) {
                new com.ferreusveritas.dynamictrees.systems.substances.SubstanceFertilize().setAmount(15).apply(world, root, at);
            }
            TreeHelper.growPulse(world, root);
        }
    }

    private void bopMudRoots(WorldServer world, BlockPos at, int water, int run) {
        Block mud = block("biomesoplenty:mud");
        if (mud == null || mud == Blocks.AIR) {
            check("bopmudroots: biomesoplenty:mud is registered", false, mud);
            return;
        }
        // Generated on a floor of BoP mud.
        BlockPos a = at;
        floor(world, a, "biomesoplenty:mud", water);
        boolean ga = DynamicTrees.grow(world, a, new Random(run * 7 + 1), "dtbackport:mangrove");
        int[] ma = muddyAround(world, a);
        if (!TreeHelper.isBranch(world.getBlockState(a))) {
            // DynamicTrees.grow answers true for a spot it leaves bare (no room, or crowded by a tree near the floor).
            this.out.println("  SKIP generated mangrove on BoP mud (run " + run + "): no tree generated here");
        } else check("generated mangrove on BoP mud, water " + water + ": muddy roots in the mud (run " + run + ")", ga && ma[0] > 0 && ma[1] + ma[2] == 0,
                "grew " + ga + ", muddy at y-1/-2/-3: " + ma[0] + "/" + ma[1] + "/" + ma[2]);
        // Seed-grown on BoP mud.
        BlockPos b = at.add(0, 0, 20);
        floor(world, b, "biomesoplenty:mud", water);
        seedGrow(world, b, run, 400);
        int[] mb = muddyAround(world, b);
        check("seed-grown mangrove on BoP mud, water " + water + ": muddy roots in the mud (run " + run + ")", mb[0] > 0 && mb[1] + mb[2] == 0,
                "muddy " + mb[0] + "/" + mb[1] + "/" + mb[2] + ", trunk " + world.getBlockState(b));
        // Control: stone floor, BoP mud only under the trunk (so it plants): no muddy roots outside it.
        BlockPos c = at.add(0, 0, -20);
        floor(world, c, "minecraft:stone", water);
        for (BlockPos q : BlockPos.getAllInBox(c.add(-1, -1, -1), c.add(1, -1, 1))) {
            world.setBlockState(q, mud.getDefaultState(), 2);
        }
        boolean gc = DynamicTrees.grow(world, c, new Random(run * 7 + 1), "dtbackport:mangrove") && TreeHelper.isBranch(world.getBlockState(c));
        int[] mc = muddyAround(world, c);
        int props = 0;
        for (BlockPos q : BlockPos.getAllInBox(c.add(-12, 0, -12), c.add(12, 14, 12))) {
            props += isPropRoot(world.getBlockState(q).getBlock()) ? 1 : 0;
        }
        if (!gc) {
            this.out.println("  SKIP generated mangrove on stone (control, run " + run + "): no tree generated here");
        } else check("generated mangrove on stone (control): prop roots, no muddy roots (run " + run + ")", props > 0 && mc[0] + mc[1] + mc[2] == 0,
                "grew " + gc + ", prop roots " + props + ", muddy " + mc[0] + "/" + mc[1] + "/" + mc[2]);
        BlockPos d = at.add(0, 0, -40);
        floor(world, d, "minecraft:stone", water);
        for (BlockPos q : BlockPos.getAllInBox(d.add(-1, -1, -1), d.add(1, -1, 1))) {
            world.setBlockState(q, mud.getDefaultState(), 2);
        }
        seedGrow(world, d, run, 400);
        int[] md = muddyAround(world, d);
        check("seed-grown mangrove on stone (control): no muddy roots (run " + run + ")", md[0] + md[1] + md[2] == 0,
                "muddy " + md[0] + "/" + md[1] + "/" + md[2] + ", trunk " + world.getBlockState(d));
    }

    private BlockPos watched;
    private boolean listening;

    /** trunklog: who takes the watched trunk base's log away (the stack where it happens). */
    private final class TrunkWatch implements net.minecraft.world.IWorldEventListener {
        @Override
        public void notifyBlockUpdate(net.minecraft.world.World w, BlockPos pos, IBlockState oldState, IBlockState newState, int flags) {
            if (pos.equals(SpeciesCheck.this.watched) && TreeHelper.isBranch(oldState) && !TreeHelper.isBranch(newState)) {
                SpeciesCheck.this.out.println("  trunkwatch " + pos + ": " + oldState + " -> " + newState + " flags " + flags);
                StackTraceElement[] st = new Throwable().getStackTrace();
                for (int k = 1; k < Math.min(st.length, 40); k++) {
                    SpeciesCheck.this.out.println("    at " + st[k]);
                }
            }
        }

        @Override public void notifyLightSet(BlockPos pos) { }
        @Override public void markBlockRangeForRenderUpdate(int a, int b, int c, int d, int e, int f) { }
        @Override public void playSoundToAllNearExcept(net.minecraft.entity.player.EntityPlayer p, net.minecraft.util.SoundEvent s, net.minecraft.util.SoundCategory c, double x, double y, double z, float v, float pi) { }
        @Override public void playRecord(net.minecraft.util.SoundEvent s, BlockPos pos) { }
        @Override public void spawnParticle(int id, boolean ignore, double x, double y, double z, double a, double b, double c, int... p) { }
        @Override public void spawnParticle(int id, boolean ignore, boolean min, double x, double y, double z, double a, double b, double c, int... p) { }
        @Override public void onEntityAdded(net.minecraft.entity.Entity e) { }
        @Override public void onEntityRemoved(net.minecraft.entity.Entity e) { }
        @Override public void broadcastSound(int id, BlockPos pos, int data) { }
        @Override public void playEvent(net.minecraft.entity.player.EntityPlayer p, int type, BlockPos pos, int data) { }
        @Override public void sendBlockBreakProgress(int id, BlockPos pos, int progress) { }
    }

    /** Swaps the chunk section holding {@code at} for one that reports who takes the watched log away, whatever the flags. */
    private void watchSection(WorldServer world, BlockPos at) {
        net.minecraft.world.chunk.Chunk chunk = world.getChunk(at);
        net.minecraft.world.chunk.storage.ExtendedBlockStorage[] arr = chunk.getBlockStorageArray();
        net.minecraft.world.chunk.storage.ExtendedBlockStorage old = arr[at.getY() >> 4];
        if (old == null || old instanceof WatchedSection) {
            return;
        }
        WatchedSection w = new WatchedSection(old.getYLocation(), true);
        try {
            for (java.lang.reflect.Field f : net.minecraft.world.chunk.storage.ExtendedBlockStorage.class.getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
                    continue;
                }
                f.setAccessible(true);
                java.lang.reflect.Field mod = null;
                if (java.lang.reflect.Modifier.isFinal(f.getModifiers())) {
                    mod = java.lang.reflect.Field.class.getDeclaredField("modifiers");
                    mod.setAccessible(true);
                    mod.setInt(f, f.getModifiers() & ~java.lang.reflect.Modifier.FINAL);
                }
                f.set(w, f.get(old));
            }
        } catch (ReflectiveOperationException e) {
            this.out.println("  trunkwatch: section swap failed " + e);
            return;
        }
        arr[at.getY() >> 4] = w;
    }

    private final class WatchedSection extends net.minecraft.world.chunk.storage.ExtendedBlockStorage {
        WatchedSection(int y, boolean sky) {
            super(y, sky);
        }

        @Override
        public void set(int x, int y, int z, IBlockState state) {
            BlockPos w = SpeciesCheck.this.watched;
            if (w != null && (w.getX() & 15) == x && (w.getY() & 15) == y && (w.getZ() & 15) == z && w.getY() >> 4 == getYLocation() >> 4) {
                IBlockState before = get(x, y, z);
                if (TreeHelper.isBranch(before) && !TreeHelper.isBranch(state)) {
                    SpeciesCheck.this.out.println("  trunkwatch section " + w + ": " + before + " -> " + state);
                    StackTraceElement[] st = new Throwable().getStackTrace();
                    for (int k = 1; k < Math.min(st.length, 45); k++) {
                        SpeciesCheck.this.out.println("    at " + st[k]);
                    }
                }
            }
            super.set(x, y, z, state);
        }
    }

    /**
     * The tree's wood as Dynamic Trees walks it (every branch block touching another by a face is joined): its blocks,
     * the joins that close a loop (a walk with no way back would never meet them), and the longest path from the base.
     */
    static String loops(WorldServer world, BlockPos at) {
        java.util.Map<BlockPos, Integer> depth = new java.util.HashMap<BlockPos, Integer>();
        java.util.Map<BlockPos, BlockPos> parent = new java.util.HashMap<BlockPos, BlockPos>();
        java.util.ArrayDeque<BlockPos> q = new java.util.ArrayDeque<BlockPos>();
        BlockPos base = at.toImmutable();
        if (!TreeHelper.isBranch(world.getBlockState(base))) {
            return "no base";
        }
        depth.put(base, 0);
        q.add(base);
        int extra = 0;
        int max = 0;
        StringBuilder where = new StringBuilder();
        java.util.Set<String> seen = new java.util.HashSet<String>();
        while (!q.isEmpty()) {
            BlockPos c = q.poll();
            for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.VALUES) {
                BlockPos n = c.offset(f);
                if (!TreeHelper.isBranch(world.getBlockState(n))) {
                    continue;
                }
                if (!depth.containsKey(n)) {
                    depth.put(n, depth.get(c) + 1);
                    max = Math.max(max, depth.get(c) + 1);
                    parent.put(n, c);
                    q.add(n);
                } else if (!n.equals(parent.get(c)) && !c.equals(parent.get(n))) {
                    String key = c.compareTo(n) < 0 ? c + "|" + n : n + "|" + c;
                    if (seen.add(key)) {
                        extra++;
                        if (extra <= 6) {
                            where.append(' ').append(c.subtract(at)).append('/').append(TreeHelper.getRadius(world, c)).append('~')
                                    .append(n.subtract(at)).append('/').append(TreeHelper.getRadius(world, n));
                        }
                    }
                }
            }
        }
        return depth.size() + " blocks, " + extra + " loop joins" + where + ", farthest " + max + " from the base";
    }

    /** The trunk column from the soil up: each block (path, radius for a branch), compact. */
    private static String column(WorldServer world, BlockPos at) {
        StringBuilder b = new StringBuilder();
        for (int dy = -1; dy <= 30; dy++) {
            IBlockState s = world.getBlockState(at.up(dy));
            String path = s.getBlock().getRegistryName() == null ? "?" : s.getBlock().getRegistryName().getPath();
            if (path.equals("air") && dy > 0) {
                b.append(' ').append(dy).append(":air..");
                break;
            }
            b.append(' ').append(dy).append(':').append(path);
            if (TreeHelper.isBranch(s)) {
                b.append('/').append(TreeHelper.getRadius(world, at.up(dy)));
            }
        }
        return b.toString();
    }

    private void grownOn(WorldServer world, String name, String soil, int water, BlockPos at, int run) {
        String label = "generated " + name + " fertilized and grown on, water " + water + " (run " + run + ")";
        floor(world, at, soil, water);
        if (!DynamicTrees.grow(world, at, new Random(run * 13 + 5), "dtbackport:" + name) || !TreeHelper.isBranch(world.getBlockState(at))) {
            this.out.println("  SKIP " + label + ": no tree generated here");
            return;
        }
        String before = loops(world, at);
        BlockPos root = at.down();
        int lost = -1;
        for (int pulses = 0; pulses < 400; pulses++) {
            if (pulses % 40 == 0) {
                new com.ferreusveritas.dynamictrees.systems.substances.SubstanceFertilize().setAmount(15).apply(world, root, at);
            }
            TreeHelper.growPulse(world, root);
            if (lost < 0 && !TreeHelper.isBranch(world.getBlockState(at))) {
                lost = pulses + 1;
            }
        }
        String after = TreeHelper.isBranch(world.getBlockState(at)) ? loops(world, at) : "base gone";
        check(label + ": trunk base stays", lost < 0, lost < 0 ? world.getBlockState(at).getBlock().getRegistryName() : "gone at pulse " + lost + ", now " + world.getBlockState(at));
        check(label + ": no loop in its wood", after.contains(" 0 loop joins"), "before " + before + "; after " + after);
    }

    /** Every root block (growing prop root, whole and muddy mangrove roots) around a tree. */
    private static java.util.Set<BlockPos> rootBlocks(WorldServer world, BlockPos at) {
        java.util.Set<BlockPos> s = new java.util.HashSet<BlockPos>();
        for (BlockPos q : BlockPos.getAllInBox(at.add(-16, -4, -16), at.add(16, 14, 16))) {
            Block b = world.getBlockState(q).getBlock();
            String id = b.getRegistryName() == null ? "" : b.getRegistryName().toString();
            if (id.equals("dtbackport:mangroveroot") || id.equals("wildupdatebackport:mangrove_roots") || id.equals("wildupdatebackport:muddy_mangrove_roots")) {
                s.add(q.toImmutable());
            }
        }
        return s;
    }

    @SuppressWarnings("unchecked")
    private void noStrayRoots(WorldServer world, BlockPos at, int water, int run, boolean grown) {
        String label = "generated mangrove grown on, water " + water + (grown ? ", generated grown" : "") + " (run " + run + ")";
        java.util.Map<Long, List<List<BlockPos>>> cache;
        try {
            java.lang.reflect.Field f = Class.forName("com.exiledradio.dtbackport.MangroveRoots").getDeclaredField("GROWING");
            f.setAccessible(true);
            cache = (java.util.Map<Long, List<List<BlockPos>>>) f.get(null);
        } catch (ReflectiveOperationException e) {
            check(label, false, e);
            return;
        }
        floor(world, at, "wildupdatebackport:mud", water);
        if (grown) {
            com.exiledradio.dtbackport.GrowthStages.FORCE.set(1.0F);
        }
        boolean ok;
        try {
            ok = DynamicTrees.grow(world, at, new Random(run * 13 + 5), "dtbackport:mangrove");
        } finally {
            com.exiledradio.dtbackport.GrowthStages.FORCE.remove();
        }
        if (!ok) {
            check(label + ": generated", false, "grow failed");
            return;
        }
        if (!TreeHelper.isBranch(world.getBlockState(at))) {
            this.out.println("  SKIP " + label + ": no tree generated here (no room or crowded)");
            return;
        }
        java.util.Set<BlockPos> before = rootBlocks(world, at);
        String trunk0 = String.valueOf(world.getBlockState(at).getBlock().getRegistryName());
        synchronized (cache) {
            cache.clear(); // as a relog drops them: the arms are laid out again from the seed
        }
        BlockPos root = at.down();
        String col = this.trunkLog ? column(world, at) : null;
        if (col != null) {
            this.watched = at.toImmutable();
            if (!this.listening) {
                this.listening = true;
                world.addEventListener(new TrunkWatch());
            }
            watchSection(world, at);
        }
        if (col != null) {
            this.out.println("  trunklog " + label + " pulse 0: " + col);
            this.out.println("  trunklog " + label + " loops: " + loops(world, at) + ", soil " + world.getBlockState(at.down()));
        }
        for (int pulses = 0; pulses < 400; pulses++) {
            if (pulses % 40 == 0) {
                new com.ferreusveritas.dynamictrees.systems.substances.SubstanceFertilize().setAmount(15).apply(world, root, at);
            }
            TreeHelper.growPulse(world, root);
            if (col != null) {
                String now = column(world, at);
                if (!now.equals(col)) {
                    this.out.println("  trunklog " + label + " pulse " + (pulses + 1) + ": " + now);
                    this.out.println("  trunklog " + label + " pulse " + (pulses + 1) + " loops: " + loops(world, at.up(1)));
                    col = now;
                }
            }
        }
        check(label + ": trunk base stays", TreeHelper.isBranch(world.getBlockState(at)), world.getBlockState(at));
        java.util.Set<BlockPos> after = rootBlocks(world, at);
        int stray = 0;
        StringBuilder where = new StringBuilder();
        for (BlockPos q : after) {
            if (!before.contains(q)) {
                stray++;
                if (stray <= 6) {
                    where.append(' ').append(q.subtract(at)).append('=').append(world.getBlockState(q).getBlock().getRegistryName().getPath());
                }
            }
        }
        check(label + ": no new root outside the generated ones", stray == 0,
                "roots " + before.size() + " -> " + after.size() + ", new " + stray + where + ", trunk " + trunk0 + " -> " + world.getBlockState(at).getBlock().getRegistryName());
    }

    private void azaleaPodzol(WorldServer world, BlockPos at) {
        boolean option = com.exiledradio.dtbackport.DTBConfig.azalea.podzol;
        try {
            for (boolean on : new boolean[] {true, false}) {
                com.exiledradio.dtbackport.DTBConfig.azalea.podzol = on;
                BlockPos a = on ? at : at.add(0, 0, 20);
                floor(world, a, "minecraft:grass", 0);
                Species species = TreeRegistry.findSpecies(new ResourceLocation("dtbackport:azalea"));
                net.minecraft.item.ItemStack seed = species.getSeedStack(1);
                ((com.ferreusveritas.dynamictrees.items.Seed) seed.getItem()).doPlanting(world, a, null, seed);
                IBlockState sap = world.getBlockState(a);
                ((IGrowable) sap.getBlock()).grow(world, new Random(7), a, sap);
                IBlockState base = world.getBlockState(a);
                if (!TreeHelper.isBranch(base)) {
                    check("azalea for the podzol check grew", false, base);
                    continue;
                }
                // The trunk's base rots away, as an old azalea's does once its soil is spent.
                species.rot(world, a, 0, TreeHelper.getBranch(base).getRadius(base), new Random(1), true);
                IBlockState soil = world.getBlockState(a.down());
                boolean podzol = soil.getBlock() == Blocks.DIRT && soil.getValue(net.minecraft.block.BlockDirt.VARIANT) == net.minecraft.block.BlockDirt.DirtType.PODZOL;
                check("azalea rotted away, azalea.podzol " + on + ": " + (on ? "podzol" : "no podzol"), podzol == on, soil);
            }
        } finally {
            com.exiledradio.dtbackport.DTBConfig.azalea.podzol = option;
        }
    }

    private void azaleaDirt(WorldServer world, BlockPos at) {
        floor(world, at, "minecraft:grass", 0);
        // Grass on dirt, as the ground is.
        world.setBlockState(at.down(2), Blocks.DIRT.getDefaultState(), 2);
        Species species = TreeRegistry.findSpecies(new ResourceLocation("dtbackport:azalea"));
        net.minecraft.item.ItemStack seed = species.getSeedStack(1);
        ((com.ferreusveritas.dynamictrees.items.Seed) seed.getItem()).doPlanting(world, at, null, seed);
        IBlockState sap = world.getBlockState(at);
        ((IGrowable) sap.getBlock()).grow(world, new Random(7), at, sap);
        IBlockState root = world.getBlockState(at.down());
        IBlockState under = world.getBlockState(at.down(2));
        check("azalea from a seed: rooted dirt under its rooty soil", TreeHelper.isRooty(root) && TreeHelper.isBranch(world.getBlockState(at))
                && under.getBlock() == block("cavesandcliffsbackport:rooted_dirt"), "root " + root + ", under " + under);
    }

    /** One seed grown in the open and one under a stone roof 16 up, 7 out each way (sky light under it about 8-9). */
    private void shade(WorldServer world, String name, String soil, int light, BlockPos at, int run) {
        Integer before = com.exiledradio.dtbackport.GrowthStages.lightRequirement;
        com.exiledradio.dtbackport.GrowthStages.lightRequirement = light;
        try {
            int[] open = seedGrown(world, name, soil, at, run, false);
            int[] shaded = seedGrown(world, name, soil, at.add(0, 0, 20), run, true);
            check("shade " + name + " light " + light + " run " + run, true, "open: " + crownLine(open) + " | shaded: " + crownLine(shaded)
                    + " | shaded/open leaves " + (open[1] == 0 ? 0 : shaded[1] * 100 / open[1]) + "%");
        } finally {
            com.exiledradio.dtbackport.GrowthStages.lightRequirement = before;
        }
    }

    private int[] seedGrown(WorldServer world, String name, String soil, BlockPos seedAt, int run, boolean roof) {
        floor(world, seedAt, soil, 0);
        if (roof) {
            for (BlockPos p : BlockPos.getAllInBox(seedAt.add(-7, 16, -7), seedAt.add(7, 16, 7))) {
                world.setBlockState(p, Blocks.STONE.getDefaultState(), 2);
            }
        }
        Species species = TreeRegistry.findSpecies(new ResourceLocation("dtbackport:" + name));
        net.minecraft.item.ItemStack seed = species.getSeedStack(1);
        ((com.ferreusveritas.dynamictrees.items.Seed) seed.getItem()).doPlanting(world, seedAt, null, seed);
        IBlockState sap = world.getBlockState(seedAt);
        ((IGrowable) sap.getBlock()).grow(world, new Random(3 + run), seedAt, sap);
        BlockPos root = seedAt.down();
        for (int pulse = 1; pulse <= 600; pulse++) {
            if (pulse % 40 == 1) {
                new com.ferreusveritas.dynamictrees.systems.substances.SubstanceFertilize().setAmount(15).apply(world, root, seedAt);
            }
            TreeHelper.growPulse(world, root);
            if (pulse % 2 == 0) {
                age(world, root, 2);
            }
        }
        age(world, root, 4);
        int[] c = crownStats(world, root);
        if (roof) {
            for (BlockPos p : BlockPos.getAllInBox(seedAt.add(-7, 16, -7), seedAt.add(7, 16, 7))) {
                world.setBlockState(p, Blocks.AIR.getDefaultState(), 2);
            }
        }
        return c;
    }

    private static String crownLine(int[] c) {
        return c[0] + " wood, " + c[1] + " leaves, upper wood " + c[2] + " (" + c[3] + " with no leaf within 2), leaves fill " + c[4]
                + "% of their " + c[5] + "x" + c[6] + "x" + c[7] + " box, trunk bends " + c[8] + (c.length > 9 ? ", flowering " + c[9] : "");
    }

    /** Ages every leaf around a tree, as its random ticks would, some passes. */
    private static void age(WorldServer world, BlockPos root, int passes) {
        Random rand = new Random(5);
        for (int i = 0; i < passes; i++) {
            for (BlockPos q : BlockPos.getAllInBox(root.add(-10, 0, -10), root.add(10, 24, 10))) {
                IBlockState s = world.getBlockState(q);
                if (s.getBlock() instanceof com.ferreusveritas.dynamictrees.blocks.BlockDynamicLeaves) {
                    ((com.ferreusveritas.dynamictrees.blocks.BlockDynamicLeaves) s.getBlock()).age(world, q, s, rand,
                            com.ferreusveritas.dynamictrees.util.SafeChunkBounds.ANY);
                }
            }
        }
    }

    /** {wood, leaves, upper wood, upper wood with no leaf within 2, fill %, box x, y, z, trunk direction changes}. */
    private static int[] crownStats(WorldServer world, BlockPos root) {
        java.util.List<BlockPos> wood = new java.util.ArrayList<BlockPos>();
        java.util.Set<BlockPos> leaves = new java.util.HashSet<BlockPos>();
        int top = 0;
        int[] lo = {99, 99, 99};
        int[] hi = {-99, -99, -99};
        for (BlockPos q : BlockPos.getAllInBox(root.add(-10, 1, -10), root.add(10, 24, 10))) {
            IBlockState s = world.getBlockState(q);
            if (TreeHelper.isBranch(s)) {
                wood.add(q.toImmutable());
                top = Math.max(top, q.getY());
            } else if (TreeHelper.isLeaves(s)) {
                leaves.add(q.toImmutable());
                int[] v = {q.getX() - root.getX(), q.getY() - root.getY(), q.getZ() - root.getZ()};
                for (int k = 0; k < 3; k++) {
                    lo[k] = Math.min(lo[k], v[k]);
                    hi[k] = Math.max(hi[k], v[k]);
                }
            }
        }
        int upper = 0;
        int bare = 0;
        for (BlockPos w : wood) {
            if (w.getY() < top - 3) {
                continue;
            }
            upper++;
            boolean near = false;
            for (BlockPos n : BlockPos.getAllInBoxMutable(w.add(-2, -2, -2), w.add(2, 2, 2))) {
                if (leaves.contains(n)) {
                    near = true;
                    break;
                }
            }
            if (!near) {
                bare++;
            }
        }
        int bx = leaves.isEmpty() ? 0 : hi[0] - lo[0] + 1;
        int by = leaves.isEmpty() ? 0 : hi[1] - lo[1] + 1;
        int bz = leaves.isEmpty() ? 0 : hi[2] - lo[2] + 1;
        int fill = leaves.isEmpty() ? 0 : 100 * leaves.size() / (bx * by * bz);
        // The trunk from the base: how often it turns (vanilla's bending trunk turns once, up to sideways).
        int turns = 0;
        BlockPos at = root.up();
        EnumFacingHolder prev = new EnumFacingHolder();
        java.util.Set<BlockPos> seen = new java.util.HashSet<BlockPos>();
        while (TreeHelper.isBranch(world.getBlockState(at)) && seen.add(at)) {
            net.minecraft.util.EnumFacing go = null;
            int best = 0;
            for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.VALUES) {
                BlockPos n = at.offset(f);
                IBlockState s = world.getBlockState(n);
                if (f != net.minecraft.util.EnumFacing.DOWN && !seen.contains(n) && TreeHelper.isBranch(s)) {
                    int r = TreeHelper.getTreePart(s).getRadius(s);
                    if (r > best) {
                        best = r;
                        go = f;
                    }
                }
            }
            if (go == null) {
                break;
            }
            if (prev.f != null && prev.f != go) {
                turns++;
            }
            prev.f = go;
            at = at.offset(go);
        }
        int flowering = 0;
        for (BlockPos q : leaves) {
            IBlockState ls = world.getBlockState(q);
            if (ls.getBlock() instanceof com.ferreusveritas.dynamictrees.blocks.BlockDynamicLeaves && ((com.ferreusveritas.dynamictrees.blocks.BlockDynamicLeaves) ls.getBlock()).getProperties(ls)
                    .getPrimitiveLeaves().getBlock().getRegistryName().getPath().startsWith("flowering")) {
                flowering++;
            }
        }
        return new int[] {wood.size(), leaves.size(), upper, bare, fill, bx, by, bz, turns, flowering};
    }

    private static final class EnumFacingHolder {
        net.minecraft.util.EnumFacing f;
    }

    /** Side views of a tree (looking north, then looking east): # wood, o leaves, . air; top row first. */
    private void sideView(WorldServer world, BlockPos root) {
        for (int axis = 0; axis < 2; axis++) {
            this.out.println("    side view " + (axis == 0 ? "x across (looking along z)" : "z across (looking along x)") + ":");
            for (int y = 16; y >= 1; y--) {
                StringBuilder row = new StringBuilder("    ");
                boolean any = false;
                for (int a = -7; a <= 7; a++) {
                    char ch = '.';
                    for (int b = -7; b <= 7; b++) {
                        BlockPos q = axis == 0 ? root.add(a, y, b) : root.add(b, y, a);
                        IBlockState s = world.getBlockState(q);
                        if (TreeHelper.isBranch(s)) {
                            ch = '#';
                            break;
                        } else if (TreeHelper.isLeaves(s)) {
                            ch = 'o';
                        }
                    }
                    any |= ch != '.';
                    row.append(ch);
                }
                if (any) {
                    this.out.println(row);
                }
            }
        }
    }

    /** One tree's wood and leaves: tips, tips with no leaf touching, thin wood with no leaf near, thin-on-thick joins. */
    private String census(WorldServer world, BlockPos root) {
        java.util.Set<BlockPos> wood = new java.util.HashSet<BlockPos>();
        java.util.ArrayDeque<BlockPos> q = new java.util.ArrayDeque<BlockPos>();
        q.add(root.up());
        while (!q.isEmpty() && wood.size() < 4000) {
            BlockPos b = q.poll();
            if (!wood.contains(b) && TreeHelper.isBranch(world.getBlockState(b))) {
                wood.add(b);
                for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.VALUES) {
                    q.add(b.offset(f));
                }
            }
        }
        int tips = 0, bareTips = 0, bareWood = 0, thin = 0, stubs = 0, leaves = 0, top = 0;
        double reach = 0;
        StringBuilder where = new StringBuilder();
        java.util.Map<BlockPos, Integer> dist = new java.util.HashMap<BlockPos, Integer>();
        java.util.ArrayDeque<BlockPos> dq = new java.util.ArrayDeque<BlockPos>();
        dist.put(root.up(), 0);
        dq.add(root.up());
        while (!dq.isEmpty()) {
            BlockPos b = dq.poll();
            for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.VALUES) {
                BlockPos o = b.offset(f);
                if (wood.contains(o) && !dist.containsKey(o)) {
                    dist.put(o, dist.get(b) + 1);
                    dq.add(o);
                }
            }
        }
        int jumps = 0;
        StringBuilder jumpAt = new StringBuilder();
        for (BlockPos b : wood) {
            IBlockState st = world.getBlockState(b);
            int r = TreeHelper.getTreePart(st).getRadius(st);
            int best = -1;
            for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.VALUES) {
                BlockPos o = b.offset(f);
                if (dist.containsKey(o) && dist.get(o) == dist.get(b) + 1) {
                    IBlockState os = world.getBlockState(o);
                    best = Math.max(best, TreeHelper.getTreePart(os).getRadius(os));
                }
            }
            if (best > 0 && r - best >= 3) {
                jumps++;
                if (jumps <= 5) {
                    jumpAt.append(' ').append(b.getX() - root.getX()).append(',').append(b.getY() - root.getY()).append(',')
                            .append(b.getZ() - root.getZ()).append(" r").append(r).append(">r").append(best);
                }
            }
        }
        where.append(" | jumps ").append(jumps).append(jumpAt);
        for (BlockPos b : wood) {
            IBlockState st = world.getBlockState(b);
            int r = TreeHelper.getTreePart(st).getRadius(st);
            top = Math.max(top, b.getY() - root.getY());
            int n = 0;
            boolean touching = false;
            for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.VALUES) {
                BlockPos o = b.offset(f);
                IBlockState os = world.getBlockState(o);
                if (wood.contains(o)) {
                    n++;
                    int orad = TreeHelper.getTreePart(os).getRadius(os);
                    if (r <= 2 && orad >= 5 && f.getAxis().isHorizontal()) {
                        stubs++;
                        if (stubs <= 4) {
                            where.append(" stub ").append(b.subtract(root)).append(" r").append(r).append(" on r").append(orad);
                        }
                    }
                } else if (TreeHelper.isLeaves(os)) {
                    touching = true;
                }
            }
            if (n == 1 && !b.equals(root.up())) {
                tips++;
                if (!touching) {
                    bareTips++;
                }
            }
            if (r <= 3 && b.getY() - root.getY() > 2) {
                thin++;
                boolean near = false;
                for (BlockPos o : BlockPos.getAllInBoxMutable(b.add(-1, -1, -1), b.add(1, 1, 1))) {
                    near |= TreeHelper.isLeaves(world.getBlockState(o));
                }
                if (!near) {
                    bareWood++;
                    if (bareWood <= 4) {
                        where.append(" bare ").append(b.subtract(root));
                    }
                }
            }
        }
        for (BlockPos o : BlockPos.getAllInBoxMutable(root.add(-10, 1, -10), root.add(10, 30, 10))) {
            if (TreeHelper.isLeaves(world.getBlockState(o))) {
                leaves++;
                reach = Math.max(reach, Math.sqrt(Math.pow(o.getX() - root.getX(), 2) + Math.pow(o.getZ() - root.getZ(), 2)));
            }
        }
        IBlockState base = world.getBlockState(root.up());
        int baseR = TreeHelper.isBranch(base) ? TreeHelper.getTreePart(base).getRadius(base) : 0;
        StringBuilder column = new StringBuilder();
        for (BlockPos c = root.up(); TreeHelper.isBranch(world.getBlockState(c)); c = c.up()) {
            IBlockState cs = world.getBlockState(c);
            column.append(column.length() == 0 ? "" : ",").append(TreeHelper.getTreePart(cs).getRadius(cs));
        }
        return String.format("reach %.1f, ", reach) + "wood " + wood.size() + ", column r[" + column + "], top " + top + ", leaves " + leaves + " (" + (wood.isEmpty() ? 0 : leaves / wood.size())
                + " per log), tips " + tips + " bare " + bareTips + ", thin wood " + thin + " bare " + bareWood + ", thin-on-thick " + stubs + where;
    }

    private boolean potionOnce;

    private void young(WorldServer world, String name, String soil, BlockPos at, int roof) {
        floor(world, at, soil, 0);
        if (roof > 0) {
            for (BlockPos q : BlockPos.getAllInBoxMutable(at.add(-6, roof, -6), at.add(6, roof, 6))) {
                world.setBlockState(q, Blocks.STONE.getDefaultState(), 2);
            }
        }
        int planned = 0;
        Species species = TreeRegistry.findSpecies(new ResourceLocation("dtbackport", name));
        net.minecraft.item.ItemStack seed = species.getSeedStack(1);
        ((com.ferreusveritas.dynamictrees.items.Seed) seed.getItem()).doPlanting(world, at, null, seed);
        IBlockState sap = world.getBlockState(at);
        ((IGrowable) sap.getBlock()).grow(world, new Random(3), at, sap);
        BlockPos root = at.down();
        StringBuilder sb = new StringBuilder();
        java.util.Set<BlockPos> plannedLogs = Trees.plannedLogs(world, root, TreeHelper.getExactSpecies(world, at));
        planned = plannedLogs == null ? 0 : plannedLogs.size();
        int earlyWhole = 0;
        int bare = 0;
        int fastest = 0;
        int lastBase = 0;
        for (int pulse = 1; pulse <= 400; pulse++) {
            if (this.potionOnce ? pulse == 1 : pulse % 40 == 1) {
                new com.ferreusveritas.dynamictrees.systems.substances.SubstanceFertilize().setAmount(15).apply(world, root, at);
            }
            TreeHelper.growPulse(world, root);
            int branches = 0;
            int leaves = 0;
            for (BlockPos q : BlockPos.getAllInBox(at.add(-8, 0, -8), at.add(8, 24, 8))) {
                IBlockState s = world.getBlockState(q);
                if (TreeHelper.isBranch(s)) {
                    branches++;
                } else if (TreeHelper.isLeaves(s)) {
                    leaves++;
                }
            }
            IBlockState b = world.getBlockState(at);
            int base = TreeHelper.isBranch(b) ? TreeHelper.getTreePart(b).getRadius(b) : 0;
            if (branches > 0 && leaves == 0) {
                bare++;
            }
            // A tree already grown (a small plan) has its grown trunk.
            if (pulse <= 20 && base > fastest && (planned == 0 || branches < planned * 9 / 10)) {
                fastest = base;
            }
            int whole = 0;
            if (name.contains("mangrove")) {
                for (BlockPos q : BlockPos.getAllInBox(at.add(-8, -2, -8), at.add(8, 12, 8))) {
                    Block qb = world.getBlockState(q).getBlock();
                    if (qb.getRegistryName() != null && qb.getRegistryName().toString().equals("wildupdatebackport:mangrove_roots")) {
                        whole++;
                    }
                }
                if (whole > 0 && planned > 0 && branches < planned / 2) {
                    earlyWhole++;
                }
            }
            if (pulse % 20 == 0 || base != lastBase && pulse % 5 == 0) {
                sb.append(' ').append(pulse).append(':').append(branches).append('b').append(leaves).append('l').append('r').append(base)
                        .append(whole > 0 ? "w" + whole : "");
            }
            lastBase = base;
        }
        this.out.println("  young " + name + (this.potionOnce ? " one potion" : "") + (roof > 0 ? " roof " + roof : "") + " planned " + planned + " (pulse:branches b, leaves l, base radius r, whole roots w)" + sb);
        if (name.contains("mangrove")) {
            check("young " + name + (roof > 0 ? " roof " + roof : "") + " roots stay growing until the tree is half grown", earlyWhole == 0,
                    earlyWhole + " pulses with whole roots under half the plan");
        }
        check("young " + name + " always has leaves while it grows", bare == 0, bare + " pulses with only branches");
        // Dynamic Trees' own thickening (measured with the whole-log step off): radius 6-7 by pulse 20.
        check("young " + name + " trunk thickens at Dynamic Trees' pace (radius by pulse 20)", fastest <= 7, fastest);
    }

    private int growingRoots(WorldServer world, BlockPos at) {
        int n = 0;
        for (BlockPos q : BlockPos.getAllInBox(at.add(-12, -6, -12), at.add(12, 14, 12))) {
            Block b = world.getBlockState(q).getBlock();
            if (b.getRegistryName() != null && b.getRegistryName().toString().equals("dtbackport:mangroveroot")) {
                n++;
            }
        }
        return n;
    }

    private void fellRoots(WorldServer world, BlockPos at, boolean surface) {
        floor(world, at, "wildupdatebackport:mud", 0);
        Species species = TreeRegistry.findSpecies(new ResourceLocation("dtbackport", "mangrove"));
        net.minecraft.item.ItemStack seed = species.getSeedStack(1);
        ((com.ferreusveritas.dynamictrees.items.Seed) seed.getItem()).doPlanting(world, at, null, seed);
        IBlockState sap = world.getBlockState(at);
        ((IGrowable) sap.getBlock()).grow(world, new Random(3), at, sap);
        BlockPos root = at.down();
        int pulses = 0;
        while (pulses < 3000 && growingRoots(world, at) < 4) {
            if (pulses % 40 == 0) {
                new com.ferreusveritas.dynamictrees.systems.substances.SubstanceFertilize().setAmount(15).apply(world, root, at);
            }
            TreeHelper.growPulse(world, root);
            pulses++;
        }
        if (surface) {
            while (pulses < 3000 && growingRoots(world, at) > 0 && surfaceRoots(world, at.down(), new StringBuilder())[0] == 0) {
                if (pulses % 40 == 0) {
                    new com.ferreusveritas.dynamictrees.systems.substances.SubstanceFertilize().setAmount(15).apply(world, root, at);
                }
                TreeHelper.growPulse(world, root);
                pulses++;
            }
            StringBuilder grown = new StringBuilder();
            int n = surfaceRoots(world, at.down(), grown)[0];
            check("growing mangrove has surface roots while its prop roots still grow", n > 0 && growingRoots(world, at) > 0,
                    grown + ", growing roots " + growingRoots(world, at) + " after " + pulses + " pulses");
        }
        int before = growingRoots(world, at);
        check("mangrove grows prop roots before they are whole", before >= 4, before + " after " + pulses + " pulses");
        IBlockState base = world.getBlockState(at);
        if (!(base.getBlock() instanceof com.ferreusveritas.dynamictrees.blocks.BlockBranch)) {
            check("felled mangrove's growing roots go with it", false, "no trunk at " + at + ": " + base);
            return;
        }
        com.ferreusveritas.dynamictrees.util.BranchDestructionData data = ((com.ferreusveritas.dynamictrees.blocks.BlockBranch) base.getBlock())
                .destroyBranchFromNode(world, at, net.minecraft.util.EnumFacing.DOWN, false);
        int after = growingRoots(world, at);
        int dropped = 0;
        for (com.ferreusveritas.dynamictrees.blocks.BlockBranch.BlockItemStack bis : data.leavesDrops) {
            net.minecraft.item.ItemStack st = bis.stack;
            if (st.getItem().getRegistryName() != null && st.getItem().getRegistryName().getPath().equals("mangrove_roots")) {
                dropped += st.getCount();
            }
        }
        StringBuilder sd = new StringBuilder();
        int[] sr = surfaceRoots(world, at.down(), sd);
        check("felled mangrove leaves no stray surface roots", sr[2] == 0 && sr[3] == 0, sd);
        check("felled mangrove's growing roots go with it", after == 0 && dropped > 0,
                "growing roots " + before + " -> " + after + ", mangrove_roots dropped " + dropped);
    }

    private void breakRoots(WorldServer world, BlockPos at, boolean whole) {
        floor(world, at, "wildupdatebackport:mud", 0);
        Species species = TreeRegistry.findSpecies(new ResourceLocation("dtbackport", "mangrove"));
        net.minecraft.item.ItemStack seed = species.getSeedStack(1);
        ((com.ferreusveritas.dynamictrees.items.Seed) seed.getItem()).doPlanting(world, at, null, seed);
        IBlockState sap = world.getBlockState(at);
        ((IGrowable) sap.getBlock()).grow(world, new Random(3), at, sap);
        BlockPos root = at.down();
        Block wholeRoots = block("wildupdatebackport:mangrove_roots");
        int pulses = 0;
        BlockPos target = null;
        while (pulses < 6000) {
            if (pulses % 40 == 0) {
                new com.ferreusveritas.dynamictrees.systems.substances.SubstanceFertilize().setAmount(15).apply(world, root, at);
            }
            TreeHelper.growPulse(world, root);
            pulses++;
            if (whole && surfaceRoots(world, root, new StringBuilder())[0] == 0) {
                continue;
            }
            if (pulses % 5 == 0) {
                target = weakest(world, at, whole ? wholeRoots : block("dtbackport:mangroveroot"));
                if (target != null) {
                    break;
                }
            }
        }
        String label = "broken mangrove root" + (whole ? " (whole)" : " (growing)");
        if (target == null) {
            StringBuilder why = new StringBuilder();
            cutOff(world, at, why, null);
            check(label + ": cut-off roots go", false, "no arm to break after " + pulses + " pulses; " + why + "; " + growingRoots(world, at) + " growing; surface " + surfaceRoots(world, root, new StringBuilder())[0]);
            return;
        }
        StringBuilder before = new StringBuilder();
        cutOff(world, at, before, null);
        int growingBefore = growingRoots(world, at);
        int[] sb = surfaceRoots(world, root, new StringBuilder());
        IBlockState state = world.getBlockState(target);
        net.minecraftforge.common.util.FakePlayer player = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(world);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.world.BlockEvent.BreakEvent(world, target, state, player));
        world.setBlockToAir(target);
        StringBuilder unchecked = new StringBuilder();
        int[] u = cutOff(world, at, unchecked, null);
        com.exiledradio.dtbackport.MangroveRootSupport.process(world);
        StringBuilder after = new StringBuilder();
        int[] a = cutOff(world, at, after, null);
        int growingAfter = growingRoots(world, at);
        int[] sa = surfaceRoots(world, root, new StringBuilder());
        String detail = "broke " + state.getBlock().getRegistryName() + " at " + target.subtract(at) + " after " + pulses + " pulses; before: " + before
                + "; broken, before the check: " + unchecked + "; after: " + after + "; growing roots " + growingBefore + " -> " + growingAfter + ", surface roots " + sb[0] + " -> " + sa[0];
        // Vanilla's rule, the default (MangroveRootSupport.CutOff.KEEP_ALL): the cut-off roots stay, every one.
        check(label + ": cut-off roots stay (vanilla)", (whole || u[0] + u[1] > 0) && a[0] == u[0] && a[1] == u[1], detail);
        check(label + ": the other arms' roots stay", growingAfter > 0 || sa[0] > 0, detail);
    }

    /** The root of this kind whose loss would cut the most growing and surface roots off the trunk, or null. */
    private BlockPos weakest(WorldServer world, BlockPos at, Block kind) {
        BlockPos found = null;
        int most = 0;
        for (BlockPos q : BlockPos.getAllInBox(at.add(-16, -6, -16), at.add(16, 14, 16))) {
            if (kind == null || world.getBlockState(q).getBlock() != kind) {
                continue;
            }
            int[] lost = cutOff(world, at, new StringBuilder(), q.toImmutable());
            if (lost[0] + lost[1] > most) {
                most = lost[0] + lost[1];
                found = q.toImmutable();
            }
        }
        return found;
    }

    /**
     * Dynamic root pieces around a tree that no longer reach its trunk through roots: {growing prop roots, surface
     * roots}. Roots join through growing and whole ones, sideways, up and down and across an edge.
     */
    private int[] cutOff(WorldServer world, BlockPos at, StringBuilder detail, BlockPos without) {
        Block growing = block("dtbackport:mangroveroot");
        Block surface = block("dtbackport:mangrovesurfaceroot");
        java.util.Set<BlockPos> reached = new java.util.HashSet<BlockPos>();
        java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<BlockPos>();
        Iterable<BlockPos> box = BlockPos.getAllInBox(at.add(-16, -6, -16), at.add(16, 14, 16));
        for (BlockPos q : box) {
            IBlockState qs = world.getBlockState(q);
            if (!isPropRoot(qs.getBlock()) || q.equals(without) || qs.getBlock() == growing && !origin(qs)) {
                continue;
            }
            for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.HORIZONTALS) {
                if (TreeHelper.isBranch(world.getBlockState(q.offset(f))) && reached.add(q.toImmutable())) {
                    queue.add(q.toImmutable());
                }
            }
        }
        while (!queue.isEmpty()) {
            BlockPos p = queue.poll();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        int d = Math.abs(dx) + Math.abs(dy) + Math.abs(dz);
                        BlockPos n = p.add(dx, dy, dz);
                        Block nb = world.getBlockState(n).getBlock();
                        // Growing roots join through faces; whole ones touch across an edge too.
                        boolean edgeOk = world.getBlockState(p).getBlock() != growing && nb != growing;
                        if ((d == 1 || d == 2 && edgeOk) && !n.equals(without) && !reached.contains(n) && isPropRoot(nb)) {
                            reached.add(n);
                            queue.add(n);
                        }
                    }
                }
            }
        }
        int lostGrowing = 0;
        java.util.Set<BlockPos> surfaces = new java.util.HashSet<BlockPos>();
        for (BlockPos q : box) {
            Block b = world.getBlockState(q).getBlock();
            if (b == growing && !reached.contains(q) && !q.equals(without)) {
                lostGrowing++;
            } else if (surface != null && b == surface) {
                surfaces.add(q.toImmutable());
            }
        }
        // A surface run stays joined if one of its roots lies beside a reached prop root.
        int lostSurface = 0;
        java.util.Set<BlockPos> seen = new java.util.HashSet<BlockPos>();
        for (BlockPos start : surfaces) {
            if (!seen.add(start)) {
                continue;
            }
            int run = 0;
            boolean joined = false;
            queue.add(start);
            while (!queue.isEmpty()) {
                BlockPos p = queue.poll();
                run++;
                for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.HORIZONTALS) {
                    joined |= reached.contains(p.offset(f));
                    for (int dy = -1; dy <= 1; dy++) {
                        BlockPos n = p.offset(f).up(dy);
                        if (surfaces.contains(n) && seen.add(n)) {
                            queue.add(n);
                        }
                    }
                }
            }
            if (!joined) {
                lostSurface += run;
            }
        }
        detail.append("cut off: growing ").append(lostGrowing).append(", surface ").append(lostSurface).append(" (of ").append(surfaces.size())
                .append("), roots reaching the trunk ").append(reached.size());
        return new int[] {lostGrowing, lostSurface};
    }

    /**
     * A mangrove on a floor that steps down a block {@code 3 + run % 4} blocks out, from a gravel edge (under {@code water} blocks of water),
     * generated and grown from a seed: every surface root joined through a face to its run or its prop root (or by a
     * riser Dynamic Trees draws, with air over the lower root), and every growing prop root joined to the trunk through
     * faces.
     */
    private void diagRoots(WorldServer world, BlockPos at, int water, int run, boolean seedGrown) {
        floor(world, at, "wildupdatebackport:mud", water);
        int step = 3 + run % 4;
        IBlockState mud = block("wildupdatebackport:mud").getDefaultState();
        for (BlockPos p : BlockPos.getAllInBox(at.add(-12, -1, -12), at.add(12, -1, 12))) {
            int d = Math.max(Math.abs(p.getX() - at.getX()), Math.abs(p.getZ() - at.getZ()));
            if (d >= step) {
                world.setBlockState(p, water > 0 ? Blocks.WATER.getDefaultState() : Blocks.AIR.getDefaultState(), 2);
                world.setBlockState(p.down(), mud, 2);
            } else if (d == step - 1) {
                // The step's edge is gravel, where a root cannot go down: the arm steps aside and down at once.
                world.setBlockState(p, Blocks.GRAVEL.getDefaultState(), 2);
            }
        }
        String label = "mangrove on a step " + step + " out, water " + water + (seedGrown ? ", seed grown" : ", generated");
        if (seedGrown) {
            Species species = TreeRegistry.findSpecies(new ResourceLocation("dtbackport", "mangrove"));
            net.minecraft.item.ItemStack seed = species.getSeedStack(1);
            ((com.ferreusveritas.dynamictrees.items.Seed) seed.getItem()).doPlanting(world, at, null, seed);
            IBlockState sap = world.getBlockState(at);
            if (sap.getBlock() instanceof IGrowable) {
                ((IGrowable) sap.getBlock()).grow(world, new Random(3 + run), at, sap);
            }
            for (int pulses = 0; pulses < 80; pulses++) {
                if (pulses % 40 == 0) {
                    new com.ferreusveritas.dynamictrees.systems.substances.SubstanceFertilize().setAmount(15).apply(world, at.down(), at);
                }
                TreeHelper.growPulse(world, at.down());
            }
        } else if (!DynamicTrees.grow(world, at, new Random(run * 31 + 7), "dtbackport:mangrove")) {
            check(label + ": grows", false, "");
            return;
        }
        Block surface = block("dtbackport:mangrovesurfaceroot");
        Block growing = block("dtbackport:mangroveroot");
        Block muddy = block("wildupdatebackport:muddy_mangrove_roots");
        int surfaces = 0;
        int loose = 0;
        StringBuilder where = new StringBuilder();
        java.util.Set<BlockPos> roots = new java.util.HashSet<BlockPos>();
        for (BlockPos q : BlockPos.getAllInBox(at.add(-16, -6, -16), at.add(16, 14, 16))) {
            IBlockState s = world.getBlockState(q);
            if (isPropRoot(s.getBlock()) || s.getBlock() == muddy) {
                roots.add(q.toImmutable());
            }
            if (surface == null || s.getBlock() != surface) {
                continue;
            }
            surfaces++;
            boolean joined = false;
            for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.HORIZONTALS) {
                Block n = world.getBlockState(q.offset(f)).getBlock();
                joined |= n == surface || isPropRoot(n);
                // A step: Dynamic Trees draws a riser from the lower root, with air over it.
                joined |= world.isAirBlock(q.up()) && world.getBlockState(q.offset(f).up()).getBlock() == surface;
                joined |= world.isAirBlock(q.offset(f)) && world.getBlockState(q.offset(f).down()).getBlock() == surface;
            }
            if (!joined) {
                loose++;
                where.append(' ').append(q.subtract(at));
            }
        }
        // Growing prop roots: joined to the trunk through faces (whole and muddy roots carry the join).
        java.util.Set<BlockPos> reached = new java.util.HashSet<BlockPos>();
        java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<BlockPos>();
        for (BlockPos q : roots) {
            for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.HORIZONTALS) {
                if (TreeHelper.isBranch(world.getBlockState(q.offset(f))) && reached.add(q)) {
                    queue.add(q);
                }
            }
        }
        while (!queue.isEmpty()) {
            BlockPos p = queue.poll();
            for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.VALUES) {
                BlockPos n = p.offset(f);
                if (roots.contains(n) && reached.add(n)) {
                    queue.add(n);
                }
            }
        }
        int detached = 0;
        for (BlockPos q : roots) {
            if (world.getBlockState(q).getBlock() == growing && !reached.contains(q)) {
                detached++;
                where.append(" p").append(q.subtract(at));
            }
        }
        check(label + ": surface roots join their run through a face", loose == 0, loose + " of " + surfaces + " loose:" + where);
        check(label + ": growing prop roots join the trunk through faces", detached == 0, detached + " detached:" + where);
    }

    /**
     * A mangrove grown until its roots start and {@code first} pulses more, then a relog as far as the roots know it (their in-memory arms dropped),
     * then grown on: the arms planned again match the ones grown so far, and no root grows outside them.
     */
    @SuppressWarnings("unchecked")
    private void relogRoots(WorldServer world, BlockPos at, int water, int first, boolean plant) {
        floor(world, at, "wildupdatebackport:mud", water);
        Species species = TreeRegistry.findSpecies(new ResourceLocation("dtbackport", "mangrove"));
        net.minecraft.item.ItemStack seed = species.getSeedStack(1);
        ((com.ferreusveritas.dynamictrees.items.Seed) seed.getItem()).doPlanting(world, at, null, seed);
        IBlockState sap = world.getBlockState(at);
        if (sap.getBlock() instanceof IGrowable) {
            ((IGrowable) sap.getBlock()).grow(world, new Random(3), at, sap);
        }
        BlockPos root = at.down();
        String label = "mangrove roots after a relog (water " + water + ", " + first + " pulses first" + (plant ? ", a plant grown in each arm's way" : "") + ")";
        java.util.Map<Long, List<List<BlockPos>>> cache;
        try {
            java.lang.reflect.Field f = Class.forName("com.exiledradio.dtbackport.MangroveRoots").getDeclaredField("GROWING");
            f.setAccessible(true);
            cache = (java.util.Map<Long, List<List<BlockPos>>>) f.get(null);
        } catch (ReflectiveOperationException e) {
            check(label, false, e);
            return;
        }
        synchronized (cache) {
            cache.clear(); // only this tree's arms from here on
        }
        // Grown until it has laid out its arms, then {@code first} pulses more.
        int extra = -1;
        for (int pulses = 0; pulses < 400 && extra < first; pulses++) {
            if (pulses % 40 == 0) {
                new com.ferreusveritas.dynamictrees.systems.substances.SubstanceFertilize().setAmount(15).apply(world, root, at);
            }
            TreeHelper.growPulse(world, root);
            synchronized (cache) {
                if (extra >= 0 || !cache.isEmpty()) {
                    extra++;
                }
            }
        }
        java.util.Set<BlockPos> planned = new java.util.HashSet<BlockPos>();
        List<List<BlockPos>> before = null;
        synchronized (cache) {
            for (List<List<BlockPos>> arms : cache.values()) {
                before = arms;
                for (List<BlockPos> arm : arms) {
                    planned.addAll(arm);
                }
            }
            cache.clear();
        }
        if (before == null) {
            check(label + ": roots planned before the relog", false, "no arms after " + first + " pulses");
            return;
        }
        // Meanwhile something a root cannot grow through grows where each arm goes next (kelp, a cobweb).
        java.util.List<BlockPos> plants = new java.util.ArrayList<BlockPos>();
        Block kelp = block("updateaquaticbackport:kelp");
        for (List<BlockPos> arm : before) {
            for (BlockPos q : arm) {
                IBlockState s = world.getBlockState(q);
                String id = s.getBlock().getRegistryName() == null ? "" : s.getBlock().getRegistryName().toString();
                if (plant && !id.startsWith("dtbackport:mangrove") && !id.equals("wildupdatebackport:mangrove_roots")
                        && !id.equals("wildupdatebackport:muddy_mangrove_roots") && !id.equals("wildupdatebackport:mud")) {
                    boolean wet = s.getMaterial() == Material.WATER;
                    world.setBlockState(q, wet && kelp != null ? kelp.getDefaultState() : Blocks.WEB.getDefaultState(), 2);
                    plants.add(q);
                    break;
                }
            }
        }
        for (int pulses = 0; pulses < 200; pulses++) {
            if (pulses % 40 == 0) {
                new com.ferreusveritas.dynamictrees.systems.substances.SubstanceFertilize().setAmount(15).apply(world, root, at);
            }
            TreeHelper.growPulse(world, root);
        }
        List<List<BlockPos>> after = null;
        synchronized (cache) {
            for (List<List<BlockPos>> arms : cache.values()) {
                after = arms;
            }
        }
        StringBuilder diff = new StringBuilder();
        if (after != null && !after.equals(before)) {
            for (int a = 0; a < Math.max(before.size(), after.size()); a++) {
                List<BlockPos> b = a < before.size() ? before.get(a) : java.util.Collections.<BlockPos>emptyList();
                List<BlockPos> c = a < after.size() ? after.get(a) : java.util.Collections.<BlockPos>emptyList();
                for (int k = 0; k < Math.max(b.size(), c.size()); k++) {
                    BlockPos x = k < b.size() ? b.get(k) : null;
                    BlockPos y = k < c.size() ? c.get(k) : null;
                    if (x == null || !x.equals(y)) {
                        diff.append(" arm ").append(a).append(" step ").append(k).append(": ").append(x == null ? null : x.subtract(at))
                                .append(" -> ").append(y == null ? null : y.subtract(at));
                        if (x != null) {
                            diff.append(" (now ").append(world.getBlockState(x).getBlock().getRegistryName()).append(')');
                        }
                        break;
                    }
                }
            }
        }
        int outside = 0;
        StringBuilder where = new StringBuilder();
        for (BlockPos q : BlockPos.getAllInBox(at.add(-16, -6, -16), at.add(16, 14, 16))) {
            Block b = world.getBlockState(q).getBlock();
            String id = b.getRegistryName() == null ? "" : b.getRegistryName().toString();
            if ((id.equals("dtbackport:mangroveroot") || id.equals("wildupdatebackport:mangrove_roots")) && !planned.contains(q)) {
                outside++;
                if (outside <= 6) {
                    where.append(' ').append(q.subtract(at));
                }
            }
        }
        int eaten = 0;
        for (BlockPos q : plants) {
            Block b = world.getBlockState(q).getBlock();
            if (isPropRoot(b)) {
                eaten++;
            }
        }
        if (plant) {
            check(label + ": roots stop at the plant", !plants.isEmpty() && eaten == 0, plants.size() + " plants, " + eaten + " replaced");
        }
        check(label + ": the arms planned again are the same", after == null || after.equals(before), diff.length() == 0 ? "same" : diff);
        check(label + ": no root grows outside the first arms", outside == 0, outside + " outside:" + where);
    }

    /** @return the pale oak's surface roots around a generated tree, and the two-block plant tops left without a bottom */
    private int[] paleRoots(WorldServer world, BlockPos at, int run, boolean plants) {
        floor(world, at, "trickytrialsbackport:pale_moss_block", 0);
        Block carpet = block("trickytrialsbackport:pale_moss_carpet");
        if (plants) {
            for (BlockPos q : BlockPos.getAllInBox(at.add(-11, 0, -11), at.add(11, 0, 11))) {
                if (Math.max(Math.abs(q.getX() - at.getX()), Math.abs(q.getZ() - at.getZ())) < 2) {
                    continue;
                }
                int k = (q.getX() * 7 + q.getZ() * 13) & 7;
                if (k < 4 && carpet != null) {
                    world.setBlockState(q, carpet.getDefaultState(), 2);
                } else if (k == 4) {
                    world.setBlockState(q, Blocks.RED_FLOWER.getDefaultState(), 2);
                } else if (k == 5) {
                    world.setBlockState(q, Blocks.DOUBLE_PLANT.getDefaultState().withProperty(net.minecraft.block.BlockDoublePlant.VARIANT,
                            net.minecraft.block.BlockDoublePlant.EnumPlantType.ROSE), 2);
                    world.setBlockState(q.up(), Blocks.DOUBLE_PLANT.getDefaultState().withProperty(net.minecraft.block.BlockDoublePlant.HALF,
                            net.minecraft.block.BlockDoublePlant.EnumBlockHalf.UPPER), 2);
                }
            }
        }
        if (!DynamicTrees.grow(world, at, new Random(run * 71 + 3), "dtbackport:paleoak")) {
            check("pale oak roots through plants (run " + run + "): grows", false, "");
            return new int[] {0, 0};
        }
        int roots = 0;
        int floating = 0;
        for (BlockPos q : BlockPos.getAllInBox(at.add(-12, 0, -12), at.add(12, 1, 12))) {
            Block b = world.getBlockState(q).getBlock();
            if (b instanceof com.ferreusveritas.dynamictrees.blocks.BlockSurfaceRoot) {
                roots++;
            }
            if (b == Blocks.DOUBLE_PLANT && world.getBlockState(q).getValue(net.minecraft.block.BlockDoublePlant.HALF)
                    == net.minecraft.block.BlockDoublePlant.EnumBlockHalf.UPPER && world.getBlockState(q.down()).getBlock() != Blocks.DOUBLE_PLANT) {
                floating++;
            }
        }
        this.out.println("  pale oak roots (run " + run + (plants ? ", through plants" : ", bare") + "): " + roots + " roots, " + floating + " floating tops");
        return new int[] {roots, floating};
    }

    private void plantRoots(WorldServer world, BlockPos at, int water, boolean seedGrown) {
        floor(world, at, "wildupdatebackport:mud", water);
        Block grass = water > 0 ? block("updateaquaticbackport:seagrass") : Blocks.TALLGRASS;
        Block stop = water > 0 ? block("updateaquaticbackport:kelp") : Blocks.WEB;
        String label = "mangrove roots through plants (water " + water + (seedGrown ? ", seed grown" : ", generated") + ")";
        if (grass == null || stop == null) {
            check(label, false, "no seagrass or kelp");
            return;
        }
        java.util.Set<BlockPos> grassAt = new java.util.HashSet<BlockPos>();
        java.util.Set<BlockPos> stopAt = new java.util.HashSet<BlockPos>();
        for (BlockPos q : BlockPos.getAllInBox(at.add(-10, 0, -10), at.add(10, 0, 10))) {
            int d = Math.max(Math.abs(q.getX() - at.getX()), Math.abs(q.getZ() - at.getZ()));
            if (d < 2) {
                continue;
            }
            boolean kelp = (q.getX() * 7 + q.getZ() * 13 & 7) == 0;
            IBlockState st = kelp ? stop.getDefaultState() : grass == Blocks.TALLGRASS
                    ? Blocks.TALLGRASS.getDefaultState().withProperty(net.minecraft.block.BlockTallGrass.TYPE, net.minecraft.block.BlockTallGrass.EnumType.GRASS)
                    : grass.getDefaultState();
            world.setBlockState(q, st, 2);
            (kelp ? stopAt : grassAt).add(q.toImmutable());
        }
        if (seedGrown) {
            Species species = TreeRegistry.findSpecies(new ResourceLocation("dtbackport", "mangrove"));
            net.minecraft.item.ItemStack seed = species.getSeedStack(1);
            ((com.ferreusveritas.dynamictrees.items.Seed) seed.getItem()).doPlanting(world, at, null, seed);
            IBlockState sap = world.getBlockState(at);
            if (sap.getBlock() instanceof IGrowable) {
                ((IGrowable) sap.getBlock()).grow(world, new Random(5), at, sap);
            }
            for (int pulses = 0; pulses < 300; pulses++) {
                if (pulses % 40 == 0) {
                    new com.ferreusveritas.dynamictrees.systems.substances.SubstanceFertilize().setAmount(15).apply(world, at.down(), at);
                }
                TreeHelper.growPulse(world, at.down());
            }
        } else if (!DynamicTrees.grow(world, at, new Random(11), "dtbackport:mangrove")) {
            check(label + ": grows", false, "");
            return;
        }
        int onGrass = 0;
        int dry = 0;
        for (BlockPos q : grassAt) {
            if (isPropRoot(world.getBlockState(q).getBlock())) {
                onGrass++;
                if (water > 0 && !com.exiledradio.backportcore.waterlog.Waterlogging.hasWater(world, q)) {
                    dry++;
                }
            }
        }
        int onStop = 0;
        for (BlockPos q : stopAt) {
            if (isPropRoot(world.getBlockState(q).getBlock())) {
                onStop++;
            }
        }
        String detail = "roots in the plant's place " + onGrass + " (without water " + dry + "), stopping plant replaced " + onStop + " of " + stopAt.size();
        check(label + ": roots grow down through " + grass.getRegistryName(), onGrass > 0 && dry == 0, detail);
        check(label + ": roots never take the place of " + stop.getRegistryName(), onStop == 0, detail);
    }

    private void rootRuns(WorldServer world, BlockPos at, int water, int run, boolean seedGrown, String soil) {
        floor(world, at, soil, water);
        String label = "mangrove surface root runs (" + soil + ", water " + water + ", run " + run + (seedGrown ? ", seed grown" : ", generated") + ")";
        if (seedGrown) {
            Species species = TreeRegistry.findSpecies(new ResourceLocation("dtbackport", "mangrove"));
            net.minecraft.item.ItemStack seed = species.getSeedStack(1);
            ((com.ferreusveritas.dynamictrees.items.Seed) seed.getItem()).doPlanting(world, at, null, seed);
            IBlockState sap = world.getBlockState(at);
            if (sap.getBlock() instanceof IGrowable) {
                ((IGrowable) sap.getBlock()).grow(world, new Random(7 + run), at, sap);
            }
            for (int pulses = 0; pulses < 600; pulses++) {
                if (pulses % 40 == 0) {
                    new com.ferreusveritas.dynamictrees.systems.substances.SubstanceFertilize().setAmount(15).apply(world, at.down(), at);
                }
                TreeHelper.growPulse(world, at.down());
            }
        } else if (!DynamicTrees.grow(world, at, new Random(run * 53 + 1), "dtbackport:mangrove")) {
            check(label + ": grows", false, "");
            return;
        }
        Block surface = block("dtbackport:mangrovesurfaceroot");
        com.ferreusveritas.dynamictrees.blocks.BlockSurfaceRoot sr = (com.ferreusveritas.dynamictrees.blocks.BlockSurfaceRoot) surface;
        java.util.Set<BlockPos> all = new java.util.HashSet<BlockPos>();
        for (BlockPos q : BlockPos.getAllInBox(at.add(-20, -6, -20), at.add(20, 14, 20))) {
            if (world.getBlockState(q).getBlock() == surface) {
                all.add(q.toImmutable());
            }
        }
        java.util.Set<BlockPos> seen = new java.util.HashSet<BlockPos>();
        java.util.List<Integer> lengths = new java.util.ArrayList<Integer>();
        StringBuilder seqs = new StringBuilder();
        int worstJump = 0;
        for (BlockPos q : all) {
            if (seen.contains(q)) {
                continue;
            }
            // Where the run starts: the root beside a prop root (else any).
            java.util.List<BlockPos> part = new java.util.ArrayList<BlockPos>();
            java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<BlockPos>();
            queue.add(q);
            seen.add(q);
            while (!queue.isEmpty()) {
                BlockPos c = queue.poll();
                part.add(c);
                for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.HORIZONTALS) {
                    for (int dy = -1; dy <= 1; dy++) {
                        BlockPos n = c.offset(f).up(dy);
                        if (all.contains(n) && seen.add(n)) {
                            queue.add(n);
                        }
                    }
                }
            }
            part.sort((x, y) -> sr.getRadius(world.getBlockState(y)) - sr.getRadius(world.getBlockState(x)));
            lengths.add(part.size());
            seqs.append(" [");
            for (BlockPos c : part) {
                int r = sr.getRadius(world.getBlockState(c));
                seqs.append(r);
                for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.HORIZONTALS) {
                    IBlockState ns = world.getBlockState(c.offset(f));
                    if (isPropRoot(ns.getBlock())) {
                        int pr = 8;
                        for (net.minecraft.block.properties.IProperty<?> pp : ns.getPropertyKeys()) {
                            if (pp.getName().equals("radius")) {
                                pr = (Integer) ns.getValue(pp);
                            }
                        }
                        worstJump = Math.max(worstJump, pr - r);
                        seqs.append('<').append(pr);
                    }
                }
                seqs.append(' ');
            }
            seqs.setLength(seqs.length() - 1);
            seqs.append(']');
        }
        int min = lengths.isEmpty() ? 0 : java.util.Collections.min(lengths);
        int max = lengths.isEmpty() ? 0 : java.util.Collections.max(lengths);
        double avg = lengths.isEmpty() ? 0 : lengths.stream().mapToInt(Integer::intValue).average().getAsDouble();
        StringBuilder sd = new StringBuilder();
        int[] st = surfaceRoots(world, at.down(), sd);
        String detail = String.format("%d runs, blocks per run min %d avg %.1f max %d, biggest prop-to-first step %d; radii (r<prop):%s; %s",
                lengths.size(), min, avg, max, worstJump, seqs, sd);
        this.out.println("  runs " + label + ": " + detail);
        // None yet on a tree whose trunk is still too thin for them.
        check(label + ": runs of several blocks", lengths.isEmpty() || avg >= 3.0, detail);
        check(label + ": no jump from the prop root to its surface root", worstJump <= 1, detail);
        check(label + ": every surface root held and from a prop root", st[2] == 0 && st[3] == 0, detail);
        // The root graph: surface roots joined sideways (level or a step), as Dynamic Trees draws them.
        int crowded = 0;
        int forks = 0;
        int loops = 0;
        java.util.Set<BlockPos> done = new java.util.HashSet<BlockPos>();
        for (BlockPos q : all) {
            int degree = 0;
            for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.HORIZONTALS) {
                for (int dy = -1; dy <= 1; dy++) {
                    if (all.contains(q.offset(f).up(dy))) {
                        degree++;
                    }
                }
            }
            if (degree == 3) {
                forks++;
            } else if (degree > 3) {
                crowded++;
            }
            if (done.contains(q)) {
                continue;
            }
            int nodes = 0;
            int ends = 0;
            java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<BlockPos>();
            queue.add(q);
            done.add(q);
            while (!queue.isEmpty()) {
                BlockPos c = queue.poll();
                nodes++;
                for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.HORIZONTALS) {
                    for (int dy = -1; dy <= 1; dy++) {
                        BlockPos n = c.offset(f).up(dy);
                        if (all.contains(n)) {
                            ends++;
                            if (done.add(n)) {
                                queue.add(n);
                            }
                        }
                    }
                }
            }
            if (ends / 2 >= nodes) {
                loops++;
            }
        }
        String shape = "pieces with 3 neighbors (forks) " + forks + " in " + lengths.size() + " runs, with more " + crowded + ", runs with a loop " + loops;
        this.out.println("  shape " + label + ": " + shape);
        check(label + ": spokes and forks, no ladders or loops", crowded == 0 && loops == 0 && forks <= lengths.size(), shape);
        int[] form = new int[5];
        String look = runForm(world, all, form);
        this.out.println("  form " + label + ": " + look);
        int[] fin = new int[4];
        String finished = runFinish(world, all, fin);
        this.out.println("  finish " + label + ": " + finished);
        check(label + ": runs finish (none cut short, 90% of their length, no stubs)", fin[1] == 0 && fin[2] >= 90 && fin[3] == 0, finished);
        String forks2 = forkBalance(world, all, form);
        this.out.println("  forks " + label + ": " + forks2);
        check(label + ": every fork has a plain main run (side 2 thinner, shorter)", form[0] == 0, forks2);
        // R2: muddy mangrove roots under every surface root (the soils here are all mud or growThrough ground).
        Block muddy = block("wildupdatebackport:muddy_mangrove_roots");
        int bare = 0;
        for (BlockPos q : all) {
            if (world.getBlockState(q.down()).getBlock() != muddy) {
                bare++;
            }
        }
        check(label + ": muddy mangrove roots under every surface root", !all.isEmpty() && bare == 0, bare + " of " + all.size() + " on bare ground");
    }

    private void rootCurve(WorldServer world, BlockPos at, int water, int run) {
        floor(world, at, "wildupdatebackport:mud", water);
        Species species = TreeRegistry.findSpecies(new ResourceLocation("dtbackport", "mangrove"));
        net.minecraft.item.ItemStack seed = species.getSeedStack(1);
        ((com.ferreusveritas.dynamictrees.items.Seed) seed.getItem()).doPlanting(world, at, null, seed);
        IBlockState sap = world.getBlockState(at);
        if (sap.getBlock() instanceof IGrowable) {
            ((IGrowable) sap.getBlock()).grow(world, new Random(11 + run), at, sap);
        }
        Block whole = block("wildupdatebackport:mangrove_roots");
        Block growing = block("dtbackport:mangroveroot");
        StringBuilder curve = new StringBuilder();
        int last = 0;
        int biggest = 0;
        int biggestAt = 0;
        int finalWhole = 0;
        int firstWhole = -1;
        int allWhole = -1;
        int teePulses = 0;
        int invertedPulses = 0;
        StringBuilder invertedSample = new StringBuilder();
        for (int pulse = 1; pulse <= 400; pulse++) {
            if (pulse % 40 == 1) {
                new com.ferreusveritas.dynamictrees.systems.substances.SubstanceFertilize().setAmount(15).apply(world, at.down(), at);
            }
            TreeHelper.growPulse(world, at.down());
            int w = 0;
            int g = 0;
            for (BlockPos q : BlockPos.getAllInBox(at.add(-12, -2, -12), at.add(12, 14, 12))) {
                Block b = world.getBlockState(q).getBlock();
                if (b == whole) {
                    w++;
                } else if (b == growing) {
                    g++;
                }
            }
            if (w - last > biggest) {
                biggest = w - last;
                biggestAt = pulse;
            }
            if (w > 0 && firstWhole < 0) {
                firstWhole = pulse;
            }
            if (w > 0 && g == 0 && allWhole < 0) {
                allWhole = pulse;
            }
            last = w;
            finalWhole = w;
            int[] form = new int[5];
            forkBalance(world, surfaceAround(world, at, 20), form);
            if (form[0] > 0) {
                teePulses++;
            }
            // R5: along an arm a root is never thicker than the one before it, nearer the trunk.
            int inv = inverted(world, at, whole, growing);
            if (inv > 0) {
                invertedPulses++;
                if (invertedSample.length() == 0) {
                    invertedSample.append(" first at pulse ").append(pulse).append(" (").append(inv).append(" roots)");
                }
            }
            if (pulse % 10 == 0) {
                curve.append(' ').append(pulse).append(':').append(g).append('g').append(w).append('w');
            }
        }
        String label = "mangrove prop roots turn whole gradually (water " + water + ", run " + run + ")";
        String detail = "first whole at pulse " + firstWhole + ", all whole at " + allWhole + ", most in one pulse " + biggest + " (pulse "
                + biggestAt + ") of " + finalWhole + "; growing g / whole w by pulse:" + curve;
        this.out.println("  curve " + label + ": " + detail);
        check(label, finalWhole > 0 && biggest * 3 <= finalWhole, detail);
        check("mangrove growing surface roots never fork evenly (water " + water + ", run " + run + ")", teePulses == 0, teePulses + " of 400 pulses with an even fork");
        check("mangrove prop roots never thicker than the root nearer the trunk (water " + water + ", run " + run + ")", invertedPulses == 0,
                invertedPulses + " of 400 pulses with one" + invertedSample);
    }

    /** Prop roots thicker than the root before them on their arm (MangroveRoots' own arm lists, nearer the trunk first). */
    @SuppressWarnings("unchecked")
    private int inverted(WorldServer world, BlockPos at, Block whole, Block growing) {
        Block muddy = block("wildupdatebackport:muddy_mangrove_roots");
        java.util.Map<Long, List<List<BlockPos>>> cache;
        try {
            java.lang.reflect.Field f = Class.forName("com.exiledradio.dtbackport.MangroveRoots").getDeclaredField("GROWING");
            f.setAccessible(true);
            cache = (java.util.Map<Long, List<List<BlockPos>>>) f.get(null);
        } catch (ReflectiveOperationException e) {
            return -1;
        }
        int n = 0;
        synchronized (cache) {
            for (List<List<BlockPos>> arms : cache.values()) {
                for (List<BlockPos> arm : arms) {
                    if (arm.isEmpty() || arm.get(0).distanceSq(at) > 144) {
                        continue;
                    }
                    for (int i = 1; i < arm.size(); i++) {
                        int before = propRadius(world.getBlockState(arm.get(i - 1)), whole, growing, muddy);
                        // A root turned muddy where it reached the mud is ground, whole at any size (vanilla's).
                        int here = propRadius(world.getBlockState(arm.get(i)), whole, growing, null);
                        if (before > 0 && here > before) {
                            n++;
                        }
                    }
                }
            }
        }
        return n;
    }

    private static int propRadius(IBlockState s, Block whole, Block growing, Block muddy) {
        Block b = s.getBlock();
        return b == growing ? rootRadius(s) : b == whole || b == muddy ? 8 : 0;
    }

    private static int rootRadius(IBlockState s) {
        for (net.minecraft.block.properties.IProperty<?> pp : s.getPropertyKeys()) {
            if (pp.getName().equals("radius")) {
                return (Integer) s.getValue(pp);
            }
        }
        return 8;
    }

    @SuppressWarnings("unchecked")
    private void regrow(WorldServer world, BlockPos at, int water, String where) {
        floor(world, at, "wildupdatebackport:mud", water);
        String label = "mangrove arm cut at its " + where + " root (water " + water + ")";
        java.util.Map<Long, List<List<BlockPos>>> cache;
        try {
            java.lang.reflect.Field f = Class.forName("com.exiledradio.dtbackport.MangroveRoots").getDeclaredField("GROWING");
            f.setAccessible(true);
            cache = (java.util.Map<Long, List<List<BlockPos>>>) f.get(null);
        } catch (ReflectiveOperationException e) {
            check(label, false, e);
            return;
        }
        synchronized (cache) {
            cache.clear();
        }
        Species species = TreeRegistry.findSpecies(new ResourceLocation("dtbackport", "mangrove"));
        net.minecraft.item.ItemStack seed = species.getSeedStack(1);
        ((com.ferreusveritas.dynamictrees.items.Seed) seed.getItem()).doPlanting(world, at, null, seed);
        IBlockState sap = world.getBlockState(at);
        if (sap.getBlock() instanceof IGrowable) {
            ((IGrowable) sap.getBlock()).grow(world, new Random(13), at, sap);
        }
        BlockPos root = at.down();
        Block growing = block("dtbackport:mangroveroot");
        // Grown until an arm has 4 growing roots from the trunk.
        List<BlockPos> arm = null;
        int grown = 0;
        for (int pulse = 0; pulse < 400 && arm == null; pulse++) {
            if (pulse % 40 == 0) {
                new com.ferreusveritas.dynamictrees.systems.substances.SubstanceFertilize().setAmount(15).apply(world, root, at);
            }
            TreeHelper.growPulse(world, root);
            synchronized (cache) {
                for (List<List<BlockPos>> arms : cache.values()) {
                    for (List<BlockPos> a : arms) {
                        int n = 0;
                        while (n < a.size() && world.getBlockState(a.get(n)).getBlock() == growing) {
                            n++;
                        }
                        if (n >= 4) {
                            arm = new java.util.ArrayList<BlockPos>(a);
                            grown = n;
                            break;
                        }
                    }
                }
            }
        }
        if (arm == null) {
            check(label + ": an arm to cut", false, "none with 4 growing roots");
            return;
        }
        int cut = where.equals("origin") ? 0 : where.equals("mid") ? grown / 2 : grown - 1;
        BlockPos target = arm.get(cut);
        IBlockState state = world.getBlockState(target);
        net.minecraftforge.common.util.FakePlayer player = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(world);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.world.BlockEvent.BreakEvent(world, target, state, player));
        world.setBlockToAir(target);
        // Modern Dynamic Trees' rule (KEEP_WET): the dry roots past the cut go.
        com.exiledradio.dtbackport.MangroveRootSupport.CutOff mode = com.exiledradio.dtbackport.MangroveRootSupport.cutOff;
        com.exiledradio.dtbackport.MangroveRootSupport.cutOff = com.exiledradio.dtbackport.MangroveRootSupport.CutOff.KEEP_WET;
        try {
            com.exiledradio.dtbackport.MangroveRootSupport.process(world);
        } finally {
            com.exiledradio.dtbackport.MangroveRootSupport.cutOff = mode;
        }
        StringBuilder after = new StringBuilder();
        int[] lost = cutOff(world, at, after, null);
        int left = 0;
        for (int k = cut; k < arm.size(); k++) {
            if (world.getBlockState(arm.get(k)).getBlock() == growing) {
                left++;
            }
        }
        check(label + ": nothing left past the cut", lost[0] == 0 && lost[1] == 0 && left == 0,
                "cut arm step " + cut + " of " + grown + " grown; growing roots left on the arm past the cut " + left + "; " + after);
        // Grown on: each block of the arm from the cut comes back at radius 1, one a pulse, from the trunk out.
        java.util.Map<BlockPos, Integer> firstRadius = new java.util.LinkedHashMap<BlockPos, Integer>();
        int outOfOrder = 0;
        int thick = 0;
        int wholeBack = 0;
        int perPulse = 0;
        Block whole = block("wildupdatebackport:mangrove_roots");
        java.util.Set<BlockPos> stayed = new java.util.HashSet<BlockPos>();
        for (int k = cut; k < arm.size(); k++) {
            Block b = world.getBlockState(arm.get(k)).getBlock();
            if (b == growing || b == whole) {
                stayed.add(arm.get(k)); // whole roots past the cut stay
            }
        }
        for (int pulse = 0; pulse < 60; pulse++) {
            TreeHelper.growPulse(world, root);
            int fresh = 0;
            for (int k = cut; k < arm.size(); k++) {
                BlockPos q = arm.get(k);
                IBlockState s = world.getBlockState(q);
                if ((s.getBlock() == growing || s.getBlock() == whole) && !firstRadius.containsKey(q) && !stayed.contains(q)) {
                    firstRadius.put(q, s.getBlock() == whole ? 8 : rootRadius(s));
                    fresh++;
                    if (s.getBlock() == whole) {
                        wholeBack++;
                    } else if (rootRadius(s) > 1) {
                        thick++;
                    }
                    String before = String.valueOf(world.getBlockState(arm.get(k - 1 < 0 ? 0 : k - 1)).getBlock().getRegistryName());
                    // Muddy roots in the mud before it are not grown back: they stay.
                    if (k > cut && !firstRadius.containsKey(arm.get(k - 1)) && !stayed.contains(arm.get(k - 1)) && !before.contains("mud")) {
                        outOfOrder++;
                    }
                }
            }
            perPulse = Math.max(perPulse, fresh);
        }
        StringBuilder seq = new StringBuilder();
        for (java.util.Map.Entry<BlockPos, Integer> e : firstRadius.entrySet()) {
            seq.append(' ').append(e.getValue());
        }
        String detail = "regrown " + firstRadius.size() + " blocks, radius each came back at:" + seq + "; most in one pulse " + perPulse
                + ", ahead of the block before " + outOfOrder;
        check(label + ": grows back from the cut", firstRadius.containsKey(target), detail);
        check(label + ": each block comes back thin, one a pulse", thick == 0 && wholeBack == 0 && perPulse <= 1 && outOfOrder == 0, detail);
    }

    private int unsupported(WorldServer world, BlockPos at, StringBuilder where) {
        Block surface = block("dtbackport:mangrovesurfaceroot");
        int n = 0;
        for (BlockPos q : BlockPos.getAllInBox(at.add(-20, -8, -20), at.add(20, 14, 20))) {
            if (world.getBlockState(q).getBlock() == surface && !world.getBlockState(q.down()).isNormalCube()) {
                n++;
                if (n <= 6) {
                    where.append(' ').append(q.subtract(at)).append(" over ").append(world.getBlockState(q.down()).getBlock().getRegistryName());
                }
            }
        }
        return n;
    }

    private void ledgeRoots(WorldServer world, BlockPos at, int water, int run, boolean seedGrown) {
        floor(world, at, "wildupdatebackport:mud", water);
        int edge = 2 + run % 5;
        for (BlockPos q : BlockPos.getAllInBox(at.add(-12, -4, -12), at.add(12, -1, 12))) {
            if (Math.max(Math.abs(q.getX() - at.getX()), Math.abs(q.getZ() - at.getZ())) >= edge) {
                world.setBlockState(q, water > 0 && q.getY() - at.getY() < water ? Blocks.WATER.getDefaultState() : Blocks.AIR.getDefaultState(), 2);
            }
        }
        String label = "mangrove on a bank, cliff " + edge + " out, water " + water + (seedGrown ? ", seed grown" : ", generated");
        if (seedGrown) {
            Species species = TreeRegistry.findSpecies(new ResourceLocation("dtbackport", "mangrove"));
            net.minecraft.item.ItemStack seed = species.getSeedStack(1);
            ((com.ferreusveritas.dynamictrees.items.Seed) seed.getItem()).doPlanting(world, at, null, seed);
            IBlockState sap = world.getBlockState(at);
            if (sap.getBlock() instanceof IGrowable) {
                ((IGrowable) sap.getBlock()).grow(world, new Random(17 + run), at, sap);
            }
            for (int pulse = 0; pulse < 400; pulse++) {
                if (pulse % 40 == 0) {
                    new com.ferreusveritas.dynamictrees.systems.substances.SubstanceFertilize().setAmount(15).apply(world, at.down(), at);
                }
                TreeHelper.growPulse(world, at.down());
            }
        } else if (!DynamicTrees.grow(world, at, new Random(run * 71 + 3), "dtbackport:mangrove")) {
            check(label + ": grows", false, "");
            return;
        }
        StringBuilder where = new StringBuilder();
        int n = unsupported(world, at, where);
        StringBuilder sd = new StringBuilder();
        int[] st = surfaceRoots(world, at.down(), sd);
        check(label + ": every surface root on solid ground", n == 0, n + " without:" + where + "; " + sd);
        // Later the ground under the surface roots is carved away without a block update (a lake in a neighbor
        // chunk's population): the roots left without ground go, and the roots they held.
        Block surface = block("dtbackport:mangrovesurfaceroot");
        java.util.List<BlockPos> carved = new java.util.ArrayList<BlockPos>();
        for (BlockPos q : BlockPos.getAllInBox(at.add(-20, -8, -20), at.add(20, 14, 20))) {
            if (world.getBlockState(q).getBlock() == surface && (q.getX() + q.getZ() & 1) == 0) {
                carved.add(q.down().toImmutable());
            }
        }
        for (BlockPos q : carved) {
            world.setBlockState(q, Blocks.AIR.getDefaultState(), 2);
        }
        com.exiledradio.dtbackport.MangroveRootSupport.recheck(world, new net.minecraft.util.math.ChunkPos(at));
        StringBuilder where2 = new StringBuilder();
        int m = unsupported(world, at, where2);
        StringBuilder sd2 = new StringBuilder();
        int[] st2 = surfaceRoots(world, at.down(), sd2);
        check(label + ": surface roots go when their ground is carved away", st[0] == 0 || m == 0 && st2[2] == 0 && st2[3] == 0,
                carved.size() + " carved; " + m + " without:" + where2 + "; before " + sd + "; after " + sd2);
    }

    /** A surface root's neighbors in the root graph: sideways, level or a step up or down. */
    private static java.util.List<BlockPos> rootNeighbors(java.util.Set<BlockPos> all, BlockPos q) {
        java.util.List<BlockPos> out = new java.util.ArrayList<BlockPos>();
        for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.HORIZONTALS) {
            for (int dy = -1; dy <= 1; dy++) {
                BlockPos n = q.offset(f).up(dy);
                if (all.contains(n)) {
                    out.add(n);
                }
            }
        }
        return out;
    }

    /**
     * The look of the surface roots: T splits (a piece whose two thinner neighbors lie opposite each other, across
     * from the thicker one it grows from), the longest straight stretch, turns, and runs that end turned a quarter
     * from where they left the prop root (an L). {T splits, longest straight, turns, runs, L ends}
     */
    private String runForm(WorldServer world, java.util.Set<BlockPos> all, int[] form) {
        Block surface = block("dtbackport:mangrovesurfaceroot");
        com.ferreusveritas.dynamictrees.blocks.BlockSurfaceRoot sr = (com.ferreusveritas.dynamictrees.blocks.BlockSurfaceRoot) surface;
        int tees = 0;
        int longest = 0;
        int turns = 0;
        for (BlockPos q : all) {
            java.util.List<BlockPos> n = rootNeighbors(all, q);
            int r = sr.getRadius(world.getBlockState(q));
            // Thinner neighbors on both sides of one axis, the thicker (or the prop root) on the other: a T.
            for (net.minecraft.util.EnumFacing.Axis axis : new net.minecraft.util.EnumFacing.Axis[] {net.minecraft.util.EnumFacing.Axis.X, net.minecraft.util.EnumFacing.Axis.Z}) {
                boolean plus = false;
                boolean minus = false;
                for (BlockPos m : n) {
                    int d = axis == net.minecraft.util.EnumFacing.Axis.X ? m.getX() - q.getX() : m.getZ() - q.getZ();
                    if (sr.getRadius(world.getBlockState(m)) < r) {
                        plus |= d > 0;
                        minus |= d < 0;
                    }
                }
                if (plus && minus) {
                    boolean across = false;
                    for (BlockPos m : n) {
                        int d = axis == net.minecraft.util.EnumFacing.Axis.X ? m.getX() - q.getX() : m.getZ() - q.getZ();
                        across |= d == 0 && sr.getRadius(world.getBlockState(m)) > r;
                    }
                    for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.HORIZONTALS) {
                        int d = axis == net.minecraft.util.EnumFacing.Axis.X ? f.getXOffset() : f.getZOffset();
                        across |= d == 0 && isPropRoot(world.getBlockState(q.offset(f)).getBlock());
                    }
                    if (across) {
                        tees++;
                    }
                }
            }
            if (n.size() == 2) {
                BlockPos a = n.get(0).subtract(q);
                BlockPos b = n.get(1).subtract(q);
                if (a.getX() * b.getX() + a.getZ() * b.getZ() == 0) {
                    turns++;
                }
            }
            for (net.minecraft.util.EnumFacing f : new net.minecraft.util.EnumFacing[] {net.minecraft.util.EnumFacing.EAST, net.minecraft.util.EnumFacing.SOUTH}) {
                if (all.contains(q.offset(f.getOpposite()))) {
                    continue; // counted from the start of the stretch
                }
                int len = 1;
                while (all.contains(q.offset(f, len))) {
                    len++;
                }
                longest = Math.max(longest, len);
            }
        }
        // Runs: from the piece beside a prop root to the thinnest tip.
        int runs = 0;
        int ells = 0;
        for (BlockPos q : all) {
            net.minecraft.util.EnumFacing from = null;
            for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.HORIZONTALS) {
                if (isPropRoot(world.getBlockState(q.offset(f)).getBlock())) {
                    from = f.getOpposite();
                }
            }
            if (from == null) {
                continue;
            }
            runs++;
            BlockPos c = q;
            BlockPos prev = q.offset(from.getOpposite());
            java.util.Set<BlockPos> seen = new java.util.HashSet<BlockPos>();
            seen.add(c);
            while (true) {
                BlockPos next = null;
                for (BlockPos m : rootNeighbors(all, c)) {
                    if (!seen.contains(m) && (next == null || sr.getRadius(world.getBlockState(m)) > sr.getRadius(world.getBlockState(next)))) {
                        next = m;
                    }
                }
                if (next == null) {
                    break;
                }
                seen.add(next);
                prev = c;
                c = next;
            }
            BlockPos tip = c.subtract(prev);
            if (tip.getX() * from.getXOffset() + tip.getZ() * from.getZOffset() == 0 && !c.equals(q)) {
                ells++;
            }
        }
        form[0] = tees;
        form[1] = longest;
        form[2] = turns;
        form[3] = runs;
        form[4] = ells;
        return "T splits " + tees + ", longest straight stretch " + longest + ", turns " + turns + " in " + runs + " runs, runs ending in an L " + ells;
    }

    /**
     * Each run from the piece beside its prop root down its main run (the thicker way at every fork): blocks, the
     * radius it starts at (its full length, a radius a block), the radius at its tip (1 when it finished).
     * {runs, cut short, average percent of full length, stubs of 2 or fewer blocks from a root 3 or more thick}
     */
    private String runFinish(WorldServer world, java.util.Set<BlockPos> all, int[] fin) {
        com.ferreusveritas.dynamictrees.blocks.BlockSurfaceRoot sr = (com.ferreusveritas.dynamictrees.blocks.BlockSurfaceRoot) block("dtbackport:mangrovesurfaceroot");
        int runs = 0;
        int early = 0;
        int stubs = 0;
        int percent = 0;
        StringBuilder sb = new StringBuilder();
        for (BlockPos q : all) {
            boolean first = false;
            for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.HORIZONTALS) {
                first |= isPropRoot(world.getBlockState(q.offset(f)).getBlock());
            }
            int r1 = sr.getRadius(world.getBlockState(q));
            boolean thickest = true;
            for (BlockPos m : rootNeighbors(all, q)) {
                thickest &= sr.getRadius(world.getBlockState(m)) < r1;
            }
            if (!first || !thickest) {
                continue;
            }
            runs++;
            int len = 1;
            BlockPos c = q;
            java.util.Set<BlockPos> seen = new java.util.HashSet<BlockPos>();
            seen.add(c);
            while (true) {
                BlockPos next = null;
                for (BlockPos m : rootNeighbors(all, c)) {
                    if (!seen.contains(m) && (next == null || sr.getRadius(world.getBlockState(m)) > sr.getRadius(world.getBlockState(next)))) {
                        next = m;
                    }
                }
                if (next == null) {
                    break;
                }
                seen.add(next);
                c = next;
                len++;
            }
            int tip = sr.getRadius(world.getBlockState(c));
            if (tip > 1) {
                early++;
            }
            if (len <= 2 && r1 >= 3) {
                stubs++;
            }
            percent += Math.min(100, len * 100 / r1);
            sb.append(' ').append(len).append('/').append(r1);
        }
        fin[0] = runs;
        fin[1] = early;
        fin[2] = runs == 0 ? 100 : percent / runs;
        fin[3] = stubs;
        return runs + " runs (blocks/full length):" + sb + "; cut short " + early + ", average " + fin[2] + "% of full length, stubs " + stubs;
    }

    /** The pieces down a branch from {@code from} (away from {@code back}), following the root graph. */
    private static int branchLength(java.util.Set<BlockPos> all, BlockPos from, BlockPos back) {
        java.util.Set<BlockPos> seen = new java.util.HashSet<BlockPos>();
        seen.add(back);
        seen.add(from);
        java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<BlockPos>();
        queue.add(from);
        while (!queue.isEmpty()) {
            for (BlockPos m : rootNeighbors(all, queue.poll())) {
                if (seen.add(m)) {
                    queue.add(m);
                }
            }
        }
        return seen.size() - 1;
    }

    /**
     * Every fork (a piece with three root neighbors): its thicker child is the main run, the other the side branch.
     * Even if the side is less than 2 thinner where it leaves, or not shorter. {even forks}
     */
    private String forkBalance(WorldServer world, java.util.Set<BlockPos> all, int[] form) {
        com.ferreusveritas.dynamictrees.blocks.BlockSurfaceRoot sr = (com.ferreusveritas.dynamictrees.blocks.BlockSurfaceRoot) block("dtbackport:mangrovesurfaceroot");
        int even = 0;
        StringBuilder sb = new StringBuilder();
        for (BlockPos q : all) {
            java.util.List<BlockPos> n = rootNeighbors(all, q);
            if (n.size() != 3) {
                continue;
            }
            n.sort((x, y) -> sr.getRadius(world.getBlockState(y)) - sr.getRadius(world.getBlockState(x)));
            BlockPos main = n.get(1);
            BlockPos side = n.get(2);
            int mr = sr.getRadius(world.getBlockState(main));
            int sideR = sr.getRadius(world.getBlockState(side));
            int ml = branchLength(all, main, q);
            int sl = branchLength(all, side, q);
            boolean ok = mr - sideR >= 2 && sl < ml;
            if (!ok) {
                even++;
            }
            sb.append(" [main r").append(mr).append(" x").append(ml).append(" side r").append(sideR).append(" x").append(sl).append(ok ? "" : " EVEN").append(']');
        }
        form[0] = even;
        return "forks:" + (sb.length() == 0 ? " none" : sb.toString()) + "; even " + even;
    }

    private java.util.Set<BlockPos> surfaceAround(WorldServer world, BlockPos at, int r) {
        Block surface = block("dtbackport:mangrovesurfaceroot");
        java.util.Set<BlockPos> all = new java.util.HashSet<BlockPos>();
        for (BlockPos q : BlockPos.getAllInBox(at.add(-r, -6, -r), at.add(r, 14, r))) {
            if (world.getBlockState(q).getBlock() == surface) {
                all.add(q.toImmutable());
            }
        }
        return all;
    }

    /**
     * A patch of swamp: mangroves generated on a grid {@code spacing} apart (a block or two off it), on mud under water:
     * trees per 16 x 16, and surface roots within a block of another tree's roots or wood.
     */
    private void swamp(WorldServer world, BlockPos at, int water, int spacing) {
        floor(world, at, "wildupdatebackport:mud", water);
        Random rand = new Random(spacing * 977L + water);
        java.util.List<BlockPos> trunks = new java.util.ArrayList<BlockPos>();
        for (int gx = -1; gx <= 1; gx++) {
            for (int gz = -1; gz <= 1; gz++) {
                BlockPos t = at.add(gx * spacing + rand.nextInt(3) - 1, 0, gz * spacing + rand.nextInt(3) - 1);
                if (DynamicTrees.grow(world, t, new Random(rand.nextLong()), "dtbackport:mangrove")) {
                    trunks.add(t);
                    // Debug: surface roots beside another surface root that is not one thicker or thinner.
                    java.util.Set<BlockPos> now = surfaceAround(world, at, spacing * 2 + 12);
                    com.ferreusveritas.dynamictrees.blocks.BlockSurfaceRoot dsr = (com.ferreusveritas.dynamictrees.blocks.BlockSurfaceRoot) block("dtbackport:mangrovesurfaceroot");
                    int odd = 0;
                    StringBuilder ow = new StringBuilder();
                    for (BlockPos q : now) {
                        for (BlockPos m : rootNeighbors(now, q)) {
                            int d = dsr.getRadius(world.getBlockState(q)) - dsr.getRadius(world.getBlockState(m));
                            if (d == 0) {
                                odd++;
                                if (odd <= 2) {
                                    ow.append(' ').append(q.subtract(at)).append('~').append(m.subtract(at));
                                }
                            }
                        }
                    }
                    this.out.println("  swamp grow " + trunks.size() + " at " + t.subtract(at) + ": equal-radius neighbors " + odd + ow);
                }
            }
        }
        String label = "mangrove swamp patch, trunks " + spacing + " apart, water " + water;
        // Whose each block is: wood and prop roots the nearest trunk's; a surface root its run's, followed to the
        // thicker end and the prop root it leaves.
        Block surface = block("dtbackport:mangrovesurfaceroot");
        Block muddy = block("wildupdatebackport:muddy_mangrove_roots");
        com.ferreusveritas.dynamictrees.blocks.BlockSurfaceRoot sr = (com.ferreusveritas.dynamictrees.blocks.BlockSurfaceRoot) surface;
        java.util.Set<BlockPos> all = surfaceAround(world, at, spacing * 2 + 12);
        // Prop roots: each tree's from the roots beside its trunk, through roots touching (corners too, as whole ones do).
        this.propOwner = new java.util.HashMap<BlockPos, Integer>();
        java.util.ArrayDeque<BlockPos> pq = new java.util.ArrayDeque<BlockPos>();
        for (int k = 0; k < trunks.size(); k++) {
            BlockPos t = trunks.get(k);
            for (int dy = 0; dy < 16; dy++) {
                if (!TreeHelper.isBranch(world.getBlockState(t.up(dy)))) {
                    continue;
                }
                for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.HORIZONTALS) {
                    BlockPos n = t.up(dy).offset(f);
                    Block nb = world.getBlockState(n).getBlock();
                    if ((isPropRoot(nb) || nb == muddy && world.getBlockState(n.up()).getBlock() != surface) && !this.propOwner.containsKey(n)) {
                        this.propOwner.put(n, k);
                        pq.add(n);
                    }
                }
            }
        }
        while (!pq.isEmpty()) {
            BlockPos c = pq.poll();
            for (BlockPos n : BlockPos.getAllInBox(c.add(-1, -1, -1), c.add(1, 1, 1))) {
                Block nb = world.getBlockState(n).getBlock();
                // Muddy roots under a surface root are that run's (R2), not a prop root's.
                if ((isPropRoot(nb) || nb == muddy && world.getBlockState(n.up()).getBlock() != surface) && !this.propOwner.containsKey(n)) {
                    this.propOwner.put(n.toImmutable(), this.propOwner.get(c));
                    pq.add(n.toImmutable());
                }
            }
        }
        int touching = 0;
        int pieces = all.size();
        StringBuilder where = new StringBuilder();
        for (BlockPos q : all) {
            int mine = runOwner(world, all, sr, q, trunks);
            BlockPos near = null;
            for (BlockPos n : BlockPos.getAllInBox(q.add(-1, -1, -1), q.add(1, 1, 1))) {
                if (n.equals(q)) {
                    continue;
                }
                IBlockState ns = world.getBlockState(n);
                Block nb = ns.getBlock();
                int other = -1;
                if (nb == surface) {
                    other = runOwner(world, all, sr, n.toImmutable(), trunks);
                } else if (nb == muddy && world.getBlockState(n.up()).getBlock() == surface) {
                    other = runOwner(world, all, sr, n.up().toImmutable(), trunks);
                } else if (nb == muddy && n.getY() < q.getY()) {
                    other = -1; // ground under the run's level (R2's muddy roots, left where a root gave way), not a root it meets
                } else if (isPropRoot(nb) || nb == muddy) {
                    Integer o = this.propOwner.get(n);
                    other = o == null ? -1 : o;
                } else if (TreeHelper.isBranch(ns)) {
                    other = nearest(n, trunks);
                }
                if (other >= 0 && mine >= 0 && other != mine) {
                    near = n.toImmutable();
                }
            }
            if (near != null) {
                touching++;
                if (touching <= 5) {
                    where.append(' ').append(q.subtract(at)).append(" by ").append(world.getBlockState(near).getBlock().getRegistryName())
                            .append(' ').append(near.subtract(q)).append(" r").append(sr.getRadius(world.getBlockState(q))).append(" own ").append(mine)
                            .append(" vs ").append(world.getBlockState(near).getBlock() == surface ? runOwner(world, all, sr, near, trunks) : -9)
                            .append(world.getBlockState(near).getBlock() == surface ? " r" + sr.getRadius(world.getBlockState(near)) : "");
                    where.append(" (near's owner ").append(this.propOwner.get(near)).append(", nearest trunk ").append(nearest(near, trunks)).append(')');
                }
            }
        }
        if (touching > 0) {
            // A map of the first meeting: surface root radius (and tree), prop roots P, wood W.
            BlockPos c0 = null;
            for (BlockPos q : all) {
                c0 = c0 == null || q.getX() * 31 + q.getZ() < c0.getX() * 31 + c0.getZ() ? c0 : c0;
            }
            String first = where.length() > 0 ? where.toString() : "";
            for (BlockPos q : all) {
                if (first.contains(q.subtract(at).toString())) {
                    c0 = q;
                    break;
                }
            }
            if (c0 != null) {
                StringBuilder map = new StringBuilder();
                for (int dz = -3; dz <= 3; dz++) {
                    map.append(" |");
                    for (int dx = -3; dx <= 3; dx++) {
                        BlockPos m = c0.add(dx, 0, dz);
                        IBlockState ms = world.getBlockState(m);
                        if (ms.getBlock() == surface) {
                            map.append(sr.getRadius(ms)).append(runOwner(world, all, sr, m, trunks));
                        } else if (isPropRoot(ms.getBlock())) {
                            Integer o = this.propOwner.get(m);
                            map.append('P').append(o == null ? "?" : o.toString());
                        } else if (TreeHelper.isBranch(ms)) {
                            map.append("W").append(nearest(m, trunks));
                        } else {
                            map.append("..");
                        }
                        map.append(' ');
                    }
                }
                this.out.println("  swamp map at " + c0.subtract(at) + ":" + map);
            }
        }
        double area = (2 * spacing + 1) * (2 * spacing + 1) / 256.0D;
        String detail = String.format("%d of 9 trees grown, %.1f trees per 16x16; %d surface roots, %d within a block of another tree's:%s",
                trunks.size(), trunks.size() / area, pieces, touching, where);
        this.out.println("  swamp " + label + ": " + detail);
        int[] fin = new int[4];
        String finished = runFinish(world, all, fin);
        this.out.println("  finish " + label + ": " + finished);
        check(label + ": runs finish (cut short only by another tree)", fin[2] >= 75 && fin[3] <= trunks.size() / 3, finished);
        check(label + ": no tree's roots meet another's", touching == 0, detail);
    }

    /** The swamp check's prop roots, by tree. */
    private java.util.Map<BlockPos, Integer> propOwner;

    private static int nearest(BlockPos p, java.util.List<BlockPos> trunks) {
        int best = -1;
        double d = Double.MAX_VALUE;
        for (int k = 0; k < trunks.size(); k++) {
            BlockPos t = trunks.get(k);
            double e = (p.getX() - t.getX()) * (p.getX() - t.getX()) + (p.getZ() - t.getZ()) * (p.getZ() - t.getZ());
            if (e < d) {
                d = e;
                best = k;
            }
        }
        return best;
    }

    /** The tree a surface root belongs to: up its run to the thickest piece, and the prop root beside that. */
    private int runOwner(WorldServer world, java.util.Set<BlockPos> all, com.ferreusveritas.dynamictrees.blocks.BlockSurfaceRoot sr, BlockPos q,
            java.util.List<BlockPos> trunks) {
        BlockPos c = q;
        for (int guard = 0; guard < 32; guard++) {
            BlockPos up = null;
            int r = sr.getRadius(world.getBlockState(c));
            for (BlockPos m : rootNeighbors(all, c)) {
                if (sr.getRadius(world.getBlockState(m)) > r) {
                    up = m;
                }
            }
            if (up == null) {
                break;
            }
            c = up;
        }
        for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.HORIZONTALS) {
            if (isPropRoot(world.getBlockState(c.offset(f)).getBlock())) {
                Integer o = this.propOwner == null ? null : this.propOwner.get(c.offset(f));
                return o == null ? nearest(c.offset(f), trunks) : o;
            }
        }
        return -1;
    }

    private int[] stageCounts = new int[3];
    private String radii = "";

    /** {logs, radius histogram text}: a tree's wood from its root, radii up the root's column and off it. */
    private String radiiOf(WorldServer world, BlockPos root, int[] count) {
        java.util.Set<BlockPos> wood = new java.util.HashSet<BlockPos>();
        java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<BlockPos>();
        if (TreeHelper.isBranch(world.getBlockState(root.up()))) {
            wood.add(root.up());
            queue.add(root.up());
        }
        while (!queue.isEmpty() && wood.size() < 600) {
            BlockPos q = queue.poll();
            for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.VALUES) {
                BlockPos n = q.offset(f);
                if (!wood.contains(n) && TreeHelper.isBranch(world.getBlockState(n))) {
                    wood.add(n);
                    queue.add(n);
                }
            }
        }
        StringBuilder col = new StringBuilder();
        for (BlockPos q = root.up(); wood.contains(q); q = q.up()) {
            col.append(TreeHelper.getRadius(world, q)).append(',');
        }
        java.util.Map<Integer, Integer> off = new java.util.TreeMap<Integer, Integer>();
        for (BlockPos q : wood) {
            if (q.getX() != root.getX() || q.getZ() != root.getZ()) {
                off.merge(TreeHelper.getRadius(world, q), 1, Integer::sum);
            }
        }
        int far = 0;
        for (BlockPos q : wood) {
            if (q.getY() <= root.getY() + 3) {
                continue;
            }
            boolean leafy = false;
            for (BlockPos n : BlockPos.getAllInBox(q.add(-2, -2, -2), q.add(2, 2, 2))) {
                if (Math.abs(n.getX() - q.getX()) + Math.abs(n.getY() - q.getY()) + Math.abs(n.getZ() - q.getZ()) <= 2 && TreeHelper.isLeaves(world.getBlockState(n))) {
                    leafy = true;
                    break;
                }
            }
            far += leafy ? 0 : 1;
        }
        int lone = loose(world, root.up(), new StringBuilder())[4];
        count[0] = wood.size();
        return wood.size() + " logs, column r[" + col + "] off-column " + off + ", wood more than 2 from a leaf " + far + ", lone leaves " + lone;
    }

    private void trunkTaper(WorldServer world, BlockPos at, int water, int run) {
        for (int k = 0; k < 2; k++) {
            BlockPos a = at.add(0, 0, k * 40);
            floor(world, a, "wildupdatebackport:mud", water);
            String label = "mangrove trunk tapers, no jump (water " + water + ", run " + run + (k == 0 ? ", generated" : ", seed grown") + ")";
            if (k == 0) {
                com.exiledradio.dtbackport.GrowthStages.FORCE.set(1.0F);
                try {
                    DynamicTrees.grow(world, a, new Random(run * 31 + 5), "dtbackport:mangrove");
                } finally {
                    com.exiledradio.dtbackport.GrowthStages.FORCE.remove();
                }
            } else {
                Species species = TreeRegistry.findSpecies(new ResourceLocation("dtbackport", "mangrove"));
                net.minecraft.item.ItemStack seed = species.getSeedStack(1);
                ((com.ferreusveritas.dynamictrees.items.Seed) seed.getItem()).doPlanting(world, a, null, seed);
                IBlockState sap = world.getBlockState(a);
                if (sap.getBlock() instanceof IGrowable) {
                    ((IGrowable) sap.getBlock()).grow(world, new Random(run * 17 + 3), a, sap);
                }
                for (int pulse = 0; pulse < 800; pulse++) {
                    if (pulse % 40 == 0) {
                        new com.ferreusveritas.dynamictrees.systems.substances.SubstanceFertilize().setAmount(15).apply(world, a.down(), a);
                    }
                    TreeHelper.growPulse(world, a.down());
                }
            }
            BlockPos c = a;
            for (int y = 0; y < 12 && !TreeHelper.isBranch(world.getBlockState(c)); y++) {
                c = c.up();
            }
            StringBuilder radii = new StringBuilder();
            int last = -1;
            int worst = 0;
            for (; TreeHelper.isBranch(world.getBlockState(c)); c = c.up()) {
                int r = TreeHelper.getRadius(world, c);
                radii.append(' ').append(r);
                // The step into the top log is Dynamic Trees' own growing tip, kept as it grew.
                if (last >= 0 && TreeHelper.isBranch(world.getBlockState(c.up()))) {
                    worst = Math.max(worst, last - r);
                }
                last = r;
            }
            this.out.println("  taper " + label + ":" + radii);
            check(label, last >= 0 && worst <= 2, "largest drop " + worst + ", radii up the trunk:" + radii);
        }
    }

    private void radiiCompare(WorldServer world, String name, String soil, int water, BlockPos at) {
        float[] stages = {1.0F, 0.6F, 0.3F};
        int[] counts = new int[3];
        for (int k = 0; k < 3; k++) {
            BlockPos a = at.add(0, 0, k * 40);
            floor(world, a, soil, water);
            com.exiledradio.dtbackport.GrowthStages.FORCE.set(stages[k]);
            try {
                DynamicTrees.grow(world, a, new Random(k + 3), "dtbackport:" + name);
            } finally {
                com.exiledradio.dtbackport.GrowthStages.FORCE.remove();
            }
            int[] c = new int[1];
            this.out.println(String.format("  radii %s generated %.1f: %s", name, stages[k], radiiOf(world, a.down(), c)));
            counts[k] = c[0];
        }
        BlockPos s0 = at.add(0, 0, 120);
        floor(world, s0, soil, water);
        Species species = TreeRegistry.findSpecies(new ResourceLocation("dtbackport", name));
        net.minecraft.item.ItemStack seed = species.getSeedStack(1);
        ((com.ferreusveritas.dynamictrees.items.Seed) seed.getItem()).doPlanting(world, s0, null, seed);
        IBlockState sap = world.getBlockState(s0);
        if (sap.getBlock() instanceof IGrowable) {
            ((IGrowable) sap.getBlock()).grow(world, new Random(4), s0, sap);
        }
        boolean[] shown = new boolean[3];
        for (int pulse = 1; pulse <= 900; pulse++) {
            if (pulse % 40 == 1) {
                new com.ferreusveritas.dynamictrees.systems.substances.SubstanceFertilize().setAmount(15).apply(world, s0.down(), s0);
            }
            TreeHelper.growPulse(world, s0.down());
            int[] c = new int[1];
            String r = radiiOf(world, s0.down(), c);
            for (int k = 2; k >= 0; k--) {
                if (!shown[k] && c[0] >= counts[k] * (k == 0 ? 0.7F : 1.0F)) {
                    shown[k] = true;
                    this.out.println("  radii " + name + " seed grown at pulse " + pulse + " (to match " + stages[k] + "): " + r);
                }
            }
        }
        int[] c = new int[1];
        this.out.println("  radii " + name + " seed grown 900 pulses: " + radiiOf(world, s0.down(), c));
    }

    private void look(WorldServer world, int x0, int z0, int r, String family, String staticLog) {
        for (int cx = (x0 - r) >> 4; cx <= (x0 + r) >> 4; cx++) {
            for (int cz = (z0 - r) >> 4; cz <= (z0 + r) >> 4; cz++) {
                world.getChunk(cx, cz);
                world.getChunk(cx + 1, cz);
                world.getChunk(cx, cz + 1);
                world.getChunk(cx + 1, cz + 1);
            }
        }
        Block stat = block(staticLog);
        int staticLogs = 0;
        int dynamicLogs = 0;
        java.util.List<BlockPos> roots = new java.util.ArrayList<BlockPos>();
        java.util.Set<BlockPos> staticAt = new java.util.LinkedHashSet<BlockPos>();
        for (int x = x0 - r; x <= x0 + r; x++) {
            for (int z = z0 - r; z <= z0 + r; z++) {
                for (int y = 50; y < 160; y++) {
                    BlockPos q = new BlockPos(x, y, z);
                    IBlockState st = world.getBlockState(q);
                    Block bl = st.getBlock();
                    if (stat != null && bl == stat) {
                        staticLogs++;
                        if (staticAt.size() < 5 && !world.getBlockState(q.down()).getBlock().equals(stat)) {
                            staticAt.add(q);
                        }
                    } else if (TreeHelper.isBranch(st) && String.valueOf(bl.getRegistryName()).contains(family)) {
                        dynamicLogs++;
                    } else if (TreeHelper.isRooty(st) && String.valueOf(world.getBlockState(q.up()).getBlock().getRegistryName()).contains(family)) {
                        roots.add(q);
                    }
                }
            }
        }
        this.out.println("  look " + family + ": static " + staticLog + " " + staticLogs + " (bases e.g. " + staticAt + "), dynamic " + family + " wood " + dynamicLogs
                + ", dynamic trees " + roots.size());
        check("look " + family + ": no static trees left", staticLogs == 0, staticLogs + " static logs, e.g. " + staticAt);
        int[] kinds = new int[3];
        int odd = 0;
        StringBuilder sb = new StringBuilder();
        for (BlockPos root : roots) {
            Species sp = TreeHelper.getExactSpecies(world, root);
            Set<BlockPos> plan = Trees.plannedLogs(world, root, sp);
            java.util.Set<BlockPos> wood = new java.util.HashSet<BlockPos>();
            java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<BlockPos>();
            queue.add(root.up());
            wood.add(root.up());
            while (!queue.isEmpty() && wood.size() < 600) {
                BlockPos q = queue.poll();
                for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.VALUES) {
                    BlockPos n = q.offset(f);
                    if (!wood.contains(n) && TreeHelper.isBranch(world.getBlockState(n))) {
                        wood.add(n);
                        queue.add(n);
                    }
                }
            }
            int on = 0;
            for (BlockPos q : wood) {
                on += plan != null && plan.contains(q) ? 1 : 0;
            }
            // A generated grown tree has spent soil (its plan is its worldgen one); a younger one grows on.
            IBlockState rs = world.getBlockState(root);
            int life = rs.getBlock() instanceof BlockRooty ? ((BlockRooty) rs.getBlock()).getSoilLife(rs, world, root) : 0;
            float stage = life == 0 || plan == null || plan.isEmpty() ? 1 : on / (float) plan.size();
            int kind = stage >= 0.95F ? 0 : stage >= 0.5F ? 1 : 2;
            kinds[kind]++;
            // Wood more than 2 from a leaf (above the trunk's base), whole-width wood off the trunk's column, leaf clumps.
            int far = 0;
            int whole = 0;
            for (BlockPos q : wood) {
                if (q.getY() <= root.getY() + 3) {
                    continue;
                }
                boolean leafy = false;
                for (BlockPos n : BlockPos.getAllInBox(q.add(-2, -2, -2), q.add(2, 2, 2))) {
                    if (Math.abs(n.getX() - q.getX()) + Math.abs(n.getY() - q.getY()) + Math.abs(n.getZ() - q.getZ()) <= 2 && TreeHelper.isLeaves(world.getBlockState(n))) {
                        leafy = true;
                        break;
                    }
                }
                far += leafy ? 0 : 1;
                if ((q.getX() != root.getX() || q.getZ() != root.getZ()) && TreeHelper.getRadius(world, q) >= 8) {
                    whole++;
                }
            }
            java.util.Set<BlockPos> leaves = new java.util.HashSet<BlockPos>();
            for (BlockPos q : wood) {
                for (BlockPos n : BlockPos.getAllInBox(q.add(-3, -3, -3), q.add(3, 3, 3))) {
                    if (TreeHelper.isLeaves(world.getBlockState(n))) {
                        leaves.add(n.toImmutable());
                    }
                }
            }
            int clumps = 0;
            java.util.Set<BlockPos> seen = new java.util.HashSet<BlockPos>();
            for (BlockPos q : leaves) {
                if (!seen.add(q)) {
                    continue;
                }
                clumps++;
                java.util.ArrayDeque<BlockPos> lq = new java.util.ArrayDeque<BlockPos>();
                lq.add(q);
                while (!lq.isEmpty()) {
                    BlockPos c = lq.poll();
                    for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.VALUES) {
                        BlockPos n = c.offset(f);
                        if (leaves.contains(n) && seen.add(n)) {
                            lq.add(n);
                        }
                    }
                }
            }
            int tips = 0;
            for (BlockPos q : wood) {
                int around = 0;
                for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.VALUES) {
                    around += wood.contains(q.offset(f)) ? 1 : 0;
                }
                tips += around == 1 && q.getY() > root.getY() + 1 ? 1 : 0;
            }
            // Radii: up the root's column, and every log off it.
            StringBuilder col = new StringBuilder();
            for (BlockPos q = root.up(); wood.contains(q); q = q.up()) {
                col.append(TreeHelper.getRadius(world, q)).append(',');
            }
            java.util.Map<Integer, Integer> off = new java.util.TreeMap<Integer, Integer>();
            for (BlockPos q : wood) {
                if (q.getX() != root.getX() || q.getZ() != root.getZ()) {
                    off.merge(TreeHelper.getRadius(world, q), 1, Integer::sum);
                }
            }
            this.radii = "column r[" + col + "] off-column radii " + off;
            int lone = loose(world, root.up(), new StringBuilder())[4];
            this.radii += ", lone leaves " + lone;
            boolean bad = far > 0 || whole > 0 || lone > 0;
            odd += bad ? 1 : 0;
            if (bad || sb.length() < 600) {
                sb.append(String.format(" [%s %.2f: %d logs, %d tips, %d leaf clumps, %d wood far from leaves, %d whole off trunk%s]", root.subtract(new BlockPos(x0, 0, z0)),
                        stage, wood.size(), tips, clumps, far, whole, bad ? " ODD" : "") + " life " + life + " " + this.radii);
            }
        }
        String detail = family + " trees grown " + kinds[0] + ", mid " + kinds[1] + ", young " + kinds[2] + "; odd-looking " + odd + ":" + sb;
        this.out.println("  look " + detail);
        check("look " + family + ": every dynamic tree has leaves by its wood, no whole-width limbs", odd == 0, detail);
    }

    private void tidyTime(WorldServer world, BlockPos origin) {
        String[][] kinds = {{"cherry", "minecraft:grass", "0"}, {"azalea", "minecraft:grass", "0"}, {"redpoplar", "minecraft:grass", "0"},
                {"mangrove", "wildupdatebackport:mud", "1"}, {"paleoak", "minecraft:grass", "0"}};
        java.util.List<BlockPos> roots = new java.util.ArrayList<BlockPos>();
        int n = 0;
        for (int k = 0; k < 60; k++) {
            String[] kind = kinds[k % kinds.length];
            BlockPos at = origin.add((k % 10) * 26, 0, (k / 10) * 26);
            floor(world, at, kind[1], Integer.parseInt(kind[2]));
            if (k < 50) {
                com.exiledradio.dtbackport.GrowthStages.FORCE.set(1.0F);
                try {
                    if (DynamicTrees.grow(world, at, new Random(k), "dtbackport:" + kind[0])) {
                        roots.add(at.down());
                    }
                } finally {
                    com.exiledradio.dtbackport.GrowthStages.FORCE.remove();
                }
            } else {
                Species sp = TreeRegistry.findSpecies(new ResourceLocation("dtbackport", kind[0]));
                net.minecraft.item.ItemStack seed = sp.getSeedStack(1);
                ((com.ferreusveritas.dynamictrees.items.Seed) seed.getItem()).doPlanting(world, at, null, seed);
                IBlockState sap = world.getBlockState(at);
                if (sap.getBlock() instanceof IGrowable) {
                    ((IGrowable) sap.getBlock()).grow(world, new Random(k), at, sap);
                }
                for (int pulse = 0; pulse < 30; pulse++) {
                    TreeHelper.growPulse(world, at.down());
                }
                roots.add(at.down());
            }
        }
        // Growth pulses: every tree, 20 times, the tidy on and off (alternating, twice, to even out warm-up).
        // Three ways, by turns, twice: 0 the tidy now, 1 off, 2 as it was (the whole area every pulse).
        double[] pulseMs = new double[3];
        for (int round = 0; round < 6; round++) {
            int way = round % 3;
            com.exiledradio.dtbackport.GrowthStages.tidyOnGrowth = way != 1;
            com.exiledradio.dtbackport.GrowthStages.tidyEveryPulse = way == 2;
            long t0 = System.nanoTime();
            for (int r = 0; r < 20; r++) {
                for (BlockPos root : roots) {
                    if (r % 10 == 0) {
                        new com.ferreusveritas.dynamictrees.systems.substances.SubstanceFertilize().setAmount(15).apply(world, root, root.up());
                    }
                    TreeHelper.growPulse(world, root);
                }
            }
            pulseMs[way] += (System.nanoTime() - t0) / 1.0E6 / (20.0 * roots.size()) / 2.0;
        }
        // Random ticks as a server gives them: 3 a tick in every 16-cube of the trees' chunks, 400 ticks.
        java.util.Set<Long> chunks = new java.util.HashSet<Long>();
        for (BlockPos root : roots) {
            for (int dx = -16; dx <= 16; dx += 16) {
                for (int dz = -16; dz <= 16; dz += 16) {
                    chunks.add(net.minecraft.util.math.ChunkPos.asLong((root.getX() + dx) >> 4, (root.getZ() + dz) >> 4));
                }
            }
        }
        double[] tickMs = new double[3];
        Random rand = new Random(9);
        for (int round = 0; round < 6; round++) {
            int way = round % 3;
            com.exiledradio.dtbackport.GrowthStages.tidyOnGrowth = way != 1;
            com.exiledradio.dtbackport.GrowthStages.tidyEveryPulse = way == 2;
            long t0 = System.nanoTime();
            for (int tick = 0; tick < 400; tick++) {
                for (long c : chunks) {
                    int cx = (int) (c & 4294967295L);
                    int cz = (int) (c >>> 32);
                    for (int section = 5; section <= 8; section++) {
                        for (int k = 0; k < 3; k++) {
                            BlockPos q = new BlockPos((cx << 4) + rand.nextInt(16), (section << 4) + rand.nextInt(16), (cz << 4) + rand.nextInt(16));
                            IBlockState st = world.getBlockState(q);
                            if (st.getBlock().getTickRandomly()) {
                                st.getBlock().randomTick(world, q, st, rand);
                            }
                        }
                    }
                }
            }
            tickMs[way] += (System.nanoTime() - t0) / 1.0E6 / 400.0 / 2.0;
        }
        com.exiledradio.dtbackport.GrowthStages.tidyOnGrowth = true;
        com.exiledradio.dtbackport.GrowthStages.tidyEveryPulse = false;
        String detail = String.format("%d trees (50 grown, 10 growing) in %d chunks: a growth pulse %.3f ms with the tidy, %.3f ms without (tidy %.3f ms a pulse), "
                + "%.3f ms with the old every-pulse tidy; random ticks a tick %.3f ms with, %.3f without, %.3f with the old", roots.size(), chunks.size(),
                pulseMs[0], pulseMs[1], pulseMs[0] - pulseMs[1], pulseMs[2], tickMs[0], tickMs[1], tickMs[2]);
        this.out.println("  tidytime " + detail);
        check("the leaf and moss tidy costs under 0.1 ms a growth pulse", pulseMs[0] - pulseMs[1] < 0.1, detail);
    }

    /** Leaves (of any tree kind) joined to no wood through leaves, and hanging moss with nothing above, near a tree. */
    private int[] loose(WorldServer world, BlockPos at, StringBuilder where) {
        java.util.Set<BlockPos> wood = new java.util.HashSet<BlockPos>();
        java.util.Set<BlockPos> leaves = new java.util.HashSet<BlockPos>();
        Block moss = block("trickytrialsbackport:pale_hanging_moss");
        int strays = 0;
        for (BlockPos q : BlockPos.getAllInBox(at.add(-12, -2, -12), at.add(12, 34, 12))) {
            IBlockState st = world.getBlockState(q);
            if (TreeHelper.isBranch(st)) {
                wood.add(q.toImmutable());
            } else if (st.getBlock() instanceof net.minecraft.block.BlockLeaves || TreeHelper.isLeaves(st)) {
                leaves.add(q.toImmutable());
            } else if (moss != null && st.getBlock() == moss) {
                IBlockState up = world.getBlockState(q.up());
                if (up.getBlock() != moss && !TreeHelper.isLeaves(up) && !TreeHelper.isBranch(up) && !up.isNormalCube()) {
                    strays++;
                    if (strays <= 3) {
                        where.append(" moss").append(q.subtract(at)).append(" under ").append(up.getBlock().getRegistryName());
                    }
                }
            }
        }
        java.util.Set<BlockPos> held = new java.util.HashSet<BlockPos>();
        java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<BlockPos>();
        for (BlockPos q : leaves) {
            for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.VALUES) {
                if (wood.contains(q.offset(f)) && held.add(q)) {
                    queue.add(q);
                }
            }
        }
        while (!queue.isEmpty()) {
            BlockPos q = queue.poll();
            for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.VALUES) {
                BlockPos n = q.offset(f);
                if (leaves.contains(n) && held.add(n)) {
                    queue.add(n);
                }
            }
        }
        int unheld = 0;
        for (BlockPos q : leaves) {
            if (!held.contains(q) && Math.abs(q.getX() - at.getX()) <= 10 && Math.abs(q.getZ() - at.getZ()) <= 10) {
                unheld++;
                if (unheld <= 3) {
                    where.append(' ').append(q.subtract(at));
                }
            }
        }
        // A lone leaf: one with at most one leaf beside it, not part of a cluster.
        int lone = 0;
        for (BlockPos q : leaves) {
            if (Math.abs(q.getX() - at.getX()) > 10 || Math.abs(q.getZ() - at.getZ()) > 10) {
                continue;
            }
            int n = 0;
            for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.VALUES) {
                n += leaves.contains(q.offset(f)) ? 1 : 0;
            }
            lone += n <= 1 ? 1 : 0;
        }
        return new int[] {unheld, strays, wood.size(), leaves.size(), lone};
    }

    /** Logs at radius 8 or more off the trunk's column: a whole-block limb. */
    private static int wholeLimbs(WorldServer world, BlockPos at) {
        int n = 0;
        for (BlockPos q : BlockPos.getAllInBox(at.add(-12, 1, -12), at.add(12, 34, 12))) {
            IBlockState st = world.getBlockState(q);
            // Above the trunk's base (where a low fork's limbs may start thick, as Dynamic Trees' own do).
            if (TreeHelper.isBranch(st) && (q.getX() != at.getX() || q.getZ() != at.getZ()) && q.getY() > at.getY() + 2 && TreeHelper.getRadius(world, q) >= 8) {
                n++;
            }
        }
        return n;
    }

    @SuppressWarnings("unchecked")
    private void audit(WorldServer world, String name, String soil, int water, BlockPos at) {
        Species species = TreeRegistry.findSpecies(new ResourceLocation("dtbackport", name));
        BlockPos root = at.down();
        String id = "dtbackport:" + name;
        boolean planned = Trees.plannedLogs(world, root, species) != null;
        // Generated (grown).
        floor(world, at, soil, water);
        com.exiledradio.dtbackport.GrowthStages.FORCE.set(1.0F);
        boolean made;
        try {
            made = DynamicTrees.grow(world, at, new Random(name.hashCode()), id);
        } finally {
            com.exiledradio.dtbackport.GrowthStages.FORCE.remove();
        }
        StringBuilder w = new StringBuilder();
        int[] g = loose(world, at, w);
        int gWhole = wholeLimbs(world, at);
        age(world, root, 3);
        StringBuilder w2 = new StringBuilder();
        int[] ga = loose(world, at, w2);
        String gd = "generated " + (made ? "" : "(none) ") + g[2] + " logs " + g[3] + " leaves: lone leaves " + g[4] + ", unheld " + g[0] + w + ", stray moss " + g[1]
                + ", whole limbs " + gWhole + "; after leaf ageing unheld " + ga[0] + w2 + ", stray moss " + ga[1];
        this.out.println("  audit " + name + " " + gd);
        check("audit " + name + " generated: no leaf or moss off its tree", made && g[0] == 0 && g[1] == 0 && ga[0] == 0 && ga[1] == 0, gd);
        check("audit " + name + " generated: no whole-block limbs", gWhole == 0, gd);
        check("audit " + name + " generated: no lone leaf blocks", g[4] == 0, gd);
        if (name.equals("azalea")) {
            check("audit azalea generated flowers about one leaf in four", flowering(world, at) >= 15 && flowering(world, at) <= 35, flowering(world, at) + "%");
        }
        // Seed grown, pulse by pulse.
        BlockPos at2 = at.add(0, 0, 40);
        BlockPos root2 = at2.down();
        floor(world, at2, soil, water);
        net.minecraft.item.ItemStack seed = species.getSeedStack(1);
        if (seed.isEmpty() || !(seed.getItem() instanceof com.ferreusveritas.dynamictrees.items.Seed)) {
            this.out.println("  audit " + name + ": no seed");
            return;
        }
        ((com.ferreusveritas.dynamictrees.items.Seed) seed.getItem()).doPlanting(world, at2, null, seed);
        IBlockState sap = world.getBlockState(at2);
        if (sap.getBlock() instanceof IGrowable) {
            ((IGrowable) sap.getBlock()).grow(world, new Random(2), at2, sap);
        }
        // The species that grew there (a seed can grow another of its family's species, by biome).
        Species grownAs = TreeHelper.getExactSpecies(world, root2);
        if (grownAs != null && grownAs != Species.NULLSPECIES) {
            species = grownAs;
        }
        Set<BlockPos> plan = Trees.plannedLogs(world, root2, species);
        int lastLogs = 0;
        int maxJump = 0;
        int full = -1;
        int looseStages = 0;
        int peakLogs = 0;
        for (int pulse = 1; pulse <= 900; pulse++) {
            if (pulse % 40 == 1) {
                new com.ferreusveritas.dynamictrees.systems.substances.SubstanceFertilize().setAmount(15).apply(world, root2, at2);
            }
            TreeHelper.growPulse(world, root2);
            if (pulse % 10 == 0) {
                int logs = 0;
                int onPlan = 0;
                for (BlockPos q : BlockPos.getAllInBox(at2.add(-12, 0, -12), at2.add(12, 34, 12))) {
                    if (TreeHelper.isBranch(world.getBlockState(q))) {
                        logs++;
                        onPlan += plan != null && plan.contains(q) ? 1 : 0;
                    }
                }
                maxJump = Math.max(maxJump, logs - lastLogs);
                lastLogs = logs;
                peakLogs = Math.max(peakLogs, logs);
                if (full < 0 && plan != null && onPlan >= plan.size()) {
                    full = pulse;
                }
                if (loose(world, at2, new StringBuilder())[0] > 0) {
                    looseStages++;
                }
            }
        }
        StringBuilder w3 = new StringBuilder();
        int[] sg = loose(world, at2, w3);
        int sWhole = wholeLimbs(world, at2);
        String sd = "seed grown 900 pulses: " + sg[2] + " logs" + (plan == null ? "" : " of plan " + plan.size()) + ", whole plan by pulse " + full
                + ", most new logs in 10 pulses " + maxJump + " of " + peakLogs + ", checks with unheld leaves " + looseStages + " of 90, unheld now "
                + sg[0] + w3 + ", stray moss " + sg[1] + ", whole limbs " + sWhole + ", lone leaves " + sg[4];
        this.out.println("  audit " + name + " " + sd);
        check("audit " + name + " seed grown: leaves held at every stage", looseStages == 0 && sg[0] == 0 && sg[1] == 0, sd);
        check("audit " + name + " seed grown: no whole-block limbs", sWhole == 0, sd);
        check("audit " + name + " seed grown: no lone leaf blocks", sg[4] == 0, sd);
        // Gradual: Dynamic Trees' pulse model (a block a growing tip a pulse); the most logs in 10 pulses is in the line.
        if (planned) {
            check("audit " + name + " seed grown: grows all of its plan", full > 0, sd);
        }
        if (name.equals("azalea")) {
            check("audit azalea seed grown flowers about one leaf in four", flowering(world, at2) >= 15 && flowering(world, at2) <= 35, flowering(world, at2) + "%");
        }
        // The plan after a relog: the species' plan cache dropped, laid out again.
        if (planned) {
            try {
                Class<?> cls = Class.forName("com.exiledradio.dtbackport.BackportSpecies");
                java.lang.reflect.Field f = cls.getDeclaredField("plans");
                f.setAccessible(true);
                ((java.util.Map<Long, ?>) f.get(species)).clear();
            } catch (ReflectiveOperationException e) {
                check("audit " + name + " plan cache", false, e);
            }
            Set<BlockPos> again = Trees.plannedLogs(world, root2, species);
            check("audit " + name + " the same plan after a relog", again != null && again.equals(plan), (again == null ? 0 : again.size()) + " vs " + plan.size());
        }
        // A limb cut: everything beyond it goes, and it grows back thin from the cut.
        if (planned && plan != null) {
            BlockPos cut = null;
            int best = 0;
            for (BlockPos q : plan) {
                if (q.getX() == at2.getX() && q.getZ() == at2.getZ() || !TreeHelper.isBranch(world.getBlockState(q))) {
                    continue;
                }
                // A limb log beside the trunk's column, carrying the most.
                int beyond = 0;
                for (BlockPos o : plan) {
                    beyond += Math.abs(o.getX() - at2.getX()) + Math.abs(o.getZ() - at2.getZ()) > Math.abs(q.getX() - at2.getX()) + Math.abs(q.getZ() - at2.getZ()) ? 1 : 0;
                }
                if (Math.abs(q.getX() - at2.getX()) + Math.abs(q.getZ() - at2.getZ()) == 1 && beyond > best) {
                    best = beyond;
                    cut = q;
                }
            }
            if (cut != null) {
                IBlockState cs = world.getBlockState(cut);
                ((com.ferreusveritas.dynamictrees.blocks.BlockBranch) cs.getBlock()).destroyBranchFromNode(world, cut, net.minecraft.util.EnumFacing.DOWN, false);
                world.setBlockToAir(cut);
                // Wood no longer joined to the trunk, and leaves held by none.
                java.util.Set<BlockPos> reached = new java.util.HashSet<BlockPos>();
                java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<BlockPos>();
                reached.add(at2);
                queue.add(at2);
                while (!queue.isEmpty()) {
                    BlockPos q = queue.poll();
                    for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.VALUES) {
                        BlockPos n = q.offset(f);
                        if (TreeHelper.isBranch(world.getBlockState(n)) && reached.add(n)) {
                            queue.add(n);
                        }
                    }
                }
                int adrift = 0;
                for (BlockPos q : BlockPos.getAllInBox(at2.add(-12, 0, -12), at2.add(12, 34, 12))) {
                    if (TreeHelper.isBranch(world.getBlockState(q)) && !reached.contains(q)) {
                        adrift++;
                    }
                }
                int[] lc = loose(world, at2, new StringBuilder());
                int firstRadius = -1;
                int back = -1;
                for (int pulse = 1; pulse <= 600; pulse++) {
                    if (pulse % 40 == 1) {
                        new com.ferreusveritas.dynamictrees.systems.substances.SubstanceFertilize().setAmount(15).apply(world, root2, at2);
                    }
                    TreeHelper.growPulse(world, root2);
                    if (firstRadius < 0 && TreeHelper.isBranch(world.getBlockState(cut))) {
                        firstRadius = TreeHelper.getRadius(world, cut);
                    }
                    if (back < 0 && pulse % 10 == 0) {
                        int on = 0;
                        for (BlockPos q : plan) {
                            on += TreeHelper.isBranch(world.getBlockState(q)) ? 1 : 0;
                        }
                        if (on >= plan.size()) {
                            back = pulse;
                        }
                    }
                }
                String cd = "cut a limb carrying " + best + ": wood left adrift " + adrift + ", leaves held by none " + lc[0] + "; it came back at radius " + firstRadius
                        + ", whole plan again by pulse " + back;
                this.out.println("  audit " + name + " " + cd);
                check("audit " + name + " a cut limb takes all beyond it", adrift == 0 && lc[0] == 0, cd);
                check("audit " + name + " a cut limb grows back thin, to its plan", firstRadius >= 1 && firstRadius <= 2 && back > 0, cd);
            }
        }
    }

    /** Flowering azalea leaves as a share of the azalea's leaves near a tree, percent. */
    private int flowering(WorldServer world, BlockPos at) {
        int leaves = 0;
        int flower = 0;
        for (BlockPos q : BlockPos.getAllInBox(at.add(-10, 0, -10), at.add(10, 20, 10))) {
            IBlockState st = world.getBlockState(q);
            if (st.getBlock() instanceof com.ferreusveritas.dynamictrees.blocks.BlockDynamicLeaves) {
                String props = String.valueOf(((com.ferreusveritas.dynamictrees.blocks.BlockDynamicLeaves) st.getBlock()).getProperties(st).getPrimitiveLeaves().getBlock().getRegistryName());
                if (props.contains("azalea")) {
                    leaves++;
                    flower += props.contains("flowering") ? 1 : 0;
                }
            }
        }
        return leaves == 0 ? -1 : flower * 100 / leaves;
    }

    private void stage(WorldServer world, String name, String soil, int water, BlockPos at, int k) {
        floor(world, at, soil, water);
        Species species = TreeRegistry.findSpecies(new ResourceLocation("dtbackport", name));
        int radius = 2 + k % 7;
        com.exiledradio.dtbackport.GrowthStages.LAST.remove();
        boolean made = species.generate(world, at.down(), world.getBiome(at), new Random(k * 7919L + name.hashCode()), radius,
                com.ferreusveritas.dynamictrees.util.SafeChunkBounds.ANY);
        Float stage = com.exiledradio.dtbackport.GrowthStages.LAST.get();
        BlockPos root = at.down();
        if (made && stage == null && TreeHelper.isBranch(world.getBlockState(at))) {
            // Dynamic Trees' own generation (the pale oak's, as its dark oak): sized by Dynamic Trees by the circle.
            int n = 0;
            for (BlockPos q : BlockPos.getAllInBox(at.add(-10, -2, -10), at.add(10, 30, 10))) {
                n += TreeHelper.isBranch(world.getBlockState(q)) ? 1 : 0;
            }
            this.out.println("  stage " + name + " radius " + radius + ": Dynamic Trees' own generation, " + n + " logs, base radius "
                    + TreeHelper.getRadius(world, at));
            return;
        }
        if (!made || stage == null || !TreeHelper.isBranch(world.getBlockState(at))) {
            this.out.println("  stage " + name + " radius " + radius + ": not generated");
            return;
        }
        int kind = stage >= 1.0F ? 0 : stage >= 0.5F ? 1 : 2;
        this.stageCounts[kind]++;
        if (kind == 0) {
            return;
        }
        String label = name + " generated " + (kind == 1 ? "mid" : "young") + String.format(" (%.2f, radius %d)", stage, radius);
        int decor = 0;
        for (BlockPos q : BlockPos.getAllInBox(at.add(-10, -1, -10), at.add(10, 30, 10))) {
            String bid = String.valueOf(world.getBlockState(q).getBlock().getRegistryName());
            // A mangrove's moss carpets lie on its whole roots (vanilla's root placer), not a grown tree's decorations.
            decor += bid.endsWith("shelf_mushroom") || bid.endsWith("leaf_litter") || bid.endsWith("pale_hanging_moss")
                    || bid.endsWith("moss_carpet") && !name.contains("mangrove") ? 1 : 0;
        }
        check(label + ": no grown tree's decorations", decor == 0, decor + " decoration blocks");

        // Wood and leaves: every leaf held by wood (Dynamic Trees' hydration reach), every tip in leaves.
        Set<BlockPos> plan = Trees.plannedLogs(world, root, species);
        int logs = 0;
        int bareTips = 0;
        int loose = 0;
        java.util.Set<BlockPos> leaves = new java.util.HashSet<BlockPos>();
        java.util.Set<BlockPos> wood = new java.util.HashSet<BlockPos>();
        for (BlockPos q : BlockPos.getAllInBox(at.add(-10, -2, -10), at.add(10, 30, 10))) {
            IBlockState st = world.getBlockState(q);
            if (TreeHelper.isBranch(st)) {
                wood.add(q.toImmutable());
            } else if (st.getBlock() instanceof net.minecraft.block.BlockLeaves || st.getBlock() instanceof com.ferreusveritas.dynamictrees.blocks.BlockDynamicLeaves) {
                leaves.add(q.toImmutable());
            }
        }
        logs = wood.size();
        for (BlockPos q : wood) {
            int branchNeighbors = 0;
            boolean leafy = false;
            for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.VALUES) {
                branchNeighbors += wood.contains(q.offset(f)) ? 1 : 0;
                leafy |= leaves.contains(q.offset(f));
            }
            if (branchNeighbors == 1 && q.getY() > at.getY() + 1 && !leafy) {
                bareTips++;
            }
        }
        java.util.Map<BlockPos, Integer> reach = new java.util.HashMap<BlockPos, Integer>();
        java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<BlockPos>();
        for (BlockPos q : leaves) {
            for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.VALUES) {
                if (wood.contains(q.offset(f)) && !reach.containsKey(q)) {
                    reach.put(q, 1);
                    queue.add(q);
                }
            }
        }
        while (!queue.isEmpty()) {
            BlockPos q = queue.poll();
            for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.VALUES) {
                BlockPos n = q.offset(f);
                if (leaves.contains(n) && !reach.containsKey(n)) {
                    reach.put(n, reach.get(q) + 1);
                    queue.add(n);
                }
            }
        }
        int far = 0;
        StringBuilder looseAt = new StringBuilder();
        for (BlockPos q : leaves) {
            Integer d = reach.get(q);
            if (d == null) {
                loose++;
                if (loose <= 4) {
                    looseAt.append(' ').append(q.subtract(at)).append('=').append(world.getBlockState(q).getBlock().getRegistryName());
                }
            } else if (d > 6) {
                far++;
            }
        }
        int onPlan = 0;
        for (BlockPos q : wood) {
            onPlan += plan != null && plan.contains(q) ? 1 : 0;
        }
        String detail = "logs " + logs + " (plan " + (plan == null ? 0 : plan.size()) + ", on plan " + onPlan + "), leaves " + leaves.size()
                + ", bare tips " + bareTips + ", leaves joined to no wood " + loose + looseAt + ", more than 6 leaves from wood " + far;
        this.out.println("  stage " + label + ": " + detail);
        check(label + ": wood on its plan, leaves on its tips, none loose", logs > 0 && logs - onPlan <= 3 && bareTips == 0 && loose == 0 && !leaves.isEmpty(), detail);
        if (name.contains("mangrove")) {
            StringBuilder sd = new StringBuilder();
            int[] sr = surfaceRoots(world, root, sd);
            StringBuilder cd = new StringBuilder();
            int[] co = cutOff(world, at, cd, null);
            check(label + ": roots valid", sr[2] == 0 && sr[3] == 0 && co[0] == 0 && co[1] == 0, sd + "; " + cd + "; growing roots " + growingRoots(world, at));
        }
        // Grown on: it reaches its plan.
        for (int pulse = 0; pulse < 900; pulse++) {
            if (pulse % 40 == 0) {
                new com.ferreusveritas.dynamictrees.systems.substances.SubstanceFertilize().setAmount(15).apply(world, root, at);
            }
            TreeHelper.growPulse(world, root);
        }
        int after = 0;
        int off = 0;
        for (BlockPos q : BlockPos.getAllInBox(at.add(-10, -2, -10), at.add(10, 30, 10))) {
            if (TreeHelper.isBranch(world.getBlockState(q))) {
                if (plan != null && plan.contains(q)) {
                    after++;
                } else {
                    off++;
                }
            }
        }
        StringBuilder missing = new StringBuilder();
        int shown = 0;
        for (BlockPos q : plan == null ? java.util.Collections.<BlockPos>emptySet() : plan) {
            if (!TreeHelper.isBranch(world.getBlockState(q)) && shown++ < 4) {
                missing.append(' ').append(q.subtract(at)).append('=').append(world.getBlockState(q).getBlock().getRegistryName());
                // What is around it: branches (radius) beside it, 26 around.
                missing.append(" [");
                for (BlockPos n : BlockPos.getAllInBox(q.add(-1, -1, -1), q.add(1, 1, 1))) {
                    IBlockState ns = world.getBlockState(n);
                    if (TreeHelper.isBranch(ns)) {
                        missing.append(n.subtract(q)).append("r").append(TreeHelper.getRadius(world, n)).append(plan.contains(n) ? "p" : "x").append(' ');
                    }
                }
                missing.append(']');
            }
        }
        String grown = "grown on 900 pulses: " + after + " of " + (plan == null ? 0 : plan.size()) + " planned logs, " + off + " off the plan; missing" + missing
                + "; soil life " + world.getBlockState(root);
        this.out.println("  stage " + label + ": " + grown);
        if (plan != null && after < plan.size()) {
            // The same spot, grown from a seed instead: the same plan, so the same limbs if the plan is the cause.
            floor(world, at, soil, water);
            net.minecraft.item.ItemStack seed = species.getSeedStack(1);
            ((com.ferreusveritas.dynamictrees.items.Seed) seed.getItem()).doPlanting(world, at, null, seed);
            IBlockState sap = world.getBlockState(at);
            if (sap.getBlock() instanceof IGrowable) {
                ((IGrowable) sap.getBlock()).grow(world, new Random(1), at, sap);
            }
            for (int pulse = 0; pulse < 900; pulse++) {
                if (pulse % 40 == 0) {
                    new com.ferreusveritas.dynamictrees.systems.substances.SubstanceFertilize().setAmount(15).apply(world, root, at);
                }
                TreeHelper.growPulse(world, root);
            }
            int seeded = 0;
            StringBuilder sm = new StringBuilder();
            for (BlockPos q : plan) {
                if (TreeHelper.isBranch(world.getBlockState(q))) {
                    seeded++;
                } else if (sm.length() < 200) {
                    sm.append(' ').append(q.subtract(at));
                }
            }
            this.out.println("  stage " + label + ": the same spot seed grown 900 pulses: " + seeded + " of " + plan.size() + ", missing" + sm);
        }
        // Off the plan: the joints a limb leaves thick wood with (limbJoints), as on any grown tree.
        check(label + ": grows on to its plan", plan != null && after == plan.size() && off <= 3, grown);
    }

    private void propagule(WorldServer world, BlockPos at) {
        floor(world, at, "minecraft:grass", 0);
        Block prop = block("wildupdatebackport:mangrove_propagule");
        IBlockState hanging = prop.getDefaultState();
        for (net.minecraft.block.properties.IProperty<?> pr : hanging.getPropertyKeys()) {
            if (pr.getName().equals("hanging")) {
                hanging = withValue(hanging, pr, "true");
            } else if (pr.getName().equals("age")) {
                hanging = withValue(hanging, pr, "4");
            }
        }
        BlockPos leaf = at.up(5);
        world.setBlockState(leaf, block("wildupdatebackport:mangrove_leaves").getDefaultState(), 2);
        world.setBlockState(leaf.down(), hanging, 2);
        for (net.minecraft.entity.item.EntityItem e : world.getEntitiesWithinAABB(net.minecraft.entity.item.EntityItem.class,
                new net.minecraft.util.math.AxisAlignedBB(at).grow(8))) {
            e.setDead();
        }
        world.destroyBlock(leaf.down(), true);
        String got = "";
        boolean seed = false;
        for (net.minecraft.entity.item.EntityItem e : world.getEntitiesWithinAABB(net.minecraft.entity.item.EntityItem.class,
                new net.minecraft.util.math.AxisAlignedBB(at).grow(8))) {
            got += " " + e.getItem().getItem().getRegistryName();
            seed |= e.getItem().getItem().getRegistryName().toString().equals("dtbackport:mangroveseed");
        }
        check("a broken hanging propagule drops the dynamic mangrove's seed", seed, got);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static IBlockState withValue(IBlockState state, net.minecraft.block.properties.IProperty p, String value) {
        com.google.common.base.Optional v = p.parseValue(value);
        return v.isPresent() ? state.withProperty(p, (Comparable) v.get()) : state;
    }

    private void grove(WorldServer world, String name, String soil, int spacing, BlockPos at) {
        // A floor wide enough for the grove.
        for (int cx = -5; cx <= 5; cx++) {
            for (int cz = -5; cz <= 5; cz++) {
                world.getChunk((at.getX() >> 4) + cx, (at.getZ() >> 4) + cz);
            }
        }
        IBlockState soilState = block(soil).getDefaultState();
        int half = spacing * 2 + 10;
        for (BlockPos p : BlockPos.getAllInBoxMutable(at.add(-half, -2, -half), at.add(half, 30, half))) {
            int dy = p.getY() - at.getY();
            world.setBlockState(p, dy < -1 ? Blocks.STONE.getDefaultState() : dy == -1 ? soilState : Blocks.AIR.getDefaultState(), 2);
        }
        Random rand = new Random(name.hashCode());
        int stubs = 0;
        int trees = 0;
        StringBuilder sb = new StringBuilder();
        for (int gx = -2; gx <= 2; gx++) {
            for (int gz = -2; gz <= 2; gz++) {
                BlockPos t0 = at.add(gx * spacing + rand.nextInt(3) - 1, 0, gz * spacing + rand.nextInt(3) - 1);
                if (!DynamicTrees.grow(world, t0, rand, "dtbackport:" + name)) {
                    sb.append(" x");
                    continue;
                }
                trees++;
                // A dark oak's mound lifts its root a block.
                BlockPos t = TreeHelper.isBranch(world.getBlockState(t0)) || !TreeHelper.isBranch(world.getBlockState(t0.up())) ? t0 : t0.up();
                // This tree's own branches: those connected to its trunk.
                java.util.Set<BlockPos> mine = new java.util.HashSet<BlockPos>();
                java.util.ArrayDeque<BlockPos> q = new java.util.ArrayDeque<BlockPos>();
                q.add(t);
                while (!q.isEmpty()) {
                    BlockPos b = q.poll();
                    if (!mine.add(b)) {
                        continue;
                    }
                    for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.VALUES) {
                        BlockPos n = b.offset(f);
                        if (!mine.contains(n) && n.getY() >= t.getY() && TreeHelper.isBranch(world.getBlockState(n))) {
                            q.add(n);
                        }
                    }
                }
                mine.remove(t);
                if (!TreeHelper.isBranch(world.getBlockState(t))) {
                    mine.clear();
                }
                int top = 0;
                for (BlockPos b : mine) {
                    top = Math.max(top, b.getY() - t.getY());
                }
                // A stub: the trunk's top block has no branch above or beside it.
                BlockPos up = t;
                while (TreeHelper.isBranch(world.getBlockState(up.up()))) {
                    up = up.up();
                }
                int around = 0;
                for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.HORIZONTALS) {
                    around += TreeHelper.isBranch(world.getBlockState(up.offset(f))) ? 1 : 0;
                }
                IBlockState topState = world.getBlockState(up);
                int r = TreeHelper.isBranch(topState) ? TreeHelper.getTreePart(topState).getRadius(topState) : 0;
                boolean stub = around == 0 && r >= 6;
                stubs += stub ? 1 : 0;
                sb.append(' ').append(mine.size()).append('/').append(top).append(stub ? "S" : "");
            }
        }
        this.out.println("  grove " + name + " spacing " + spacing + ": branches/top per tree" + sb);
        check("grove " + name + " spacing " + spacing + ": no trunk ends as a thick stub", stubs == 0, stubs + " of " + trees);
    }

    // --- the creaking heart ---------------------------------------------------------------------------

    private BlockPos heart;
    private boolean cutAtHeart;
    private BlockPos silkHeart;
    private BlockPos creakingAt;
    private int xpBefore;
    private net.minecraftforge.common.util.FakePlayer near;

    private static int blockLight(WorldServer world, BlockPos p) {
        return world.getLightFor(net.minecraft.world.EnumSkyBlock.BLOCK, p);
    }

    private static int count(WorldServer world, BlockPos h, String item) {
        int n = 0;
        for (net.minecraft.entity.item.EntityItem e : world.getEntitiesWithinAABB(net.minecraft.entity.item.EntityItem.class,
                new net.minecraft.util.math.AxisAlignedBB(h).grow(16))) {
            if (e.getItem().getItem().getRegistryName().getPath().equals(item)) {
                n += e.getItem().getCount();
            }
        }
        return n;
    }

    private static void clearDrops(WorldServer world, BlockPos h) {
        for (net.minecraft.entity.Entity e : world.getEntitiesWithinAABB(net.minecraft.entity.Entity.class,
                new net.minecraft.util.math.AxisAlignedBB(h).grow(16))) {
            if (e instanceof net.minecraft.entity.item.EntityItem || e instanceof net.minecraft.entity.item.EntityXPOrb) {
                e.setDead();
            }
        }
    }

    /** Experience from a felled heart: its orbs still lying there plus what the fake player near it picked up. */
    private int xp(WorldServer world, BlockPos h) {
        int n = this.near.experienceTotal - this.xpBefore;
        for (net.minecraft.entity.item.EntityXPOrb e : world.getEntitiesWithinAABB(net.minecraft.entity.item.EntityXPOrb.class,
                new net.minecraft.util.math.AxisAlignedBB(h).grow(16))) {
            n += e.getXpValue();
        }
        return n;
    }

    /** Fells the tree under {@code h} from its lowest trunk block, as an axe does, by {@code who} holding {@code axe}. */
    private static void fell(WorldServer world, BlockPos h, net.minecraftforge.common.util.FakePlayer who, net.minecraft.item.ItemStack axe) {
        BlockPos trunk = h.down();
        while (TreeHelper.isBranch(world.getBlockState(trunk.down()))) {
            trunk = trunk.down();
        }
        IBlockState st = world.getBlockState(trunk);
        who.setHeldItem(net.minecraft.util.EnumHand.MAIN_HAND, axe);
        ((com.ferreusveritas.dynamictrees.blocks.BlockBranch) st.getBlock()).futureBreak(st, world, trunk, who);
    }

    private BlockPos growCreaking(WorldServer world, BlockPos at) {
        floor(world, at, "minecraft:grass", 0);
        DynamicTrees.grow(world, at, new Random(5), "dtbackport:creakingpaleoak");
        BlockPos found = null;
        for (BlockPos p : BlockPos.getAllInBox(at.add(-3, 0, -3), at.add(3, 12, 3))) {
            Block b = world.getBlockState(p).getBlock();
            if (b.getRegistryName() != null && b.getRegistryName().getPath().startsWith("creakingheart")) {
                found = p.toImmutable();
            }
        }
        return found;
    }

    private static int resinFaces(net.minecraft.block.state.IBlockState s) {
        int n = 0;
        for (net.minecraft.block.properties.IProperty<?> prop : s.getPropertyKeys()) {
            if (prop.getValueClass() == Boolean.class && Boolean.TRUE.equals(s.getValue(prop))) {
                n++;
            }
        }
        return n;
    }

    /** A dynamic creaking pale oak's heart, awake; its creaking hurt 6 times: resin on the bark of its tree near the heart. */
    private void resin(WorldServer world, BlockPos at, int run) {
        floor(world, at, "minecraft:grass", 0);
        boolean grown = DynamicTrees.grow(world, at, new Random(5 + run * 31), "dtbackport:creakingpaleoak");
        BlockPos heart = null;
        for (BlockPos p : BlockPos.getAllInBox(at.add(-3, 0, -3), at.add(3, 14, 3))) {
            Block b = world.getBlockState(p).getBlock();
            if (b.getRegistryName() != null && b.getRegistryName().getPath().startsWith("creakingheart")) {
                heart = p.toImmutable();
            }
        }
        if (!grown || heart == null) {
            check("resin " + run + ": a creaking pale oak with its heart", false, grown + " " + heart);
            return;
        }
        net.minecraft.block.state.IBlockState hs = world.getBlockState(heart);
        net.minecraft.tileentity.TileEntity tile = world.getTileEntity(heart);
        world.setBlockState(heart, ((com.exiledradio.trickytrialsbackport.palegarden.CreakingHeartHost) hs.getBlock())
                .withHeartState(hs, com.exiledradio.trickytrialsbackport.palegarden.BlockCreakingHeart.State.AWAKE), 2);
        if (world.getTileEntity(heart) == null && tile != null) {
            tile.validate();
            world.setTileEntity(heart, tile);
        }
        StringBuilder column = new StringBuilder();
        for (int dy = -6; dy <= 8; dy++) {
            net.minecraft.block.state.IBlockState c = world.getBlockState(heart.up(dy));
            column.append(TreeHelper.isBranch(c) ? String.valueOf(TreeHelper.getBranch(c).getRadius(c)) : "-").append(dy == 0 ? "H " : " ");
        }
        int wholeLogs = 0;
        for (BlockPos q : BlockPos.getAllInBox(heart.add(-8, -8, -8), heart.add(8, 8, 8))) {
            net.minecraft.block.state.IBlockState c = world.getBlockState(q);
            wholeLogs += TreeHelper.isBranch(c) && TreeHelper.getBranch(c).getRadius(c) == 8 ? 1 : 0;
        }
        this.out.println("  resin " + run + " trunk from 6 below the heart: " + column + "; whole logs within 8: " + wholeLogs
                + "; tile " + world.getTileEntity(heart) + "; " + world.getBlockState(heart));
        Block clump = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("trickytrialsbackport", "resin_clump"));
        int placed = 0;
        int calls = 6;
        for (int k = 0; k < calls; k++) {
            placed += com.exiledradio.trickytrialsbackport.resin.ResinSpread.creakingHurt(world.getTileEntity(heart));
        }
        int faces = 0, floating = 0, far = 0;
        StringBuilder bad = new StringBuilder();
        StringBuilder insets = new StringBuilder();
        for (BlockPos p : BlockPos.getAllInBox(heart.add(-10, -10, -10), heart.add(10, 10, 10))) {
            net.minecraft.block.state.IBlockState s = world.getBlockState(p);
            if (s.getBlock() != clump) {
                continue;
            }
            faces += Integer.bitCount(com.exiledradio.trickytrialsbackport.resin.BlockResinClump.faces(s));
            this.out.println("    clump " + p + " " + s);
            far = Math.max(far, Math.abs(p.getX() - heart.getX()) + Math.abs(p.getY() - heart.getY()) + Math.abs(p.getZ() - heart.getZ()));
            for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.VALUES) {
                if (!com.exiledradio.trickytrialsbackport.resin.BlockResinClump.has(com.exiledradio.trickytrialsbackport.resin.BlockResinClump.faces(s), f)) {
                    continue;
                }
                net.minecraft.block.state.IBlockState w = world.getBlockState(p.offset(f));
                boolean held = (TreeHelper.isBranch(w) || w.getBlock() instanceof com.ferreusveritas.dynamictrees.blocks.BlockTrunkShell)
                        && com.exiledradio.trickytrialsbackport.resin.BlockResinClump.supported(world, p, f);
                int inset = com.exiledradio.trickytrialsbackport.resin.BlockResinClump.inset(world, p, f);
                insets.append(' ').append(inset);
                if (!held) {
                    floating++;
                    if (bad.length() < 200) bad.append(' ').append(p.subtract(heart)).append(' ').append(f).append(' ').append(w);
                }
            }
        }
        check("resin " + run + ": a hurt creaking grows 2-3 resin a time on its dynamic pale oak", placed >= 2 * calls && placed <= 3 * calls && faces == placed,
                placed + " placed in " + calls + " hurts, " + faces + " faces, furthest " + far + " from the heart");
        check("resin " + run + ": every resin face on the tree's bark (a whole log, or a thick trunk's side, drawn flush)", floating == 0,
                floating + bad.toString() + "; insets px:" + insets);
        check("resin " + run + ": as near the heart as vanilla's (walk of 2)", far <= 4, "furthest " + far);
    }

    /** A vanilla creaking heart between pale oak logs, awake, hurt 3 times: resin on the logs as in 1.21.4. */
    private void vanillaResin(WorldServer world, BlockPos at) {
        floor(world, at, "minecraft:grass", 0);
        Block log = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("trickytrialsbackport", "pale_oak_log"));
        Block heartBlock = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("trickytrialsbackport", "creaking_heart"));
        for (int y = 0; y < 5; y++) {
            for (BlockPos q : new BlockPos[] {at.up(y), at.up(y).east(), at.up(y).south(), at.up(y).south().east()}) {
                world.setBlockState(q, log.getDefaultState(), 2);
            }
        }
        BlockPos h = at.up(2);
        world.setBlockState(h, heartBlock.getDefaultState(), 2);
        net.minecraft.block.state.IBlockState hs = world.getBlockState(h);
        world.setBlockState(h, ((com.exiledradio.trickytrialsbackport.palegarden.CreakingHeartHost) hs.getBlock())
                .withHeartState(hs, com.exiledradio.trickytrialsbackport.palegarden.BlockCreakingHeart.State.AWAKE), 2);
        if (world.getTileEntity(h) == null) {
            world.setTileEntity(h, new com.exiledradio.trickytrialsbackport.palegarden.TileCreakingHeart());
        }
        int placed = 0;
        for (int k = 0; k < 3; k++) {
            placed += com.exiledradio.trickytrialsbackport.resin.ResinSpread.creakingHurt(world.getTileEntity(h));
        }
        check("resin: a vanilla heart's creaking still grows 2-3 resin a time on pale oak logs", placed >= 6 && placed <= 9,
                placed + " placed in 3 hurts; heart " + world.getBlockState(h));
    }

    private void creakingSetup(WorldServer world, BlockPos at) {
        floor(world, at, "minecraft:grass", 0);
        boolean grown = DynamicTrees.grow(world, at, new Random(5), "dtbackport:creakingpaleoak");
        check("creaking pale oak generates", grown, "");
        BlockPos found = null;
        for (BlockPos p : BlockPos.getAllInBox(at.add(-3, 0, -3), at.add(3, 12, 3))) {
            Block b = world.getBlockState(p).getBlock();
            if (b.getRegistryName() != null && b.getRegistryName().getPath().startsWith("creakingheart")) {
                found = p.toImmutable();
            }
        }
        net.minecraft.tileentity.TileEntity tile = found == null ? null : world.getTileEntity(found);
        check("creaking pale oak has a heart in its trunk", found != null
                && tile instanceof com.exiledradio.trickytrialsbackport.palegarden.TileCreakingHeart
                && ((com.exiledradio.trickytrialsbackport.palegarden.TileCreakingHeart) tile).isNatural()
                && TreeHelper.isBranch(world.getBlockState(found.up())), found + " " + (found == null ? null : world.getBlockState(found)) + " " + tile);
        if (found == null) {
            return;
        }
        this.heart = found;
        this.creakingAt = at;
        // Night, monsters on, and a player 6 blocks off (no real player on this server).
        world.setWorldTime(18000);
        world.getWorldInfo().setDifficulty(net.minecraft.world.EnumDifficulty.NORMAL);
        this.near = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(world);
        this.near.setPosition(found.getX() + 6.5, found.getY() - 2, found.getZ() + 0.5);
        world.playerEntities.add(this.near);
    }

    private void creakingTick(WorldServer world, int t) {
        if (this.heart == null && this.silkHeart == null) {
            return;
        }
        BlockPos h = this.heart;
        if (t == 40) {
            Block b = world.getBlockState(h).getBlock();
            check("heart is awake at night", b.getRegistryName().getPath().equals("creakingheartawakebranch"), world.getBlockState(h));
            // Tricky Trials' glow (paleGarden.creakingHeartGlow, on by default).
            check("the awake heart gives light 6", blockLight(world, h) == 6, blockLight(world, h));
        }
        if (t == 300) {
            List<com.exiledradio.trickytrialsbackport.creaking.EntityCreaking> c = world.getEntitiesWithinAABB(
                    com.exiledradio.trickytrialsbackport.creaking.EntityCreaking.class, new net.minecraft.util.math.AxisAlignedBB(h).grow(32));
            net.minecraft.tileentity.TileEntity tile = world.getTileEntity(h);
            check("heart spawns its creaking", !c.isEmpty(), c.size() + " creaking, heart tile " + tile);
            check("the creaking is linked to the heart", tile != null
                    && com.exiledradio.trickytrialsbackport.creaking.CreakingHeartHook.creaking(tile) != null, "");
            // Items already lying here (a reused test world) are not this tree's.
            clearDrops(world, h);
            // Fell the tree from its trunk with a plain axe: vanilla's heart broken without Silk Touch.
            this.xpBefore = this.near.experienceTotal;
            if (this.cutAtHeart) {
                IBlockState hs = world.getBlockState(h);
                this.near.setHeldItem(net.minecraft.util.EnumHand.MAIN_HAND, new net.minecraft.item.ItemStack(net.minecraft.init.Items.DIAMOND_AXE));
                this.out.println("  cutting at the heart " + h + " " + hs);
                this.out.flush();
                ((com.ferreusveritas.dynamictrees.blocks.BlockBranch) hs.getBlock()).futureBreak(hs, world, h, this.near);
                this.out.println("  cut done; at the heart now " + world.getBlockState(h) + ", below " + world.getBlockState(h.down()));
                this.out.flush();
            } else {
                fell(world, h, this.near, new net.minecraft.item.ItemStack(net.minecraft.init.Items.DIAMOND_AXE));
            }
        }
        if (t == 340) {
            int hearts = count(world, h, "creaking_heart");
            int resin = count(world, h, "resin_clump");
            check("felled without Silk Touch: no heart", hearts == 0, hearts);
            check("felled without Silk Touch: 1-3 resin clumps", resin >= 1 && resin <= 3, resin);
            check("a heart the tree grew gives 20-24 experience", xp(world, h) >= 20 && xp(world, h) <= 24, xp(world, h));
            check("no light left where the heart was", blockLight(world, h) == 0, blockLight(world, h));
            List<com.exiledradio.trickytrialsbackport.creaking.EntityCreaking> c = world.getEntitiesWithinAABB(
                    com.exiledradio.trickytrialsbackport.creaking.EntityCreaking.class, new net.minecraft.util.math.AxisAlignedBB(h).grow(40));
            boolean gone = true;
            for (com.exiledradio.trickytrialsbackport.creaking.EntityCreaking e : c) {
                gone &= e.isDead || e.getHealth() <= 0;
            }
            check("its creaking goes with the heart", gone, c.size() + " left");
            this.heart = null;
            // A second heart tree by day, for the dawn and dusk light and the Silk Touch drop.
            world.setWorldTime(6000);
            this.silkHeart = growCreaking(world, this.creakingAt.add(0, 0, 40));
            check("second creaking pale oak has a heart", this.silkHeart != null, "");
            if (this.silkHeart != null) {
                check("placed by day: the heart is dormant", world.getBlockState(this.silkHeart).getBlock().getRegistryName().getPath()
                        .equals("creakingheartbranch"), world.getBlockState(this.silkHeart));
                check("a dormant heart gives no light", blockLight(world, this.silkHeart) == 0, blockLight(world, this.silkHeart));
                world.setWorldTime(13000);
            }
        }
        if (this.silkHeart == null) {
            return;
        }
        BlockPos s = this.silkHeart;
        if (t == 400) {
            check("at dusk it wakes", world.getBlockState(s).getBlock().getRegistryName().getPath().equals("creakingheartawakebranch"),
                    world.getBlockState(s));
            check("at dusk it lights up", blockLight(world, s) == 6, blockLight(world, s));
            world.setWorldTime(23500);
        }
        if (t == 460) {
            check("at dawn it sleeps", world.getBlockState(s).getBlock().getRegistryName().getPath().equals("creakingheartbranch"),
                    world.getBlockState(s));
            check("at dawn its light goes out", blockLight(world, s) == 0, blockLight(world, s));
            clearDrops(world, s);
            net.minecraft.item.ItemStack silk = new net.minecraft.item.ItemStack(net.minecraft.init.Items.DIAMOND_AXE);
            silk.addEnchantment(net.minecraft.init.Enchantments.SILK_TOUCH, 1);
            this.near.setPosition(s.getX() + 6.5, s.getY() - 2, s.getZ() + 0.5);
            this.xpBefore = this.near.experienceTotal;
            fell(world, s, this.near, silk);
        }
        if (t == 500) {
            check("felled with Silk Touch: the heart", count(world, s, "creaking_heart") == 1, count(world, s, "creaking_heart"));
            check("felled with Silk Touch: no resin", count(world, s, "resin_clump") == 0, count(world, s, "resin_clump"));
            check("with Silk Touch it still gives experience", xp(world, s) >= 20 && xp(world, s) <= 24, xp(world, s));
            world.playerEntities.remove(this.near);
            this.silkHeart = null;
        }
    }

    private void potionTick() {
        WorldServer world = DimensionManager.getWorld(0);
        int t = this.potionTick++;
        creakingTick(world, t);
        for (Object[] tree : this.potions) {
            BlockPos root = (BlockPos) tree[0];
            String name = (String) tree[1];
            IBlockState rooty = world.getBlockState(root);
            if (t % 24 == 0 && TreeHelper.isRooty(rooty)) {
                if (t % 600 == 0 && t > 0 && t <= 1200) {
                    new com.ferreusveritas.dynamictrees.systems.substances.SubstanceFertilize().setAmount(15).apply(world, root, root.up());
                }
                if (rooty.getValue(BlockRooty.LIFE) > 0) {
                    TreeHelper.growPulse(world, root);
                }
            }
            // Random ticks as a player nearby would give them (no player here): randomTickSpeed 12 over the tree's box.
            Random rand = world.rand;
            for (int k = 0; k < 70; k++) {
                BlockPos p = root.add(rand.nextInt(25) - 12, rand.nextInt(37), rand.nextInt(25) - 12);
                IBlockState st = world.getBlockState(p);
                if (st.getBlock().getTickRandomly()) {
                    st.getBlock().randomTick(world, p, st, rand);
                }
            }
            if (t == 700 && (Boolean) tree[3]) {
                // Dynamic Trees oak leaves against the grown canopy, as where a Dynamic Trees oak's crown meets it.
                IBlockState oakLeaf = TreeRegistry.findSpecies(new ResourceLocation("dynamictrees", "oak")).getLeavesProperties().getDynamicLeavesState(4);
                int placed = 0;
                for (BlockPos p : BlockPos.getAllInBox(root.add(-12, 1, -12), root.add(12, 30, 12))) {
                    if (placed < 8 && world.isAirBlock(p) && world.getBlockState(p.down()).getBlock()
                            instanceof com.ferreusveritas.dynamictrees.blocks.BlockDynamicLeaves && rand.nextInt(6) == 0) {
                        world.setBlockState(p.toImmutable(), oakLeaf, 2);
                        placed++;
                    }
                }
                this.out.println("  " + name + " tick 700: placed " + placed + " oak leaves");
            }
            if (t % 12 == 0) {
                String now = leafCensus(world, root) + " falling " + world.getEntitiesWithinAABB(
                        com.ferreusveritas.dynamictrees.entities.EntityFallingTree.class, new net.minecraft.util.math.AxisAlignedBB(root).grow(16, 40, 16)).size()
                        + " species " + TreeHelper.getExactSpecies(world, root.up()).getRegistryName();
                if (!now.equals(tree[2])) {
                    this.out.println("  " + name + " tick " + t + " life " + (TreeHelper.isRooty(rooty) ? rooty.getValue(BlockRooty.LIFE) : -1) + ": " + now);
                    this.out.flush();
                    tree[2] = now;
                }
            }
        }
        if (t == 2300) {
            // Fell each tree as a player with an axe does, then count what drops.
            net.minecraftforge.common.util.FakePlayer player = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(world);
            player.setHeldItem(net.minecraft.util.EnumHand.MAIN_HAND, new net.minecraft.item.ItemStack(net.minecraft.init.Items.DIAMOND_AXE));
            for (Object[] tree : this.potions) {
                BlockPos trunk = ((BlockPos) tree[0]).up();
                net.minecraft.util.math.AxisAlignedBB box = new net.minecraft.util.math.AxisAlignedBB(trunk).grow(16, 40, 16);
                int before = world.getEntitiesWithinAABB(com.ferreusveritas.dynamictrees.entities.EntityFallingTree.class, box).size();
                IBlockState st = world.getBlockState(trunk);
                player.setPosition(trunk.getX() + 0.5, trunk.getY(), trunk.getZ() + 2.5);
                java.util.Set<Integer> old = new java.util.HashSet<Integer>();
                for (com.ferreusveritas.dynamictrees.entities.EntityFallingTree e : world.getEntities(
                        com.ferreusveritas.dynamictrees.entities.EntityFallingTree.class, x -> true)) {
                    old.add(e.getEntityId());
                }
                boolean chopped = TreeHelper.isBranch(st);
                if (chopped) {
                    // What FutureBreak does a tick after the axe breaks the trunk.
                    ((com.ferreusveritas.dynamictrees.blocks.BlockBranch) st.getBlock()).futureBreak(st, world, trunk, player);
                }
                for (com.ferreusveritas.dynamictrees.entities.EntityFallingTree e : world.getEntities(
                        com.ferreusveritas.dynamictrees.entities.EntityFallingTree.class, x -> !old.contains(x.getEntityId()))) {
                    java.util.Map<String, Integer> payload = new java.util.TreeMap<String, Integer>();
                    for (net.minecraft.item.ItemStack it : e.getPayload()) {
                        payload.merge(it.getItem().getRegistryName().toString(), it.getCount(), Integer::sum);
                    }
                    check(tree[1] + " felled tree carries its logs", payload.keySet().stream().anyMatch(k -> k.endsWith("_log") || k.equals("minecraft:log")),
                            payload + " wood volume " + e.getDestroyData().woodVolume);
                }
                this.out.println("  " + tree[1] + " chopped " + chopped);
            }
        }
        if (t >= (this.potions.isEmpty() ? (this.creakingAt != null ? 540 : 400) : 2400)) {
            this.potionTick = -2;
            for (Object[] tree : this.potions) {
                String last = (String) tree[2];
                String name = (String) tree[1];
                int kinds = last.substring(0, last.indexOf('}') + 1).split(",").length;
                check(name + " potion-grown tree keeps its leaves", name.startsWith("azalea") ? !last.contains("cherry") : kinds == 1, last);
            }
            this.out.println("DONE pass=" + this.pass + " fail=" + this.fail);
            this.out.close();
            this.dump.close();
            FMLCommonHandler.instance().getMinecraftServerInstance().initiateShutdown();
        }
    }

    private static String leafCensus(WorldServer world, BlockPos root) {
        java.util.Map<String, Integer> n = new java.util.TreeMap<String, Integer>();
        for (BlockPos p : BlockPos.getAllInBox(root.add(-12, 0, -12), root.add(12, 36, 12))) {
            IBlockState s = world.getBlockState(p);
            if (s.getBlock() instanceof com.ferreusveritas.dynamictrees.blocks.BlockDynamicLeaves) {
                IBlockState prim = ((com.ferreusveritas.dynamictrees.blocks.BlockDynamicLeaves) s.getBlock()).getProperties(s).getPrimitiveLeaves();
                String k = s.getBlock().getRegistryName().getPath() + "/t" + s.getValue(com.ferreusveritas.dynamictrees.blocks.BlockDynamicLeaves.TREE)
                        + "=" + prim.getBlock().getRegistryName().getPath();
                n.merge(k, 1, Integer::sum);
            }
        }
        // Mangrove roots: growing ones by radius, whole and muddy ones.
        java.util.Map<String, Integer> r = new java.util.TreeMap<String, Integer>();
        for (BlockPos p : BlockPos.getAllInBox(root.add(-12, -6, -12), root.add(12, 12, 12))) {
            IBlockState s = world.getBlockState(p);
            String path = s.getBlock().getRegistryName() == null ? "" : s.getBlock().getRegistryName().getPath();
            if (path.equals("mangroveroot")) {
                r.merge("r" + s.getBlock().getMetaFromState(s), 1, Integer::sum);
            } else if (path.equals("mangrove_roots") || path.equals("muddy_mangrove_roots")) {
                r.merge(path, 1, Integer::sum);
            }
        }
        return n.toString() + (r.isEmpty() ? "" : " roots " + r);
    }

    private void generated(WorldServer world, String name, String soil, int water, BlockPos at, int run) {
        floor(world, at, soil, water);
        this.water = water;
        String id = name.contains(":") ? name : "dtbackport:" + name;
        boolean grown = DynamicTrees.grow(world, at, new Random(run * 17 + name.hashCode()), id);
        check(name + " generates through Core's DynamicTrees.grow (run " + run + ")", grown, "");
        if (grown) {
            Species species = TreeRegistry.findSpecies(new ResourceLocation(id));
            report(world, name + " generated", species, at.down(), "");
            if (name.contains("mangrove")) {
                fellSurface(world, name + " generated", at);
            }
        }
    }

    /** The water depth of the tree being reported (0: dry ground). */
    private int water;

    /**
     * The mangrove's surface roots (dtbackport:mangrovesurfaceroot) around a tree: count, radii, in water, and whether
     * each would stay by Dynamic Trees' rule (a thicker root, or a prop root, beside it) and each run starts at a prop
     * root. {count, wet, unheld, runs not from a prop root}
     */
    private int[] surfaceRoots(WorldServer world, BlockPos root, StringBuilder detail) {
        Block surface = block("dtbackport:mangrovesurfaceroot");
        java.util.Set<BlockPos> all = new java.util.HashSet<BlockPos>();
        java.util.Map<Integer, Integer> radii = new java.util.TreeMap<Integer, Integer>();
        int wet = 0;
        for (BlockPos p : BlockPos.getAllInBox(root.add(-16, -6, -16), root.add(16, 8, 16))) {
            IBlockState s = world.getBlockState(p);
            if (surface != null && s.getBlock() == surface) {
                all.add(p.toImmutable());
                radii.merge(((com.ferreusveritas.dynamictrees.blocks.BlockSurfaceRoot) surface).getRadius(s), 1, Integer::sum);
                if (com.exiledradio.backportcore.waterlog.Waterlogging.hasWater(world, p)) {
                    wet++;
                }
            }
        }
        int unheld = 0;
        for (BlockPos p : all) {
            int r = ((com.ferreusveritas.dynamictrees.blocks.BlockSurfaceRoot) surface).getRadius(world.getBlockState(p));
            boolean held = false;
            for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.HORIZONTALS) {
                for (int dy = -1; dy <= 1 && !held; dy++) {
                    BlockPos n = p.offset(f).up(dy);
                    IBlockState ns = world.getBlockState(n);
                    if (ns.getBlock() == surface) {
                        held = ((com.ferreusveritas.dynamictrees.blocks.BlockSurfaceRoot) surface).getRadius(ns) > r;
                    } else if (dy == 0 && isPropRoot(ns.getBlock())) {
                        held = true;
                    }
                }
            }
            if (!held) {
                unheld++;
            }
        }
        // Runs: surface roots joined to each other (sideways, a step up or down); each must touch a prop root.
        int stray = 0;
        int runs = 0;
        java.util.Set<BlockPos> seen = new java.util.HashSet<BlockPos>();
        for (BlockPos start : all) {
            if (!seen.add(start)) {
                continue;
            }
            runs++;
            boolean anchored = false;
            java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<BlockPos>();
            queue.add(start);
            while (!queue.isEmpty()) {
                BlockPos p = queue.poll();
                for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.HORIZONTALS) {
                    anchored |= isPropRoot(world.getBlockState(p.offset(f)).getBlock());
                    for (int dy = -1; dy <= 1; dy++) {
                        BlockPos n = p.offset(f).up(dy);
                        if (all.contains(n) && seen.add(n)) {
                            queue.add(n);
                        }
                    }
                }
            }
            if (!anchored) {
                stray++;
            }
        }
        detail.append("surface roots ").append(all.size()).append(" in ").append(runs).append(" runs, radii ").append(radii)
                .append(", in water ").append(wet).append(", unheld ").append(unheld).append(", runs not from a prop root ").append(stray);
        return new int[] {all.size(), wet, unheld, stray};
    }

    private static boolean origin(IBlockState state) {
        for (net.minecraft.block.properties.IProperty<?> p : state.getPropertyKeys()) {
            if (p.getName().equals("origin")) {
                return Boolean.TRUE.equals(state.getValue(p));
            }
        }
        return false;
    }

    private static boolean isPropRoot(Block b) {
        String id = b.getRegistryName() == null ? "" : b.getRegistryName().toString();
        return id.equals("dtbackport:mangroveroot") || id.equals("wildupdatebackport:mangrove_roots");
    }

    /** A generated mangrove felled at the base: its surface roots stay (its prop roots are whole), as the dark oak's do. */
    private void fellSurface(WorldServer world, String label, BlockPos at) {
        StringBuilder before = new StringBuilder();
        int[] b = surfaceRoots(world, at.down(), before);
        IBlockState base = world.getBlockState(at);
        if (!(base.getBlock() instanceof com.ferreusveritas.dynamictrees.blocks.BlockBranch)) {
            check(label + " felled: surface roots stay", false, "no trunk at " + at + ": " + base);
            return;
        }
        ((com.ferreusveritas.dynamictrees.blocks.BlockBranch) base.getBlock()).destroyBranchFromNode(world, at, net.minecraft.util.EnumFacing.DOWN, false);
        world.setBlockToAir(at);
        // Every surface root asked whether it stays, as a neighbor change would.
        Block surface = block("dtbackport:mangrovesurfaceroot");
        for (BlockPos p : BlockPos.getAllInBox(at.add(-16, -7, -16), at.add(16, 7, 16))) {
            IBlockState s = world.getBlockState(p);
            if (s.getBlock() == surface) {
                s.neighborChanged(world, p.toImmutable(), Blocks.AIR, p.toImmutable());
            }
        }
        StringBuilder after = new StringBuilder();
        int[] a = surfaceRoots(world, at.down(), after);
        check(label + " felled: surface roots stay", a[0] == b[0] && a[2] == 0, before + " -> " + after);
    }

    private void report(WorldServer world, String label, Species species, BlockPos root, String extra) {
        Set<BlockPos> plan = Trees.plannedLogs(world, root, species);
        if (plan != null && label.endsWith("grown")) {
            StringBuilder sb = new StringBuilder("  plan:");
            for (BlockPos p : plan) {
                sb.append(' ').append(p.getX() - root.getX()).append(',').append(p.getY() - root.getY()).append(',').append(p.getZ() - root.getZ());
            }
            sb.append(" | logs:");
            int n = 0;
            for (BlockPos p : BlockPos.getAllInBox(root.add(-12, 0, -12), root.add(12, 36, 12))) {
                if (TreeHelper.isBranch(world.getBlockState(p)) && n++ < 40) {
                    sb.append(' ').append(p.getX() - root.getX()).append(',').append(p.getY() - root.getY()).append(',').append(p.getZ() - root.getZ());
                }
            }
            this.out.println(sb);
        }
        int branches = 0;
        int inPlan = 0;
        int leaves = 0;
        int roots = 0;
        int muddy = 0;
        int topY = 0;
        double topX = 0;
        double topZ = 0;
        int topCount = 0;
        int minX = 99, maxX = -99, minZ = 99, maxZ = -99, maxY = 0;
        this.dump.println("TREE " + label + " " + extra);
        {
            // Shape: radius by height band (base, middle, crown), the radius histogram, and the share of leaves boxed in by
            // leaves and wood on all six sides (Dynamic Trees' canopies are hollow, so few are).
            java.util.Map<Integer, Integer> radii = new java.util.TreeMap<Integer, Integer>();
            int leavesAll = 0;
            int inner = 0;
            int base = 0;
            for (BlockPos p : BlockPos.getAllInBox(root.add(-12, 1, -12), root.add(12, 36, 12))) {
                IBlockState s = world.getBlockState(p);
                if (TreeHelper.isBranch(s)) {
                    int r = TreeHelper.getTreePart(s).getRadius(s);
                    radii.merge(r, 1, Integer::sum);
                    if (p.equals(root.up())) {
                        base = r;
                    }
                } else if (TreeHelper.isLeaves(s)) {
                    leavesAll++;
                    boolean boxed = true;
                    for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.VALUES) {
                        IBlockState n = world.getBlockState(p.offset(f));
                        boxed &= TreeHelper.isLeaves(n) || TreeHelper.isBranch(n);
                    }
                    if (boxed) {
                        inner++;
                    }
                }
            }
            this.out.println("  shape " + label + ": base radius " + base + ", radii " + radii + ", leaves " + leavesAll
                    + ", boxed-in " + (leavesAll == 0 ? 0 : 100 * inner / leavesAll) + "%");
        }
        for (BlockPos p : BlockPos.getAllInBox(root.add(-12, -4, -12), root.add(12, 36, 12))) {
            IBlockState s = world.getBlockState(p);
            Block b = s.getBlock();
            String path = b.getRegistryName() == null ? "" : b.getRegistryName().getPath();
            char c = 0;
            if (TreeHelper.isBranch(s) && p.getY() > root.getY()) {
                c = 'B';
                branches++;
                if (plan != null && plan.contains(p)) {
                    inPlan++;
                }
                int dy = p.getY() - root.getY();
                if (dy > topY) {
                    topY = dy;
                }
            } else if (TreeHelper.isLeaves(s)) {
                c = s.getMaterial() == Material.LEAVES && path.startsWith("leaves") ? 'L' : 'L';
                leaves++;
                minX = Math.min(minX, p.getX() - root.getX());
                maxX = Math.max(maxX, p.getX() - root.getX());
                minZ = Math.min(minZ, p.getZ() - root.getZ());
                maxZ = Math.max(maxZ, p.getZ() - root.getZ());
                maxY = Math.max(maxY, p.getY() - root.getY());
            } else if (path.equals("mangrove_roots")) {
                c = 'R';
                roots++;
            } else if (path.equals("muddy_mangrove_roots")) {
                c = 'M';
                muddy++;
            } else if (TreeHelper.isRooty(s)) {
                c = 'S';
            } else if (s.getMaterial() == Material.WATER && p.getY() >= root.getY()) {
                c = 'W';
            } else if (path.contains("moss_carpet")) {
                c = 'C';
            } else if (path.equals("mangrovesurfaceroot")) {
                c = 'U';
            }
            if (c != 0) {
                this.dump.println(c + " " + (p.getX() - root.getX()) + " " + (p.getY() - root.getY()) + " " + (p.getZ() - root.getZ()));
            }
        }
        for (BlockPos p : BlockPos.getAllInBox(root.add(-12, topY - 3, -12), root.add(12, topY, 12))) {
            if (TreeHelper.isBranch(world.getBlockState(p))) {
                topX += p.getX() - root.getX();
                topZ += p.getZ() - root.getZ();
                topCount++;
            }
        }
        double lean = topCount == 0 ? 0 : Math.sqrt(Math.pow(topX / topCount, 2) + Math.pow(topZ / topCount, 2));
        String detail = String.format("%s; branches %d (plan %d, on plan %d), leaves %d, canopy x %d..%d z %d..%d top %d, "
                        + "crown offset %.1f, roots %d, muddy %d", extra, branches, plan == null ? -1 : plan.size(), inPlan,
                leaves, minX, maxX, minZ, maxZ, maxY, lean, roots, muddy);
        check(label + " has a trunk and leaves", branches >= 4 && leaves >= 10, detail);
        if (plan != null && label.endsWith("grown")) {
            check(label + " grows only where the vanilla plan goes", inPlan == branches, inPlan + "/" + branches);
        }
        if (label.startsWith("mangrove") || label.startsWith("tallmangrove")) {
            check(label + " has prop roots", roots + muddy >= 4, roots + "+" + muddy);
            StringBuilder sd = new StringBuilder();
            int[] sr = surfaceRoots(world, root, sd);
            boolean flapi = com.exiledradio.backportcore.waterlog.Waterlogging.isAvailable();
            sd.append(", water ").append(this.water).append(flapi ? ", Fluidlogged API" : ", no Fluidlogged API");
            this.out.println("  surface " + label + ": " + sd);
            if (this.water == 0) {
                check(label + " has surface roots where its prop roots land", sr[0] >= 2 && sr[2] == 0 && sr[3] == 0, sd);
            } else if (flapi) {
                check(label + " in water: surface roots keep the water", sr[0] >= 2 && sr[1] == sr[0] && sr[2] == 0 && sr[3] == 0, sd);
            } else {
                check(label + " in water: no surface roots without Fluidlogged API", sr[0] == 0, sd);
            }
        }
        this.dump.flush();
    }
}
