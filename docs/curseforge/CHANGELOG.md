# 1.3.1

*   Fixed: a dynamic sapling could look like a stone block right after planting, and stay that way until something beside it changed. This goes for Dynamic Trees' own saplings too.

# 1.3.0

*   The azalea, cherry, crimson, mangrove, pale oak and warped seeds use Dynamic Trees' own seed textures, by the Dynamic Trees team (MIT License), in place of our hand-made ones. The poplar seed keeps its own, turned to face the same way.
*   **Dynamic Trees' own items look as in its newer versions**: the oak, spruce, birch, jungle, acacia, dark oak and apple seeds, the apples on the tree, the dirt bucket and the Dendro Potion. Resource packs still come first. Set by `textures.modernDynamicTrees` in `config/dtbackport.cfg`.
*   **Mangrove roots grow through other mods' mud**: Biomes O' Plenty's mud, and any block in the `blockMud` ore dictionary, turns into muddy mangrove roots as the backports' mud does. Set by `mangrove.mud` in `config/dtbackport.cfg`. Mangrove seeds can be planted on Biomes O' Plenty's mud.
*   Mangrove roots also grow into Biomes O' Plenty's dirt, grass, path, farmland and white sand (new configs only; add them to `mangrove.growThrough` in an old one).
*   Fixed: a fully grown mangrove (most often a generated one) sprouted new prop roots from its trunk and from the ends of its old roots.
*   Fixed: a generated tree given bone meal could lose a log from its trunk's base and be left hanging. Its new growth never touches its old wood now.
*   Fixed: felling a huge crimson or warped fungus left pieces of its hat behind, most in dense forests, along with shroomlights that only the client still saw. The whole hat and its shroomlights come down with the stem now; a neighbor's hat and blocks you placed stay.
*   Fixed: cutting a trunk 3 blocks across (the thick fungi, old pale oaks) at its base could leave its leaves hanging.
*   Fixed: a thick fungus in a tight spot (a ledge, a slot between rocks) stood on a stem thinner than the trunk above it. No log is wider than the one below it now, and a forest only gets a thick fungus where its trunk has room.

# 1.2.0

*   **Huge crimson and warped fungi** (with Nether Update Backport 1.3.0): Dynamic Trees fungi in the crimson and warped forests, in vanilla's places and shape. The stems taper and thicken as they grow, the wart hats hang in a skirt, with weeping vines and shroomlights hidden inside, as vanilla's. They have their own seeds; a planted fungus grows with bone meal, then keeps growing on its own. About one in sixteen grows a thick trunk up to 3 across, and so do four fungi bone-mealed in a 2x2. Felled, the hat and shroomlights drop as blocks.
*   **Crimson and warped forests on Dynamic Trees' circles**: fungi stand evenly, about as many as vanilla's, on every floor of the forest, and none in reach of a bastion or fortress.
*   Fungus hats grow evenly around the stem; no more bare ribs on one side.
*   Generated fungi are mostly grown, with stems close to a whole block. The thick fungus's 3-wide trunk tapers evenly to a whole block under its hat. It stands on nylium and netherrack down to solid ground, and never steps inward.
*   Shroomlights at vanilla's rates, inside the hat and never side by side. A growing fungus gets its own once its hat has room.
*   Wart regrows slowly into gaps in a hat.
*   The Potion of Gigas grows the thick 3x3 fungus, and the Potion of Burgeoning grows a fungus sapling as bone meal does.
*   Weeping and twisting vines never float: a vine with nothing holding it goes, and vines in a growing fungus's way give way.
*   **Mangrove roots grow into the ground**: a prop root reaching dirt, grass, clay, sand, rooted dirt or moss grows into it as muddy mangrove roots, up to 2 blocks deep. Set by `mangrove.growThrough` and `mangrove.groundDepth` in `config/dtbackport.cfg`.
*   **Mangrove roots look grown in**: muddy mangrove roots under the surface roots, surface roots that steer around other trees' roots and climb a block under water, prop roots that taper out from the trunk instead of turning whole a block away from a thin root, and a small mangrove's trunk that tapers up from its whole base instead of jumping to a thin pole.
*   Breaking a mangrove root no longer takes the roots beyond it.
*   **Creaking hearts drop as vanilla's**: the heart with Silk Touch, otherwise 1 to 3 resin clumps, plus experience from a heart the tree grew.
*   **A hurt creaking grows resin on its dynamic tree** (with Tricky Trials Backport 1.3.0), as vanilla's does on pale oak logs: 2 or 3 clumps each time it is hit, near the heart, on the thick trunk's sides and on whole logs, drawn flat on the bark.
*   **The heart glows** with Tricky Trials Backport 1.2.0's Glowing Creaking Hearts on. It draws smooth-lit, with no seam against its logs.
*   Pale oak roots climb one-block rises of pale moss or grass.
*   Azaleas grown from a seed or sapling put rooted dirt under them.
*   An old azalea whose trunk rots away leaves podzol, as modern Dynamic Trees' azaleas do. Off with `azalea.podzol` in `config/dtbackport.cfg`.
*   Cherry leaves need no light, so a shaded cherry grows its whole crown.
*   The creaking pale oak's sapling has its model.
*   A felled tree that fails to draw is hidden and logged instead of crashing the game every time it comes into view (reported after felling a pale oak at its awake creaking heart).
*   The jar is now named `Backport-DynamicTrees-1.2.0.jar`. If you install by hand, delete the old `DynamicTrees-Backport-*.jar` first, or Forge stops with a duplicate mod error.

Needs Tricky Trials Backport 1.2.0 or newer when it is installed (1.3.0 for resin from the creaking). Needs Backport Core 1.7.0 or later.

# 1.1.1

*   **Pale oak roots grow through plants**: pale moss carpets, pale hanging moss, flowers, bushes and tall grass no longer cut a generated pale oak's surface roots short. The roots take their place, as a vanilla tree grows through them; a tall plant's top goes with its bottom.

# 1.1.0

The full release. Every backport tree now grows the way Dynamic Trees' own do, and mangroves, pale gardens and azaleas got a lot of new work.

*   **Trees grow like Dynamic Trees' own** inside their vanilla outlines: twigs off the limbs, branches that taper so only the trunk's base grows thick, and leaves around the twig ends.
*   **Young and old trees**: generated forests mix young, growing trees with mature ones, as Dynamic Trees' own do.
*   **Mangroves**: a tapering trunk and prop roots that grow out like limbs, see-through as vanilla's are. They grow through seagrass and other plants, and stop at kelp as vanilla's do.
*   **Mangrove surface roots**: where a prop root reaches the ground, a Dynamic Trees root runs along it, tapering and forking, up to 7 blocks. They stay when the tree is felled, and roots cut off from the tree go.
*   **Mangroves in water**: plant a mangrove seed under water. Trunks and roots keep the water they grow through (with Fluidlogged API). Mangroves also grow on clay.
*   **Creaking hearts in dynamic pale oaks** (with Tricky Trials Backport 1.1.0): the heart sits in the trunk, wakes at night and spawns its creaking. Felling the tree drops the heart.
*   **Pale gardens grown by Dynamic Trees**, with about as many creaking hearts per area as vanilla's.
*   **Azaleas**: a thin trunk that bends into forked limbs with leaves on every twig, one leaf in four flowering. They grow on every ground vanilla's do, sand, terracotta and snow included.
*   **Poplars**: slim, tapering trunks with limbs that curve out and up into round crowns, and 26.3's shelf mushrooms and leaf litter in dappled forests.
*   **Saplings follow Dynamic Trees' replaceVanillaSapling option**, as vanilla's saplings do.
*   **Faster world generation** under Dynamic Trees' trees.
*   Visual fixes for roots, creaking hearts, cactus, leaves and hanging moss.

# 1.0.1

*   **Seeds for every tree**, drawn like Dynamic Trees' acorns: the cherry seed, mangrove seed, azalea seed, pale oak acorn and poplar seed. Leaves drop them, and a dirt bucket trades them for the backport's sapling and back.
*   **A placed sapling becomes a dynamic sapling at once**, as Dynamic Trees does for vanilla saplings: the cherry sapling, mangrove propagule, azalea bushes, pale oak sapling and poplar sapling. A mangrove propagule placed under water stays the propagule and grows as before.
*   A pale oak grows from one sapling or acorn, as Dynamic Trees' dark oak does.
*   Fixed: felled trees dropped no logs.
*   Fixed: where a Dynamic Trees oak's leaves touched a backport tree, they spread over its canopy.

# 1.0.0

First release.

*   **Dynamic Trees for the backports' trees**, in their vanilla shapes: cherry (Trails & Tales Backport), mangrove and tall mangrove (Wild Update Backport), azalea (Caves & Cliffs Backport), pale oak (Tricky Trials Backport) and red, orange and yellow poplar (Game Drops Backport).
*   Each backport's saplings grow into them, and its biomes generate them in place of its static trees.
*   **Growing mangrove roots**: prop roots reach down from the trunk into the water and mud as the tree grows up, thin at first and thickening with the tree, like its branches, until a grown tree has whole mangrove roots (with moss carpets), as vanilla's. They are mangrove roots (they hold water, and break into mangrove roots), and stay when the tree is felled, as vanilla's do.
*   Azaleas grow over rooted dirt, and mud, moss, rooted dirt and pale moss count as soil.
*   Pale oak trunks thicken as they grow, to nearly two blocks across, as vanilla's 2x2 trunk. They grow through grass, moss carpets and hanging moss, as vanilla trees do.
*   **Whole logs, as vanilla's**: a tree's limbs thicken as it grows, to whole logs when grown, never thin twigs beside a thick trunk. Its leaves live while wood is within six leaves of them, as vanilla's, so the canopy needs no extra twigs; and felling a tree takes all of its leaves.
*   **Bee nests** (with Buzzy Bees Backport): dynamic cherries in cherry groves (1 in 20) and dynamic mangroves (1 in 100) get nests, as their static trees do.
*   **Vanilla canopies**: every tree grows its vanilla foliage placer's exact leaves, filling in as each branch grows: cherry's hanging layers, mangrove's and azalea's loose spread (one azalea leaf in four flowering), pale oak's flat dark oak rows, poplar's rhombus dome.
*   **The static trees' decorations**: mangroves get leaf vines and hanging propagules, pale oaks pale moss and hanging moss (with Tricky Trials Backport), poplars grown from saplings shelf mushrooms (with Game Drops Backport).
*   **Leaf litter under Dynamic Trees' forest and dark forest trees** (with Tricky Trials Backport), which never got any.
*   **Bee nests on Dynamic Trees' oaks and birches grown from saplings near flowers** (1 in 20, with Buzzy Bees Backport).

Needs Dynamic Trees 0.9.27 or newer and Backport Core 1.4.9 or newer. Install it next to the backports whose trees you want dynamic.
