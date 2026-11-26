package com.exiledradio.dtbackport;

import com.ferreusveritas.dynamictrees.api.cells.ICell;
import com.ferreusveritas.dynamictrees.api.cells.ICellKit;
import com.ferreusveritas.dynamictrees.api.cells.ICellSolver;
import com.ferreusveritas.dynamictrees.util.SimpleVoxmap;
import net.minecraft.util.EnumFacing;

/**
 * Leaves in the vanilla foliage placer's shape: this mod places every leaf ({@link Plan#foliage}), and Dynamic Trees
 * only keeps them alive. A leaf lives while wood is within four leaves of it (wood gives 5, each leaf one less), so a
 * leaf cut off from its tree decays; it never spreads leaves of its own ({@link BackportLeaves}), and worldgen adds no
 * cluster of Dynamic Trees' own (the cluster is empty).
 */
final class VanillaFoliageKit implements ICellKit {

    static final VanillaFoliageKit INSTANCE = new VanillaFoliageKit();
    /** The farthest a leaf can be from wood, counting leaf to leaf. */
    static final int REACH = 4;

    private static final ICell[] LEAVES = new ICell[16];
    private static final ICell BRANCH = new Value(REACH + 1);

    static {
        for (int i = 0; i < LEAVES.length; i++) {
            LEAVES[i] = new Value(i);
        }
    }

    private final SimpleVoxmap cluster = new SimpleVoxmap(1, 1, 1).setCenter(new net.minecraft.util.math.BlockPos(0, 0, 0));

    private VanillaFoliageKit() {
    }

    @Override
    public ICell getCellForLeaves(int hydro) {
        return LEAVES[Math.max(0, Math.min(15, hydro))];
    }

    @Override
    public ICell getCellForBranch(int radius, int meta) {
        return radius > 0 ? BRANCH : LEAVES[0];
    }

    @Override
    public ICellSolver getCellSolver() {
        return cells -> {
            int best = 0;
            for (EnumFacing f : EnumFacing.VALUES) {
                ICell c = cells[f.ordinal()];
                if (c != null) {
                    best = Math.max(best, c.getValueFromSide(f.getOpposite()));
                }
            }
            return Math.max(0, Math.min(REACH, best - 1));
        };
    }

    @Override
    public SimpleVoxmap getLeafCluster() {
        return this.cluster;
    }

    @Override
    public int getDefaultHydration() {
        return REACH;
    }

    private static final class Value implements ICell {
        private final int value;

        Value(int value) {
            this.value = value;
        }

        @Override
        public int getValue() {
            return this.value;
        }

        @Override
        public int getValueFromSide(EnumFacing side) {
            return this.value;
        }
    }
}
