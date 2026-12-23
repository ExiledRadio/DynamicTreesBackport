package com.exiledradio.dtbackport;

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
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Dynamic Trees' own items as its newer versions (release/1.21.1) draw them: the seeds, the apple, the dirt bucket and
 * the Dendro Potion. This add-on's seeds are drawn the newer way, which faces the other way from 0.9.29's.
 * The files are under {@code assets/dtbackport/dynamictrees/}, by the path they take the place of in Dynamic Trees. Every
 * resource pack still comes before them. Off with {@code textures.modernDynamicTrees}.
 */
@SideOnly(Side.CLIENT)
final class ModernTextures implements IResourcePack {

    private static final String DYNAMIC_TREES = "dynamictrees";
    private static final String ROOT = "/assets/dtbackport/dynamictrees/";
    private static final Set<String> FILES = new HashSet<String>(Arrays.asList(
            "textures/items/oakseed.png", "textures/items/spruceseed.png", "textures/items/birchseed.png",
            "textures/items/jungleseed.png", "textures/items/acaciaseed.png", "textures/items/darkoakseed.png",
            "textures/items/appleseed.png", "textures/items/dirtbucket.png", "textures/items/dendropotion.png",
            "textures/items/dendropotion_overlay.png", "textures/blocks/apple.png", "models/item/dendropotion.json",
            "models/block/apple_age0.json", "models/block/apple_age1.json", "models/block/apple_age2.json",
            "models/block/apple_age3.json"));

    private ModernTextures() {
    }

    /** From construction, before the game's first resource load: above the mods' own files, below the player's packs. */
    static void install() {
        List<IResourcePack> packs = ObfuscationReflectionHelper.getPrivateValue(Minecraft.class, Minecraft.getMinecraft(), "field_110449_ao");
        packs.add(new ModernTextures());
    }

    @Override
    public boolean resourceExists(ResourceLocation location) {
        return DTBConfig.textures.modernDynamicTrees && DYNAMIC_TREES.equals(location.getNamespace())
                && FILES.contains(location.getPath());
    }

    @Override
    public InputStream getInputStream(ResourceLocation location) throws IOException {
        InputStream in = resourceExists(location) ? ModernTextures.class.getResourceAsStream(ROOT + location.getPath()) : null;
        if (in == null) {
            throw new FileNotFoundException(location.toString());
        }
        return in;
    }

    @Override
    public Set<String> getResourceDomains() {
        return Collections.singleton(DYNAMIC_TREES);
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
        return "Dynamic Trees - Backport modern textures";
    }
}
