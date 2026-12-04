package com.exiledradio.dtbackport;

import com.ferreusveritas.dynamictrees.blocks.BlockDynamicLeaves;
import com.ferreusveritas.dynamictrees.blocks.LeavesPaging;
import com.ferreusveritas.dynamictrees.systems.DirtHelper;
import com.ferreusveritas.dynamictrees.trees.Species;
import net.minecraft.block.Block;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Loader;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Nether Update Backport's huge crimson and warped fungi as Dynamic Trees: a family per wood, its stem the branch
 * ({@link FungusBranch}), its hat dynamic wart blocks ({@link WartLeaves}), its nylium the soil
 * ({@link RootyNylium}). Each fungus grows in the shape of 1.16's {@code HugeFungusFeature} ({@link FungusSpecies}).
 * Made only when Nether Update Backport is installed with its fungus blocks.
 */
final class Fungi {

    static final String NU = "netherupdatebackport";

    /** One wood: crimson or warped. */
    static final class Wood {
        final String name;
        final boolean crimson;
        /** Fixed leaves sequence (page 2 of our leaves blocks, after the trees' 0-7). */
        final int leavesSeq;
        Block stem;
        Block nylium;
        Block hat;
        Block fungus;
        Block shroomlight;
        Block vines;
        Block vinesPlant;
        WartLeaves.Properties leaves;
        /** The branch of a thick (3x3) fungus's stem ({@code dtbackport:<wood>megabranch}). */
        FungusBranch mega;
        FungusFamily family;
        FungusSpecies species;
        RootyNylium rooty;
        /** Dynamic Trees' soil type that only this wood's nylium is. */
        String soil;

        Wood(String name, boolean crimson, int leavesSeq) {
            this.name = name;
            this.crimson = crimson;
            this.leavesSeq = leavesSeq;
            this.soil = "dtb" + name + "nylium";
        }

        IBlockState leavesState() {
            return this.leaves.getDynamicLeavesState(4);
        }

        /** A weeping vine tip at vanilla's age (0-25), in Nether Update Backport's age range. */
        IBlockState vineTip(int age25) {
            IBlockState tip = this.vines.getDefaultState();
            for (IProperty<?> p : tip.getPropertyKeys()) {
                if (p.getName().equals("age") && p instanceof PropertyInteger) {
                    PropertyInteger age = (PropertyInteger) p;
                    int max = 0;
                    for (Integer v : age.getAllowedValues()) {
                        max = Math.max(max, v);
                    }
                    return tip.withProperty(age, Math.min(max, age25 * (max + 1) / 25));
                }
            }
            return tip;
        }
    }

    static final Wood CRIMSON = new Wood("crimson", true, 8);
    static final Wood WARPED = new Wood("warped", false, 9);
    static final Wood[] WOODS = {CRIMSON, WARPED};

    private Fungi() {
    }

    static boolean present() {
        return Loader.isModLoaded(NU);
    }

    @Nullable
    static Wood wood(Species species) {
        for (Wood w : WOODS) {
            if (w.species != null && w.species == species) {
                return w;
            }
        }
        return null;
    }

    /** In Register&lt;Block&gt;, after Nether Update Backport's: the families, their leaves and rooty nylium. */
    static void blocks(RegistryEvent.Register<Block> event) {
        if (!present()) {
            return;
        }
        for (Wood w : WOODS) {
            w.stem = Trees.block(NU, w.name + "_stem");
            w.nylium = Trees.block(NU, w.name + "_nylium");
            w.fungus = Trees.block(NU, w.name + "_fungus");
            w.hat = w.crimson ? Blocks.NETHER_WART_BLOCK : Trees.block(NU, "warped_wart_block");
            w.shroomlight = Trees.block(NU, "shroomlight");
            w.vines = Trees.block(NU, "weeping_vines");
            w.vinesPlant = Trees.block(NU, "weeping_vines_plant");
            if (w.stem == null || w.nylium == null || w.hat == null || w.shroomlight == null || w.vines == null || w.vinesPlant == null) {
                DynamicTreesBackport.LOGGER.warn("Nether Update Backport is installed without its {} fungus blocks (its fungus stream off?): "
                        + "no dynamic {} fungi.", w.name, w.name);
                continue;
            }
            if (DirtHelper.getSoilFlags(w.soil) == 0) {
                DirtHelper.createNewAdjective(w.soil);
            }
            DirtHelper.registerSoil(w.nylium, w.soil);
            w.leaves = new WartLeaves.Properties(w.hat.getDefaultState());
            LeavesPaging.getLeavesMapForModId(DynamicTreesBackport.MOD_ID).computeIfAbsent(w.leavesSeq / 4,
                    k -> (BlockDynamicLeaves) new WartLeaves().setDefaultNaming(DynamicTreesBackport.MOD_ID, "leaves" + k));
            LeavesPaging.getLeavesBlockForSequence(DynamicTreesBackport.MOD_ID, w.leavesSeq, w.leaves);
            w.rooty = new RootyNylium(w);
            w.family = FungusFamily.create(w);
            List<Block> blocks = new ArrayList<Block>();
            w.family.getRegisterableBlocks(blocks);
            blocks.add(w.rooty);
            event.getRegistry().registerAll(blocks.toArray(new Block[0]));
        }
    }

    static void items(RegistryEvent.Register<Item> event) {
        for (Wood w : WOODS) {
            if (w.family != null) {
                List<Item> items = new ArrayList<Item>();
                w.family.getRegisterableItems(items);
                event.getRegistry().registerAll(items.toArray(new Item[0]));
            }
        }
    }

    static void species(RegistryEvent.Register<Species> event) {
        for (Wood w : WOODS) {
            if (w.species != null) {
                event.getRegistry().register(w.species);
            }
        }
    }

    /** Once every item exists: the stems felled fungi drop. */
    static void init() {
        for (Wood w : WOODS) {
            if (w.family != null) {
                w.family.resolveLogDrop();
            }
        }
    }
}
