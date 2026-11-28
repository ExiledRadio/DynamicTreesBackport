package com.exiledradio.dtbackport.check;

import com.mojang.authlib.GameProfile;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.SPacketBlockChange;
import net.minecraft.network.play.server.SPacketChunkData;
import net.minecraft.network.play.server.SPacketMultiBlockChange;
import net.minecraft.network.play.server.SPacketUnloadChunk;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.PlayerInteractionManager;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLServerStartedEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.io.File;
import java.io.PrintWriter;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * What a client sees of generated trees, against what the server holds. With {@code dtb-ghost.txt} in the server
 * folder ({@code x0 z0 x1 z1 step ticksPerStep settleTicks [lane]}), a fake player with a capturing connection is added
 * to the overworld's player chunk map and flown along lanes through the area, so chunks generate, populate and are sent
 * in the order real play gives. The client's copy of each chunk is the server's chunk at the moment its chunk packet was
 * sent, plus every block change packet after. At the end ({@code dtb-ghost-result.txt}), every block where the client's
 * copy and the server differ, by (client block, server block).
 */
@Mod(modid = "dtbackportghostcheck", name = "Dynamic Trees - Backport ghost check", version = "1",
        dependencies = "required-after:dtbackport")
public final class GhostCheck {

    private static final int Y0 = 40;
    private static final int Y1 = 200;

    private final Map<Long, int[]> client = new HashMap<Long, int[]>();
    private final Map<String, Integer> diffs = new TreeMap<String, Integer>();
    private final Map<String, List<String>> samples = new HashMap<String, List<String>>();
    private int sent;
    private int changes;
    private int unloadedDiffs;

    private EntityPlayerMP player;
    private WorldServer world;
    private int[] cfg;
    private final List<int[]> path = new ArrayList<int[]>();
    private int step = -1;
    private int wait;
    private int settle = -1;
    private int start = 60;

    @Mod.EventHandler
    public void started(FMLServerStartedEvent event) throws Exception {
        File f = new File("dtb-ghost.txt");
        if (!f.isFile()) {
            return;
        }
        String[] p = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).trim().split("\\s+");
        this.cfg = new int[p.length];
        for (int i = 0; i < p.length; i++) {
            this.cfg[i] = Integer.parseInt(p[i]);
        }
        int x0 = cfg[0], z0 = cfg[1], x1 = cfg[2], z1 = cfg[3], stepLen = cfg[4];
        int lane = cfg.length > 7 ? cfg[7] : 48;
        boolean east = true;
        for (int z = z0; z <= z1; z += lane) {
            for (int i = 0; i <= (x1 - x0) / stepLen; i++) {
                int x = east ? x0 + i * stepLen : x1 - i * stepLen;
                this.path.add(new int[] {x, z});
            }
            east = !east;
        }
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) throws Exception {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (this.start > 0 && --this.start == 0) {
            begin();
            return;
        }
        if (this.player == null) {
            return;
        }
        if (this.settle > 0) {
            if (this.settle == 20) {
                // Self-test: one block set without telling clients (flag 16) must show as a difference, one set with
                // flag 2 as a block change and no difference.
                int[] at = this.path.get(this.path.size() - 1);
                BlockPos top = this.world.getHeight(new BlockPos(at[0], 0, at[1]));
                this.world.setBlockState(top.up(3), net.minecraft.init.Blocks.GOLD_BLOCK.getDefaultState(), 16);
                this.world.setBlockState(top.up(5), net.minecraft.init.Blocks.DIAMOND_BLOCK.getDefaultState(), 2);
            }
            if (--this.settle == 0) {
                finish();
            }
            return;
        }
        if (this.wait > 0) {
            this.wait--;
            return;
        }
        this.step++;
        if (this.step >= this.path.size()) {
            this.settle = this.cfg[6];
            return;
        }
        int[] at = this.path.get(this.step);
        move(at[0], at[1]);
        this.wait = this.cfg[5];
    }

    private void begin() {
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        this.world = DimensionManager.getWorld(0);
        this.player = new EntityPlayerMP(server, this.world, new GameProfile(UUID.fromString("0d7e1a8c-2f3b-4c5d-9e6f-1a2b3c4d5e6f"),
                "ghostprobe"), new PlayerInteractionManager(this.world));
        NetworkManager nm = new NetworkManager(EnumPacketDirection.SERVERBOUND);
        // Mods' packets to a player look up its channel's FML dispatcher: a channel without one sends them nowhere.
        try {
            for (Field f : NetworkManager.class.getDeclaredFields()) {
                if (f.getType() == io.netty.channel.Channel.class) {
                    f.setAccessible(true);
                    f.set(nm, new io.netty.channel.embedded.EmbeddedChannel());
                }
            }
        } catch (IllegalAccessException e) {
            throw new RuntimeException(e);
        }
        new NetHandlerPlayServer(server, nm, this.player) {
            @Override
            public void sendPacket(Packet<?> packet) {
                capture(packet);
            }

            @Override
            public void update() {
            }
        };
        int[] first = this.path.get(0);
        this.player.setPosition(first[0] + 0.5, 120, first[1] + 0.5);
        this.world.getPlayerChunkMap().addPlayer(this.player);
        this.step = 0;
        this.wait = this.cfg[5];
    }

    private void move(int x, int z) {
        this.player.setPosition(x + 0.5, 120, z + 0.5);
        this.world.getPlayerChunkMap().updateMovingPlayer(this.player);
    }

    private static long key(int cx, int cz) {
        return ChunkPos.asLong(cx, cz);
    }

    private void capture(Packet<?> packet) {
        try {
            if (packet instanceof SPacketChunkData) {
                int[] ints = ints(packet, 3);
                boolean full = bool(packet);
                int cx = ints[0], cz = ints[1], mask = ints[2];
                long k = key(cx, cz);
                int[] col = this.client.get(k);
                if (col == null || full) {
                    col = new int[16 * 16 * (Y1 - Y0)];
                    this.client.put(k, col);
                    mask = 0xFFFF;
                }
                for (int sy = 0; sy < 16; sy++) {
                    if ((mask & (1 << sy)) == 0) {
                        continue;
                    }
                    for (int y = Math.max(Y0, sy * 16); y < Math.min(Y1, sy * 16 + 16); y++) {
                        for (int z = 0; z < 16; z++) {
                            for (int x = 0; x < 16; x++) {
                                col[idx(x, y, z)] = Block.getStateId(this.world.getBlockState(new BlockPos((cx << 4) + x, y, (cz << 4) + z)));
                            }
                        }
                    }
                }
                this.sent++;
            } else if (packet instanceof SPacketBlockChange) {
                BlockPos pos = (BlockPos) field(packet, BlockPos.class);
                IBlockState state = (IBlockState) field(packet, IBlockState.class);
                set(pos, state);
            } else if (packet instanceof SPacketMultiBlockChange) {
                ChunkPos cp = (ChunkPos) field(packet, ChunkPos.class);
                Object[] data = (Object[]) arrayField(packet);
                for (Object d : data) {
                    short off = (Short) field(d, short.class);
                    IBlockState state = (IBlockState) field(d, IBlockState.class);
                    set(new BlockPos((cp.x << 4) + (off >> 12 & 15), off & 255, (cp.z << 4) + (off >> 8 & 15)), state);
                }
            } else if (packet instanceof SPacketUnloadChunk) {
                int[] ints = ints(packet, 2);
                long k = key(ints[0], ints[1]);
                int[] col = this.client.remove(k);
                if (col != null) {
                    this.unloadedDiffs += compare(ints[0], ints[1], col);
                }
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private void set(BlockPos pos, IBlockState state) {
        int[] col = this.client.get(key(pos.getX() >> 4, pos.getZ() >> 4));
        if (col != null && pos.getY() >= Y0 && pos.getY() < Y1) {
            col[idx(pos.getX() & 15, pos.getY(), pos.getZ() & 15)] = Block.getStateId(state);
            this.changes++;
        }
    }

    private static int idx(int x, int y, int z) {
        return ((y - Y0) << 8) | (z << 4) | x;
    }

    private int compare(int cx, int cz, int[] col) {
        int n = 0;
        for (int y = Y0; y < Y1; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    BlockPos pos = new BlockPos((cx << 4) + x, y, (cz << 4) + z);
                    IBlockState server = this.world.getBlockState(pos);
                    int c = col[idx(x, y, z)];
                    if (c == Block.getStateId(server)) {
                        continue;
                    }
                    IBlockState cs = Block.getStateById(c);
                    String cn = String.valueOf(cs.getBlock().getRegistryName());
                    String sn = String.valueOf(server.getBlock().getRegistryName());
                    if (cn.equals(sn)) {
                        cn = cn + "/" + cs.getBlock().getMetaFromState(cs);
                        sn = sn + "/" + server.getBlock().getMetaFromState(server);
                    }
                    String k = "client " + cn + "  server " + sn;
                    this.diffs.merge(k, 1, Integer::sum);
                    List<String> s = this.samples.computeIfAbsent(k, q -> new ArrayList<String>());
                    if (s.size() < 12) {
                        s.add(pos.getX() + " " + pos.getY() + " " + pos.getZ());
                    }
                    n++;
                }
            }
        }
        return n;
    }

    private void finish() throws Exception {
        int live = 0;
        for (Map.Entry<Long, int[]> e : this.client.entrySet()) {
            ChunkPos cp = new ChunkPos((int) (long) e.getKey(), (int) (e.getKey() >> 32));
            live += compare(cp.x, cp.z, e.getValue());
        }
        try (PrintWriter out = new PrintWriter(Files.newBufferedWriter(new File("dtb-ghost-result.txt").toPath(), StandardCharsets.UTF_8))) {
            out.println("chunk packets " + this.sent + ", block changes " + this.changes + ", chunks held at end " + this.client.size());
            out.println("differences: in held chunks " + live + ", in chunks unloaded on the way " + this.unloadedDiffs);
            List<Map.Entry<String, Integer>> list = new ArrayList<Map.Entry<String, Integer>>(this.diffs.entrySet());
            list.sort((a, b) -> b.getValue() - a.getValue());
            for (Map.Entry<String, Integer> e : list) {
                out.println(e.getValue() + "  " + e.getKey() + "   e.g. " + this.samples.get(e.getKey()));
            }
        }
        this.world.getPlayerChunkMap().removePlayer(this.player);
        FMLCommonHandler.instance().getMinecraftServerInstance().initiateShutdown();
    }

    private static int[] ints(Object o, int n) throws IllegalAccessException {
        int[] out = new int[n];
        int i = 0;
        for (Field f : o.getClass().getDeclaredFields()) {
            if (f.getType() == int.class && !java.lang.reflect.Modifier.isStatic(f.getModifiers()) && i < n) {
                f.setAccessible(true);
                out[i++] = f.getInt(o);
            }
        }
        return out;
    }

    private static boolean bool(Object o) throws IllegalAccessException {
        for (Field f : o.getClass().getDeclaredFields()) {
            if (f.getType() == boolean.class && !java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
                f.setAccessible(true);
                return f.getBoolean(o);
            }
        }
        return false;
    }

    private static Object field(Object o, Class<?> type) throws IllegalAccessException {
        for (Field f : o.getClass().getDeclaredFields()) {
            if (type.isAssignableFrom(f.getType()) && !java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
                f.setAccessible(true);
                return f.get(o);
            }
        }
        throw new IllegalStateException("no " + type + " in " + o.getClass());
    }

    private static Object arrayField(Object o) throws IllegalAccessException {
        for (Field f : o.getClass().getDeclaredFields()) {
            if (f.getType().isArray() && !java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
                f.setAccessible(true);
                return f.get(o);
            }
        }
        throw new IllegalStateException("no array in " + o.getClass());
    }
}
