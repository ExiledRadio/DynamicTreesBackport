package com.exiledradio.dtbackport;

import com.ferreusveritas.dynamictrees.api.treedata.ILeavesProperties;
import com.ferreusveritas.dynamictrees.blocks.BlockBranch;
import com.ferreusveritas.dynamictrees.trees.TreeFamily;
import net.minecraft.util.ResourceLocation;

/** A huge fungus's Dynamic Trees family ({@code dtbackport:crimson}, {@code dtbackport:warped}): its stem and its hat. */
final class FungusFamily extends TreeFamily {

    final Fungi.Wood wood;

    private FungusFamily(Fungi.Wood wood) {
        super(new ResourceLocation(DynamicTreesBackport.MOD_ID, wood.name));
        this.wood = wood;
        setPrimitiveLog(wood.stem.getDefaultState());
        wood.leaves.setTree(this);
        wood.species = new FungusSpecies(this, wood);
        setCommonSpecies(wood.species);
    }

    static FungusFamily create(Fungi.Wood wood) {
        return new FungusFamily(wood);
    }

    /** Nether Update Backport registers its stem's item after its blocks: read again in init. */
    void resolveLogDrop() {
        setPrimitiveLog(getPrimitiveLog());
    }

    @Override
    public BlockBranch createBranch() {
        return new FungusBranch(getName() + "branch");
    }

    @Override
    public ILeavesProperties getCommonLeaves() {
        return this.wood != null ? this.wood.leaves : super.getCommonLeaves();
    }
}
