package com.exiledradio.dtbackport;

import com.ferreusveritas.dynamictrees.api.cells.ICellKit;
import com.ferreusveritas.dynamictrees.blocks.LeavesProperties;
import net.minecraft.block.state.IBlockState;

/** Dynamic leaves that look like, drop like and tint like a backport's leaves block. */
final class BackportLeavesProperties extends LeavesProperties {

    private final int smother;

    BackportLeavesProperties(IBlockState primitive, ICellKit cellKit, int smother) {
        super(primitive, cellKit);
        this.smother = smother;
    }

    @Override
    public int getSmotherLeavesMax() {
        return this.smother;
    }
}
