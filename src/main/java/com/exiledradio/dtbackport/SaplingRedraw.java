package com.exiledradio.dtbackport;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import com.ferreusveritas.dynamictrees.blocks.BlockDynamicSapling;
import com.ferreusveritas.dynamictrees.trees.Species;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Draws a new dynamic sapling again once its species has arrived. Dynamic Trees' tile entity takes the species from the server but does not ask
 * for a redraw, so a sapling drawn before that stayed a stone block until something beside it changed. Any tree's sapling, not only ours.
 */
@SideOnly(Side.CLIENT)
@Mod.EventBusSubscriber(modid = DynamicTreesBackport.MOD_ID, value = Side.CLIENT)
public final class SaplingRedraw {

    /** How long a species may take, in ticks. One that never comes belongs to a mod that is gone. */
    private static final int WAIT = 200;

    /** New saplings without a species, and the ticks they have left. Client thread only. */
    private static final Map<BlockPos, Integer> WAITING = new HashMap<BlockPos, Integer>();

    private SaplingRedraw() {
    }

    @SubscribeEvent
    public static void load(WorldEvent.Load event) {
        if (event.getWorld().isRemote) {
            WAITING.clear();
            event.getWorld().addEventListener(new Changes());
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || WAITING.isEmpty()) {
            return;
        }
        World world = Minecraft.getMinecraft().world;
        if (world == null) {
            WAITING.clear();
            return;
        }
        for (Iterator<Map.Entry<BlockPos, Integer>> it = WAITING.entrySet().iterator(); it.hasNext();) {
            Map.Entry<BlockPos, Integer> e = it.next();
            BlockPos pos = e.getKey();
            IBlockState state = world.getBlockState(pos);
            if (!(state.getBlock() instanceof BlockDynamicSapling) || e.getValue() <= 0) {
                it.remove();
            } else if (((BlockDynamicSapling) state.getBlock()).getSpecies(world, pos, state) != Species.NULLSPECIES) {
                world.markBlockRangeForRenderUpdate(pos, pos);
                it.remove();
            } else {
                e.setValue(e.getValue() - 1);
            }
        }
    }

    /** Notes each sapling that appears in the client's world. */
    private static final class Changes extends net.minecraft.pathfinding.PathWorldListener {

        @Override
        public void notifyBlockUpdate(World world, BlockPos pos, IBlockState oldState, IBlockState newState, int flags) {
            if (newState.getBlock() instanceof BlockDynamicSapling && oldState.getBlock() != newState.getBlock()) {
                WAITING.put(pos.toImmutable(), WAIT);
            }
        }
    }
}
