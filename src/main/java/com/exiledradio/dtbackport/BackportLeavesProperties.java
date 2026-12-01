package com.exiledradio.dtbackport;

import com.ferreusveritas.dynamictrees.api.cells.ICellKit;
import com.ferreusveritas.dynamictrees.blocks.LeavesProperties;
import net.minecraft.block.state.IBlockState;

/** Dynamic leaves that look like, drop like and tint like a backport's leaves block. */
final class BackportLeavesProperties extends LeavesProperties {

    private final int smother;
    private final int light;

    BackportLeavesProperties(IBlockState primitive, ICellKit cellKit, int smother, int light) {
        super(primitive, cellKit);
        this.smother = smother;
        this.light = light;
    }

    @Override
    public int getLightRequirement() {
        return GrowthStages.lightRequirement != null ? GrowthStages.lightRequirement : this.light;
    }

    @Override
    public int getSmotherLeavesMax() {
        return this.smother;
    }
}
