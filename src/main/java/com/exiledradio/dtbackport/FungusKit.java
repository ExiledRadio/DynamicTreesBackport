package com.exiledradio.dtbackport;

import com.ferreusveritas.dynamictrees.api.cells.ICell;
import com.ferreusveritas.dynamictrees.api.cells.ICellKit;
import com.ferreusveritas.dynamictrees.api.cells.ICellSolver;
import com.ferreusveritas.dynamictrees.util.SimpleVoxmap;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

/**
 * A huge fungus's hat as Dynamic Trees grows it, after modern Dynamic Trees' {@code NetherFungusLeafCell}: wart blocks
 * gather round the stem's top and the ribs under it, and hang. A wart block beside wood is wettest (4) and passes its
 * water every way; any drier one passes it only down, one less a block. So the hat closes over the ribs and a ring round
 * them, and its rim hangs two blocks below, as vanilla's skirt.
 */
final class FungusKit implements ICellKit {

    static final FungusKit INSTANCE = new FungusKit();
    private static final int WOOD = 5;
    /** The thickest wood that waters wart. */
    static final int THIN = 3;

    private static final ICell[] LEAVES = new ICell[5];
    private static final ICell BRANCH = new Leaf(WOOD);

    static {
        for (int i = 0; i < LEAVES.length; i++) {
            LEAVES[i] = new Leaf(i);
        }
    }

    private final SimpleVoxmap cluster;

    private FungusKit() {
        // The cluster Dynamic Trees places round each end at generation: what the solver keeps round one block of wood.
        // Filled first, centered after: SimpleVoxmap.setVoxel(x, y, z) counts from the center once one is set, and set
        // first it shifted the whole hat 2 east and 2 south (the user's one-sided hats and bare ribs).
        SimpleVoxmap cluster = new SimpleVoxmap(5, 4, 5);
        int[][][] h = new int[5][4][5];
        h[2][2][2] = WOOD;
        for (int pass = 0; pass < 6; pass++) {
            for (int x = 0; x < 5; x++) {
                for (int y = 0; y < 4; y++) {
                    for (int z = 0; z < 5; z++) {
                        if (x == 2 && y == 2 && z == 2) {
                            continue;
                        }
                        int best = 0;
                        for (EnumFacing f : EnumFacing.VALUES) {
                            int nx = x + f.getXOffset(), ny = y + f.getYOffset(), nz = z + f.getZOffset();
                            if (nx < 0 || ny < 0 || nz < 0 || nx >= 5 || ny >= 4 || nz >= 5) {
                                continue;
                            }
                            best = Math.max(best, passed(h[nx][ny][nz], f.getOpposite()));
                        }
                        h[x][y][z] = Math.max(0, best - 1);
                    }
                }
            }
        }
        for (int x = 0; x < 5; x++) {
            for (int y = 0; y < 4; y++) {
                for (int z = 0; z < 5; z++) {
                    if (h[x][y][z] > 0 && h[x][y][z] < WOOD) {
                        cluster.setVoxel(x, y, z, (byte) h[x][y][z]);
                    }
                }
            }
        }
        this.cluster = cluster.setCenter(new BlockPos(2, 2, 2));
    }

    /** What a cell of this value gives the block on its {@code side}: wood and wet wart every way, drier wart only down. */
    private static int passed(int value, EnumFacing side) {
        if (value >= 4) {
            return value;
        }
        return side == EnumFacing.DOWN ? value : 0;
    }

    @Override
    public ICell getCellForLeaves(int hydro) {
        return LEAVES[Math.max(0, Math.min(4, hydro))];
    }

    @Override
    public ICell getCellForBranch(int radius, int meta) {
        // The thin wood waters the hat: the ribs and the stem's top in the hat, as they thicken a little with the fungus
        // (only radius 1 left a thickened rib bare, its wart gone on that side). The stem under the hat is thickened
        // past this (BackportSpecies.fungusStem), so it carries no wart down its length.
        return radius <= THIN ? BRANCH : LEAVES[0];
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
            return Math.max(0, Math.min(4, best - 1));
        };
    }

    @Override
    public SimpleVoxmap getLeafCluster() {
        return this.cluster;
    }

    @Override
    public int getDefaultHydration() {
        return 4;
    }

    private static final class Leaf implements ICell {
        private final int value;

        Leaf(int value) {
            this.value = value;
        }

        @Override
        public int getValue() {
            return this.value;
        }

        @Override
        public int getValueFromSide(EnumFacing side) {
            return passed(this.value, side);
        }
    }
}
