package com.exiledradio.dtbackport;

import com.ferreusveritas.dynamictrees.blocks.BlockDynamicSapling;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.play.server.SPacketBlockChange;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * A placed sapling that became Dynamic Trees' ({@code replaceVanillaSapling}) is sent with its species at once. Otherwise the player's game
 * gets the block first and the species up to a tick later, and Dynamic Trees draws a sapling without a species as stone. {@link SaplingRedraw}
 * is the client's half.
 */
@Mod.EventBusSubscriber(modid = DynamicTreesBackport.MOD_ID)
public final class SaplingSync {

    private SaplingSync() {
    }

    /** Last, after Dynamic Trees and {@link Trees#placed} put their sapling there. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void placed(BlockEvent.PlaceEvent event) {
        if (!(event.getWorld() instanceof WorldServer)) {
            return;
        }
        WorldServer world = (WorldServer) event.getWorld();
        BlockPos pos = event.getPos();
        if (!(world.getBlockState(pos).getBlock() instanceof BlockDynamicSapling)) {
            return;
        }
        TileEntity tile = world.getTileEntity(pos);
        SPacketUpdateTileEntity species = tile == null ? null : tile.getUpdatePacket();
        if (species == null) {
            return;
        }
        for (EntityPlayerMP player : world.getPlayers(EntityPlayerMP.class,
                p -> p.connection != null && world.getPlayerChunkMap().isPlayerWatchingChunk(p, pos.getX() >> 4, pos.getZ() >> 4))) {
            player.connection.sendPacket(new SPacketBlockChange(world, pos));
            player.connection.sendPacket(species);
        }
    }
}
