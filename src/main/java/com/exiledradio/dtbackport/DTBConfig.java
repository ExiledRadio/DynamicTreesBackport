package com.exiledradio.dtbackport;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.config.Config;
import net.minecraftforge.common.config.ConfigManager;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.oredict.OreDictionary;

import java.util.HashSet;
import java.util.Set;

/** {@code config/dtbackport.cfg}. */
@Config(modid = DynamicTreesBackport.MOD_ID)
@Mod.EventBusSubscriber(modid = DynamicTreesBackport.MOD_ID)
public final class DTBConfig {

    @Config.Comment("Mangrove roots.")
    public static final Mangrove mangrove = new Mangrove();

    public static final class Mangrove {
        @Config.Comment({"Ground a dynamic mangrove's prop roots grow into, turning it into muddy mangrove roots (vanilla's roots grow only",
                "through mud, and stop at other ground). Block names (modid:block) or ore dictionary names (ore:name).",
                "Blocks with a tile entity, unbreakable blocks and Dynamic Trees' own blocks are never grown through."})
        public String[] growThrough = {"minecraft:dirt", "minecraft:grass", "minecraft:mycelium", "minecraft:clay", "minecraft:sand",
                "minecraft:grass_path", "minecraft:farmland", "cavesandcliffsbackport:rooted_dirt", "cavesandcliffsbackport:moss_block",
                "trickytrialsbackport:pale_moss_block"};

        @Config.Comment("How many blocks of that ground in a row a root arm grows into before it stops (mud does not count).")
        @Config.RangeInt(min = 0, max = 15)
        public int groundDepth = 2;
    }

    @Config.Comment("Azaleas.")
    public static final Azalea azalea = new Azalea();

    public static final class Azalea {
        @Config.Comment({"An old azalea whose trunk rots away leaves podzol where it stood, as modern Dynamic Trees' azaleas do.",
                "Vanilla's azaleas never make podzol."})
        public boolean podzol = true;
    }

    private static Set<Block> blocks;
    private static Set<Integer> ores;

    private DTBConfig() {
    }

    @SubscribeEvent
    public static void changed(ConfigChangedEvent.OnConfigChangedEvent event) {
        if (event.getModID().equals(DynamicTreesBackport.MOD_ID)) {
            ConfigManager.sync(DynamicTreesBackport.MOD_ID, Config.Type.INSTANCE);
            blocks = null;
        }
    }

    /** After {@link Mangrove#growThrough} changes in code (the server check): read it again. */
    public static void reload() {
        blocks = null;
    }

    private static void resolve() {
        Set<Block> b = new HashSet<Block>();
        Set<Integer> o = new HashSet<Integer>();
        for (String s : mangrove.growThrough) {
            s = s.trim();
            if (s.startsWith("ore:")) {
                o.add(OreDictionary.getOreID(s.substring(4)));
            } else if (!s.isEmpty()) {
                Block block = Block.REGISTRY.getObject(new ResourceLocation(s));
                if (block != null && block != net.minecraft.init.Blocks.AIR) {
                    b.add(block);
                }
            }
        }
        ores = o;
        blocks = b;
    }

    /** Ground a mangrove root may grow into ({@link Mangrove#growThrough}). */
    static boolean rootsGrowThrough(World world, BlockPos pos, IBlockState state) {
        if (blocks == null) {
            resolve();
        }
        Block block = state.getBlock();
        if (block.hasTileEntity(state) || state.getBlockHardness(world, pos) < 0 || com.ferreusveritas.dynamictrees.api.TreeHelper.isTreePart(block)) {
            return false;
        }
        if (blocks.contains(block)) {
            return true;
        }
        if (ores.isEmpty()) {
            return false;
        }
        Item item = Item.getItemFromBlock(block);
        if (item == net.minecraft.init.Items.AIR) {
            return false;
        }
        for (int id : OreDictionary.getOreIDs(new ItemStack(item, 1, block.damageDropped(state)))) {
            if (ores.contains(id)) {
                return true;
            }
        }
        return false;
    }
}
