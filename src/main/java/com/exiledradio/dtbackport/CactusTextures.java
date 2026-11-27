package com.exiledradio.dtbackport;

import com.exiledradio.backportcore.CoreConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.client.resources.data.IMetadataSection;
import net.minecraft.client.resources.data.MetadataSerializer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.awt.image.BufferedImage;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Dynamic Trees' cactus cuts its trunk and arms from the middle of the cactus texture (columns 3-12 and 4-11). The
 * 1.14 texture Backport Core's modern textures bring keeps its outline and spines at the edges, so that middle is
 * flat stripes. This add-on points Dynamic Trees' cactus at its own textures, the 1.14 cactus squeezed into that
 * middle ({@code assets/dtbackport/textures/blocks/cactus_branch_*}); with the modern textures off, this pack serves
 * 1.12's cactus under those names instead, so the dynamic cactus always matches the vanilla one.
 */
@SideOnly(Side.CLIENT)
final class CactusTextures implements IResourcePack {

    private static final String SIDE = "textures/blocks/cactus_branch_side.png";
    private static final String TOP = "textures/blocks/cactus_branch_top.png";

    private CactusTextures() {
    }

    /** From construction, before the game's first resource load: on top of every pack, as Core places its own. */
    static void install() {
        List<IResourcePack> packs = ObfuscationReflectionHelper.getPrivateValue(Minecraft.class, Minecraft.getMinecraft(), "field_110449_ao");
        packs.add(new CactusTextures());
    }

    /** Core's switch for its modern textures, as Core reads it. */
    private static boolean modern() {
        return CoreConfig.textures.modernTextures && CoreConfig.lookAndFeel.newerLook;
    }

    private static String vanilla(ResourceLocation location) {
        if (!DynamicTreesBackport.MOD_ID.equals(location.getNamespace())) {
            return null;
        }
        if (SIDE.equals(location.getPath())) {
            return "textures/blocks/cactus_side.png";
        }
        if (TOP.equals(location.getPath())) {
            return "textures/blocks/cactus_top.png";
        }
        return null;
    }

    @Override
    public InputStream getInputStream(ResourceLocation location) throws IOException {
        String path = vanilla(location);
        if (path == null || modern()) {
            throw new FileNotFoundException(location.toString());
        }
        return Minecraft.getMinecraft().getResourcePackRepository().rprDefaultResourcePack
                .getInputStream(new ResourceLocation("minecraft", path));
    }

    @Override
    public boolean resourceExists(ResourceLocation location) {
        return vanilla(location) != null && !modern();
    }

    @Override
    public Set<String> getResourceDomains() {
        return Collections.singleton(DynamicTreesBackport.MOD_ID);
    }

    @Override
    public <T extends IMetadataSection> T getPackMetadata(MetadataSerializer serializer, String section) {
        return null;
    }

    @Override
    public BufferedImage getPackImage() throws IOException {
        throw new FileNotFoundException("pack.png");
    }

    @Override
    public String getPackName() {
        return "Dynamic Trees - Backport cactus";
    }
}
