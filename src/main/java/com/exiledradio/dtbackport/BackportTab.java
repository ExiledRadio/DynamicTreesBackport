package com.exiledradio.dtbackport;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** The add-on's creative tab: the installed trees' seeds, with the first tree's seed as its icon. */
final class BackportTab extends CreativeTabs {

    private final ItemStack icon;

    BackportTab(ItemStack icon) {
        super(DynamicTreesBackport.MOD_ID);
        this.icon = icon;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public ItemStack createIcon() {
        return this.icon.copy();
    }
}
