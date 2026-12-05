package com.exiledradio.dtbackport;

import com.ferreusveritas.dynamictrees.api.treedata.ILeavesProperties;
import com.ferreusveritas.dynamictrees.items.Seed;
import com.ferreusveritas.dynamictrees.trees.TreeFamily;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

/** A backport tree's Dynamic Trees family: its branch block (thick for the pale oak), log and leaves. */
final class BackportFamily extends TreeFamily {

    /** {@link TreeFamily}'s constructor asks {@link #isThick} before this class's fields are set. */
    private static Trees.Def building;

    final Trees.Def def;
    /**
     * The dark oak's surface roots, for a tree grown as Dynamic Trees' dark oak ({@link Trees.Def#darkOak}); the mangrove's
     * from where its prop roots land ({@link MangroveSurfaceRoot}).
     */
    private com.ferreusveritas.dynamictrees.blocks.BlockSurfaceRoot surfaceRoots;

    private BackportFamily(Trees.Def def, IBlockState log) {
        super(new ResourceLocation(DynamicTreesBackport.MOD_ID, def.family));
        this.def = def;
        if (def.darkOak) {
            this.surfaceRoots = new com.ferreusveritas.dynamictrees.blocks.BlockSurfaceRoot(net.minecraft.block.material.Material.WOOD, getName() + "root");
        } else if (def.family.equals("mangrove")) {
            // "mangroveroot" is taken: the growing prop root (MangroveRootBlock).
            MangroveRoots.surfaceRoots = new MangroveSurfaceRoot(getName() + "surfaceroot");
            this.surfaceRoots = MangroveRoots.surfaceRoots;
        }
        setPrimitiveLog(log);
        for (Trees.LeavesDef l : def.leaves) {
            l.properties.setTree(this);
            IBlockState primitive = l.properties.getPrimitiveLeaves();
            addConnectableVanillaLeaves(state -> state.getBlock() == primitive.getBlock());
        }
        for (Trees.SpeciesDef s : def.species) {
            s.species = new BackportSpecies(this, s);
        }
        setCommonSpecies(def.species.get(0).species);
        // The Potion of Gigas turns a fungus into its thick 3x3 one.
        if (def.fungus && def.species.size() > 1) {
            def.species.get(0).species.setMegaSpecies(def.species.get(1).species);
        }
        // Nether stems never burn.
        if (def.fungus && getDynamicBranch() instanceof com.ferreusveritas.dynamictrees.blocks.BlockBranchBasic) {
            ((com.ferreusveritas.dynamictrees.blocks.BlockBranchBasic) getDynamicBranch()).setFlammability(0).setFireSpreadSpeed(0);
            if (getDynamicBranch() instanceof com.ferreusveritas.dynamictrees.blocks.BlockBranchThick) {
                ((com.ferreusveritas.dynamictrees.blocks.BlockBranchBasic) ((com.ferreusveritas.dynamictrees.blocks.BlockBranchThick) getDynamicBranch())
                        .getPairSide(true)).setFlammability(0).setFireSpreadSpeed(0);
            }
        }
        // The tree's seed, drawn as Dynamic Trees draws its acorns: dtbackport:cherryseed, poplarseed and so on.
        def.species.get(0).species.setSeedStack(new ItemStack(new Seed(DynamicTreesBackport.MOD_ID + ":" + def.family + "seed")));
        for (int i = 1; i < def.species.size(); i++) {
            def.species.get(i).species.setRequiresTileEntity(true);
        }
    }

    static synchronized BackportFamily create(Trees.Def def, IBlockState log) {
        building = def;
        try {
            return new BackportFamily(def, log);
        } finally {
            building = null;
        }
    }

    /**
     * The log a felled tree drops. Dynamic Trees takes it from the log block's item, which the backports register after
     * their blocks, so at construction it is still empty; set again in init.
     */
    void resolveLogDrop() {
        setPrimitiveLog(getPrimitiveLog());
    }

    @Override
    public boolean isThick() {
        return (this.def != null ? this.def : building).thick;
    }

    /** Dynamic Trees' branch, same name, keeping the vanilla canopy and trunk rules ({@link Branches}). */
    @Override
    public com.ferreusveritas.dynamictrees.blocks.BlockBranch createBranch() {
        return Branches.create(getName() + "branch", isThick(), (this.def != null ? this.def : building).throughWater);
    }

    @Override
    public java.util.List<net.minecraft.block.Block> getRegisterableBlocks(java.util.List<net.minecraft.block.Block> blocks) {
        blocks = super.getRegisterableBlocks(blocks);
        if (this.surfaceRoots != null) {
            blocks.add(this.surfaceRoots);
        }
        return blocks;
    }

    @Override
    public com.ferreusveritas.dynamictrees.blocks.BlockSurfaceRoot getSurfaceRoots() {
        return this.surfaceRoots;
    }

    @Override
    public ILeavesProperties getCommonLeaves() {
        return this.def.leaves.get(0).properties;
    }
}
