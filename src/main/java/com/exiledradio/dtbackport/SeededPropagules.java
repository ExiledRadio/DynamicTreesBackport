package com.exiledradio.dtbackport;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.storage.WorldSavedData;

import java.util.HashSet;
import java.util.Set;

/**
 * The propagules a mangrove seed planted under water ({@link BackportSpecies#plantPropagule}), per world: they grow
 * into the dynamic mangrove even where Dynamic Trees leaves the backports' saplings alone ({@code
 * replaceVanillaSapling} off), since the seed is Dynamic Trees'. Saved with the world, so a propagule planted before a
 * restart still grows dynamic.
 */
public final class SeededPropagules extends WorldSavedData {

    private static final String NAME = DynamicTreesBackport.MOD_ID + "_seeded_propagules";

    private final Set<Long> spots = new HashSet<Long>();

    public SeededPropagules(String name) {
        super(name);
    }

    private static SeededPropagules of(World world) {
        SeededPropagules data = (SeededPropagules) world.getPerWorldStorage().getOrLoadData(SeededPropagules.class, NAME);
        if (data == null) {
            data = new SeededPropagules(NAME);
            world.getPerWorldStorage().setData(NAME, data);
        }
        return data;
    }

    static void add(World world, BlockPos pos) {
        if (!world.isRemote) {
            SeededPropagules data = of(world);
            if (data.spots.add(pos.toLong())) {
                data.markDirty();
            }
        }
    }

    /** @return true (and forgets it) if a seed planted the propagule here */
    static boolean take(World world, BlockPos pos) {
        SeededPropagules data = of(world);
        if (data.spots.remove(pos.toLong())) {
            data.markDirty();
            return true;
        }
        return false;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        this.spots.clear();
        net.minecraft.nbt.NBTTagList list = nbt.getTagList("spots", net.minecraftforge.common.util.Constants.NBT.TAG_LONG);
        for (int i = 0; i < list.tagCount(); i++) {
            this.spots.add(((net.minecraft.nbt.NBTTagLong) list.get(i)).getLong());
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        net.minecraft.nbt.NBTTagList list = new net.minecraft.nbt.NBTTagList();
        for (long l : this.spots) {
            list.appendTag(new net.minecraft.nbt.NBTTagLong(l));
        }
        nbt.setTag("spots", list);
        return nbt;
    }
}
