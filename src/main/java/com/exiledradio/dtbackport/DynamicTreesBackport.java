package com.exiledradio.dtbackport;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Dynamic Trees - Backport: Dynamic Trees species for the Backport family's trees (cherry, mangrove, azalea, pale oak,
 * poplar), each made only when the backport that owns it is installed. The backports place their trees where they did;
 * Backport Core's {@code DynamicTrees.grow} grows these species there instead.
 */
@Mod(modid = DynamicTreesBackport.MOD_ID, name = DynamicTreesBackport.NAME, version = DynamicTreesBackport.VERSION,
        acceptedMinecraftVersions = "[1.12.2]",
        updateJSON = "https://raw.githubusercontent.com/ExiledRadio/BackportCore/main/updates/dtbackport.json",
        dependencies = "required-after:dynamictrees@[0.9.27,);required-after:backportcore@[1.7.0,);"
                + "after:trailsandtalesbackport;after:wildupdatebackport;after:cavesandcliffsbackport;"
                + "after:trickytrialsbackport@[1.2.0,);after:gamedropsbackport;after:buzzybeesbackport;after:netherupdatebackport")
public final class DynamicTreesBackport {

    public static final String MOD_ID = "dtbackport";
    public static final String NAME = "@MOD_NAME@";
    public static final String VERSION = "@VERSION@";
    public static final Logger LOGGER = LogManager.getLogger(MOD_ID);

    /** Before the game's first resource load, which comes before pre-init: the texture packs. */
    @Mod.EventHandler
    public void construct(net.minecraftforge.fml.common.event.FMLConstructionEvent event) {
        if (event.getSide().isClient()) {
            CactusTextures.install();
            ModernTextures.install();
        }
    }

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        Trees.preInit();
        if (event.getSide().isClient()) {
            SafeFallingTreeRender.register();
        }
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        Trees.init();
        BeeNestTrees.init();
        DynamicTreeLitter.init();
        FungusForests.init();
        SaplingNests.init();
        if (event.getSide().isClient()) {
            ClientSetup.colors();
        }
    }
}
